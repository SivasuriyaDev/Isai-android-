package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.Playlist
import com.example.model.Song
import com.example.model.TamilMood
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val roomJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Entity(tableName = "custom_playlists")
data class CustomPlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val coverUrl: String?,
    val accentColor: Long,
    val isAuto: Boolean,
    val isSpotifyMatched: Boolean,
    val spotifyPlaylistId: String?,
    val songsJson: String,
    val createdAt: Long
) {
    fun toPlaylist(): Playlist {
        val songs = runCatching { roomJson.decodeFromString<List<Song>>(songsJson) }.getOrDefault(emptyList())
        return Playlist(
            id = id,
            name = name,
            description = description,
            coverUrl = coverUrl,
            accentColor = accentColor,
            isAuto = isAuto,
            isSpotifyMatched = isSpotifyMatched,
            spotifyPlaylistId = spotifyPlaylistId,
            songs = songs,
            createdAt = createdAt
        )
    }

    companion object {
        fun fromPlaylist(p: Playlist) = CustomPlaylistEntity(
            id = p.id,
            name = p.name,
            description = p.description,
            coverUrl = p.coverUrl,
            accentColor = p.accentColor,
            isAuto = p.isAuto,
            isSpotifyMatched = p.isSpotifyMatched,
            spotifyPlaylistId = p.spotifyPlaylistId,
            songsJson = roomJson.encodeToString(p.songs),
            createdAt = p.createdAt
        )
    }
}

@Entity(tableName = "liked_songs")
data class LikedSongEntity(
    @PrimaryKey val id: String,
    val songJson: String,
    val likedAt: Long
) {
    fun toSong(): Song? = runCatching { roomJson.decodeFromString<Song>(songJson) }.getOrNull()

    companion object {
        fun fromSong(s: Song) = LikedSongEntity(
            id = s.id,
            songJson = roomJson.encodeToString(s),
            likedAt = System.currentTimeMillis()
        )
    }
}

@Entity(tableName = "recent_songs")
data class RecentSongEntity(
    @PrimaryKey val id: String,
    val songJson: String,
    val playedAt: Long
) {
    fun toSong(): Song? = runCatching { roomJson.decodeFromString<Song>(songJson) }.getOrNull()

    companion object {
        fun fromSong(s: Song) = RecentSongEntity(
            id = s.id,
            songJson = roomJson.encodeToString(s),
            playedAt = System.currentTimeMillis()
        )
    }
}

@Entity(tableName = "cached_streams")
data class CachedStreamEntity(
    @PrimaryKey val matchKey: String,
    val streamUrl: String,
    val audioFormat: String,
    val artworkUrl: String?,
    val durationSec: Int?,
    val cachedAt: Long,
    val sourceType: String = "jiosaavn-aac",
    val sourceLabel: String = "JioSaavn · Full Audio",
    val sourceId: String? = null,
    val matchedAlbum: String? = null,
    val matchedYear: String? = null
)

@Entity(tableName = "cached_playlists")
data class CachedPlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val coverUrl: String?,
    val accentColor: Long,
    val spotifyPlaylistId: String?,
    val spotifyUrl: String?,
    val sourceNote: String?,
    val songsJson: String,
    val cachedAt: Long
) {
    fun toPlaylist(): Playlist {
        val songs = runCatching { roomJson.decodeFromString<List<Song>>(songsJson) }.getOrDefault(emptyList())
        return Playlist(
            id = id,
            name = name,
            description = description,
            coverUrl = coverUrl,
            accentColor = accentColor,
            isAuto = false,
            isSpotifyMatched = true,
            spotifyPlaylistId = spotifyPlaylistId,
            spotifyUrl = spotifyUrl,
            sourceNote = sourceNote,
            songs = songs,
            createdAt = cachedAt
        )
    }

    companion object {
        fun fromPlaylist(p: Playlist) = CachedPlaylistEntity(
            id = p.id,
            name = p.name,
            description = p.description,
            coverUrl = p.coverUrl,
            accentColor = p.accentColor,
            spotifyPlaylistId = p.spotifyPlaylistId,
            spotifyUrl = p.spotifyUrl,
            sourceNote = p.sourceNote,
            songsJson = roomJson.encodeToString(p.songs),
            cachedAt = System.currentTimeMillis()
        )
    }
}

@Entity(tableName = "offline_tracks")
data class OfflineTrackEntity(
    @PrimaryKey val trackKey: String,
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val composer: String,
    val year: String,
    val durationSec: Int,
    val moodId: String,
    val imageUrl: String,
    val localFilePath: String,
    val sizeBytes: Long,
    val audioFormat: String,
    val playlistId: String?,
    val downloadedAt: Long
) {
    fun toSong(): Song = Song(
        id = songId,
        title = title,
        artist = artist,
        album = album,
        composer = composer,
        year = year,
        durationSec = durationSec,
        language = "tamil",
        mood = TamilMood.entries.firstOrNull { it.id == moodId } ?: TamilMood.MELODY,
        imageUrl = imageUrl,
        streamUrl = "file://$localFilePath",
        sourceType = "offline-download",
        sourceLabel = "Offline · $audioFormat",
        bitrateLabel = audioFormat,
        isPreview = false
    )
}
