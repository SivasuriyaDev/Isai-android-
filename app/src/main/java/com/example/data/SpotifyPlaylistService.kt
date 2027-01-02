package com.example.data

import com.example.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class ExtractedSpotifyPlaylist(
    val spotifyId: String,
    val name: String,
    val coverUrl: String?,
    val tracks: List<Song>
)

class SpotifyPlaylistService {

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        private val NEXT_DATA_REGEX =
            Regex("""<script id="__NEXT_DATA__" type="application/json">([\s\S]*?)</script>""")
    }

    fun parseSpotifyPlaylistId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        Regex("""^spotify:playlist:([a-zA-Z0-9]+)$""").find(trimmed)?.let { return it.groupValues[1] }
        Regex("""open\.spotify\.com/(?:intl-[a-z-]+/)?(?:embed/)?playlist/([a-zA-Z0-9]+)""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { return it.groupValues[1] }
        if (Regex("""^[a-zA-Z0-9]{20,24}$""").matches(trimmed)) return trimmed
        return null
    }

    suspend fun resolvePlaylistIdFromInput(input: String): String? {
        parseSpotifyPlaylistId(input)?.let { return it }
        val trimmed = input.trim()
        if (!trimmed.contains("spotify.link", ignoreCase = true) && !trimmed.contains("spoti.fi", ignoreCase = true)) {
            return null
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(trimmed).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 7000
                    readTimeout = 7000
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                conn.responseCode
                val finalUrl = conn.url?.toString().orEmpty()
                conn.disconnect()
                parseSpotifyPlaylistId(finalUrl)
            }.getOrNull()
        }
    }

    fun inferLanguageFromPlaylistName(name: String): String {
        val lower = name.lowercase(Locale.US)
        return when {
            lower.contains("[ml]") || lower.contains("malayalam") || lower.contains("mollywood") ||
                lower.contains("kerala") || lower.contains("malayali") || lower.contains("kochi") -> "malayalam"
            lower.contains("[te]") || lower.contains("telugu") || lower.contains("tollywood") ||
                lower.contains("hyderabad") -> "telugu"
            lower.contains("[kn]") || lower.contains("kannada") || lower.contains("sandalwood") ||
                lower.contains("bengaluru") || lower.contains("bangalore") -> "kannada"
            lower.contains("[ta]") || lower.contains("tamil") || lower.contains("kollywood") ||
                lower.contains("chennai") || lower.contains("anirudh") || lower.contains("yuvan") ||
                lower.contains("ilaiyaraaja") || lower.contains("harris jayaraj") || lower.contains("g.v. prakash") ||
                lower.contains("santhosh narayanan") -> "tamil"
            lower.contains("[hi]") || lower.contains("hindi") || lower.contains("bollywood") ||
                lower.contains("arijit") || lower.contains("desibeats") -> "hindi"
            lower.contains("[en]") || lower.contains("english") || lower.contains("today's top") ||
                lower.contains("viral hits") || lower.contains("billboard") || lower.contains("global top") ||
                lower.contains("pop hits") -> "english"
            else -> "all"
        }
    }

    fun inferCategoryFromPlaylistName(name: String): String {
        val lower = name.lowercase(Locale.US)
        return when {
            Regex("""(90s|2000s|00s|2010s|10s|80s|retro|evergreen|classic|oldies|gold)""").containsMatchIn(lower) -> "Era"
            Regex("""(party|dance|mass|hip hop|rap|bgm|workout|gym|kuthu|club|banger|phonk)""").containsMatchIn(lower) -> "Party & BGM"
            Regex("""(love|romantic|melody|sad|heartbreak|chill|lofi|lo-fi|acoustic|duet|night drive|travel|feel good|sleep)""").containsMatchIn(lower) -> "Romance & Chill"
            Regex("""(this is|best of|essential|composer|singer|hits of|all time|favourite|favorite|special)""").containsMatchIn(lower) -> "Composers & Singers"
            else -> "Trending"
        }
    }

    fun detectPlaylistLanguageFromTracks(playlistName: String, tracks: List<Song>): String {
        val fromName = inferLanguageFromPlaylistName(playlistName)
        if (fromName != "all") return fromName
        if (tracks.isEmpty()) return "all"

        val scores = mutableMapOf(
            "tamil" to 0,
            "malayalam" to 0,
            "telugu" to 0,
            "kannada" to 0,
            "hindi" to 0,
            "english" to 0
        )

        val artistHints = mapOf(
            "tamil" to listOf("anirudh", "a.r. rahman", "ilaiyaraaja", "yuvan", "harris jayaraj", "g. v. prakash", "g.v. prakash", "santhosh narayanan", "dhanush", "vijay", "karthik", "spb", "shreya ghoshal", "sid sriram", "pradeep kumar", "d. imman", "hiphop tamizha", "sai abhyankkar"),
            "malayalam" to listOf("sushin shyam", "jakes bejoy", "hesham abdul", "vishnu vijay", "shaan rahman", "gopi sundar", "bijibal", "k. s. chithra", "vineeth sreenivasan", "job kurian", "dabzee", "fejo", "vedan", "mg sreekumar", "k. j. yesudas", "vidyasagar", "ouuseppachan", "rex vijayan", "govind vasantha", "deepak dev"),
            "telugu" to listOf("devi sri prasad", "thaman", "m. m. keeravani", "bheems", "ramajogayya", "chandrabose", "sirivennela", "anurag kulkarni", "ram miriyala", "mangli", "manisharma", "rp patnaik", "mickey j meyer", "gopi sunder", "allu arjun", "prabhas", "mahesh babu"),
            "kannada" to listOf("arjun janya", "ravi basrur", "charan raj", "b. ajaneesh", "v. harikrishna", "mano murthy", "raghu dixit", "sonu nigam", "vijay prakash", "sanjith hegde", "chandan shetty", "vasuki vaibhav", "puneeth", "yash", "hamsalekha", "gurukiran"),
            "hindi" to listOf("arijit singh", "pritam", "vishal-shekhar", "shankar-ehsaan-loy", "atif aslam", "jubin nautiyal", "amit trivedi", "badshah", "yo yo honey", "sachin-jigar", "tanishk bagchi", "sachet", "armaan malik", "neha kakkar", "mohit chauhan", "k.k.", "kumar sanu", "udit narayan"),
            "english" to listOf("the weeknd", "taylor swift", "ed sheeran", "drake", "billie eilish", "dua lipa", "bruno mars", "coldplay", "imagine dragons", "justin bieber", "ariana grande", "post malone", "eminem", "kendrick lamar", "olivia rodrigo", "sabrina carpenter", "travis scott", "charlie puth", "shawn mendes", "lana del rey", "maroon 5", "linkin park", "alan walker", "avicii", "calvin harris")
        )

        for (track in tracks.take(40)) {
            val combined = "${track.title} ${track.artist}".lowercase(Locale.US)
            for (ch in track.title) {
                when (ch) {
                    in '\u0B80'..'\u0BFF' -> scores["tamil"] = (scores["tamil"] ?: 0) + 5
                    in '\u0D00'..'\u0D7F' -> scores["malayalam"] = (scores["malayalam"] ?: 0) + 5
                    in '\u0C00'..'\u0C7F' -> scores["telugu"] = (scores["telugu"] ?: 0) + 5
                    in '\u0C80'..'\u0CFF' -> scores["kannada"] = (scores["kannada"] ?: 0) + 5
                    in '\u0900'..'\u097F' -> scores["hindi"] = (scores["hindi"] ?: 0) + 5
                }
            }
            for ((lang, hints) in artistHints) {
                if (hints.any { combined.contains(it) }) {
                    scores[lang] = (scores[lang] ?: 0) + (if (lang == "english") 3 else 2)
                }
            }
        }

        val best = scores.maxByOrNull { it.value } ?: return "all"
        return if (best.value >= 4) best.key else "all"
    }

    fun extractSpotifyTrackId(uriOrUrl: String?): String? {
        if (uriOrUrl.isNullOrBlank()) return null
        val trimmed = uriOrUrl.trim()
        Regex("""^spotify:track:([a-zA-Z0-9]+)$""").find(trimmed)?.let { return it.groupValues[1] }
        Regex("""open\.spotify\.com/(?:embed/)?track/([a-zA-Z0-9]+)""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { return it.groupValues[1] }
        if (Regex("""^[a-zA-Z0-9]{20,24}$""").matches(trimmed)) return trimmed
        return null
    }

    private fun inferYearFromPlaylistName(name: String): String {
        return when {
            Regex("""202[0-6]|latest|hot hits|trending|new""", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "2025"
            Regex("""2010s|10s""", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "2016"
            Regex("""2000s|00s""", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "2006"
            Regex("""1990s|90s|ilaiyaraaja""", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "1995"
            Regex("""1980s|80s""", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "1986"
            else -> "2024"
        }
    }

    suspend fun fetchEmbedPlaylist(
        spotifyPlaylistId: String,
        fallbackAlbumName: String? = null,
        fallbackCoverUrl: String? = null,
        fallbackComposer: String? = null,
        language: String? = null
    ): ExtractedSpotifyPlaylist? = withContext(Dispatchers.IO) {
        try {
            val endpoint = "https://open.spotify.com/embed/playlist/$spotifyPlaylistId"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 9000
                readTimeout = 9000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "text/html")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext null
            }
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val match = NEXT_DATA_REGEX.find(html) ?: return@withContext null
            val root = JSONObject(match.groupValues[1])
            val entity = root.optJSONObject("props")
                ?.optJSONObject("pageProps")
                ?.optJSONObject("state")
                ?.optJSONObject("data")
                ?.optJSONObject("entity") ?: return@withContext null

            val trackArray = entity.optJSONArray("trackList") ?: return@withContext null
            val rawName = entity.optString("name").ifBlank { entity.optString("title") }
            val name = TamilMatching.decodeHtmlEntities(rawName.ifBlank { fallbackAlbumName ?: "Spotify Playlist" })
            val coverUrl = entity.optJSONObject("coverArt")
                ?.optJSONArray("sources")
                ?.optJSONObject(0)
                ?.optString("url")
                ?.ifBlank { null } ?: fallbackCoverUrl

            val normalizedLang = language?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
                ?: inferLanguageFromPlaylistName(name)
            val inferredYear = inferYearFromPlaylistName(name)
            val tracks = ArrayList<Song>(trackArray.length())

            for (i in 0 until trackArray.length()) {
                val t = trackArray.optJSONObject(i) ?: continue
                val title = TamilMatching.decodeHtmlEntities(t.optString("title"))
                    .replace('\u00A0', ' ').trim()
                if (title.isEmpty()) continue
                val artist = TamilMatching.decodeHtmlEntities(t.optString("subtitle"))
                    .replace('\u00A0', ' ').trim().ifBlank { "Spotify Artist" }
                val durMs = t.optLong("duration", 210_000L)
                val durSec = if (durMs > 1000L) (durMs / 1000L).toInt() else 210
                val trackId = extractSpotifyTrackId(t.optString("uri"))
                val composer = fallbackComposer ?: artist.substringBefore(",").trim()

                tracks.add(
                    Song(
                        id = if (trackId != null) "sp_$trackId" else "sp_${spotifyPlaylistId}_$i",
                        title = title,
                        artist = artist,
                        album = fallbackAlbumName ?: name,
                        composer = composer,
                        year = inferredYear,
                        durationSec = durSec,
                        language = normalizedLang,
                        mood = TamilMatching.classifyTamilMood(title, name, artist, composer, inferredYear),
                        imageUrl = coverUrl.orEmpty(),
                        streamUrl = "",
                        previewUrl = "",
                        spotifyTrackId = trackId,
                        spotifyUrl = trackId?.let { "https://open.spotify.com/track/$it" },
                        sourceType = "spotify-catalog",
                        sourceLabel = "Spotify"
                    )
                )
            }

            if (tracks.isEmpty()) return@withContext null
            ExtractedSpotifyPlaylist(
                spotifyId = spotifyPlaylistId,
                name = name,
                coverUrl = coverUrl,
                tracks = TamilMatching.deduplicateSongs(tracks)
            )
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun fetchEmbedTrack(
        spotifyTrackId: String
    ): Song? = withContext(Dispatchers.IO) {
        val cleanId = extractSpotifyTrackId(spotifyTrackId) ?: spotifyTrackId.trim()
        if (cleanId.isEmpty()) return@withContext null
        try {
            val endpoint = "https://open.spotify.com/embed/track/$cleanId"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "text/html")
            }
            val code = conn.responseCode
            val html = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                ""
            }
            conn.disconnect()

            val match = NEXT_DATA_REGEX.find(html)
            if (match != null) {
                val root = JSONObject(match.groupValues[1])
                val entity = root.optJSONObject("props")
                    ?.optJSONObject("pageProps")
                    ?.optJSONObject("state")
                    ?.optJSONObject("data")
                    ?.optJSONObject("entity")
                if (entity != null) {
                    val rawTitle = entity.optString("name").ifBlank { entity.optString("title") }
                    val title = TamilMatching.cleanSpotifyTrackTitle(
                        TamilMatching.decodeHtmlEntities(rawTitle)
                    ).ifBlank { TamilMatching.decodeHtmlEntities(rawTitle) }
                    if (title.isNotBlank()) {
                        val artistsArr = entity.optJSONArray("artists")
                        val artistNames = ArrayList<String>()
                        if (artistsArr != null) {
                            for (i in 0 until artistsArr.length()) {
                                val aName = artistsArr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                                if (aName.isNotEmpty()) artistNames.add(TamilMatching.decodeHtmlEntities(aName))
                            }
                        }
                        val artist = artistNames.joinToString(", ")
                            .ifBlank { TamilMatching.decodeHtmlEntities(entity.optString("subtitle")) }
                            .replace('\u00A0', ' ')
                            .trim()
                            .ifBlank { "Spotify Artist" }
                        val coverUrl = entity.optJSONObject("visualIdentity")
                            ?.optJSONArray("image")
                            ?.optJSONObject(0)
                            ?.optString("url")
                            ?.ifBlank { null }
                            ?: entity.optJSONObject("coverArt")
                                ?.optJSONArray("sources")
                                ?.optJSONObject(0)
                                ?.optString("url")
                                ?.ifBlank { null }
                            ?: ""
                        val album = entity.optJSONObject("albumOfTrack")?.optString("name")
                            ?.let { TamilMatching.decodeHtmlEntities(it).trim() }
                            ?.ifBlank { null }
                            ?: "Spotify"
                        val durMs = entity.optLong("duration", 210_000L)
                        val durSec = if (durMs > 1000L) (durMs / 1000L).toInt().coerceIn(30, 1200) else 210
                        val lang = inferLanguageFromPlaylistName("$title $artist")
                        val composer = artist.substringBefore(",").trim()

                        return@withContext Song(
                            id = "sp_$cleanId",
                            title = title,
                            artist = artist,
                            album = album,
                            composer = composer,
                            year = "2025",
                            durationSec = durSec,
                            language = lang,
                            mood = TamilMatching.classifyTamilMood(title, album, artist, composer, "2025"),
                            imageUrl = coverUrl,
                            streamUrl = "",
                            previewUrl = "",
                            spotifyTrackId = cleanId,
                            spotifyUrl = "https://open.spotify.com/track/$cleanId",
                            sourceType = "spotify-catalog",
                            sourceLabel = "Spotify"
                        )
                    }
                }
            }

            // Keyless Spotify oEmbed fallback
            val oembedUrl = "https://open.spotify.com/oembed?url=${URLEncoder.encode("https://open.spotify.com/track/$cleanId", "UTF-8")}"
            val oeConn = (URL(oembedUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (oeConn.responseCode in 200..299) {
                val oeJson = JSONObject(oeConn.inputStream.bufferedReader().use { it.readText() })
                oeConn.disconnect()
                val rawTitle = TamilMatching.decodeHtmlEntities(oeJson.optString("title")).trim()
                if (rawTitle.isNotBlank()) {
                    val title = TamilMatching.cleanSpotifyTrackTitle(rawTitle).ifBlank { rawTitle }
                    val thumb = oeJson.optString("thumbnail_url").trim()
                    return@withContext Song(
                        id = "sp_$cleanId",
                        title = title,
                        artist = "Spotify Artist",
                        album = "Spotify",
                        composer = "Spotify Artist",
                        year = "2025",
                        durationSec = 210,
                        language = inferLanguageFromPlaylistName(title),
                        mood = TamilMatching.classifyTamilMood(title, "Spotify", ""),
                        imageUrl = thumb,
                        streamUrl = "",
                        previewUrl = "",
                        spotifyTrackId = cleanId,
                        spotifyUrl = "https://open.spotify.com/track/$cleanId",
                        sourceType = "spotify-catalog",
                        sourceLabel = "Spotify"
                    )
                }
            } else {
                oeConn.disconnect()
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun discoverSpotifyIdsFromWebSearch(
        sitePath: String,
        query: String,
        idPattern: Regex,
        limit: Int
    ): List<String> {
        val discovered = LinkedHashSet<String>()
        val encStrict = URLEncoder.encode("site:$sitePath $query", "UTF-8")
        val encBroad = URLEncoder.encode("$sitePath $query", "UTF-8")
        val searchUrls = listOf(
            "https://lite.duckduckgo.com/lite/?q=$encStrict",
            "https://html.duckduckgo.com/html/?q=$encStrict",
            "https://www.bing.com/search?q=$encStrict",
            "https://lite.duckduckgo.com/lite/?q=$encBroad"
        )
        for (endpoint in searchUrls) {
            if (discovered.size >= limit) break
            runCatching {
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4500
                    readTimeout = 4500
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "text/html")
                }
                if (conn.responseCode in 200..299) {
                    val html = conn.inputStream.bufferedReader().use { it.readText() }
                    idPattern.findAll(html).forEach { m ->
                        val pid = m.groupValues[1]
                        if (pid.isNotBlank()) discovered.add(pid)
                    }
                }
                conn.disconnect()
            }
            if (discovered.size >= limit) break
        }
        return discovered.take(limit)
    }

    /**
     * Keyless live Spotify track discovery: finds public open.spotify.com/track/{id}
     * results matching [query] and hydrates each via Spotify's public embed/oEmbed endpoints.
     */
    suspend fun searchPublicSpotifyTracks(
        query: String,
        limit: Int = 8
    ): List<Song> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()

        extractSpotifyTrackId(clean)?.let { directTrackId ->
            val single = fetchEmbedTrack(directTrackId)
            return@withContext if (single != null) listOf(single) else emptyList()
        }

        val idPattern = Regex(
            """open\.spotify\.com(?:%2F|/)(?:intl-[a-z-]+(?:%2F|/))?(?:embed(?:%2F|/))?track(?:%2F|/)([a-zA-Z0-9]{20,24})""",
            RegexOption.IGNORE_CASE
        )
        val trackIds = discoverSpotifyIdsFromWebSearch(
            sitePath = "open.spotify.com/track",
            query = clean,
            idPattern = idPattern,
            limit = limit.coerceIn(2, 12)
        )
        if (trackIds.isEmpty()) return@withContext emptyList()

        coroutineScope {
            trackIds.map { tid ->
                async { fetchEmbedTrack(tid) }
            }.awaitAll().filterNotNull()
        }
    }

    /**
     * Keyless live Spotify playlist discovery: finds public open.spotify.com/playlist/{id}
     * results matching [query] and hydrates each via Spotify's public embed endpoint.
     */
    suspend fun searchPublicSpotifyPlaylists(
        query: String,
        limit: Int = 6
    ): List<ExtractedSpotifyPlaylist> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()

        // Direct Spotify link / ID fast-path
        resolvePlaylistIdFromInput(clean)?.let { directId ->
            val one = fetchEmbedPlaylist(directId)
            return@withContext if (one != null) listOf(one) else emptyList()
        }

        val idPattern = Regex(
            """open\.spotify\.com(?:%2F|/)(?:intl-[a-z-]+(?:%2F|/))?(?:embed(?:%2F|/))?playlist(?:%2F|/)([a-zA-Z0-9]{20,24})""",
            RegexOption.IGNORE_CASE
        )
        val discoveredIds = discoverSpotifyIdsFromWebSearch(
            sitePath = "open.spotify.com/playlist",
            query = clean,
            idPattern = idPattern,
            limit = limit.coerceIn(2, 12)
        )
        if (discoveredIds.isEmpty()) return@withContext emptyList()

        coroutineScope {
            discoveredIds.take(limit).map { pid ->
                async { fetchEmbedPlaylist(pid) }
            }.awaitAll().filterNotNull()
        }
    }
}
