package com.example.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.CachedStreamEntity
import com.example.data.local.CustomPlaylistEntity
import com.example.data.local.IsaiDao
import com.example.data.local.LikedSongEntity
import com.example.data.local.RecentSongEntity
import com.example.model.ArtistAlbumSummary
import com.example.model.ArtistProfile
import com.example.model.AutoPlaylistRule
import com.example.model.Playlist
import com.example.model.Song
import com.example.model.SpotifyDirectoryItem
import com.example.model.TamilMood
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MusicRepository(
    private val context: Context,
    private val dao: IsaiDao,
    val jioSaavnService: JioSaavnService,
    val spotifyService: SpotifyPlaylistService,
    val offlineManager: OfflineDownloadManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _songPool = MutableStateFlow(TamilCatalogData.FALLBACK_TAMIL_TRACKS)
    private val _autoPlaylists = MutableStateFlow(
        TamilCatalogData.buildDailyPlaylistsBundle(TamilCatalogData.FALLBACK_TAMIL_TRACKS)
    )
    val autoPlaylists: StateFlow<List<Playlist>> = _autoPlaylists.asStateFlow()

    private val _featuredSongs = MutableStateFlow(TamilCatalogData.FALLBACK_TAMIL_TRACKS.take(24))
    val featuredSongs: StateFlow<List<Song>> = _featuredSongs.asStateFlow()

    private val _isRefreshingFeed = MutableStateFlow(false)
    val isRefreshingFeed: StateFlow<Boolean> = _isRefreshingFeed.asStateFlow()

    val customPlaylists: Flow<List<Playlist>> = dao.observeCustomPlaylists().map { list ->
        list.map { it.toPlaylist() }
    }

    val likedSongs: Flow<List<Song>> = dao.observeLikedSongs().map { list ->
        list.mapNotNull { it.toSong() }
    }

    val recentSongs: Flow<List<Song>> = dao.observeRecentSongs().map { list ->
        list.mapNotNull { it.toSong() }
    }

    val directoryItems: List<SpotifyDirectoryItem> = TamilCatalogData.SPOTIFY_TAMIL_DIRECTORY

    private val directoryCache = HashMap<String, Playlist>()

    init {
        scope.launch {
            refreshDailyPlaylists(force = false)
        }
    }

    suspend fun refreshDailyPlaylists(force: Boolean = true) {
        if (_isRefreshingFeed.value && !force) return
        _isRefreshingFeed.value = true
        try {
            val seedDirIds = listOf(
                "sp-hot-hits-tamil",
                "sp-latest-tamil",
                "sp-trending-now-tamil",
                "sp-this-is-anirudh",
                "sp-this-is-rahman",
                "sp-tamil-romance",
                "sp-this-is-yuvan"
            )
            val fetchedSongs = coroutineScope {
                seedDirIds.map { dirId ->
                    async {
                        val item = directoryItems.firstOrNull { it.id == dirId } ?: return@async emptyList()
                        val extracted = spotifyService.fetchEmbedPlaylist(
                            spotifyPlaylistId = item.spotifyPlaylistId,
                            fallbackAlbumName = item.name,
                            fallbackCoverUrl = item.coverUrl
                        )
                        extracted?.tracks?.take(30) ?: emptyList()
                    }
                }.awaitAll().flatten()
            }

            // Enrich top featured fallback tracks with JioSaavn artwork so Home looks vivid & crisp!
            val jioHot = runCatching { jioSaavnService.searchTamilSongs("latest tamil hits 2025", 16) }.getOrDefault(emptyList())

            val combined = TamilMatching.deduplicateSongs(
                jioHot + fetchedSongs + TamilCatalogData.FALLBACK_TAMIL_TRACKS
            )
            if (combined.isNotEmpty()) {
                _songPool.value = combined
                val built = TamilCatalogData.buildDailyPlaylistsBundle(combined)
                _autoPlaylists.value = built
                _featuredSongs.value = TamilMatching.deduplicateSongs(
                    jioHot + built.first().songs + TamilCatalogData.FALLBACK_TAMIL_TRACKS
                ).take(28)
            }
        } catch (_: Throwable) {
            // Keep rich fallback bundle on offline launch
        } finally {
            _isRefreshingFeed.value = false
        }
    }

    suspend fun searchTamilSongs(query: String, limit: Int = 28): List<Song> {
        val clean = query.trim()
        if (clean.isEmpty()) return _featuredSongs.value.take(limit)

        val qLower = clean.lowercase(Locale.US)
        val localMatches = _songPool.value.filter { song ->
            "${song.title} ${song.artist} ${song.album} ${song.composer} ${song.mood.label}"
                .lowercase(Locale.US).contains(qLower)
        }

        val liveMatches = runCatching { jioSaavnService.searchTamilSongs(clean, limit) }
            .getOrDefault(emptyList())

        val combined = TamilMatching.deduplicateSongs(liveMatches + localMatches)
        if (combined.isNotEmpty()) return combined.take(limit)

        val tokens = qLower.split(Regex("\\s+")).filter { it.length >= 3 }
        if (tokens.isNotEmpty()) {
            val fuzzy = _songPool.value.filter { s ->
                val hay = "${s.title} ${s.artist} ${s.album} ${s.composer}".lowercase(Locale.US)
                tokens.any { hay.contains(it) }
            }
            if (fuzzy.isNotEmpty()) return fuzzy.take(limit)
        }
        return TamilCatalogData.FALLBACK_TAMIL_TRACKS.take(12)
    }

    suspend fun loadDirectoryPlaylist(dirId: String): Playlist? {
        directoryCache[dirId]?.let { return it }
        val item = directoryItems.firstOrNull { it.id == dirId } ?: return null

        val extracted = spotifyService.fetchEmbedPlaylist(
            spotifyPlaylistId = item.spotifyPlaylistId,
            fallbackAlbumName = item.name,
            fallbackCoverUrl = item.coverUrl
        )

        val songs = when {
            extracted != null && extracted.tracks.isNotEmpty() -> extracted.tracks
            else -> {
                val searched = searchTamilSongs(item.searchQuery, 26)
                searched.ifEmpty { TamilCatalogData.FALLBACK_TAMIL_TRACKS.take(20) }
            }
        }

        val pl = Playlist(
            id = item.id,
            name = extracted?.name ?: item.name,
            description = item.description,
            coverUrl = extracted?.coverUrl ?: item.coverUrl,
            accentColor = item.accentColor,
            isAuto = false,
            isSpotifyMatched = true,
            spotifyPlaylistId = item.spotifyPlaylistId,
            spotifyUrl = "https://open.spotify.com/playlist/${item.spotifyPlaylistId}",
            sourceNote = "${songs.size} tracks · Spotify Tamil Catalog",
            songs = songs
        )
        directoryCache[dirId] = pl
        return pl
    }

    suspend fun importSpotifyUrl(input: String): Playlist? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val playlistId = spotifyService.parseSpotifyPlaylistId(trimmed)
        if (playlistId != null) {
            val extracted = spotifyService.fetchEmbedPlaylist(playlistId)
            if (extracted != null && extracted.tracks.isNotEmpty()) {
                val playlist = Playlist(
                    id = "sp-imp-$playlistId-${System.currentTimeMillis()}",
                    name = extracted.name,
                    description = "${extracted.tracks.size} tracks synced from Spotify",
                    coverUrl = extracted.coverUrl ?: extracted.tracks.firstOrNull()?.imageUrl,
                    accentColor = 0xFF1DB954L,
                    isSpotifyMatched = true,
                    spotifyPlaylistId = playlistId,
                    spotifyUrl = "https://open.spotify.com/playlist/$playlistId",
                    sourceNote = "Imported from Spotify",
                    songs = extracted.tracks
                )
                dao.upsertPlaylist(CustomPlaylistEntity.fromPlaylist(playlist))
                return playlist
            }
        }

        // Fallback query search mix
        val matchedDir = directoryItems.firstOrNull {
            it.name.contains(trimmed, ignoreCase = true) || trimmed.contains(it.name, ignoreCase = true)
        }
        if (matchedDir != null) {
            return loadDirectoryPlaylist(matchedDir.id)
        }

        val songs = searchTamilSongs(trimmed, 25)
        val playlist = Playlist(
            id = "sp-mix-${System.currentTimeMillis()}",
            name = "$trimmed · Tamil Mix",
            description = "Curated Tamil playlist matching \"$trimmed\".",
            coverUrl = songs.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl ?: TamilCatalogData.COVER_TRENDING,
            accentColor = 0xFF1DB954L,
            isSpotifyMatched = true,
            songs = songs
        )
        dao.upsertPlaylist(CustomPlaylistEntity.fromPlaylist(playlist))
        return playlist
    }

    suspend fun getArtistProfile(artistName: String): ArtistProfile {
        val cleanName = artistName.trim().ifBlank { "Anirudh Ravichander" }
        val spotlight = TamilCatalogData.COMPOSER_SPOTLIGHTS.firstOrNull {
            it.name.contains(cleanName, ignoreCase = true) || cleanName.contains(it.name.substringBefore(" "), ignoreCase = true)
        }
        val tracks = searchTamilSongs(cleanName, 30)
        val albumMap = LinkedHashMap<String, ArtistAlbumSummary>()
        for (t in tracks) {
            val key = t.album.lowercase(Locale.US)
            val prev = albumMap[key]
            if (prev == null) {
                albumMap[key] = ArtistAlbumSummary(t.album, t.year, t.imageUrl, 1)
            } else {
                albumMap[key] = prev.copy(
                    trackCount = prev.trackCount + 1,
                    imageUrl = TamilMatching.preferTrackArtwork(prev.imageUrl, t.imageUrl)
                )
            }
        }
        val cover = spotlight?.coverUrl
            ?: tracks.firstOrNull { !TamilMatching.isGenericArtwork(it.imageUrl) }?.imageUrl
            ?: TamilCatalogData.COVER_TRENDING
        return ArtistProfile(
            name = spotlight?.name ?: cleanName,
            coverUrl = cover,
            tracks = tracks,
            albums = albumMap.values.take(10)
        )
    }

    suspend fun resolvePlayableSong(song: Song, forceRefresh: Boolean = false): Song {
        // 1. Check local/offline download
        val offlineUri = offlineManager.getOfflinePlayableUri(song)
        if (!offlineUri.isNullOrBlank()) {
            return song.copy(
                streamUrl = offlineUri,
                sourceType = "offline-download",
                sourceLabel = "Offline High Quality"
            )
        }

        // 2. Keep already valid local SAF or file URI or cached valid HTTPS stream if not forceRefresh
        if (!forceRefresh && (song.streamUrl.startsWith("content://") || song.streamUrl.startsWith("file://"))) {
            return song
        }
        if (!forceRefresh && song.streamUrl.startsWith("https://") && !song.isPreview) {
            return song
        }

        val matchKey = offlineManager.buildTrackKey(song)
        if (!forceRefresh) {
            val cached = dao.getCachedStream(matchKey)
            // Cache streams for up to 12 hours
            if (cached != null && (System.currentTimeMillis() - cached.cachedAt) < 12 * 3600_000L) {
                return song.copy(
                    streamUrl = cached.streamUrl,
                    bitrateLabel = cached.audioFormat,
                    imageUrl = TamilMatching.preferTrackArtwork(song.imageUrl, cached.artworkUrl),
                    durationSec = cached.durationSec ?: song.durationSec,
                    sourceType = "jiosaavn-aac",
                    sourceLabel = "High Quality Audio"
                )
            }
        }

        // 3. Resolve live via JioSaavn DES-ECB 320kbps engine
        val resolved = jioSaavnService.resolveSongAudio(
            title = song.title,
            artist = song.artist,
            album = song.album,
            forceRefresh = forceRefresh
        )

        if (resolved.found && resolved.streamUrl.isNotBlank()) {
            val bestArt = TamilMatching.preferTrackArtwork(song.imageUrl, resolved.artwork)
            dao.upsertCachedStream(
                CachedStreamEntity(
                    matchKey = matchKey,
                    streamUrl = resolved.streamUrl,
                    audioFormat = resolved.audioFormat,
                    artworkUrl = bestArt,
                    durationSec = resolved.durationSec,
                    cachedAt = System.currentTimeMillis()
                )
            )
            return song.copy(
                streamUrl = resolved.streamUrl,
                bitrateLabel = resolved.audioFormat,
                imageUrl = bestArt,
                durationSec = resolved.durationSec ?: song.durationSec,
                sourceType = "jiosaavn-aac",
                sourceLabel = "High Quality Audio"
            )
        }

        return song
    }

    suspend fun toggleLike(song: Song, currentlyLiked: Boolean) {
        if (currentlyLiked) {
            dao.deleteLikedSong(song.id)
        } else {
            dao.insertLikedSong(LikedSongEntity.fromSong(song))
        }
    }

    suspend fun recordRecentSong(song: Song) {
        dao.upsertRecentSong(RecentSongEntity.fromSong(song))
    }

    suspend fun createCustomPlaylist(name: String, description: String = "", initialSongs: List<Song> = emptyList()): Playlist {
        val pl = Playlist(
            id = "custom-${System.currentTimeMillis()}",
            name = name.trim().ifBlank { "My Tamil Mix" },
            description = description.trim().ifBlank { "Custom Tamil playlist created in IsaiStream." },
            coverUrl = initialSongs.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl ?: TamilCatalogData.COVER_TRENDING,
            accentColor = 0xFF1DB954L,
            isAuto = false,
            songs = TamilMatching.deduplicateSongs(initialSongs)
        )
        dao.upsertPlaylist(CustomPlaylistEntity.fromPlaylist(pl))
        return pl
    }

    suspend fun generateAndSaveAutoPlaylist(
        name: String,
        mood: TamilMood,
        composer: String,
        era: String,
        query: String
    ): Playlist {
        val searchTerms = listOf(query, composer).filter { it.isNotBlank() }.joinToString(" ").trim()
        val liveResults = if (searchTerms.isNotBlank()) searchTamilSongs(searchTerms, 32) else emptyList()
        val combined = TamilMatching.deduplicateSongs(liveResults + _songPool.value)
        val built = TamilMatching.buildAutoPlaylist(
            id = "auto-custom-${System.currentTimeMillis()}",
            name = name.ifBlank { "${composer.ifBlank { mood.label }} Tamil Mix" },
            description = "Smart Tamil mix (${composer.ifBlank { "All Composers" }}, ${mood.label}).",
            accentColor = 0xFF1DB954L,
            rule = AutoPlaylistRule(
                mood = mood.id,
                composer = composer.ifBlank { null },
                era = era,
                query = query.ifBlank { null },
                limit = 28
            ),
            pool = combined
        )
        dao.upsertPlaylist(CustomPlaylistEntity.fromPlaylist(built))
        return built
    }

    suspend fun addSongToPlaylist(playlist: Playlist, song: Song) {
        val merged = TamilMatching.deduplicateSongs(playlist.songs + song)
        val updated = playlist.copy(
            songs = merged,
            coverUrl = playlist.coverUrl ?: song.imageUrl.ifBlank { null }
        )
        dao.upsertPlaylist(CustomPlaylistEntity.fromPlaylist(updated))
    }

    suspend fun deleteCustomPlaylist(playlistId: String) {
        dao.deletePlaylistById(playlistId)
    }

    suspend fun importLocalAudioUris(uris: List<Uri>): Playlist? = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext null
        val imported = ArrayList<Song>()
        val cr = context.contentResolver

        for (uri in uris) {
            runCatching {
                cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            var displayName = "Local Tamil Track"
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = cursor.getString(idx) ?: displayName
                }
            }
            val retriever = MediaMetadataRetriever()
            var title = displayName.substringBeforeLast('.')
            var artist = "Local Audio"
            var album = "Device Music"
            var durationSec = 210
            runCatching {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let { title = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let { artist = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }?.let { album = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let {
                    if (it > 1000L) durationSec = (it / 1000L).toInt()
                }
            }
            runCatching { retriever.release() }

            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
            val quality = if (ext == "flac" || ext == "wav") "Lossless Local" else "Local ${ext.uppercase(Locale.US).ifBlank { "MP3" }}"

            imported.add(
                Song(
                    id = "local_${uri.toString().hashCode()}",
                    title = title,
                    artist = artist,
                    album = album,
                    composer = artist.substringBefore(",").trim(),
                    year = "2025",
                    durationSec = durationSec,
                    language = "tamil",
                    mood = TamilMatching.classifyTamilMood(title, album, artist),
                    imageUrl = TamilCatalogData.COVER_TRENDING,
                    streamUrl = uri.toString(),
                    sourceType = "local-file",
                    sourceLabel = quality,
                    bitrateLabel = quality
                )
            )
        }

        if (imported.isEmpty()) return@withContext null
        createCustomPlaylist(
            name = "Imported Device Audio (${imported.size})",
            description = "Local MP3 / FLAC / M4A files routed through C++ DSP Studio.",
            initialSongs = imported
        )
    }
}
