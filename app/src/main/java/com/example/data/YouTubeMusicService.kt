package com.example.data

import android.util.Xml
import com.example.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class ExtractedYouTubePlaylist(
    val playlistId: String,
    val name: String,
    val description: String,
    val coverUrl: String?,
    val tracks: List<Song>,
    val viaApiV3: Boolean
)

data class YouTubePlaylistSummary(
    val playlistId: String,
    val name: String,
    val channelTitle: String,
    val coverUrl: String,
    val description: String,
    val trackCount: Int = 0
)

/**
 * 100% Keyless Global & Multi-Language Music Catalog Service.
 * Uses only public, zero-key, zero-secret endpoints (Apple iTunes Search & Top Charts RSS,
 * Deezer Public Search API, and public RSS/oEmbed feeds). Requires no user API keys,
 * personal credentials, or account sign-in.
 */
class YouTubeMusicService {

    companion object {
        private const val ITUNES_SEARCH_BASE = "https://itunes.apple.com/search"
        private const val DEEZER_SEARCH_BASE = "https://api.deezer.com/search"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }

    fun parsePlaylistId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        Regex("""[?&]list=([a-zA-Z0-9_-]{10,64})""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { return it.groupValues[1] }
        if (Regex("""^(?:PL|RD|OLAK5uy_|UU|LL|FL)[a-zA-Z0-9_-]{8,60}$""").matches(trimmed)) {
            return trimmed
        }
        return null
    }

    fun parseVideoId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        Regex("""(?:music\.youtube\.com|youtube\.com)/watch\?[^#\s]*[?&]?v=([a-zA-Z0-9_-]{11})""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { return it.groupValues[1] }
        Regex("""(?:music\.youtube\.com|youtube\.com)/(?:shorts|embed)/([a-zA-Z0-9_-]{11})""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { return it.groupValues[1] }
        Regex("""youtu\.be/([a-zA-Z0-9_-]{11})""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { return it.groupValues[1] }
        if (Regex("""^[a-zA-Z0-9_-]{11}$""").matches(trimmed)) return trimmed
        return null
    }

    private fun cleanChannelName(rawChannel: String): String {
        return TamilMatching.decodeHtmlEntities(rawChannel)
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""VEVO$""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { "Isai Catalog" }
    }

    private fun isGenericLabelChannel(channel: String): Boolean {
        val lower = channel.lowercase(Locale.US)
        return Regex("""(sony music|think music|t-series|saregama|zee music|aditya music|lahari|junglee|tips|eros|yrf|sun tv|muzic247|satyam|times music|official|records|music)""")
            .containsMatchIn(lower)
    }

    internal fun cleanTrackTitleAndArtist(
        rawTitle: String,
        rawChannel: String
    ): Pair<String, String> {
        var title = TamilMatching.decodeHtmlEntities(rawTitle)
            .replace('\u00A0', ' ')
            .trim()
        var artist = cleanChannelName(rawChannel)

        val albumFromTitle = TamilMatching.extractFromAlbum(title)

        title = title
            .replace(Regex("""\s*[\[(]\s*(?:official\s+)?(?:music\s+)?(?:video|audio|lyrical(?:\s+video)?|lyric\s+video|full\s+video|full\s+song|video\s+song|hd|4k|uhd|visualizer|teaser|promo|slowed\s*\+?\s*reverb|lofi)\s*[\])]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\|\s*[^|]*(?:4k|hd|official|lyric|video|song|full|tamil|telugu|malayalam|kannada|hindi|anirudh|rahman|thaman|dsp|vijay|ajith|rajini|suriya|dhanush)[^|]*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*//\s*.*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        val dashParts = title.split(Regex("""\s+[-–—]\s+"""), limit = 2)
        if (dashParts.size == 2) {
            val left = dashParts[0].trim()
            val right = dashParts[1].trim()
            val leftLooksLikeArtist = artist.equals(left, ignoreCase = true) ||
                artist.contains(left, ignoreCase = true) ||
                isGenericLabelChannel(artist) ||
                !right.lowercase(Locale.US).startsWith("from ")
            if (leftLooksLikeArtist && right.isNotBlank() && left.length in 2..40 &&
                !right.lowercase(Locale.US).contains("official") &&
                !right.lowercase(Locale.US).startsWith("tamil") &&
                !right.lowercase(Locale.US).startsWith("lyrical")
            ) {
                if (isGenericLabelChannel(artist) || artist == "Isai Catalog") {
                    artist = left
                    title = right
                } else if (left.equals(artist, ignoreCase = true)) {
                    title = right
                }
            }
        }

        if (title.contains(" | ")) {
            val pipeParts = title.split(" | ").map { it.trim() }.filter { it.isNotBlank() }
            if (pipeParts.isNotEmpty()) {
                title = pipeParts[0]
            }
        }

        val cleanedTitle = TamilMatching.cleanSpotifyTrackTitle(title)
            .ifBlank { TamilMatching.decodeHtmlEntities(rawTitle).trim() }
        val finalArtist = if (isGenericLabelChannel(artist) && albumFromTitle.isNotBlank()) {
            albumFromTitle
        } else {
            artist
        }
        return cleanedTitle to finalArtist
    }

    private fun inferLanguageFromMetadata(title: String, artist: String, hintLang: String? = null): String {
        val explicit = TamilMatching.extractExplicitLanguageTag(title)
        if (!explicit.isNullOrBlank()) return explicit
        val h = hintLang?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() && it != "all" && it != "global" }
        if (h != null) return h
        val text = "$title $artist"
        for (ch in text) {
            when (ch) {
                in '\u0B80'..'\u0BFF' -> return "tamil"
                in '\u0D00'..'\u0D7F' -> return "malayalam"
                in '\u0C00'..'\u0C7F' -> return "telugu"
                in '\u0C80'..'\u0CFF' -> return "kannada"
                in '\u0900'..'\u097F' -> return "hindi"
                in '\u0980'..'\u09FF' -> return "bengali"
                in '\u0A00'..'\u0A7F' -> return "punjabi"
                in '\u0A80'..'\u0AFF' -> return "gujarati"
                in '\u0600'..'\u06FF' -> return "arabic"
                in '\uAC00'..'\uD7AF' -> return "korean"
                in '\u3040'..'\u30FF' -> return "japanese"
            }
        }
        val lower = text.lowercase(Locale.US)
        return when {
            Regex("""(anirudh|rahman|ilaiyaraaja|yuvan|harris jayaraj|g\.?v\.? prakash|santhosh narayanan|sid sriram|pradeep kumar|dhanush|vijay|kollywood|tamil)""").containsMatchIn(lower) -> "tamil"
            Regex("""(sushin shyam|jakes bejoy|hesham|vineeth sreenivasan|dabzee|mollywood|malayalam)""").containsMatchIn(lower) -> "malayalam"
            Regex("""(devi sri prasad|thaman|keeravani|anurag kulkarni|tollywood|telugu)""").containsMatchIn(lower) -> "telugu"
            Regex("""(ravi basrur|arjun janya|charan raj|sandalwood|kannada)""").containsMatchIn(lower) -> "kannada"
            Regex("""(arijit singh|pritam|atif aslam|shreya ghoshal|bollywood|hindi)""").containsMatchIn(lower) -> "hindi"
            Regex("""(diljit dosanjh|ap dhillon|karan aujla|sidhu moose|guru randhawa|punjabi)""").containsMatchIn(lower) -> "punjabi"
            Regex("""(bhojpuri|pawan singh|khesari)""").containsMatchIn(lower) -> "bhojpuri"
            Regex("""(marathi|ajay-atul|ajay atul)""").containsMatchIn(lower) -> "marathi"
            Regex("""(bengali|rabindra|bangla|anupam roy)""").containsMatchIn(lower) -> "bengali"
            else -> "global"
        }
    }

    private fun httpGetText(urlStr: String, accept: String = "application/json"): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", accept)
            }
            if (conn.responseCode !in 200..299) {
                return null
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Keyless Apple iTunes public Top Songs RSS JSON feed (supports IN, US, GB, KR, JP, etc.).
     */
    suspend fun fetchMusicCharts(
        regionCode: String = "IN",
        limit: Int = 35
    ): List<Song> = withContext(Dispatchers.IO) {
        val safeMax = limit.coerceIn(10, 50)
        val country = regionCode.trim().lowercase(Locale.US).ifBlank { "in" }
        val url = "https://itunes.apple.com/$country/rss/topsongs/limit=$safeMax/json"
        val body = httpGetText(url) ?: return@withContext emptyList()
        val entries = runCatching {
            JSONObject(body).optJSONObject("feed")?.optJSONArray("entry")
        }.getOrNull() ?: return@withContext emptyList()

        val songs = ArrayList<Song>(entries.length())
        for (i in 0 until entries.length()) {
            val item = entries.optJSONObject(i) ?: continue
            val rawTitle = item.optJSONObject("im:name")?.optString("label").orEmpty()
            val rawArtist = item.optJSONObject("im:artist")?.optString("label").orEmpty()
            val title = TamilMatching.cleanSpotifyTrackTitle(TamilMatching.decodeHtmlEntities(rawTitle))
                .ifBlank { rawTitle.trim() }
            val artist = TamilMatching.decodeHtmlEntities(rawArtist).ifBlank { "Isai Catalog" }
            if (title.isBlank()) continue

            val trackId = item.optJSONObject("id")?.optJSONObject("attributes")?.optString("im:id")
                ?.takeIf { it.isNotBlank() } ?: "chart_${country}_$i"
            val album = item.optJSONObject("im:collection")?.optJSONObject("im:name")
                ?.optString("label")?.let { TamilMatching.decodeHtmlEntities(it) }
                ?.ifBlank { "Top Charts" } ?: "Top Charts"

            val images = item.optJSONArray("im:image")
            var thumb = ""
            if (images != null && images.length() > 0) {
                thumb = images.optJSONObject(images.length() - 1)?.optString("label").orEmpty()
                    .replace(Regex("""/\d+x\d+bb\."""), "/600x600bb.")
            }

            val year = item.optJSONObject("im:releaseDate")?.optString("label")
                ?.take(4)?.takeIf { it.length == 4 } ?: "2025"
            val lang = inferLanguageFromMetadata(title, artist)

            songs.add(
                Song(
                    id = "glob_it_$trackId",
                    title = title,
                    artist = artist,
                    album = album,
                    composer = artist.substringBefore(",").trim(),
                    year = year,
                    durationSec = 210,
                    language = lang,
                    mood = TamilMatching.classifyTamilMood(title, album, artist, artist, year),
                    imageUrl = thumb,
                    streamUrl = "",
                    previewUrl = "",
                    sourceType = "global-catalog",
                    sourceLabel = "Full Track Ready"
                )
            )
        }
        TamilMatching.deduplicateSongs(songs)
    }

    /**
     * Keyless multi-language global catalog search using Apple iTunes Search API + Deezer Public API.
     */
    suspend fun searchMusicTracks(
        query: String,
        language: String = "all",
        limit: Int = 24
    ): List<Song> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val langLower = language.trim().lowercase(Locale.US)
        val searchTerm = if (langLower != "all" && langLower != "global" && !clean.contains(langLower, ignoreCase = true)) {
            "$clean $langLower"
        } else {
            clean
        }

        val storefront = when (langLower) {
            "tamil", "hindi", "malayalam", "telugu", "kannada", "punjabi", "bengali", "marathi", "gujarati", "bhojpuri" -> "IN"
            "korean" -> "KR"
            "japanese" -> "JP"
            "arabic" -> "AE"
            "all", "global" -> "IN"
            else -> "US"
        }

        val mergedTracks = coroutineScope {
            val itPrimary = async { searchItunes(searchTerm, storefront, language, limit) }
            val itGlobal = async {
                if (storefront != "US" && (langLower == "all" || langLower == "global")) {
                    searchItunes(clean, "US", language, (limit / 2).coerceAtLeast(10))
                } else {
                    emptyList()
                }
            }
            val dz = async { searchDeezer(searchTerm, language, limit) }
            val yt = async { searchPublicYouTubeTracks(searchTerm, language, (limit / 2).coerceAtLeast(10)) }
            yt.await() + itPrimary.await() + dz.await() + itGlobal.await()
        }

        TamilMatching.deduplicateSongs(mergedTracks).take(limit)
    }

    private fun parseDurationTextSec(raw: String): Int? {
        val parts = raw.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    private fun searchPublicYouTubeTracks(
        term: String,
        hintLang: String,
        limit: Int
    ): List<Song> {
        val url = "https://www.youtube.com/results?search_query=${enc("$term song")}&sp=EgIQAQ%253D%253D"
        val html = httpGetText(url, accept = "text/html") ?: return emptyList()
        val root = extractYtInitialDataJson(html) ?: return emptyList()
        val renderers = ArrayList<JSONObject>()
        collectJsonObjectsByKey(root, "videoRenderer", renderers)
        if (renderers.isEmpty()) return emptyList()

        val out = ArrayList<Song>(limit)
        val seenIds = HashSet<String>()
        val isVariantQuery = Regex("""\b(lofi|lo-fi|karaoke|instrumental|slowed|reverb|mashup|remix|cover|8d)\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(term)
        for (vr in renderers) {
            if (out.size >= limit) break
            val vid = vr.optString("videoId").trim()
            if (vid.isBlank() || !seenIds.add(vid)) continue
            val rawTitle = extractYtText(vr.optJSONObject("title"))
            if (rawTitle.isBlank()) continue
            if (!isVariantQuery && Regex("""\b(karaoke|slowed\s*\+?\s*reverb|8d\s+audio|1\s+hour|jukebox|full\s+album)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rawTitle)) {
                continue
            }
            val lengthText = extractYtText(vr.optJSONObject("lengthText"))
            val durSec = parseDurationTextSec(lengthText) ?: 210
            if (durSec < 45 || durSec > 720) continue
            val rawChannel = extractYtText(vr.optJSONObject("ownerText"))
                .ifBlank { extractYtText(vr.optJSONObject("shortBylineText")) }
                .ifBlank { "Isai Catalog" }
            val (title, artist) = cleanTrackTitleAndArtist(rawTitle, rawChannel)
            if (title.isBlank()) continue
            val thumbs = vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            val thumb = if (thumbs != null && thumbs.length() > 0) {
                thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
            } else {
                "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
            }
            val album = TamilMatching.extractFromAlbum(rawTitle).ifBlank { "Single" }
            val lang = inferLanguageFromMetadata(rawTitle, rawChannel, hintLang)
            out.add(
                Song(
                    id = "ytm_$vid",
                    title = title,
                    artist = artist,
                    album = album,
                    composer = artist.substringBefore(",").trim(),
                    year = "2025",
                    durationSec = durSec,
                    language = lang,
                    mood = TamilMatching.classifyTamilMood(title, album, artist, artist, "2025"),
                    imageUrl = thumb,
                    streamUrl = "",
                    previewUrl = "",
                    youtubeTrackId = vid,
                    youtubeUrl = "https://music.youtube.com/watch?v=$vid",
                    sourceType = "ytmusic-catalog",
                    sourceLabel = "Full Audio Ready"
                )
            )
        }
        return out
    }

    private fun searchItunes(
        term: String,
        country: String,
        hintLang: String,
        limit: Int
    ): List<Song> {
        val safeMax = limit.coerceIn(5, 35)
        val url = "$ITUNES_SEARCH_BASE?term=${enc(term)}&media=music&entity=song&country=$country&limit=$safeMax"
        val body = httpGetText(url) ?: return emptyList()
        val results = runCatching { JSONObject(body).optJSONArray("results") }.getOrNull()
            ?: return emptyList()

        val out = ArrayList<Song>(results.length())
        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            val trackId = obj.optLong("trackId", 0L)
            val rawTitle = obj.optString("trackName")
            val rawArtist = obj.optString("artistName")
            val title = TamilMatching.cleanSpotifyTrackTitle(TamilMatching.decodeHtmlEntities(rawTitle))
                .ifBlank { rawTitle.trim() }
            val artist = TamilMatching.decodeHtmlEntities(rawArtist).ifBlank { "Isai Catalog" }
            if (title.isBlank()) continue

            val album = TamilMatching.decodeHtmlEntities(obj.optString("collectionName")).ifBlank { "Single" }
            val durSec = (obj.optInt("trackTimeMillis", 210_000) / 1000).coerceIn(30, 1200)
            val thumb = obj.optString("artworkUrl100")
                .replace("100x100bb", "600x600bb")
                .replace("100x100", "600x600")
            val year = obj.optString("releaseDate").take(4).takeIf { it.length == 4 } ?: "2025"
            val lang = inferLanguageFromMetadata(title, artist, hintLang)

            out.add(
                Song(
                    id = "glob_it_${if (trackId != 0L) trackId else i}",
                    title = title,
                    artist = artist,
                    album = album,
                    composer = artist.substringBefore(",").trim(),
                    year = year,
                    durationSec = durSec,
                    language = lang,
                    mood = TamilMatching.classifyTamilMood(title, album, artist, artist, year),
                    imageUrl = thumb,
                    streamUrl = "",
                    previewUrl = "",
                    sourceType = "global-catalog",
                    sourceLabel = "Full Track Ready"
                )
            )
        }
        return out
    }

    private fun searchDeezer(
        term: String,
        hintLang: String,
        limit: Int
    ): List<Song> {
        val safeMax = limit.coerceIn(5, 30)
        val url = "$DEEZER_SEARCH_BASE?q=${enc(term)}&limit=$safeMax"
        val body = httpGetText(url) ?: return emptyList()
        val data = runCatching { JSONObject(body).optJSONArray("data") }.getOrNull()
            ?: return emptyList()

        val out = ArrayList<Song>(data.length())
        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            val trackId = obj.optLong("id", 0L)
            val rawTitle = obj.optString("title_short").ifBlank { obj.optString("title") }
            val rawArtist = obj.optJSONObject("artist")?.optString("name").orEmpty()
            val title = TamilMatching.cleanSpotifyTrackTitle(TamilMatching.decodeHtmlEntities(rawTitle))
                .ifBlank { rawTitle.trim() }
            val artist = TamilMatching.decodeHtmlEntities(rawArtist).ifBlank { "Isai Catalog" }
            if (title.isBlank()) continue

            val albumObj = obj.optJSONObject("album")
            val album = TamilMatching.decodeHtmlEntities(albumObj?.optString("title").orEmpty()).ifBlank { "Single" }
            val thumb = albumObj?.optString("cover_big")
                ?.takeIf { it.isNotBlank() }
                ?: albumObj?.optString("cover_xl")
                ?.takeIf { it.isNotBlank() }
                ?: albumObj?.optString("cover_medium").orEmpty()
            val durSec = obj.optInt("duration", 210).coerceIn(30, 1200)
            val lang = inferLanguageFromMetadata(title, artist, hintLang)

            out.add(
                Song(
                    id = "glob_dz_${if (trackId != 0L) trackId else i}",
                    title = title,
                    artist = artist,
                    album = album,
                    composer = artist.substringBefore(",").trim(),
                    year = "2025",
                    durationSec = durSec,
                    language = lang,
                    mood = TamilMatching.classifyTamilMood(title, album, artist, artist, "2025"),
                    imageUrl = thumb,
                    streamUrl = "",
                    previewUrl = "",
                    sourceType = "global-catalog",
                    sourceLabel = "Full Track Ready"
                )
            )
        }
        return out
    }

    /**
     * Keyless playlist search combining public music playlists (zero API key) + Deezer Public Search API.
     */
    suspend fun searchMusicPlaylists(
        query: String,
        limit: Int = 16
    ): List<YouTubePlaylistSummary> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val (ytPublic, deezerPublic) = coroutineScope {
            val ytDef = async { searchPublicPlaylistsViaWeb(clean, (limit / 2).coerceAtLeast(6)) }
            val dzDef = async { searchDeezerPlaylists(clean, (limit / 2).coerceAtLeast(6)) }
            ytDef.await() to dzDef.await()
        }
        val combined = ArrayList<YouTubePlaylistSummary>(ytPublic.size + deezerPublic.size)
        val seenNames = HashSet<String>()
        for (item in ytPublic + deezerPublic) {
            val key = TamilMatching.normalizeTransliteratedText(item.name).ifBlank { item.playlistId }
            if (seenNames.add(key)) {
                combined.add(item)
            }
        }
        combined.take(limit)
    }

    private fun extractYtInitialDataJson(html: String): JSONObject? {
        val marker = "var ytInitialData = "
        val altMarker = "ytInitialData = "
        var startIdx = html.indexOf(marker)
        val offset = if (startIdx >= 0) {
            startIdx + marker.length
        } else {
            startIdx = html.indexOf(altMarker)
            if (startIdx < 0) return null
            startIdx + altMarker.length
        }
        val jsonStart = html.indexOf('{', offset)
        if (jsonStart < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in jsonStart until html.length) {
            val ch = html[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            return runCatching { JSONObject(html.substring(jsonStart, i + 1)) }.getOrNull()
                        }
                    }
                }
            }
        }
        return null
    }

    private fun collectJsonObjectsByKey(node: Any?, targetKey: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                if (node.has(targetKey)) {
                    node.optJSONObject(targetKey)?.let { out.add(it) }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k != targetKey) {
                        collectJsonObjectsByKey(node.opt(k), targetKey, out)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectJsonObjectsByKey(node.opt(i), targetKey, out)
                }
            }
        }
    }

    private fun extractYtText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText").trim()
        if (simple.isNotEmpty()) return TamilMatching.decodeHtmlEntities(simple)
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return TamilMatching.decodeHtmlEntities(sb.toString().trim())
    }

    private fun searchPublicPlaylistsViaWeb(query: String, limit: Int): List<YouTubePlaylistSummary> {
        val searchUrl = "https://www.youtube.com/results?search_query=${enc("$query playlist")}&sp=EgIQAw%253D%253D"
        val html = httpGetText(searchUrl, accept = "text/html") ?: return emptyList()
        val root = extractYtInitialDataJson(html) ?: return emptyList()
        val renderers = ArrayList<JSONObject>()
        collectJsonObjectsByKey(root, "playlistRenderer", renderers)
        val lockups = ArrayList<JSONObject>()
        collectJsonObjectsByKey(root, "lockupViewModel", lockups)

        val out = ArrayList<YouTubePlaylistSummary>()
        val seenIds = HashSet<String>()
        for (pr in renderers) {
            if (out.size >= limit) break
            val pid = pr.optString("playlistId").trim()
            if (pid.isBlank() || !seenIds.add(pid)) continue
            val title = extractYtText(pr.optJSONObject("title")).ifBlank { "Curated Playlist" }
            val creator = extractYtText(pr.optJSONObject("shortBylineText")).ifBlank { "Isai" }
            val countText = extractYtText(pr.optJSONObject("videoCountText"))
                .ifBlank { pr.optString("videoCount") }
            val countNum = Regex("""\d+""").find(countText)?.value?.toIntOrNull() ?: 0
            val thumbs = pr.optJSONArray("thumbnails")
                ?.optJSONObject(0)
                ?.optJSONArray("thumbnails")
                ?: pr.optJSONObject("thumbnailRenderer")
                    ?.optJSONObject("playlistVideoThumbnailRenderer")
                    ?.optJSONObject("thumbnail")
                    ?.optJSONArray("thumbnails")
            val cover = if (thumbs != null && thumbs.length() > 0) {
                thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
            } else {
                ""
            }
            out.add(
                YouTubePlaylistSummary(
                    playlistId = pid,
                    name = title,
                    channelTitle = cleanChannelName(creator),
                    coverUrl = cover,
                    description = if (countNum > 0) "$countNum tracks · Curated playlist" else "Curated playlist",
                    trackCount = countNum
                )
            )
        }
        // Newer lockupViewModel layout support
        for (lv in lockups) {
            if (out.size >= limit) break
            val pid = lv.optString("contentId").trim()
            if (pid.isBlank() || (!pid.startsWith("PL") && !pid.startsWith("OLAK5uy_")) || !seenIds.add(pid)) continue
            val meta = lv.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
            val title = meta?.optJSONObject("title")?.optString("content")
                ?.let { TamilMatching.decodeHtmlEntities(it) }
                ?.takeIf { it.isNotBlank() } ?: continue
            val thumbs = lv.optJSONObject("contentImage")
                ?.optJSONObject("collectionThumbnailViewModel")
                ?.optJSONObject("primaryThumbnail")
                ?.optJSONObject("thumbnailViewModel")
                ?.optJSONObject("image")
                ?.optJSONArray("sources")
            val cover = if (thumbs != null && thumbs.length() > 0) {
                thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
            } else {
                ""
            }
            out.add(
                YouTubePlaylistSummary(
                    playlistId = pid,
                    name = title,
                    channelTitle = "Isai",
                    coverUrl = cover,
                    description = "Curated playlist",
                    trackCount = 0
                )
            )
        }
        return out
    }

    private fun searchDeezerPlaylists(query: String, limit: Int): List<YouTubePlaylistSummary> {
        val url = "$DEEZER_SEARCH_BASE/playlist?q=${enc(query)}&limit=${limit.coerceIn(4, 20)}"
        val body = httpGetText(url) ?: return emptyList()
        val items = runCatching { JSONObject(body).optJSONArray("data") }.getOrNull()
            ?: return emptyList()

        val out = ArrayList<YouTubePlaylistSummary>(items.length())
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val pid = item.optLong("id", 0L).takeIf { it > 0L }?.toString().orEmpty()
            if (pid.isBlank()) continue
            val title = TamilMatching.decodeHtmlEntities(item.optString("title")).ifBlank { "Curated Playlist" }
            val creator = item.optJSONObject("user")?.optString("name")?.ifBlank { "Isai" } ?: "Isai"
            val cover = item.optString("picture_big").ifBlank { item.optString("picture_medium") }
            val trackCount = item.optInt("nb_tracks", 0)
            out.add(
                YouTubePlaylistSummary(
                    playlistId = "dz_$pid",
                    name = title,
                    channelTitle = creator,
                    coverUrl = cover,
                    description = if (trackCount > 0) "$trackCount tracks · Curated by $creator" else "Curated playlist",
                    trackCount = trackCount
                )
            )
        }
        return out
    }

    /**
     * Keyless playlist extractor (supports Deezer public playlists, public HTML playlist pages, and public RSS/Atom feeds).
     */
    suspend fun fetchPlaylistById(
        playlistId: String,
        fallbackName: String? = null,
        fallbackCoverUrl: String? = null,
        language: String? = null
    ): ExtractedYouTubePlaylist? = withContext(Dispatchers.IO) {
        val cleanId = playlistId.trim()
        if (cleanId.isEmpty()) return@withContext null

        if (cleanId.startsWith("dz_")) {
            return@withContext fetchDeezerPlaylistById(
                dzId = cleanId.removePrefix("dz_"),
                fallbackName = fallbackName,
                fallbackCoverUrl = fallbackCoverUrl,
                language = language
            )
        }

        val (fromHtml, fromRss) = coroutineScope {
            val h = async { fetchPlaylistViaHtml(cleanId, fallbackName, fallbackCoverUrl, language) }
            val r = async { fetchPlaylistViaRss(cleanId, fallbackName, fallbackCoverUrl, language) }
            h.await() to r.await()
        }
        when {
            fromHtml != null && fromRss != null ->
                if (fromHtml.tracks.size >= fromRss.tracks.size) fromHtml else fromRss
            fromHtml != null -> fromHtml
            else -> fromRss
        }
    }

    private fun fetchDeezerPlaylistById(
        dzId: String,
        fallbackName: String?,
        fallbackCoverUrl: String?,
        language: String?
    ): ExtractedYouTubePlaylist? {
        val url = "https://api.deezer.com/playlist/${enc(dzId)}?limit=60"
        val body = httpGetText(url) ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val plTitle = TamilMatching.decodeHtmlEntities(root.optString("title"))
            .ifBlank { fallbackName ?: "Curated Playlist" }
        val plCover = root.optString("picture_big")
            .ifBlank { root.optString("picture_medium") }
            .ifBlank { fallbackCoverUrl.orEmpty() }
            .ifBlank { null }

        val data = root.optJSONObject("tracks")?.optJSONArray("data")
            ?: run {
                val tracksBody = httpGetText("https://api.deezer.com/playlist/${enc(dzId)}/tracks?limit=60")
                runCatching { JSONObject(tracksBody ?: "").optJSONArray("data") }.getOrNull()
            } ?: return null

        val songs = ArrayList<Song>(data.length())
        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            val trackId = obj.optLong("id", 0L)
            val rawTitle = obj.optString("title_short").ifBlank { obj.optString("title") }
            val rawArtist = obj.optJSONObject("artist")?.optString("name").orEmpty()
            val title = TamilMatching.cleanSpotifyTrackTitle(TamilMatching.decodeHtmlEntities(rawTitle))
                .ifBlank { rawTitle.trim() }
            val artist = TamilMatching.decodeHtmlEntities(rawArtist).ifBlank { "Isai Artist" }
            if (title.isBlank()) continue
            val albumObj = obj.optJSONObject("album")
            val album = TamilMatching.decodeHtmlEntities(albumObj?.optString("title").orEmpty()).ifBlank { plTitle }
            val thumb = albumObj?.optString("cover_big")
                ?.takeIf { it.isNotBlank() }
                ?: albumObj?.optString("cover_medium")
                ?.takeIf { it.isNotBlank() }
                ?: plCover.orEmpty()
            val durSec = obj.optInt("duration", 210).coerceIn(30, 1200)
            val lang = inferLanguageFromMetadata(title, artist, language)
            songs.add(
                Song(
                    id = "glob_dzp_${dzId}_${if (trackId != 0L) trackId else i}",
                    title = title,
                    artist = artist,
                    album = album,
                    composer = artist.substringBefore(",").trim(),
                    year = "2025",
                    durationSec = durSec,
                    language = lang,
                    mood = TamilMatching.classifyTamilMood(title, album, artist),
                    imageUrl = thumb,
                    streamUrl = "",
                    previewUrl = "",
                    sourceType = "global-catalog",
                    sourceLabel = "Full Track Ready"
                )
            )
        }
        val deduped = TamilMatching.deduplicateSongs(songs)
        if (deduped.isEmpty()) return null
        return ExtractedYouTubePlaylist(
            playlistId = "dz_$dzId",
            name = plTitle,
            description = "${deduped.size} tracks · Curated playlist",
            coverUrl = plCover ?: deduped.firstOrNull()?.imageUrl,
            tracks = deduped,
            viaApiV3 = false
        )
    }

    private fun fetchPlaylistViaHtml(
        playlistId: String,
        fallbackName: String?,
        fallbackCoverUrl: String?,
        language: String?
    ): ExtractedYouTubePlaylist? {
        val url = "https://www.youtube.com/playlist?list=${enc(playlistId)}"
        val html = httpGetText(url, accept = "text/html") ?: return null
        val root = extractYtInitialDataJson(html) ?: return null

        val headerTitle = root.optJSONObject("metadata")
            ?.optJSONObject("playlistMetadataRenderer")
            ?.optString("title")
            ?.let { TamilMatching.decodeHtmlEntities(it).trim() }
            ?.takeIf { it.isNotBlank() }
            ?: fallbackName?.takeIf { it.isNotBlank() }
            ?: "Curated Playlist"

        val renderers = ArrayList<JSONObject>()
        collectJsonObjectsByKey(root, "playlistVideoRenderer", renderers)
        if (renderers.isEmpty()) return null

        val songs = ArrayList<Song>(renderers.size)
        for ((idx, item) in renderers.withIndex()) {
            val vid = item.optString("videoId").trim()
            val rawTitle = extractYtText(item.optJSONObject("title"))
            if (vid.isBlank() || rawTitle.isBlank() ||
                rawTitle.equals("[Deleted video]", true) ||
                rawTitle.equals("[Private video]", true)
            ) continue
            val rawChannel = extractYtText(item.optJSONObject("shortBylineText")).ifBlank { "Isai" }
            val (cleanTitle, cleanArtist) = cleanTrackTitleAndArtist(rawTitle, rawChannel)
            if (cleanTitle.isBlank()) continue
            val durSec = item.optString("lengthSeconds").toIntOrNull()?.coerceIn(30, 1200) ?: 210
            val thumbs = item.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            val thumb = if (thumbs != null && thumbs.length() > 0) {
                thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
            } else {
                "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
            }
            val album = TamilMatching.extractFromAlbum(rawTitle).ifBlank { headerTitle }
            val lang = inferLanguageFromMetadata(rawTitle, rawChannel, language)
            songs.add(
                Song(
                    id = "glob_pl_${vid}_$idx",
                    title = cleanTitle,
                    artist = cleanArtist,
                    album = album,
                    composer = cleanArtist.substringBefore(",").trim(),
                    year = "2025",
                    durationSec = durSec,
                    language = lang,
                    mood = TamilMatching.classifyTamilMood(cleanTitle, album, cleanArtist),
                    imageUrl = thumb,
                    streamUrl = "",
                    previewUrl = "",
                    youtubeTrackId = vid,
                    sourceType = "global-catalog",
                    sourceLabel = "Full Track Ready"
                )
            )
        }
        val deduped = TamilMatching.deduplicateSongs(songs)
        if (deduped.isEmpty()) return null
        return ExtractedYouTubePlaylist(
            playlistId = playlistId,
            name = headerTitle,
            description = "${deduped.size} tracks · Curated playlist",
            coverUrl = fallbackCoverUrl ?: deduped.firstOrNull()?.imageUrl,
            tracks = deduped,
            viaApiV3 = false
        )
    }

    private fun fetchPlaylistViaRss(
        playlistId: String,
        fallbackName: String?,
        fallbackCoverUrl: String?,
        language: String?
    ): ExtractedYouTubePlaylist? {
        val rssUrl = "https://www.youtube.com/feeds/videos.xml?playlist_id=${enc(playlistId)}"
        val xml = httpGetText(rssUrl, accept = "application/atom+xml, application/xml, text/xml")
            ?: return null
        return runCatching {
            val parser = Xml.newPullParser()
            parser.setInput(StringReader(xml))

            var feedTitle = fallbackName?.takeIf { it.isNotBlank() } ?: "Curated Playlist"
            var insideEntry = false
            var currentTag = ""
            var entryVideoId = ""
            var entryTitle = ""
            var entryAuthor = ""
            var entryThumb = ""
            val songs = ArrayList<Song>()

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty()
                        currentTag = tag
                        if (tag == "entry") {
                            insideEntry = true
                            entryVideoId = ""
                            entryTitle = ""
                            entryAuthor = ""
                            entryThumb = ""
                        } else if (insideEntry && (tag == "thumbnail" || tag == "media:thumbnail")) {
                            parser.getAttributeValue(null, "url")?.takeIf { it.isNotBlank() }?.let {
                                entryThumb = it
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            if (!insideEntry && currentTag == "title" && fallbackName.isNullOrBlank()) {
                                feedTitle = TamilMatching.decodeHtmlEntities(text)
                            } else if (insideEntry) {
                                when (currentTag) {
                                    "videoId", "yt:videoId" -> if (entryVideoId.isEmpty()) entryVideoId = text
                                    "title" -> entryTitle += text
                                    "name" -> if (entryAuthor.isEmpty()) entryAuthor = text
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "entry" && insideEntry) {
                            insideEntry = false
                            if (entryVideoId.isNotBlank() && entryTitle.isNotBlank()) {
                                val (cleanTitle, cleanArtist) = cleanTrackTitleAndArtist(entryTitle, entryAuthor)
                                val album = TamilMatching.extractFromAlbum(entryTitle).ifBlank { feedTitle }
                                val thumb = entryThumb.ifBlank { "https://i.ytimg.com/vi/$entryVideoId/hqdefault.jpg" }
                                val lang = inferLanguageFromMetadata(entryTitle, entryAuthor, language)
                                songs.add(
                                    Song(
                                        id = "glob_rss_${entryVideoId}_${songs.size}",
                                        title = cleanTitle,
                                        artist = cleanArtist,
                                        album = album,
                                        composer = cleanArtist.substringBefore(",").trim(),
                                        year = "2025",
                                        durationSec = 210,
                                        language = lang,
                                        mood = TamilMatching.classifyTamilMood(cleanTitle, album, cleanArtist),
                                        imageUrl = thumb,
                                        streamUrl = "",
                                        previewUrl = "",
                                        youtubeTrackId = entryVideoId,
                                        sourceType = "global-catalog",
                                        sourceLabel = "Full Track Ready"
                                    )
                                )
                            }
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }

            val deduped = TamilMatching.deduplicateSongs(songs)
            if (deduped.isEmpty()) return@runCatching null
            ExtractedYouTubePlaylist(
                playlistId = playlistId,
                name = feedTitle,
                description = "${deduped.size} tracks · Curated playlist",
                coverUrl = fallbackCoverUrl ?: deduped.firstOrNull()?.imageUrl,
                tracks = deduped,
                viaApiV3 = false
            )
        }.getOrNull()
    }

    /**
     * Keyless public oEmbed single-track metadata lookup (zero API key required).
     */
    suspend fun fetchSingleTrackFromUrl(urlInput: String): Song? = withContext(Dispatchers.IO) {
        val videoId = parseVideoId(urlInput) ?: return@withContext null
        val canonicalWatchUrl = "https://www.youtube.com/watch?v=$videoId"
        val oembedUrl = "https://www.youtube.com/oembed?url=${enc(canonicalWatchUrl)}&format=json"
        val body = httpGetText(oembedUrl) ?: return@withContext null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
        val rawTitle = json.optString("title")
        val rawAuthor = json.optString("author_name")
        if (rawTitle.isBlank()) return@withContext null
        val (title, artist) = cleanTrackTitleAndArtist(rawTitle, rawAuthor)
        val album = TamilMatching.extractFromAlbum(rawTitle).ifBlank { "Single" }
        val thumb = json.optString("thumbnail_url").ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
        val lang = inferLanguageFromMetadata(rawTitle, rawAuthor)
        Song(
            id = "glob_oe_$videoId",
            title = title,
            artist = artist,
            album = album,
            composer = artist.substringBefore(",").trim(),
            year = "2025",
            durationSec = 210,
            language = lang,
            mood = TamilMatching.classifyTamilMood(title, album, artist),
            imageUrl = thumb,
            streamUrl = "",
            previewUrl = "",
            youtubeTrackId = videoId,
            sourceType = "global-catalog",
            sourceLabel = "Full Track Ready"
        )
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
