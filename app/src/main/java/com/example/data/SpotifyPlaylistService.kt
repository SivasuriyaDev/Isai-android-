package com.example.data

import com.example.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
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
            lower.contains("malayalam") || lower.contains("mollywood") || lower.contains("kerala") -> "malayalam"
            lower.contains("telugu") || lower.contains("tollywood") -> "telugu"
            lower.contains("kannada") || lower.contains("sandalwood") -> "kannada"
            lower.contains("tamil") || lower.contains("kollywood") || lower.contains("anirudh") ||
                lower.contains("yuvan") || lower.contains("ilaiyaraaja") -> "tamil"
            lower.contains("hindi") || lower.contains("bollywood") || lower.contains("arijit") -> "hindi"
            lower.contains("english") || lower.contains("today's top") || lower.contains("viral hits") -> "english"
            else -> "all"
        }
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
                        sourceLabel = "Full Track Ready"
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
}
