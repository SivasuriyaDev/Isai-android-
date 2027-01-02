package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class TamilMood(val id: String, val label: String) {
    ALL("all", "All Moods"),
    MELODY("melody", "Melody"),
    KUTHU("kuthu", "Kuthu"),
    MASS("mass", "Mass & BGM"),
    ROMANTIC("romantic", "Romantic"),
    RETRO("retro", "Retro Classics"),
    DEVOTIONAL("devotional", "Devotional")
}

@Serializable
enum class EraFilter(val id: String, val label: String) {
    ALL("all", "All Eras"),
    LATEST("latest", "Latest (2021+)"),
    ERA_2010S("2010s", "2010s"),
    ERA_2000S("2000s", "2000s"),
    ERA_90S("90s", "80s & 90s")
}

enum class RepeatMode {
    OFF, ALL, ONE
}

@Serializable
data class AutoPlaylistRule(
    val mood: String = "all",
    val composer: String? = null,
    val era: String = "all",
    val query: String? = null,
    val limit: Int = 25
)

@Serializable
data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val composer: String = artist.substringBefore(",").trim(),
    val year: String = "2024",
    val durationSec: Int = 210,
    val language: String = "tamil",
    val mood: TamilMood = TamilMood.MELODY,
    val imageUrl: String = "",
    val streamUrl: String = "",
    val previewUrl: String = "",
    val spotifyTrackId: String? = null,
    val spotifyUrl: String? = null,
    val youtubeTrackId: String? = null,
    val youtubeUrl: String? = null,
    val sourceType: String = "spotify-catalog",
    val sourceLabel: String = "Full Track Ready",
    val bitrateLabel: String? = null,
    val isPreview: Boolean = false
)

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val description: String = "",
    val coverUrl: String? = null,
    val accentColor: Long = 0xFF1DB954L,
    val isAuto: Boolean = false,
    val isDailyMix: Boolean = false,
    val isSpotifyMatched: Boolean = false,
    val isYouTubeMusic: Boolean = false,
    val dailyDateKey: String? = null,
    val badgeLabel: String? = null,
    val spotifyPlaylistId: String? = null,
    val spotifyUrl: String? = null,
    val youtubePlaylistId: String? = null,
    val youtubeUrl: String? = null,
    val sourceNote: String? = null,
    val autoRule: AutoPlaylistRule? = null,
    val songs: List<Song> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val language: String? = null,
    val category: String? = null
)

data class SpotifyDirectoryItem(
    val id: String,
    val name: String,
    val description: String,
    val category: String,
    val accentColor: Long,
    val coverUrl: String,
    val spotifyPlaylistId: String,
    val searchQuery: String,
    val estimatedTracks: Int,
    val official: Boolean,
    val language: String = "Tamil"
)

data class YouTubeMusicDirectoryItem(
    val id: String,
    val name: String,
    val description: String,
    val category: String,
    val accentColor: Long,
    val coverUrl: String,
    val youtubePlaylistId: String = "",
    val searchQuery: String,
    val estimatedTracks: Int,
    val language: String = "Tamil",
    val regionCode: String = "IN",
    val isChart: Boolean = false
)

data class ComposerSpotlight(
    val name: String,
    val subtitle: String,
    val coverUrl: String,
    val fallbackDrawableResName: String,
    val accentColor: Long,
    val query: String
)

data class PlayingPlaylistContext(
    val id: String,
    val name: String
)

data class ArtistProfile(
    val name: String,
    val coverUrl: String,
    val tracks: List<Song>,
    val albums: List<ArtistAlbumSummary>
)

data class ArtistAlbumSummary(
    val name: String,
    val year: String,
    val imageUrl: String,
    val trackCount: Int
)

data class PlaylistDownloadProgress(
    val playlistId: String,
    val playlistName: String,
    val completed: Int,
    val total: Int,
    val currentTitle: String
)
