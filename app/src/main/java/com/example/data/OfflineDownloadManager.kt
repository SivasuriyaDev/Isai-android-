package com.example.data

import android.content.Context
import com.example.data.local.IsaiDao
import com.example.data.local.OfflineTrackEntity
import com.example.model.Playlist
import com.example.model.PlaylistDownloadProgress
import com.example.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class OfflineDownloadManager(
    private val context: Context,
    private val dao: IsaiDao,
    private val jioSaavnService: JioSaavnService,
    private val gaanaService: GaanaService
) {
    private val offlineDir: File by lazy {
        File(context.filesDir, "offline_audio").apply { mkdirs() }
    }

    val offlineTracksMap: Flow<Map<String, OfflineTrackEntity>> = dao.observeOfflineTracks().map { list ->
        list.associateBy { it.trackKey }
    }

    val offlineTracksList: Flow<List<OfflineTrackEntity>> = dao.observeOfflineTracks()

    private val _activeSongDownloads = MutableStateFlow<Set<String>>(emptySet())
    val activeSongDownloads: StateFlow<Set<String>> = _activeSongDownloads.asStateFlow()

    private val _playlistProgress = MutableStateFlow<PlaylistDownloadProgress?>(null)
    val playlistProgress: StateFlow<PlaylistDownloadProgress?> = _playlistProgress.asStateFlow()

    fun buildTrackKey(song: Song): String {
        val titleKey = TamilMatching.cleanBaseTrackTitle(song.title)
            .let { TamilMatching.transliterateTamilToLatin(it) }
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        val artistKey = TamilMatching.transliterateTamilToLatin(
            song.artist.split(Regex(",|&|\\|", RegexOption.IGNORE_CASE)).firstOrNull() ?: song.composer
        )
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        if (titleKey.isBlank()) {
            return (song.spotifyTrackId ?: song.id).lowercase(Locale.US)
                .replace(Regex("[^a-z0-9_-]+"), "_").take(96)
        }
        return "${titleKey}__${artistKey}".take(96).ifBlank { song.id }
    }

    suspend fun getOfflinePlayableUri(song: Song): String? {
        val key = buildTrackKey(song)
        val record = dao.getOfflineTrack(key) ?: return null
        val file = File(record.localFilePath)
        return if (file.exists() && file.length() > 4096L) {
            file.toURI().toString()
        } else {
            dao.deleteOfflineTrack(key)
            null
        }
    }

    suspend fun downloadSong(song: Song, playlistId: String? = null): Boolean = withContext(Dispatchers.IO) {
        val key = buildTrackKey(song)
        val existing = dao.getOfflineTrack(key)
        if (existing != null && File(existing.localFilePath).let { it.exists() && it.length() > 4096L }) {
            if (existing.playlistId == null && playlistId != null) {
                dao.upsertOfflineTrack(existing.copy(playlistId = playlistId))
            }
            return@withContext true
        }

        _activeSongDownloads.value = _activeSongDownloads.value + song.id
        try {
            var targetUrl = song.streamUrl
            var audioFormat = song.bitrateLabel ?: "320 kbps AAC"
            var resolvedArt = song.imageUrl
            var resolvedDur = song.durationSec

            if (targetUrl.isBlank() ||
                targetUrl.startsWith("content://") ||
                targetUrl.startsWith("file://") ||
                song.isPreview ||
                TamilMatching.isPreviewAudioUrl(targetUrl)
            ) {
                if (targetUrl.startsWith("file://")) return@withContext true
                val resolved = jioSaavnService.resolveSongAudio(
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    targetLanguage = song.language
                )
                if (resolved.found && resolved.streamUrl.isNotBlank() && !resolved.isPreview && !TamilMatching.isPreviewAudioUrl(resolved.streamUrl)) {
                    targetUrl = resolved.streamUrl
                    audioFormat = resolved.audioFormat
                    if (!resolved.artwork.isNullOrBlank()) resolvedArt = TamilMatching.preferTrackArtwork(song.imageUrl, resolved.artwork)
                    if (resolved.durationSec != null && resolved.durationSec > 0) resolvedDur = resolved.durationSec
                } else {
                    val gaanaResolved = gaanaService.resolveSongAudio(
                        title = song.title,
                        artist = song.artist,
                        album = song.album,
                        targetLanguage = song.language
                    )
                    if (gaanaResolved.found && gaanaResolved.streamUrl.isNotBlank() && !gaanaResolved.streamUrl.contains(".m3u8", ignoreCase = true)) {
                        targetUrl = gaanaResolved.streamUrl
                        audioFormat = gaanaResolved.audioFormat
                        if (!gaanaResolved.artwork.isNullOrBlank()) resolvedArt = TamilMatching.preferTrackArtwork(song.imageUrl, gaanaResolved.artwork)
                        if (gaanaResolved.durationSec != null && gaanaResolved.durationSec > 0) resolvedDur = gaanaResolved.durationSec
                    } else {
                        return@withContext false
                    }
                }
            }
            if (targetUrl.contains(".m3u8", ignoreCase = true)) {
                return@withContext false
            }

            val targetFile = File(offlineDir, "$key.m4a")
            val tempFile = File(offlineDir, "$key.tmp")

            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "IsaiAndroid/2.0")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext false
            }
            val contentType = conn.contentType.orEmpty().lowercase(Locale.US)
            if (contentType.contains("text/html")) {
                conn.disconnect()
                return@withContext false
            }

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            conn.disconnect()

            if (!tempFile.exists() || tempFile.length() < 8192L) {
                tempFile.delete()
                return@withContext false
            }

            if (targetFile.exists()) targetFile.delete()
            tempFile.renameTo(targetFile)

            dao.upsertOfflineTrack(
                OfflineTrackEntity(
                    trackKey = key,
                    songId = song.id,
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    composer = song.composer,
                    year = song.year,
                    durationSec = resolvedDur,
                    moodId = song.mood.id,
                    imageUrl = resolvedArt,
                    localFilePath = targetFile.absolutePath,
                    sizeBytes = targetFile.length(),
                    audioFormat = audioFormat,
                    playlistId = playlistId,
                    downloadedAt = System.currentTimeMillis()
                )
            )
            true
        } catch (_: Throwable) {
            false
        } finally {
            _activeSongDownloads.value = _activeSongDownloads.value - song.id
        }
    }

    suspend fun downloadPlaylist(playlist: Playlist): Int {
        val songs = playlist.songs.take(50)
        if (songs.isEmpty()) return 0
        var downloaded = 0
        songs.forEachIndexed { idx, song ->
            _playlistProgress.value = PlaylistDownloadProgress(
                playlistId = playlist.id,
                playlistName = playlist.name,
                completed = idx,
                total = songs.size,
                currentTitle = song.title
            )
            if (downloadSong(song, playlist.id)) {
                downloaded++
            }
        }
        _playlistProgress.value = null
        return downloaded
    }

    suspend fun deleteOfflineSong(song: Song) = withContext(Dispatchers.IO) {
        val key = buildTrackKey(song)
        dao.getOfflineTrack(key)?.let { File(it.localFilePath).delete() }
        dao.deleteOfflineTrack(key)
    }

    suspend fun deleteOfflinePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        val all = dao.getOfflineTracksByPlaylist(playlistId)
        all.forEach { File(it.localFilePath).delete() }
        dao.deleteOfflineByPlaylist(playlistId)
    }

    suspend fun clearAllDownloads() = withContext(Dispatchers.IO) {
        offlineDir.listFiles()?.forEach { it.delete() }
        dao.deleteAllOfflineTracks()
    }
}
