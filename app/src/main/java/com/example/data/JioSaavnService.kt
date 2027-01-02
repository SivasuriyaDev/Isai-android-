package com.example.data

import android.util.Base64
import com.example.model.Song
import com.example.model.TamilMood
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.DESKeySpec

data class JioSaavnSearchCandidate(
    val id: String,
    val title: String,
    val album: String,
    val artists: String,
    val music: String,
    val language: String,
    val durationSec: Int?,
    val artwork: String,
    val is320kbps: Boolean,
    val encryptedMediaUrl: String,
    val year: String = "2024"
)

data class JioSaavnPlaylistSummary(
    val listId: String,
    val name: String,
    val imageUrl: String,
    val trackCount: Int,
    val language: String,
    val subtitle: String
)

data class ResolvedAudioResult(
    val found: Boolean,
    val streamUrl: String = "",
    val durationSec: Int? = null,
    val audioFormat: String = "320 kbps AAC",
    val artwork: String? = null,
    val isPreview: Boolean = false,
    val sourceId: String? = null,
    val matchedAlbum: String? = null,
    val matchedYear: String? = null
)

class JioSaavnService {

    companion object {
        private const val DES_KEY = "38346591"
        private val SUPPORTED_LANGUAGES = setOf("tamil", "malayalam", "telugu", "kannada", "english", "hindi")
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }

    private val resolutionCache = ConcurrentHashMap<String, ResolvedAudioResult>()

    private val desSecretKey by lazy {
        val keySpec = DESKeySpec(DES_KEY.toByteArray(Charsets.US_ASCII))
        SecretKeyFactory.getInstance("DES").generateSecret(keySpec)
    }

    fun decryptStreamUrls(encryptedMediaUrl: String, is320kbps: Boolean): Map<String, String> {
        val clean = encryptedMediaUrl.trim()
        if (clean.length < 16) return emptyMap()

        return try {
            val cipherBytes = Base64.decode(clean, Base64.DEFAULT)
            if (cipherBytes.isEmpty() || cipherBytes.size % 8 != 0) return emptyMap()

            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, desSecretKey)
            val plainBytes = cipher.doFinal(cipherBytes)

            val decoded = String(plainBytes, Charsets.UTF_8)
                .trimEnd('\u0000')
                .trim()
                .replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://")

            if (!decoded.startsWith("https://", ignoreCase = true)) return emptyMap()

            mapOf(
                "320" to if (is320kbps) decoded.replace("_96.mp4", "_320.mp4", ignoreCase = true) else "",
                "160" to decoded.replace("_96.mp4", "_160.mp4", ignoreCase = true),
                "96" to decoded,
                "48" to decoded.replace("_96.mp4", "_48.mp4", ignoreCase = true)
            )
        } catch (_: Throwable) {
            try {
                // Fallback NoPadding if PKCS5 fails on custom padding
                val cipherBytes = Base64.decode(clean, Base64.DEFAULT)
                val cipher = Cipher.getInstance("DES/ECB/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, desSecretKey)
                val plainBytes = cipher.doFinal(cipherBytes)
                val padLen = plainBytes.last().toInt() and 0xFF
                val end = if (padLen in 1..8 && (0 until padLen).all { (plainBytes[plainBytes.size - 1 - it].toInt() and 0xFF) == padLen }) {
                    plainBytes.size - padLen
                } else {
                    plainBytes.size
                }
                val decoded = String(plainBytes, 0, end, Charsets.UTF_8)
                    .trimEnd('\u0000')
                    .trim()
                    .replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
                if (!decoded.startsWith("https://", ignoreCase = true)) return emptyMap()
                mapOf(
                    "320" to if (is320kbps) decoded.replace("_96.mp4", "_320.mp4", ignoreCase = true) else "",
                    "160" to decoded.replace("_96.mp4", "_160.mp4", ignoreCase = true),
                    "96" to decoded
                )
            } catch (_: Throwable) {
                emptyMap()
            }
        }
    }

