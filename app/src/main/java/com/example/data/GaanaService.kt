package com.example.data

import android.util.Base64
import com.example.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class GaanaSearchCandidate(
    val seokey: String,
    val title: String,
    val artists: String,
    val language: String,
    val artwork: String
)

data class GaanaTrackDetail(
    val seokey: String,
    val title: String,
    val artists: String,
    val album: String,
    val language: String,
    val durationSec: Int?,
    val artwork: String,
    val veryHighUrl: String,
    val highUrl: String,
    val mediumUrl: String
)

/**
 * Kotlin port of IsaiStream's GaanaPy resolver (`gaanaResolver.ts`), generalized
 * for multi-language full-length audio resolution (Tamil, Malayalam, Telugu, Kannada, English).
 * Supports Gaana `apiv2`, Gaana SSR `/search/songs/{query}`, and direct `/song/{seokey}` slug probing.
 */
class GaanaService {

    companion object {
        private const val GAANA_AES_KEY = "gy1t#b@jl(b\$wtme"
        private const val GAANA_BLOCK_SIZE = 16
        private const val GAANA_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private val SUPPORTED_LANGUAGES = setOf("tamil", "malayalam", "telugu", "kannada", "english", "hindi")
        private val SCRIPT_TAG_REGEX = Regex("""<script[^>]*>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)
        private const val POSITIVE_TTL_MS = 45 * 60_000L
        private const val NEGATIVE_TTL_MS = 3 * 60_000L
        private const val WAF_COOLDOWN_MS = 90 * 1000L
    }

    private data class CacheEntry(
        val result: ResolvedAudioResult,
        val expiresAt: Long
    )

    private val keySpec by lazy {
        SecretKeySpec(GAANA_AES_KEY.toByteArray(Charsets.UTF_8), "AES")
    }

    private val resolutionCache = ConcurrentHashMap<String, CacheEntry>()
    @Volatile
    private var apiV2BlockedUntil = 0L

    fun decryptStreamUrl(encryptedData: String): String {
        return try {
            val clean = encryptedData.trim()
            if (clean.length < 20) return ""
            val offset = clean[0].digitToIntOrNull() ?: return ""
            if (offset < 0 || clean.length <= offset + GAANA_BLOCK_SIZE) return ""

            val ivRaw = clean.substring(offset, offset + GAANA_BLOCK_SIZE)
            val ivBytes = ivRaw.toByteArray(Charsets.UTF_8)
            if (ivBytes.size != GAANA_BLOCK_SIZE) return ""

            val cipherB64 = clean.substring(offset + GAANA_BLOCK_SIZE)
            val cipherBytes = Base64.decode(cipherB64, Base64.DEFAULT)
            if (cipherBytes.isEmpty() || cipherBytes.size % GAANA_BLOCK_SIZE != 0) return ""

            val cipher = Cipher.getInstance("AES/CBC/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, IvParameterSpec(ivBytes))
            val decrypted = cipher.doFinal(cipherBytes)
            if (decrypted.isEmpty()) return ""

            val padLen = decrypted.last().toInt() and 0xFF
            var end = decrypted.size
            if (padLen in 1..GAANA_BLOCK_SIZE && decrypted.size >= padLen) {
                val validPad = (0 until padLen).all { (decrypted[decrypted.size - 1 - it].toInt() and 0xFF) == padLen }
                if (validPad) end = decrypted.size - padLen
            }

            val decoded = String(decrypted, 0, end, Charsets.UTF_8)
                .trimEnd('\u0000')
                .trim()
                .replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
            if (decoded.startsWith("https://", ignoreCase = true)) decoded else ""
        } catch (_: Throwable) {
            ""
        }
    }

    fun isAllowedGaanaCdnUrl(rawUrl: String): Boolean {
        return try {
            val u = URL(rawUrl)
            if (!u.protocol.equals("https", ignoreCase = true)) return false
            val host = u.host.lowercase(Locale.US)
            host.endsWith(".akamaized.net") ||
                host.endsWith(".akamaihd.net") ||
                host.endsWith(".gaanacdn.com") ||
                host == "gaana.com" ||
                host.endsWith(".gaana.com")
        } catch (_: Throwable) {
            false
        }
    }

    private fun cleanTitle(title: String): String {
        return TamilMatching.cleanSpotifyTrackTitle(title)
            .replace(Regex("""\s*\(\s*from\s+[^)]+\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\[\s*from\s+[^\]]+\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\(\s*(?:tamil|telugu|hindi|malayalam|kannada|english|original motion picture soundtrack|soundtrack|single|film version)\s*\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun cleanBaseTitle(title: String): String {
        return TamilMatching.cleanBaseTrackTitle(title)
            .replace(Regex("""\s*-\s*[^a-zA-Z0-9\s].*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun extractPrimaryArtist(artist: String?): String {
        if (artist.isNullOrBlank()) return ""
        return artist.split(Regex(",|&|\\bfeat\\.?\\b|\\bft\\.?\\b|\\|", RegexOption.IGNORE_CASE))
            .firstOrNull()?.trim().orEmpty()
    }

    private fun compactInitials(text: String): String {
        return text.replace(Regex("""\b([A-Za-z])\.\s*(?=[A-Za-z]\b)"""), "$1")
            .replace(".", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun slugifySegment(value: String): String {
        return TamilMatching.decodeHtmlEntities(value)
            .lowercase(Locale.US)
            .replace("&", " and ")
            .replace(Regex("""['’"]"""), "")
            .replace(Regex("""[^a-z0-9]+"""), "-")
            .replace(Regex("""^-+|-+$"""), "")
    }

    private fun isGenericAlbum(album: String?): Boolean {
        if (album.isNullOrBlank()) return true
        return Regex(
            """\b(spotify|playlist|hot hits|all out|trending|top \d+|best of|essential|mix|hits|kollywood|mollywood|tollywood|sandalwood|romance|melody|party|retro|90s|2000s|2010s|tamil songs|malayalam songs|telugu songs|kannada songs)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(album)
    }

    fun scoreCandidate(
        cand: GaanaSearchCandidate,
        targetTitle: String,
        targetArtist: String = "",
        targetLanguage: String? = null,
        targetDurationSec: Int? = null,
        allowCrossLanguageExact: Boolean = false
    ): Int {
        val cleanedTarget = cleanTitle(targetTitle).ifBlank { targetTitle.trim() }
        val baseTarget = cleanBaseTitle(targetTitle).ifBlank { cleanedTarget }
        val normTargetTitle = TamilMatching.normalizeTransliteratedText(cleanedTarget)
        val normBaseTarget = TamilMatching.normalizeTransliteratedText(baseTarget).ifBlank { normTargetTitle }

        val cleanedCand = cleanTitle(cand.title).ifBlank { cand.title.trim() }
        val baseCand = cleanBaseTitle(cand.title).ifBlank { cleanedCand }
        val normCandTitle = TamilMatching.normalizeTransliteratedText(cleanedCand)
        val normBaseCand = TamilMatching.normalizeTransliteratedText(baseCand).ifBlank { normCandTitle }
        val normRawCand = TamilMatching.normalizeTransliteratedText(TamilMatching.decodeHtmlEntities(cand.title))

        if (normTargetTitle.isBlank() || normCandTitle.isBlank()) return -1

        val langLower = cand.language.trim().lowercase(Locale.US)
        val reqLang = targetLanguage?.trim()?.lowercase(Locale.US)?.takeIf {
            it.isNotBlank() && it != "all" && it != "any"
        }
        val candExplicitLangTag = TamilMatching.extractExplicitLanguageTag(cand.title)
        if (reqLang != null) {
            if (candExplicitLangTag != null && candExplicitLangTag != reqLang) return -1
            if (!allowCrossLanguageExact) {
                if (reqLang == "english") {
                    if (langLower.isNotBlank() && langLower != "english") return -1
                } else if (reqLang in SUPPORTED_LANGUAGES) {
                    if (langLower.isNotBlank() && langLower != reqLang) return -1
                } else {
                    if (langLower == "instrumental") return -1
                }
            } else if (langLower == "instrumental") {
                return -1
            }
        } else {
            if (langLower == "instrumental") return -1
        }

        val targetLower = targetTitle.lowercase(Locale.US)
        val candLower = "${cand.title} ${cand.artists}".lowercase(Locale.US)
        val isVariantTarget = Regex("""\b(lofi|lo-fi|cover|karaoke|instrumental|unplugged|mashup|remix|rendition|slowed|reverb|whistle|acoustic|live)\b""").containsMatchIn(targetLower)
        val isVariantCand = Regex("""\b(lofi|lo-fi|cover|tribute|karaoke|instrumental|unplugged|mashup|remix|rendition|slowed|reverb|whistle|in the style of|originally performed|sped\s*up|nightcore|8d|afropop|piano\s*film)\b""").containsMatchIn(candLower)
        if (!isVariantTarget && isVariantCand) return -1

        val targetVariants = listOf(normTargetTitle, normBaseTarget).distinct().filter { it.isNotBlank() }
        val candVariants = listOf(normCandTitle, normBaseCand, normRawCand).distinct().filter { it.isNotBlank() }

        var titleScore = -1
        for (nt in targetVariants) {
            for (nc in candVariants) {
                val s = when {
                    nc == nt -> if (nt == normTargetTitle && nc == normCandTitle) 70 else 66
                    minOf(nt.length, nc.length) >= 5 &&
                        kotlin.math.abs(nt.length - nc.length) <= 2 &&
                        (nc.startsWith(nt) || nt.startsWith(nc)) -> 62
                    nt.length >= 4 && (nc.startsWith("$nt ") || nc.contains(" $nt")) -> 52
                    else -> {
                        val targetWords = nt.split(" ").filter { it.length >= 2 }
                        if (targetWords.isEmpty()) -1
                        else {
                            val candWords = nc.split(" ").filter { it.length >= 2 }.toSet()
                            val overlap = targetWords.count { it in candWords }
                            val ratio = overlap.toDouble() / targetWords.size.toDouble()
                            if (ratio >= 0.74) (ratio * 44).toInt() else -1
                        }
                    }
                }
                if (s > titleScore) titleScore = s
            }
        }
        if (titleScore < 0) return -1

        var artistScore = 0
        val targetArtists = targetArtist.split(Regex(",|&|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bwith\\b|\\|", RegexOption.IGNORE_CASE))
            .map { TamilMatching.normalizeTransliteratedText(compactInitials(it.trim())) }
            .filter { it.length >= 3 }
        val normCandArtist = TamilMatching.normalizeTransliteratedText(compactInitials(cand.artists))

        if (targetArtists.isNotEmpty() && normCandArtist.isNotBlank()) {
            val hasArtistMatch = targetArtists.any { ta ->
                normCandArtist.contains(ta) || ta.contains(normCandArtist) ||
                    ta.split(" ").filter { it.length >= 4 }.any { normCandArtist.contains(it) } ||
                    ta.replace(" ", "").let { compact -> compact.length >= 5 && normCandArtist.replace(" ", "").contains(compact) }
            }
            if (hasArtistMatch) {
                artistScore = 30
            } else if (!allowCrossLanguageExact && titleScore >= 68 && (normBaseTarget.contains(" ") || normBaseTarget.length >= 9)) {
                artistScore = 0
            } else {
                return -1
            }
        } else if (allowCrossLanguageExact) {
            return -1
        }

        if (allowCrossLanguageExact && (titleScore < 66 || artistScore < 30)) return -1

        val durationAdj = if (targetDurationSec != null && targetDurationSec > 45) {
            // Note: duration is verified again once Gaana track detail is fetched
            0
        } else 0

        val langBonus = when {
            reqLang != null && langLower == reqLang -> 20
            allowCrossLanguageExact -> 0
            langLower == "tamil" -> 10
            else -> 0
        }
        return titleScore + artistScore + durationAdj + langBonus
    }

    private fun parseRawTrackObject(raw: JSONObject, fallbackSeokey: String): GaanaTrackDetail? {
        val seokey = raw.optString("seokey").trim().ifBlank { fallbackSeokey }
        val title = TamilMatching.decodeHtmlEntities(raw.optString("track_title").trim())
        if (seokey.isEmpty() || title.isEmpty()) return null

        val artistList = ArrayList<String>()
        val artistArr = raw.optJSONArray("artist")
        if (artistArr != null) {
            for (i in 0 until artistArr.length()) {
                val name = artistArr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                if (name.isNotEmpty()) artistList.add(TamilMatching.decodeHtmlEntities(name))
            }
        }

        val urls = raw.optJSONObject("urls") ?: return null
        val medMsg = urls.optJSONObject("medium")?.optString("message").orEmpty()
        val highMsg = urls.optJSONObject("high")?.optString("message").orEmpty()
        val autoMsg = urls.optJSONObject("auto")?.optString("message").orEmpty()

        val baseFromHigh = if (highMsg.isNotBlank()) decryptStreamUrl(highMsg) else ""
        val baseFromMed = if (medMsg.isNotBlank()) decryptStreamUrl(medMsg) else ""
        val baseFromAuto = if (autoMsg.isNotBlank()) decryptStreamUrl(autoMsg) else ""

        val seedUrl = baseFromHigh.ifBlank { baseFromMed }.ifBlank { baseFromAuto }
        if (seedUrl.isBlank()) return null

        val bitrateRegex = Regex("""(64|128|320)\.mp4""", RegexOption.IGNORE_CASE)
        val veryHigh = seedUrl.replace(bitrateRegex, "320.mp4")
        val high = baseFromHigh.ifBlank { seedUrl.replace(bitrateRegex, "128.mp4") }
        val medium = baseFromMed.ifBlank { seedUrl.replace(bitrateRegex, "64.mp4") }

        val durRaw = raw.optString("duration").toIntOrNull()
        val durationSec = if (durRaw != null && durRaw > 0) durRaw else null
        if (durationSec != null && durationSec < 45) return null

        val artwork = raw.optString("artwork_large").trim()
            .ifBlank { raw.optString("artwork_web").trim() }
            .ifBlank { raw.optString("artwork").trim() }
            .replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://")

        return GaanaTrackDetail(
            seokey = seokey,
            title = title,
            artists = artistList.joinToString(", "),
            album = TamilMatching.decodeHtmlEntities(raw.optString("album_title").trim()),
            language = raw.optString("language").trim(),
            durationSec = durationSec,
            artwork = artwork,
            veryHighUrl = veryHigh,
            highUrl = high,
            mediumUrl = medium
        )
    }

    private fun findTrackObjectInJson(node: Any?, expectedSeokey: String? = null): JSONObject? {
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findTrackObjectInJson(node.opt(i), expectedSeokey)
                    if (found != null) return found
                }
            }
            is JSONObject -> {
                val hasTitle = node.has("track_title") && node.optString("track_title").isNotBlank()
                val hasUrls = node.optJSONObject("urls") != null
                if (hasTitle && hasUrls) {
                    val seo = node.optString("seokey").trim()
                    if (expectedSeokey.isNullOrBlank() || seo.isBlank() || seo.equals(expectedSeokey, ignoreCase = true)) {
                        return node
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if (v is JSONObject || v is JSONArray) {
                        val found = findTrackObjectInJson(v, expectedSeokey)
                        if (found != null) return found
                    }
                }
            }
        }
        return null
    }

    private fun extractTrackFromHtml(html: String, seokey: String): GaanaTrackDetail? {
        for (match in SCRIPT_TAG_REGEX.findAll(html)) {
            val body = match.groupValues[1].trim()
            if (!body.startsWith("{") || !body.contains("\"track_title\"") || !body.contains("\"urls\"")) continue
            try {
                val root = JSONObject(body)
                val record = findTrackObjectInJson(root, seokey) ?: findTrackObjectInJson(root, null)
                if (record != null) {
                    val detail = parseRawTrackObject(record, seokey)
                    if (detail != null) return detail
                }
            } catch (_: Throwable) {
                // Try next script block
            }
        }
        return null
    }

    private fun collectSearchCandidatesFromJson(node: Any?, out: MutableList<GaanaSearchCandidate>, seen: MutableSet<String>) {
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectSearchCandidatesFromJson(node.opt(i), out, seen)
                }
            }
            is JSONObject -> {
                val seo = node.optString("seo").trim().ifBlank { node.optString("seokey").trim() }
                val title = node.optString("ti").trim()
                    .ifBlank { node.optString("track_title").trim() }
                val hasTrackFields = node.has("sti") || node.has("artist") || node.has("duration") || node.has("album_title")
                if (seo.isNotBlank() && title.isNotBlank() && hasTrackFields && seen.add(seo)) {
                    val artists = node.optString("sti").trim().ifBlank {
                        val arr = node.optJSONArray("artist")
                        if (arr != null) {
                            (0 until arr.length()).mapNotNull {
                                arr.optJSONObject(it)?.optString("name")?.trim()?.takeIf { n -> n.isNotEmpty() }
                            }.joinToString(", ")
                        } else ""
                    }
                    val aw = node.optString("aw").trim()
                        .ifBlank { node.optString("artwork").trim() }
                        .ifBlank { node.optString("artwork_web").trim() }
                        .replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
                    out.add(
                        GaanaSearchCandidate(
                            seokey = seo,
                            title = TamilMatching.decodeHtmlEntities(title),
                            artists = TamilMatching.decodeHtmlEntities(artists),
                            language = node.optString("language").trim(),
                            artwork = aw
                        )
                    )
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if (v is JSONObject || v is JSONArray) {
                        collectSearchCandidatesFromJson(v, out, seen)
                    }
                }
            }
        }
    }

    private suspend fun searchCatalogViaApiV2(query: String): List<GaanaSearchCandidate>? = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() < apiV2BlockedUntil) return@withContext null
        try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val endpoint = "https://gaana.com/apiv2?country=IN&page=0&secType=track&type=search&keyword=$encoded"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", GAANA_UA)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Origin", "https://gaana.com")
                setRequestProperty("Referer", "https://gaana.com/")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            }
            conn.outputStream.use { it.write(ByteArray(0)) }
            val code = conn.responseCode
            val txt = runCatching {
                (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            conn.disconnect()

            if (code == 403 || code == 429 || !txt.trim().startsWith("{")) {
                if (code == 403 || code == 429 || txt.contains("Access Denied", ignoreCase = true) || txt.contains("edgesuite", ignoreCase = true)) {
                    apiV2BlockedUntil = System.currentTimeMillis() + WAF_COOLDOWN_MS
                }
                return@withContext null
            }

            val parsed = JSONObject(txt)
            val gd = parsed.optJSONArray("gr")?.optJSONObject(0)?.optJSONArray("gd") ?: return@withContext emptyList()
            val out = ArrayList<GaanaSearchCandidate>(gd.length())
            for (i in 0 until gd.length()) {
                val item = gd.optJSONObject(i) ?: continue
                val seo = item.optString("seo").trim()
                val title = item.optString("ti").trim()
                if (seo.isEmpty() || title.isEmpty()) continue
                out.add(
                    GaanaSearchCandidate(
                        seokey = seo,
                        title = TamilMatching.decodeHtmlEntities(title),
                        artists = TamilMatching.decodeHtmlEntities(item.optString("sti").trim()),
                        language = item.optString("language").trim(),
                        artwork = item.optString("aw").trim().replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
                    )
                )
            }
            out
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun searchCatalogViaSsr(query: String): List<GaanaSearchCandidate> = withContext(Dispatchers.IO) {
        try {
            val encodedPath = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
            val endpoint = "https://gaana.com/search/songs/$encodedPath"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("User-Agent", GAANA_UA)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Referer", "https://gaana.com/")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext emptyList()
            }
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val out = ArrayList<GaanaSearchCandidate>()
            val seen = HashSet<String>()
            for (match in SCRIPT_TAG_REGEX.findAll(html)) {
                val body = match.groupValues[1].trim()
                if (!body.startsWith("{") || (!body.contains("\"seo\"") && !body.contains("\"seokey\""))) continue
                runCatching {
                    val root = JSONObject(body)
                    collectSearchCandidatesFromJson(root, out, seen)
                }
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun searchCatalog(query: String): List<GaanaSearchCandidate> {
        if (query.isBlank()) return emptyList()
        val apiHits = searchCatalogViaApiV2(query)
        if (!apiHits.isNullOrEmpty()) return apiHits
        return searchCatalogViaSsr(query)
    }

    private suspend fun fetchDetailAndVerifyHls(seokey: String): Triple<GaanaTrackDetail, String, String>? =
        withContext(Dispatchers.IO) {
            var detail: GaanaTrackDetail? = null

            // Prefer SSR song page directly (works reliably without Akamai apiv2 403 WAF)
            try {
                val endpoint = "https://gaana.com/song/${URLEncoder.encode(seokey, "UTF-8").replace("+", "%20")}"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7000
                    readTimeout = 7000
                    setRequestProperty("User-Agent", GAANA_UA)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                    setRequestProperty("Referer", "https://gaana.com/")
                }
                if (conn.responseCode in 200..299) {
                    val html = conn.inputStream.bufferedReader().use { it.readText() }
                    detail = extractTrackFromHtml(html, seokey)
                }
                conn.disconnect()
            } catch (_: Throwable) {
                // Fallback to apiv2 songDetail if available
            }

            if (detail == null && System.currentTimeMillis() >= apiV2BlockedUntil) {
                try {
                    val endpoint = "https://gaana.com/apiv2?type=songDetail&seokey=${URLEncoder.encode(seokey, "UTF-8")}"
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        doOutput = true
                        connectTimeout = 5000
                        readTimeout = 5000
                        setRequestProperty("User-Agent", GAANA_UA)
                        setRequestProperty("Accept", "application/json")
                        setRequestProperty("Origin", "https://gaana.com")
                        setRequestProperty("Referer", "https://gaana.com/song/$seokey")
                    }
                    conn.outputStream.use { it.write(ByteArray(0)) }
                    if (conn.responseCode in 200..299) {
                        val rawText = conn.inputStream.bufferedReader().use { it.readText() }
                        if (rawText.trim().startsWith("{")) {
                            val firstTrack = JSONObject(rawText).optJSONArray("tracks")?.optJSONObject(0)
                            if (firstTrack != null) detail = parseRawTrackObject(firstTrack, seokey)
                        }
                    } else if (conn.responseCode == 403 || conn.responseCode == 429) {
                        apiV2BlockedUntil = System.currentTimeMillis() + WAF_COOLDOWN_MS
                    }
                    conn.disconnect()
                } catch (_: Throwable) {
                    // Ignore
                }
            }

            val resolvedDetail = detail ?: return@withContext null

            val qualities = listOf(
                resolvedDetail.veryHighUrl to "320 kbps HLS",
                resolvedDetail.highUrl to "128 kbps HLS",
                resolvedDetail.mediumUrl to "64 kbps HLS"
            )

            for ((url, label) in qualities) {
                if (url.isBlank() || !isAllowedGaanaCdnUrl(url)) continue
                try {
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                        setRequestProperty("User-Agent", GAANA_UA)
                        setRequestProperty("Origin", "https://gaana.com")
                        setRequestProperty("Referer", "https://gaana.com/")
                    }
                    val ok = conn.responseCode in 200..299
                    val manifest = if (ok) conn.inputStream.bufferedReader().use { it.readText() } else ""
                    conn.disconnect()
                    if (!ok || !manifest.contains("#EXTM3U", ignoreCase = true)) continue
                    // Skip DRM-encrypted HLS streams
                    if (Regex("""#EXT-X-KEY:""", RegexOption.IGNORE_CASE).containsMatchIn(manifest)) continue
                    return@withContext Triple(resolvedDetail, url, label)
                } catch (_: Throwable) {
                    // Try lower quality variant
                }
            }
            null
        }

    suspend fun resolveBySeokey(seokey: String): ResolvedAudioResult {
        val cleanKey = seokey.removePrefix("gn_").trim()
        if (cleanKey.isEmpty()) return ResolvedAudioResult(false)
        val verified = fetchDetailAndVerifyHls(cleanKey) ?: return ResolvedAudioResult(false)
        val (detail, masterUrl, audioFormat) = verified
        if (detail.durationSec != null && detail.durationSec < 45) return ResolvedAudioResult(false)
        return ResolvedAudioResult(
            found = true,
            streamUrl = masterUrl,
            durationSec = detail.durationSec,
            audioFormat = audioFormat,
            artwork = detail.artwork.ifBlank { null },
            isPreview = false,
            sourceId = detail.seokey,
            matchedAlbum = detail.album.ifBlank { null }
        )
    }

    suspend fun resolveSongAudio(
        title: String,
        artist: String = "",
        album: String = "",
        targetLanguage: String? = null,
        targetDurationSec: Int? = null,
        forceRefresh: Boolean = false
    ): ResolvedAudioResult {
        val cleanedTitle = cleanTitle(title).ifBlank { title.trim() }
        val baseTitle = cleanBaseTitle(title).ifBlank { cleanedTitle }
        val fromAlbum = TamilMatching.extractFromAlbum(title)
        val effectiveAlbum = fromAlbum.ifBlank { if (!isGenericAlbum(album)) cleanTitle(album) else "" }
        val splitArtists = artist.split(Regex(",|&|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bwith\\b|\\|", RegexOption.IGNORE_CASE))
            .map { it.trim() }.filter { it.isNotBlank() }
        val primaryArtist = splitArtists.firstOrNull().orEmpty()
        val secondaryArtist = splitArtists.getOrNull(1).orEmpty()
        if (cleanedTitle.isBlank()) return ResolvedAudioResult(false)

        val langTag = targetLanguage?.trim()?.lowercase(Locale.US)?.ifBlank { "any" } ?: "any"
        val cacheKey = "${TamilMatching.normalizeTransliteratedText(baseTitle)}::${TamilMatching.normalizeTransliteratedText(primaryArtist)}::${slugifySegment(effectiveAlbum)}::$langTag"
        if (!forceRefresh) {
            resolutionCache[cacheKey]?.let { entry ->
                if (entry.expiresAt > System.currentTimeMillis()) return entry.result
            }
        }

        val candidateMap = LinkedHashMap<String, GaanaSearchCandidate>()
        fun add(items: List<GaanaSearchCandidate>) {
            for (c in items) {
                candidateMap.putIfAbsent(c.seokey, c)
            }
        }

        fun scoreAll(allowCrossLang: Boolean): List<Pair<GaanaSearchCandidate, Int>> {
            return candidateMap.values
                .map {
                    it to scoreCandidate(
                        cand = it,
                        targetTitle = title,
                        targetArtist = artist.ifBlank { primaryArtist },
                        targetLanguage = targetLanguage,
                        targetDurationSec = targetDurationSec,
                        allowCrossLanguageExact = allowCrossLang
                    )
                }
                .filter { it.second >= 66 }
                .sortedByDescending { it.second }
        }

        // Step 1: Search Gaana catalog with progressive queries
        val queries = LinkedHashSet<String>()
        if (primaryArtist.isNotBlank() && !baseTitle.contains(primaryArtist, ignoreCase = true)) {
            queries.add("$baseTitle $primaryArtist")
        }
        if (effectiveAlbum.isNotBlank() && !baseTitle.contains(effectiveAlbum, ignoreCase = true)) {
            queries.add("$baseTitle $effectiveAlbum")
        }
        if (secondaryArtist.isNotBlank() && !baseTitle.contains(secondaryArtist, ignoreCase = true)) {
            queries.add("$baseTitle $secondaryArtist")
        }
        queries.add(baseTitle)
        if (langTag != "any" && langTag != "all" && baseTitle.split(" ").size <= 3) {
            queries.add("$baseTitle $langTag")
        }

        var ranked: List<Pair<GaanaSearchCandidate, Int>> = emptyList()
        for (q in queries.take(4)) {
            add(searchCatalog(q))
            ranked = scoreAll(allowCrossLang = false)
            if (ranked.isNotEmpty()) break
        }

        if (ranked.isEmpty() && langTag != "any" && langTag != "all") {
            ranked = scoreAll(allowCrossLang = true)
        }

        for ((cand, _) in ranked.take(3)) {
            val verified = fetchDetailAndVerifyHls(cand.seokey) ?: continue
            val (detail, masterUrl, audioFormat) = verified
            if (detail.durationSec != null && detail.durationSec < 45) continue
            if (targetDurationSec != null && targetDurationSec > 45 && detail.durationSec != null) {
                if (kotlin.math.abs(targetDurationSec - detail.durationSec) > 75 && ranked.size > 1) continue
            }
            val res = ResolvedAudioResult(
                found = true,
                streamUrl = masterUrl,
                durationSec = detail.durationSec,
                audioFormat = audioFormat,
                artwork = detail.artwork.ifBlank { cand.artwork }.ifBlank { null },
                isPreview = false,
                sourceId = detail.seokey,
                matchedAlbum = detail.album.ifBlank { null }
            )
            resolutionCache[cacheKey] = CacheEntry(res, System.currentTimeMillis() + POSITIVE_TTL_MS)
            return res
        }

        // Step 2: Direct SSR slug probe (catches original songs like "blinding-lights-the-weeknd" or
        // "raa-mathilukal-from-hail-mary" when Gaana's search index ranks covers/remixes higher)
        val titleSlug = slugifySegment(baseTitle)
        val artistSlug = slugifySegment(primaryArtist)
        val secondaryArtistSlug = slugifySegment(secondaryArtist)
        val albumSlug = if (effectiveAlbum.isNotBlank()) slugifySegment(effectiveAlbum) else ""
        val slugCandidates = LinkedHashSet<String>()
        if (titleSlug.isNotBlank()) {
            if (albumSlug.isNotBlank()) slugCandidates.add("$titleSlug-from-$albumSlug")
            if (artistSlug.isNotBlank()) slugCandidates.add("$titleSlug-$artistSlug")
            if (secondaryArtistSlug.isNotBlank()) slugCandidates.add("$titleSlug-$secondaryArtistSlug")
            slugCandidates.add(titleSlug)
            if (albumSlug.isNotBlank()) slugCandidates.add("$titleSlug-$albumSlug")
            slugCandidates.add("$titleSlug-1")
            if (langTag in SUPPORTED_LANGUAGES && langTag != "english") {
                slugCandidates.add("$titleSlug-$langTag")
            }
        }

        if (slugCandidates.isNotEmpty()) {
            val probeResults = coroutineScope {
                slugCandidates.take(6).map { slug ->
                    async { fetchDetailAndVerifyHls(slug) }
                }.awaitAll()
            }
            for (verified in probeResults.filterNotNull()) {
                val (detail, masterUrl, audioFormat) = verified
                val candScore = scoreCandidate(
                    GaanaSearchCandidate(
                        seokey = detail.seokey,
                        title = detail.title,
                        artists = detail.artists,
                        language = detail.language.ifBlank { targetLanguage ?: "" },
                        artwork = detail.artwork
                    ),
                    targetTitle = title,
                    targetArtist = artist.ifBlank { primaryArtist },
                    targetLanguage = targetLanguage,
                    targetDurationSec = targetDurationSec
                )
                if (candScore < 70) continue
                val res = ResolvedAudioResult(
                    found = true,
                    streamUrl = masterUrl,
                    durationSec = detail.durationSec,
                    audioFormat = audioFormat,
                    artwork = detail.artwork.ifBlank { null },
                    isPreview = false,
                    sourceId = detail.seokey,
                    matchedAlbum = detail.album.ifBlank { null }
                )
                resolutionCache[cacheKey] = CacheEntry(res, System.currentTimeMillis() + POSITIVE_TTL_MS)
                return res
            }
        }

        val miss = ResolvedAudioResult(false)
        resolutionCache[cacheKey] = CacheEntry(miss, System.currentTimeMillis() + NEGATIVE_TTL_MS)
        return miss
    }

    suspend fun searchSongs(
        query: String,
        languageFilter: String = "all",
        limit: Int = 20
    ): List<Song> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val reqLang = languageFilter.trim().lowercase(Locale.US).ifBlank { "all" }
        val candidates = searchCatalog(clean)
        val out = ArrayList<Song>()
        for (c in candidates) {
            val cLang = c.language.trim().lowercase(Locale.US)
            if (reqLang == "all") {
                if (cLang.isNotBlank() && cLang !in SUPPORTED_LANGUAGES) continue
            } else {
                if (cLang.isNotBlank() && !cLang.equals(reqLang, ignoreCase = true)) continue
            }
            val lowerTitle = c.title.lowercase(Locale.US)
            if (Regex("""\b(karaoke|instrumental|in the style of|originally performed|tribute|ringtone)\b""").containsMatchIn(lowerTitle)) {
                continue
            }
            val songLang = cLang.ifBlank { if (reqLang == "all") "tamil" else reqLang }
            val fallbackArtist = "${songLang.replaceFirstChar { it.uppercase() }} Artist"
            out.add(
                Song(
                    id = "gn_${c.seokey}",
                    title = c.title,
                    artist = c.artists.ifBlank { fallbackArtist },
                    album = c.title,
                    composer = extractPrimaryArtist(c.artists).ifBlank { fallbackArtist },
                    year = "2025",
                    durationSec = 210,
                    language = songLang,
                    mood = TamilMatching.classifyTamilMood(c.title, "", c.artists),
                    imageUrl = c.artwork,
                    streamUrl = "",
                    sourceType = "gaana-catalog",
                    sourceLabel = "Gaana · Full Audio Ready",
                    isPreview = false
                )
            )
            if (out.size >= limit) break
        }
        return TamilMatching.deduplicateSongs(out)
    }
}
