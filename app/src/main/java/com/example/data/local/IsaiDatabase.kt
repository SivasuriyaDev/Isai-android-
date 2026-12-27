package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface IsaiDao {
    // Custom Playlists
    @Query("SELECT * FROM custom_playlists ORDER BY createdAt DESC")
    fun observeCustomPlaylists(): Flow<List<CustomPlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(entity: CustomPlaylistEntity)

    @Query("DELETE FROM custom_playlists WHERE id = :id")
    suspend fun deletePlaylistById(id: String)

    // Liked Songs
    @Query("SELECT * FROM liked_songs ORDER BY likedAt DESC")
    fun observeLikedSongs(): Flow<List<LikedSongEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLikedSong(entity: LikedSongEntity)

    @Query("DELETE FROM liked_songs WHERE id = :id")
    suspend fun deleteLikedSong(id: String)

    // Recent Songs
    @Query("SELECT * FROM recent_songs ORDER BY playedAt DESC LIMIT 40")
    fun observeRecentSongs(): Flow<List<RecentSongEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentSong(entity: RecentSongEntity)

    // Cached Streams
    @Query("SELECT * FROM cached_streams WHERE matchKey = :key LIMIT 1")
    suspend fun getCachedStream(key: String): CachedStreamEntity?

    @Query("SELECT * FROM cached_streams")
    suspend fun getAllCachedStreams(): List<CachedStreamEntity>

    @Query("SELECT * FROM cached_streams WHERE artworkUrl IS NOT NULL AND artworkUrl != ''")
    suspend fun getAllCachedStreamsWithArtwork(): List<CachedStreamEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedStream(entity: CachedStreamEntity)

    @Query("DELETE FROM cached_streams WHERE matchKey = :key")
    suspend fun deleteCachedStream(key: String)

    // Cached Directory / Spotify Playlists
    @Query("SELECT * FROM cached_playlists WHERE id = :id LIMIT 1")
    suspend fun getCachedPlaylist(id: String): CachedPlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedPlaylist(entity: CachedPlaylistEntity)

    @Query("DELETE FROM cached_playlists WHERE id = :id")
    suspend fun deleteCachedPlaylist(id: String)

    // Offline Tracks
    @Query("SELECT * FROM offline_tracks ORDER BY downloadedAt DESC")
    fun observeOfflineTracks(): Flow<List<OfflineTrackEntity>>

    @Query("SELECT * FROM offline_tracks WHERE trackKey = :trackKey LIMIT 1")
    suspend fun getOfflineTrack(trackKey: String): OfflineTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOfflineTrack(entity: OfflineTrackEntity)

    @Query("DELETE FROM offline_tracks WHERE trackKey = :trackKey")
    suspend fun deleteOfflineTrack(trackKey: String)

    @Query("SELECT * FROM offline_tracks WHERE playlistId = :playlistId")
    suspend fun getOfflineTracksByPlaylist(playlistId: String): List<OfflineTrackEntity>

    @Query("DELETE FROM offline_tracks WHERE playlistId = :playlistId")
    suspend fun deleteOfflineByPlaylist(playlistId: String)

    @Query("DELETE FROM offline_tracks")
    suspend fun deleteAllOfflineTracks()
}

@Database(
    entities = [
        CustomPlaylistEntity::class,
        LikedSongEntity::class,
        RecentSongEntity::class,
        CachedStreamEntity::class,
        CachedPlaylistEntity::class,
        OfflineTrackEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class IsaiDatabase : RoomDatabase() {
    abstract fun isaiDao(): IsaiDao
}