    fun isAllowedJioSaavnCdnUrl(rawUrl: String): Boolean {
        return try {
            val u = URL(rawUrl)
            if (!u.protocol.equals("https", ignoreCase = true)) return false
            val host = u.host.lowercase(Locale.US)
            if (host.startsWith("preview.") || u.path.lowercase(Locale.US).endsWith("_p.mp4")) return false
            host.endsWith(".saavncdn.com") || host == "saavncdn.com" || host.endsWith(".jiosaavn.com")
        } catch (_: Throwable) {
            false
        }
    }

    fun cleanJioSaavnTitle(title: String): String {
        return TamilMatching.cleanSpotifyTrackTitle(title)
            .replace(Regex("""\s*\(\s*from\s+[^)]+\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\[\s*from\s+[^\]]+\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\(\s*(?:tamil|telugu|hindi|malayalam|kannada|english|original motion picture soundtrack|soundtrack|single|film version)\s*\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun cleanBaseTitle(title: String): String {
        return TamilMatching.cleanBaseTrackTitle(title)
            .replace(Regex("""\s*-\s*[^a-zA-Z0-9\s].*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun compactInitials(text: String): String {
        // Turns "G. V. Prakash" -> "GV Prakash", matching "G.V. Prakash Kumar" cleanly
        return text.replace(Regex("""\b([A-Za-z])\.\s*(?=[A-Za-z]\b)"""), "$1")
            .replace(".", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun extractPrimaryArtist(artist: String?): String {
        if (artist.isNullOrBlank()) return ""
        return artist.split(Regex(",|&|\\bfeat\\.?\\b|\\bft\\.?\\b|\\|", RegexOption.IGNORE_CASE))
            .firstOrNull()?.trim().orEmpty()
    }

    fun isGenericPlaylistAlbum(album: String?): Boolean {
        if (album.isNullOrBlank()) return true
        return Regex(
            """\b(spotify|playlist|hot hits|all out|trending|top \d+|best of|essential|mix|hits|kollywood|mollywood|tollywood|sandalwood|romance|melody|party|retro|90s|2000s|2010s|tamil songs|malayalam songs|telugu songs|kannada songs)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(album)
    }

    fun scoreCandidate(
        cand: JioSaavnSearchCandidate,
        targetTitle: String,
        targetArtist: String = "",
        targetLanguage: String? = null,
        targetAlbum: String = "",
        targetDurationSec: Int? = null,
        allowCrossLanguageExact: Boolean = false
    ): Int {
        val cleanTarget = cleanJioSaavnTitle(targetTitle).ifBlank { targetTitle.trim() }
        val baseTarget = cleanBaseTitle(targetTitle).ifBlank { cleanTarget }
        val normTargetTitle = TamilMatching.normalizeTransliteratedText(cleanTarget)
        val normBaseTargetTitle = TamilMatching.normalizeTransliteratedText(baseTarget).ifBlank { normTargetTitle }

        val cleanCand = cleanJioSaavnTitle(cand.title).ifBlank { cand.title.trim() }
        val baseCand = cleanBaseTitle(cand.title).ifBlank { cleanCand }
        val normCandTitle = TamilMatching.normalizeTransliteratedText(cleanCand)
        val normBaseCandTitle = TamilMatching.normalizeTransliteratedText(baseCand).ifBlank { normCandTitle }
        val normRawCandTitle = TamilMatching.normalizeTransliteratedText(TamilMatching.decodeHtmlEntities(cand.title))

        if (normTargetTitle.isBlank() || normCandTitle.isBlank()) return -1

        val langLower = cand.language.trim().lowercase(Locale.US)
        val reqLang = targetLanguage?.trim()?.lowercase(Locale.US)?.takeIf {
            it.isNotBlank() && it != "all" && it != "any" && it != "global"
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
        if (cand.durationSec != null && cand.durationSec < 45) return -1

        val targetLower = targetTitle.lowercase(Locale.US)
        val candMetaLower = "${cand.title} ${cand.album}".lowercase(Locale.US)
        val isVariantTarget = Regex("""\b(lofi|lo-fi|cover|karaoke|instrumental|unplugged|mashup|remix|rendition|slowed|reverb|drill|whistle|acoustic|live)\b""").containsMatchIn(targetLower)
        val isVariantCand = Regex("""\b(lofi|lo-fi|cover|tribute|karaoke|instrumental|unplugged|mashup|remix|rendition|slowed|reverb|drill|ringtone|afropop|sped\s*up|nightcore|8d|piano\s*film|8\s*d)\b""").containsMatchIn(candMetaLower)
        if (!isVariantTarget && isVariantCand) return -1

        val bestTitleTargetVariants = listOf(normTargetTitle, normBaseTargetTitle).distinct().filter { it.isNotBlank() }
        val bestCandVariants = listOf(normCandTitle, normBaseCandTitle, normRawCandTitle).distinct().filter { it.isNotBlank() }

        var titleScore = -1
        for (nt in bestTitleTargetVariants) {
            for (nc in bestCandVariants) {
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
                            if (ratio >= 0.72) (ratio * 44).toInt() else -1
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
        val normCandArtist = TamilMatching.normalizeTransliteratedText(
            compactInitials(listOf(cand.artists, cand.music).filter { it.isNotBlank() }.joinToString(", "))
        )

        if (targetArtists.isNotEmpty() && normCandArtist.isNotBlank()) {
            val hasArtistMatch = targetArtists.any { ta ->
                normCandArtist.contains(ta) || ta.contains(normCandArtist) ||
                    ta.split(" ").filter { it.length >= 4 }.any { normCandArtist.contains(it) } ||
                    ta.replace(" ", "").let { compact -> compact.length >= 5 && normCandArtist.replace(" ", "").contains(compact) }
            }
            if (hasArtistMatch) {
                artistScore = 30
            } else if (!allowCrossLanguageExact && titleScore >= 66 && (normBaseTargetTitle.contains(" ") || normBaseTargetTitle.length >= 8)) {
                artistScore = 0
            } else {
                return -1
            }
        } else if (allowCrossLanguageExact) {
            return -1
        }

        // Cross-language fallback requires very strong title + artist match
        if (allowCrossLanguageExact && (titleScore < 66 || artistScore < 30)) return -1

        val albumBonus = if (targetAlbum.isNotBlank() && !isGenericPlaylistAlbum(targetAlbum) && cand.album.isNotBlank()) {
            val normTargetAlbum = TamilMatching.normalizeTransliteratedText(cleanJioSaavnTitle(targetAlbum))
            val normCandAlbum = TamilMatching.normalizeTransliteratedText(cleanJioSaavnTitle(cand.album))
            if (normTargetAlbum.length >= 3 && normCandAlbum.length >= 3 &&
                (normCandAlbum == normTargetAlbum || normCandAlbum.contains(normTargetAlbum) || normTargetAlbum.contains(normCandAlbum))
            ) 12 else 0
        } else 0

        val durationAdj = if (targetDurationSec != null && targetDurationSec > 45 && cand.durationSec != null && cand.durationSec > 45) {
            val diff = kotlin.math.abs(targetDurationSec - cand.durationSec)
            when {
                diff <= 5 -> 14
                diff <= 12 -> 8
                diff <= 25 -> 2
                diff > 60 -> -18
                else -> 0
            }
        } else 0

        val langBonus = when {
            reqLang != null && langLower == reqLang -> 20
            allowCrossLanguageExact -> 0
            langLower == "tamil" -> 10
            else -> 0
        }
        return titleScore + artistScore + albumBonus + durationAdj + langBonus
    }

    suspend fun searchRawCandidates(query: String, limit: Int = 15): List<JioSaavnSearchCandidate> =
        withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            try {
                val encoded = URLEncoder.encode(query.trim(), "UTF-8")
                val endpoint =
                    "https://www.jiosaavn.com/api.php?__call=search.getResults&p=0&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=$limit&q=$encoded"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7000
                    readTimeout = 7000
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Referer", "https://www.jiosaavn.com/")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                parseSearchResults(body)
            } catch (_: Throwable) {
                emptyList()
            }
        }

    fun parseSearchResults(rawJson: String): List<JioSaavnSearchCandidate> {
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("{")) return emptyList()
        return try {
            val root = JSONObject(trimmed)
            val results = root.optJSONArray("results") ?: return emptyList()
            val out = ArrayList<JioSaavnSearchCandidate>(results.length())
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val id = item.optString("id").trim()
                val title = item.optString("title").trim()
                if (id.isEmpty() || title.isEmpty()) continue
                val more = item.optJSONObject("more_info") ?: JSONObject()
                val enc = more.optString("encrypted_media_url").trim()
                if (enc.isEmpty()) continue

                val artistMap = more.optJSONObject("artistMap") ?: JSONObject()
                val artistNames = LinkedHashSet<String>()
                for (key in listOf("primary_artists", "singers")) {
                    val arr = artistMap.optJSONArray(key) ?: continue
                    for (j in 0 until arr.length()) {
                        val name = arr.optJSONObject(j)?.optString("name")?.trim().orEmpty()
                        if (name.isNotEmpty()) artistNames.add(TamilMatching.decodeHtmlEntities(name))
                    }
                }
                val music = TamilMatching.decodeHtmlEntities(more.optString("music").trim())
                val dur = more.optString("duration").toIntOrNull()?.takeIf { it > 0 }
                val is320 = more.optString("320kbps").equals("true", ignoreCase = true)
                val rawImage = item.optString("image").trim()
                val artwork = rawImage.replace("150x150", "500x500")
                    .replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
                val year = item.optString("year").ifBlank { more.optString("year") }.ifBlank { "2024" }

                out.add(
                    JioSaavnSearchCandidate(
                        id = id,
                        title = TamilMatching.decodeHtmlEntities(title),
                        album = TamilMatching.decodeHtmlEntities(more.optString("album").trim()),
                        artists = artistNames.joinToString(", "),
                        music = music,
                        language = item.optString("language").trim(),
                        durationSec = dur,
                        artwork = artwork,
                        is320kbps = is320,
                        encryptedMediaUrl = enc,
                        year = year
                    )
                )
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun searchTamilSongs(query: String, limit: Int = 24): List<Song> =
        searchSongs(query = query, languageFilter = "tamil", limit = limit)

    suspend fun searchSongs(
        query: String,
        languageFilter: String = "all",
        limit: Int = 28
    ): List<Song> {
        val reqLang = languageFilter.trim().lowercase(Locale.US).ifBlank { "all" }
        val candidates = searchRawCandidates(query, limit)
        val out = ArrayList<Song>()
        for (c in candidates) {
            val cLang = c.language.trim().lowercase(Locale.US)
            if (reqLang != "all" && reqLang != "any" && reqLang != "global") {
                if (cLang.isNotBlank() && !cLang.equals(reqLang, ignoreCase = true)) continue
            }
            if (c.durationSec != null && c.durationSec < 45) continue
            val urls = decryptStreamUrls(c.encryptedMediaUrl, c.is320kbps)
            val streamUrl = listOf(urls["320"], urls["160"], urls["96"])
                .firstOrNull { !it.isNullOrBlank() && isAllowedJioSaavnCdnUrl(it) }
                .orEmpty()
            val format = when {
                !urls["320"].isNullOrBlank() && streamUrl == urls["320"] -> "320 kbps AAC"
                !urls["160"].isNullOrBlank() && streamUrl == urls["160"] -> "160 kbps AAC"
                streamUrl.isNotBlank() -> "96 kbps AAC"
                else -> null
            }
            val songLang = cLang.ifBlank { if (reqLang == "all") "tamil" else reqLang }
            val fallbackArtist = "${songLang.replaceFirstChar { it.uppercase() }} Artist"
            val composer = extractPrimaryArtist(c.music.ifBlank { c.artists }).ifBlank { fallbackArtist }
            out.add(
                Song(
                    id = "js_${c.id}",
                    title = c.title,
                    artist = c.artists.ifBlank { c.music.ifBlank { fallbackArtist } },
                    album = c.album.ifBlank { "${songLang.replaceFirstChar { it.uppercase() }} Hits" },
                    composer = composer,
                    year = c.year,
                    durationSec = c.durationSec ?: 210,
                    language = songLang,
                    mood = TamilMatching.classifyTamilMood(c.title, c.album, c.artists, composer, c.year),
                    imageUrl = c.artwork,
                    streamUrl = streamUrl,
                    sourceType = if (streamUrl.isNotBlank()) "jiosaavn-aac" else "spotify-catalog",
                    sourceLabel = if (streamUrl.isNotBlank()) "High Quality Audio" else "Full Track Ready",
                    bitrateLabel = format,
                    isPreview = false
                )
            )
        }
        return TamilMatching.deduplicateSongs(out).take(limit)
    }

    suspend fun resolveById(songId: String): ResolvedAudioResult = withContext(Dispatchers.IO) {
        val cleanId = songId.removePrefix("js_").trim()
        if (cleanId.isEmpty()) return@withContext ResolvedAudioResult(false)
        try {
            val encoded = URLEncoder.encode(cleanId, "UTF-8")
            val endpoint =
                "https://www.jiosaavn.com/api.php?__call=song.getDetails&pids=$encoded&_format=json&_marker=0&api_version=4&ctx=web6dot0"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Referer", "https://www.jiosaavn.com/")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val trimmed = body.trim()
            if (!trimmed.startsWith("{")) return@withContext ResolvedAudioResult(false)
            val root = JSONObject(trimmed)
            val songObj = root.optJSONArray("songs")?.optJSONObject(0)
                ?: root.optJSONObject(cleanId)
                ?: return@withContext ResolvedAudioResult(false)
            val more = songObj.optJSONObject("more_info") ?: JSONObject()
            val enc = more.optString("encrypted_media_url").trim()
            if (enc.isEmpty()) return@withContext ResolvedAudioResult(false)
            val is320 = more.optString("320kbps").equals("true", ignoreCase = true)
            val urls = decryptStreamUrls(enc, is320)
            val chosen = listOf(
                urls["320"] to "320 kbps AAC",
                urls["160"] to "160 kbps AAC",
                urls["96"] to "96 kbps AAC"
            ).firstOrNull { (u, _) ->
                !u.isNullOrBlank() && isAllowedJioSaavnCdnUrl(u) && !TamilMatching.isPreviewAudioUrl(u)
            } ?: return@withContext ResolvedAudioResult(false)
            val artwork = songObj.optString("image").trim()
                .replace("150x150", "500x500")
                .replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
                .ifBlank { null }
            ResolvedAudioResult(
                found = true,
                streamUrl = chosen.first!!,
                durationSec = more.optString("duration").toIntOrNull()?.takeIf { it > 0 },
                audioFormat = chosen.second,
                artwork = artwork,
                isPreview = false,
                sourceId = cleanId,
                matchedAlbum = TamilMatching.decodeHtmlEntities(more.optString("album").trim()).ifBlank { null },
                matchedYear = songObj.optString("year").ifBlank { more.optString("year") }.ifBlank { null }
            )
        } catch (_: Throwable) {
            ResolvedAudioResult(false)
        }
    }

    suspend fun resolveSongAudio(
        title: String,
        artist: String = "",
        album: String = "",
        targetLanguage: String? = null,
        targetDurationSec: Int? = null,
        forceRefresh: Boolean = false
    ): ResolvedAudioResult {
        val cleanTitle = cleanJioSaavnTitle(title).ifBlank { title.trim() }
        val baseTitle = cleanBaseTitle(title).ifBlank { cleanTitle }
        val fromAlbum = TamilMatching.extractFromAlbum(title)
        val effectiveAlbum = fromAlbum.ifBlank { if (!isGenericPlaylistAlbum(album)) cleanJioSaavnTitle(album) else "" }
        val splitArtists = artist.split(Regex(",|&|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bwith\\b|\\|", RegexOption.IGNORE_CASE))
            .map { it.trim() }.filter { it.isNotBlank() }
        val primaryArtist = splitArtists.firstOrNull().orEmpty()
        val secondaryArtist = splitArtists.getOrNull(1).orEmpty()
        if (cleanTitle.isBlank()) return ResolvedAudioResult(false)

        val langTag = targetLanguage?.trim()?.lowercase(Locale.US)?.ifBlank { "any" } ?: "any"
        val cacheKey = "${cleanTitle.lowercase(Locale.US)}::${primaryArtist.lowercase(Locale.US)}::${effectiveAlbum.lowercase(Locale.US)}::$langTag"
        if (!forceRefresh) {
            resolutionCache[cacheKey]?.let { if (it.found) return it }
        }

        val candidateMap = LinkedHashMap<String, JioSaavnSearchCandidate>()
        fun add(items: List<JioSaavnSearchCandidate>) {
            for (c in items) {
                candidateMap.putIfAbsent(c.id, c)
            }
        }

        fun scoreAll(allowCrossLang: Boolean): List<Pair<JioSaavnSearchCandidate, Int>> {
            return candidateMap.values
                .map {
                    it to scoreCandidate(
                        cand = it,
                        targetTitle = title,
                        targetArtist = artist.ifBlank { primaryArtist },
                        targetLanguage = targetLanguage,
                        targetAlbum = effectiveAlbum,
                        targetDurationSec = targetDurationSec,
                        allowCrossLanguageExact = allowCrossLang
                    )
                }
                .filter { it.second >= 66 }
                .sortedByDescending { it.second }
        }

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
        if (!cleanTitle.equals(baseTitle, ignoreCase = true)) {
            if (primaryArtist.isNotBlank()) queries.add("$cleanTitle $primaryArtist")
            queries.add(cleanTitle)
        }

        var ranked: List<Pair<JioSaavnSearchCandidate, Int>> = emptyList()
        for (q in queries.take(5)) {
            add(searchRawCandidates(q, 15))
            ranked = scoreAll(allowCrossLang = false)
            if (ranked.isNotEmpty()) break
        }

        if (ranked.isEmpty() && langTag != "any" && langTag != "all") {
            add(searchRawCandidates("$baseTitle $langTag", 15))
            ranked = scoreAll(allowCrossLang = false)
        }

        // Cross-language fallback only on already-fetched candidates with strict exact title + artist check
        if (ranked.isEmpty() && langTag != "any" && langTag != "all") {
            ranked = scoreAll(allowCrossLang = true)
        }

        for ((cand, _) in ranked.take(3)) {
            val urls = decryptStreamUrls(cand.encryptedMediaUrl, cand.is320kbps)
            val chosen = listOf(
                urls["320"] to "320 kbps AAC",
                urls["160"] to "160 kbps AAC",
                urls["96"] to "96 kbps AAC"
            ).firstOrNull { (u, _) ->
                !u.isNullOrBlank() && isAllowedJioSaavnCdnUrl(u) && !TamilMatching.isPreviewAudioUrl(u)
            }

            if (chosen != null && !chosen.first.isNullOrBlank()) {
                val res = ResolvedAudioResult(
                    found = true,
                    streamUrl = chosen.first!!,
                    durationSec = cand.durationSec,
                    audioFormat = chosen.second,
                    artwork = cand.artwork.ifBlank { null },
                    isPreview = false,
                    sourceId = cand.id,
                    matchedAlbum = cand.album.ifBlank { null },
                    matchedYear = cand.year.ifBlank { null }
                )
                resolutionCache[cacheKey] = res
                return res
            }
        }

        val miss = ResolvedAudioResult(false)
        resolutionCache[cacheKey] = miss
        return miss
    }

    suspend fun searchPlaylists(query: String, limit: Int = 10): List<JioSaavnPlaylistSummary> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.isEmpty()) return@withContext emptyList()
            try {
                val encoded = URLEncoder.encode(clean, "UTF-8")
                val safeLimit = limit.coerceIn(4, 20)
                val endpoint =
                    "https://www.jiosaavn.com/api.php?__call=search.getPlaylistResults&p=1&n=$safeLimit&_format=json&_marker=0&api_version=4&ctx=web6dot0&q=$encoded"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6500
                    readTimeout = 6500
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Referer", "https://www.jiosaavn.com/")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val trimmed = body.trim()
                if (!trimmed.startsWith("{")) return@withContext emptyList()
                val results = JSONObject(trimmed).optJSONArray("results") ?: return@withContext emptyList()
                val out = ArrayList<JioSaavnPlaylistSummary>(results.length())
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val listId = item.optString("id").ifBlank { item.optString("listid") }.trim()
                    val title = TamilMatching.decodeHtmlEntities(
                        item.optString("title").ifBlank { item.optString("listname") }.trim()
                    )
                    if (listId.isEmpty() || title.isEmpty()) continue
                    val image = item.optString("image").trim()
                        .replace("150x150", "500x500")
                        .replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
                    val more = item.optJSONObject("more_info")
                    val count = more?.optString("song_count")?.toIntOrNull()
                        ?: item.optString("count").toIntOrNull()
                        ?: 25
                    val lang = more?.optString("language")?.ifBlank { item.optString("language") }
                        ?.trim().orEmpty()
                    val sub = TamilMatching.decodeHtmlEntities(
                        item.optString("subtitle").ifBlank { more?.optString("firstname").orEmpty() }.trim()
                    )
                    out.add(
                        JioSaavnPlaylistSummary(
                            listId = listId,
                            name = title,
                            imageUrl = image,
                            trackCount = count,
                            language = lang,
                            subtitle = sub
                        )
                    )
                }
                out
            } catch (_: Throwable) {
                emptyList()
            }
        }

    suspend fun fetchPlaylistDetails(listId: String, fallbackName: String? = null): List<Song> =
        withContext(Dispatchers.IO) {
            val cleanId = listId.trim()
            if (cleanId.isEmpty()) return@withContext emptyList()
            try {
                val encoded = URLEncoder.encode(cleanId, "UTF-8")
                val endpoint =
                    "https://www.jiosaavn.com/api.php?__call=playlist.getDetails&listid=$encoded&_format=json&_marker=0&api_version=4&ctx=web6dot0"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7500
                    readTimeout = 7500
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Referer", "https://www.jiosaavn.com/")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val trimmed = body.trim()
                if (!trimmed.startsWith("{")) return@withContext emptyList()
                val root = JSONObject(trimmed)
                val listArr = root.optJSONArray("list") ?: root.optJSONArray("songs") ?: return@withContext emptyList()
                val wrapped = JSONObject().put("results", listArr).toString()
                val candidates = parseSearchResults(wrapped)
                val plTitle = TamilMatching.decodeHtmlEntities(
                    root.optString("title").ifBlank { root.optString("listname") }.ifBlank { fallbackName ?: "Curated Mix" }
                )
                val out = candidates.mapNotNull { c ->
                    if (c.durationSec != null && c.durationSec < 45) return@mapNotNull null
                    val urls = decryptStreamUrls(c.encryptedMediaUrl, c.is320kbps)
                    val streamUrl = listOf(urls["320"], urls["160"], urls["96"])
                        .firstOrNull { !it.isNullOrBlank() && isAllowedJioSaavnCdnUrl(it) }
                        .orEmpty()
                    val format = when {
                        !urls["320"].isNullOrBlank() && streamUrl == urls["320"] -> "320 kbps AAC"
                        !urls["160"].isNullOrBlank() && streamUrl == urls["160"] -> "160 kbps AAC"
                        streamUrl.isNotBlank() -> "96 kbps AAC"
                        else -> null
                    }
                    val songLang = c.language.trim().lowercase(Locale.US).ifBlank { "tamil" }
                    val composer = extractPrimaryArtist(c.music.ifBlank { c.artists })
                        .ifBlank { "Isai Artist" }
                    Song(
                        id = "js_${c.id}",
                        title = c.title,
                        artist = c.artists.ifBlank { c.music.ifBlank { composer } },
                        album = c.album.ifBlank { plTitle },
                        composer = composer,
                        year = c.year,
                        durationSec = c.durationSec ?: 210,
                        language = songLang,
                        mood = TamilMatching.classifyTamilMood(c.title, c.album, c.artists, composer, c.year),
                        imageUrl = c.artwork,
                        streamUrl = streamUrl,
                        sourceType = if (streamUrl.isNotBlank()) "jiosaavn-aac" else "spotify-catalog",
                        sourceLabel = if (streamUrl.isNotBlank()) "High Quality Audio" else "Full Track Ready",
                        bitrateLabel = format,
                        isPreview = false
                    )
                }
                TamilMatching.deduplicateSongs(out)
            } catch (_: Throwable) {
                emptyList()
            }
        }
}
