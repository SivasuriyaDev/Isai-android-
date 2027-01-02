package com.example.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.CachedPlaylistEntity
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
import com.example.model.YouTubeMusicDirectoryItem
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
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MusicRepository(
    private val context: Context,
    private val dao: IsaiDao,
    val jioSaavnService: JioSaavnService,
    val gaanaService: GaanaService,
    val spotifyService: SpotifyPlaylistService,
    val youTubeMusicService: YouTubeMusicService,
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

    private val _youtubeTopCharts = MutableStateFlow<List<Song>>(emptyList())
    val youtubeTopCharts: StateFlow<List<Song>> = _youtubeTopCharts.asStateFlow()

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

    val directoryItems: List<SpotifyDirectoryItem> = TamilCatalogData.SPOTIFY_DIRECTORY
    val youtubeDirectoryItems: List<YouTubeMusicDirectoryItem> = YouTubeMusicDirectory.ITEMS

    companion object {
        private const val JIOSAAVN_LINK_TTL_MS = 30L * 24 * 3600_000L // 30 days
        private const val GAANA_LINK_TTL_MS = 24L * 3600_000L // 24 hours (auto-refreshes via seokey on error)
        private const val DAILY_FEED_CACHE_ID = "daily-feed-cache"
        private const val DAILY_FEED_TTL_MS = 6L * 3600_000L // 6 hours
    }

    private val _resolvedArtworkMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val resolvedArtworkMap: StateFlow<Map<String, String>> = _resolvedArtworkMap.asStateFlow()

    private val _resolvedReadyKeys = MutableStateFlow<Set<String>>(emptySet())
    val resolvedReadyKeys: StateFlow<Set<String>> = _resolvedReadyKeys.asStateFlow()

    private val resolvedStreamCache = java.util.concurrent.ConcurrentHashMap<String, CachedStreamEntity>()
    private val artworkAttemptedKeys = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    private val directoryCache = java.util.concurrent.ConcurrentHashMap<String, Playlist>()

    init {
        scope.launch {
            runCatching {
                val allCached = dao.getAllCachedStreams()
                if (allCached.isNotEmpty()) {
                    val seededArt = LinkedHashMap<String, String>()
                    val seededReady = HashSet<String>()
                    for (entry in allCached) {
                        if (entry.streamUrl.isNotBlank() && !TamilMatching.isPreviewAudioUrl(entry.streamUrl)) {
                            resolvedStreamCache[entry.matchKey] = entry
                            seededReady.add(entry.matchKey)
                        }
                        val art = entry.artworkUrl?.trim().orEmpty()
                        if (art.isNotBlank() && !TamilMatching.isGenericArtwork(art)) {
                            seededArt[entry.matchKey] = art
                        }
                    }
                    if (seededArt.isNotEmpty()) {
                        _resolvedArtworkMap.value = seededArt
                    }
                    if (seededReady.isNotEmpty()) {
                        _resolvedReadyKeys.value = seededReady
                    }
                }
                val dailyCached = dao.getCachedPlaylist(DAILY_FEED_CACHE_ID)?.toPlaylist()
                if (dailyCached != null && dailyCached.songs.isNotEmpty()) {
                    val enriched = dailyCached.songs.map { applySavedCache(it) }
                    _songPool.value = enriched
                    val built = TamilCatalogData.buildDailyPlaylistsBundle(enriched)
                    _autoPlaylists.value = built
                    _featuredSongs.value = TamilMatching.deduplicateSongs(
                        built.first().songs + TamilCatalogData.FALLBACK_TAMIL_TRACKS
                    ).take(28)
                }
            }
            refreshDailyPlaylists(force = false)
        }
    }

    private fun isCacheEntryFresh(entry: CachedStreamEntity): Boolean {
        val isGaana = entry.sourceType == "gaana-hls" ||
            entry.streamUrl.contains(".m3u8", ignoreCase = true) ||
            entry.audioFormat.contains("HLS", ignoreCase = true)
        val maxAge = if (isGaana) GAANA_LINK_TTL_MS else JIOSAAVN_LINK_TTL_MS
        return (System.currentTimeMillis() - entry.cachedAt) < maxAge
    }

    private fun publishResolvedArtwork(matchKey: String, artworkUrl: String?, playlistCoverUrl: String? = null) {
        val art = artworkUrl?.trim().orEmpty()
        if (art.isBlank() || TamilMatching.isGenericArtwork(art)) return
        if (!playlistCoverUrl.isNullOrBlank() && art == playlistCoverUrl.trim()) return
        val current = _resolvedArtworkMap.value
        if (current[matchKey] == art) return
        _resolvedArtworkMap.value = current + (matchKey to art)
    }

    private fun cacheStreamEntry(entry: CachedStreamEntity, playlistCoverUrl: String? = null) {
        resolvedStreamCache[entry.matchKey] = entry
        if (entry.streamUrl.isNotBlank() && !TamilMatching.isPreviewAudioUrl(entry.streamUrl)) {
            val cur = _resolvedReadyKeys.value
            if (entry.matchKey !in cur) {
                _resolvedReadyKeys.value = cur + entry.matchKey
            }
        }
        publishResolvedArtwork(entry.matchKey, entry.artworkUrl, playlistCoverUrl)
    }

    fun applySavedCache(song: Song, playlistCoverUrl: String? = null): Song {
        val key = offlineManager.buildTrackKey(song)
        val cached = resolvedStreamCache[key]
        val cachedArt = _resolvedArtworkMap.value[key] ?: cached?.artworkUrl
        val preferredArt = if (!cachedArt.isNullOrBlank()) {
            TamilMatching.preferTrackArtwork(song.imageUrl, cachedArt, playlistCoverUrl)
        } else song.imageUrl

        if (cached != null && cached.streamUrl.isNotBlank() && !TamilMatching.isPreviewAudioUrl(cached.streamUrl)) {
            val isGaana = cached.sourceType == "gaana-hls" ||
                cached.streamUrl.contains(".m3u8", ignoreCase = true) ||
                cached.audioFormat.contains("HLS", ignoreCase = true)
            return song.copy(
                streamUrl = cached.streamUrl,
                bitrateLabel = cached.audioFormat,
                imageUrl = preferredArt,
                durationSec = cached.durationSec ?: song.durationSec,
                album = if (!cached.matchedAlbum.isNullOrBlank() && jioSaavnService.isGenericPlaylistAlbum(song.album)) cached.matchedAlbum else song.album,
                year = if (!cached.matchedYear.isNullOrBlank() && song.year == "2024") cached.matchedYear else song.year,
                sourceType = if (isGaana) "gaana-hls" else "jiosaavn-aac",
                sourceLabel = cached.sourceLabel.ifBlank { if (isGaana) "Gaana · Full Audio" else "JioSaavn · Full Audio" },
                isPreview = false
            )
        }
        return if (preferredArt != song.imageUrl) song.copy(imageUrl = preferredArt) else song
    }

    fun getInstantCachedSong(song: Song): Song? {
        if (song.streamUrl.startsWith("content://") || song.streamUrl.startsWith("file://")) {
            return song.copy(isPreview = false)
        }
        if (song.streamUrl.startsWith("https://") && !song.isPreview && !TamilMatching.isPreviewAudioUrl(song.streamUrl)) {
            return applySavedCache(song)
        }
        val key = offlineManager.buildTrackKey(song)
        val cached = resolvedStreamCache[key] ?: return null
        if (cached.streamUrl.isBlank() || TamilMatching.isPreviewAudioUrl(cached.streamUrl)) return null
        if (!isCacheEntryFresh(cached)) return null
        return applySavedCache(song)
    }

    fun resolveDisplayArtwork(song: Song, playlistCoverUrl: String? = null): String {
        val key = offlineManager.buildTrackKey(song)
        val cachedArt = _resolvedArtworkMap.value[key] ?: resolvedStreamCache[key]?.artworkUrl
        if (!cachedArt.isNullOrBlank()) {
            return TamilMatching.preferTrackArtwork(song.imageUrl, cachedArt, playlistCoverUrl)
        }
        return song.imageUrl
    }

    suspend fun refreshDailyPlaylists(force: Boolean = true) {
        if (_isRefreshingFeed.value && !force) return
        if (!force) {
            val cachedEntity = runCatching { dao.getCachedPlaylist(DAILY_FEED_CACHE_ID) }.getOrNull()
            if (cachedEntity != null &&
                (System.currentTimeMillis() - cachedEntity.cachedAt) < DAILY_FEED_TTL_MS
            ) {
                val cachedPl = runCatching { cachedEntity.toPlaylist() }.getOrNull()
                if (cachedPl != null && cachedPl.songs.isNotEmpty()) {
                    return
                }
            }
        }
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
                runCatching {
                    val cachePl = Playlist(
                        id = DAILY_FEED_CACHE_ID,
                        name = "Daily Cache",
                        description = "Cached daily Tamil feed",
                        coverUrl = built.firstOrNull()?.coverUrl,
                        accentColor = 0xFF1DB954L,
                        isAuto = true,
                        songs = combined.take(120)
                    )
                    dao.upsertCachedPlaylist(CachedPlaylistEntity.fromPlaylist(cachePl))
                }
            }
        } catch (_: Throwable) {
            // Keep rich fallback bundle on offline launch
        } finally {
            _isRefreshingFeed.value = false
        }
    }

    suspend fun searchTamilSongs(query: String, limit: Int = 28): List<Song> =
        searchSongs(query = query, languageFilter = "tamil", limit = limit)

    suspend fun searchSongs(
        query: String,
        languageFilter: String = "all",
        limit: Int = 36
    ): List<Song> {
        val clean = query.trim()
        val reqLang = languageFilter.trim().lowercase(Locale.US).ifBlank { "all" }
        if (clean.isEmpty()) {
            return if (reqLang == "all" || reqLang == "tamil") _featuredSongs.value.take(limit) else emptyList()
        }

        // Support pasting a Spotify or track URL directly into Search
        if (clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith("spotify:", ignoreCase = true)
        ) {
            val spTrackId = spotifyService.extractSpotifyTrackId(clean)
            if (spTrackId != null) {
                val spSong = runCatching { spotifyService.fetchEmbedTrack(spTrackId) }.getOrNull()
                if (spSong != null) {
                    val related = runCatching {
                        jioSaavnService.searchSongs("${spSong.title} ${spSong.artist}", "all", 15)
                    }.getOrDefault(emptyList())
                    return TamilMatching.deduplicateSongs(listOf(applySavedCache(spSong)) + related).take(limit)
                }
            }
            val directTrack = runCatching { youTubeMusicService.fetchSingleTrackFromUrl(clean) }.getOrNull()
            if (directTrack != null) {
                val related = runCatching {
                    jioSaavnService.searchSongs("${directTrack.title} ${directTrack.artist}", "all", 15)
                }.getOrDefault(emptyList())
                return TamilMatching.deduplicateSongs(listOf(applySavedCache(directTrack)) + related).take(limit)
            }
        }

        val qLower = clean.lowercase(Locale.US)
        val normQuery = TamilMatching.normalizeTransliteratedText(clean)
        val localMatches = _songPool.value.filter { song ->
            val langOk = reqLang == "all" || song.language.equals(reqLang, ignoreCase = true)
            langOk && "${song.title} ${song.artist} ${song.album} ${song.composer} ${song.mood.label}"
                .lowercase(Locale.US).contains(qLower)
        }

        val (spotifyMatches, jioMatches, gaanaMatches, ytSongsMatches) = coroutineScope {
            val spDef = async {
                runCatching { spotifyService.searchPublicSpotifyTracks(clean, 8) }.getOrDefault(emptyList())
            }
            val jioDef = async {
                runCatching { jioSaavnService.searchSongs(clean, reqLang, limit) }.getOrDefault(emptyList())
            }
            val gaanaDef = async {
                runCatching { gaanaService.searchSongs(clean, reqLang, 18) }.getOrDefault(emptyList())
            }
            val ytDef = async {
                runCatching { youTubeMusicService.searchMusicTracks(clean, reqLang, 20) }.getOrDefault(emptyList())
            }
            listOf(spDef.await(), jioDef.await(), gaanaDef.await(), ytDef.await())
        }.let { list ->
            SearchSongBundle(list[0], list[1], list[2], list[3])
        }

        val enrichedSpotify = spotifyMatches
            .filter { reqLang == "all" || it.language == "all" || it.language.equals(reqLang, ignoreCase = true) }
            .map { applySavedCache(it) }
        val enrichedYtSongs = ytSongsMatches.map { applySavedCache(it) }
        var combined = TamilMatching.deduplicateSongs(
            enrichedSpotify + jioMatches + gaanaMatches + enrichedYtSongs + localMatches
        )

        // If user filtered a specific language and got few results, broaden across all languages as universal fallback
        if (combined.size < 4 && reqLang != "all") {
            val broadJio = runCatching { jioSaavnService.searchSongs(clean, "all", limit) }.getOrDefault(emptyList())
            combined = TamilMatching.deduplicateSongs(combined + broadJio)
        }

        if (combined.isNotEmpty()) {
            val ranked = combined.sortedByDescending { song ->
                val titleLower = song.title.lowercase(Locale.US)
                val normTitle = TamilMatching.normalizeTransliteratedText(song.title)
                val hasStream = song.streamUrl.isNotBlank() && !song.isPreview
                var score = 0
                if (titleLower == qLower || (normQuery.isNotBlank() && normTitle == normQuery)) score += 100
                else if (titleLower.startsWith(qLower) || (normQuery.isNotBlank() && normTitle.startsWith(normQuery))) score += 65
                else if (titleLower.contains(qLower) || (normQuery.isNotBlank() && normTitle.contains(normQuery))) score += 40
                if (song.artist.lowercase(Locale.US).contains(qLower)) score += 20
                if (hasStream) score += 12
                if (song.spotifyTrackId != null) score += 6
                score
            }
            return ranked.take(limit)
        }

        val tokens = qLower.split(Regex("\\s+")).filter { it.length >= 3 }
        if (tokens.isNotEmpty()) {
            val fuzzy = _songPool.value.filter { s ->
                val langOk = reqLang == "all" || s.language.equals(reqLang, ignoreCase = true)
                val hay = "${s.title} ${s.artist} ${s.album} ${s.composer}".lowercase(Locale.US)
                langOk && tokens.any { hay.contains(it) }
            }
            if (fuzzy.isNotEmpty()) return fuzzy.take(limit)
        }
        return if (reqLang == "tamil") TamilCatalogData.FALLBACK_TAMIL_TRACKS.take(12) else emptyList()
    }

    private data class SearchSongBundle(
        val spotify: List<Song>,
        val jioSaavn: List<Song>,
        val gaana: List<Song>,
        val ytSongs: List<Song>
    )

    suspend fun searchPlaylists(
        query: String,
        languageFilter: String = "all",
        limit: Int = 18
    ): List<Playlist> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val qLower = clean.lowercase(Locale.US)
        val reqLang = languageFilter.trim().lowercase(Locale.US).ifBlank { "all" }

        // Direct Spotify playlist URL fast-path (original Spotify playlists only)
        if (clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith("spotify:", ignoreCase = true)
        ) {
            val spId = spotifyService.resolvePlaylistIdFromInput(clean)
            if (spId != null) {
                val ext = spotifyService.fetchEmbedPlaylist(spId)
                if (ext != null && ext.tracks.isNotEmpty()) {
                    val cover = ext.coverUrl ?: ext.tracks.firstOrNull()?.imageUrl
                    val enriched = ext.tracks.map { applySavedCache(it, cover) }
                    return listOf(
                        Playlist(
                            id = "sp-live-$spId",
                            name = ext.name,
                            description = "${enriched.size} tracks synced from Spotify",
                            coverUrl = cover,
                            accentColor = 0xFF1DB954L,
                            isSpotifyMatched = true,
                            spotifyPlaylistId = spId,
                            spotifyUrl = "https://open.spotify.com/playlist/$spId",
                            sourceNote = "${enriched.size} tracks · Spotify",
                            songs = enriched
                        )
                    )
                }
            }
            return emptyList()
        }

        val tokens = qLower.split(Regex("\\s+")).filter { it.length >= 2 }
        fun matchesTokens(text: String): Boolean {
            val hay = text.lowercase(Locale.US)
            return hay.contains(qLower) || (tokens.size > 1 && tokens.all { hay.contains(it) })
        }

        val localSpotifyDirMatches = directoryItems.filter { item ->
            val langOk = reqLang == "all" || reqLang == "global" || item.language.equals(reqLang, ignoreCase = true)
            langOk && matchesTokens("${item.name} ${item.description} ${item.searchQuery} ${item.language} ${item.category}")
        }.map { item ->
            Playlist(
                id = item.id,
                name = item.name,
                description = item.description,
                coverUrl = item.coverUrl,
                accentColor = item.accentColor,
                isSpotifyMatched = true,
                spotifyPlaylistId = item.spotifyPlaylistId,
                spotifyUrl = "https://open.spotify.com/playlist/${item.spotifyPlaylistId}",
                sourceNote = "${item.estimatedTracks} tracks · Spotify",
                language = item.language,
                category = item.category
            )
        }

        val liveSpotify = runCatching {
            val spQuery = if (reqLang != "all" && reqLang != "global" && !clean.contains(reqLang, ignoreCase = true)) {
                "$clean $reqLang"
            } else {
                clean
            }
            spotifyService.searchPublicSpotifyPlaylists(spQuery, limit.coerceIn(6, 10))
        }.getOrDefault(emptyList())

        val liveSpotifyMapped = liveSpotify.map { ext ->
            val cover = ext.coverUrl ?: ext.tracks.firstOrNull()?.imageUrl
            val enriched = ext.tracks.map { applySavedCache(it, cover) }
            val detectedLang = spotifyService.detectPlaylistLanguageFromTracks(ext.name, enriched)
                .takeIf { it != "all" }?.replaceFirstChar { it.uppercase(Locale.US) }
            Playlist(
                id = "sp-live-${ext.spotifyId}",
                name = ext.name,
                description = "${enriched.size} tracks · Spotify",
                coverUrl = cover,
                accentColor = 0xFF1DB954L,
                isSpotifyMatched = true,
                spotifyPlaylistId = ext.spotifyId,
                spotifyUrl = "https://open.spotify.com/playlist/${ext.spotifyId}",
                sourceNote = "${enriched.size} tracks · Spotify",
                songs = enriched,
                language = detectedLang
            )
        }

        val allCandidates = liveSpotifyMapped + localSpotifyDirMatches
        val seenKeys = HashSet<String>()
        val deduped = ArrayList<Playlist>(allCandidates.size)
        for (pl in allCandidates) {
            val spKey = pl.spotifyPlaylistId?.takeIf { it.isNotBlank() } ?: pl.id
            if (seenKeys.add(spKey)) {
                deduped.add(pl)
            }
        }

        return deduped.sortedByDescending { pl ->
            val titleLower = pl.name.lowercase(Locale.US)
            var score = 0
            if (titleLower == qLower) score += 100
            else if (titleLower.startsWith(qLower)) score += 70
            else if (titleLower.contains(qLower)) score += 45
            if (pl.songs.isNotEmpty()) score += 15
            if (reqLang != "all" && pl.language?.equals(reqLang, ignoreCase = true) == true) score += 20
            score
        }.take(limit)
    }

    suspend fun loadJioSaavnPlaylistById(
        listId: String,
        fallbackName: String? = null,
        fallbackCoverUrl: String? = null,
        language: String? = null
    ): Playlist? {
        val tracks = jioSaavnService.fetchPlaylistDetails(listId, fallbackName)
        if (tracks.isEmpty()) return null
        val cover = fallbackCoverUrl?.takeIf { it.isNotBlank() }
            ?: tracks.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl
        val enriched = tracks.map { applySavedCache(it, cover) }
        return Playlist(
            id = "js-pl-$listId",
            name = fallbackName?.ifBlank { null } ?: "Curated Playlist",
            description = "${enriched.size} tracks",
            coverUrl = cover,
            accentColor = 0xFF1EE3C3L,
            sourceNote = "${enriched.size} tracks · Isai",
            songs = enriched,
            language = language
        )
    }

    suspend fun loadYouTubeTopCharts(regionCode: String = "IN", forceRefresh: Boolean = false): List<Song> {
        if (!forceRefresh && _youtubeTopCharts.value.isNotEmpty()) {
            return _youtubeTopCharts.value
        }
        val apiCharts = runCatching { youTubeMusicService.fetchMusicCharts(regionCode, 30) }.getOrDefault(emptyList())
        val resolvedCharts = if (apiCharts.isNotEmpty()) {
            apiCharts.map { applySavedCache(it) }
        } else {
            val (tamilHot, indianHot) = coroutineScope {
                val t = async { runCatching { jioSaavnService.searchSongs("latest tamil trending hits 2025", "tamil", 14) }.getOrDefault(emptyList()) }
                val i = async { runCatching { jioSaavnService.searchSongs("trending indian hits 2025", "all", 14) }.getOrDefault(emptyList()) }
                t.await() to i.await()
            }
            TamilMatching.deduplicateSongs(tamilHot + indianHot + _featuredSongs.value.take(12))
                .take(24)
                .map { applySavedCache(it) }
        }
        _youtubeTopCharts.value = resolvedCharts
        return resolvedCharts
    }

    suspend fun searchYouTubeMusicLibrary(
        query: String,
        language: String = "all"
    ): Pair<List<Song>, List<YouTubePlaylistSummary>> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList<Song>() to emptyList()
        val reqLang = language.trim().lowercase(Locale.US).ifBlank { "all" }
        return coroutineScope {
            val tracksDef = async { searchSongs(clean, reqLang, limit = 28) }
            val playlistsDef = async {
                runCatching { youTubeMusicService.searchMusicPlaylists(clean, 14) }.getOrDefault(emptyList())
            }
            tracksDef.await() to playlistsDef.await()
        }
    }

    suspend fun loadYouTubeDirectoryPlaylist(dirId: String, forceRefresh: Boolean = false): Playlist? {
        if (!forceRefresh) {
            directoryCache[dirId]?.let { cachedPl ->
                return cachedPl.copy(songs = cachedPl.songs.map { applySavedCache(it, cachedPl.coverUrl) })
            }
            val diskCached = runCatching { dao.getCachedPlaylist(dirId)?.toPlaylist() }.getOrNull()
            if (diskCached != null && diskCached.songs.isNotEmpty()) {
                val enriched = diskCached.copy(songs = diskCached.songs.map { applySavedCache(it, diskCached.coverUrl) })
                directoryCache[dirId] = enriched
                return enriched
            }
        }

        val item = youtubeDirectoryItems.firstOrNull { it.id == dirId } ?: return null
        val itemLang = item.language.trim().lowercase(Locale.US).ifBlank { "all" }

        val ytTracks = when {
            item.youtubePlaylistId.isNotBlank() ->
                runCatching {
                    youTubeMusicService.fetchPlaylistById(
                        playlistId = item.youtubePlaylistId,
                        fallbackName = item.name,
                        fallbackCoverUrl = item.coverUrl,
                        language = itemLang
                    )?.tracks.orEmpty()
                }.getOrDefault(emptyList())
            item.isChart ->
                runCatching { youTubeMusicService.fetchMusicCharts(item.regionCode, 35) }.getOrDefault(emptyList())
            else ->
                runCatching { youTubeMusicService.searchMusicTracks(item.searchQuery, itemLang, 30) }.getOrDefault(emptyList())
        }

        val targetMinTracks = 42
        val mergedWithFallback = when {
            ytTracks.size >= targetMinTracks -> ytTracks
            else -> {
                val (jioList, gaanaList) = coroutineScope {
                    val j = async { runCatching { jioSaavnService.searchSongs(item.searchQuery, itemLang, 42) }.getOrDefault(emptyList()) }
                    val g = async { runCatching { gaanaService.searchSongs(item.searchQuery, itemLang, 20) }.getOrDefault(emptyList()) }
                    j.await() to g.await()
                }
                val combined = TamilMatching.deduplicateSongs(ytTracks + jioList + gaanaList)
                if (combined.isNotEmpty()) combined
                else if (itemLang == "tamil" || itemLang == "all") TamilCatalogData.FALLBACK_TAMIL_TRACKS.take(20)
                else emptyList()
            }
        }

        val coverUrl = mergedWithFallback.firstOrNull { !TamilMatching.isGenericArtwork(it.imageUrl) }?.imageUrl ?: item.coverUrl
        val enrichedSongs = mergedWithFallback.map { applySavedCache(it, coverUrl) }
        val sourceNote = "${enrichedSongs.size} tracks · Global Charts · Ad-Free"

        val pl = Playlist(
            id = item.id,
            name = item.name,
            description = item.description,
            coverUrl = coverUrl,
            accentColor = item.accentColor,
            isAuto = false,
            isYouTubeMusic = true,
            youtubePlaylistId = item.youtubePlaylistId.ifBlank { null },
            youtubeUrl = item.youtubePlaylistId.takeIf { it.isNotBlank() }?.let {
                "https://music.youtube.com/playlist?list=$it"
            },
            sourceNote = sourceNote,
            songs = enrichedSongs,
            language = item.language,
            category = item.category
        )
        directoryCache[dirId] = pl
        if (pl.songs.isNotEmpty()) {
            scope.launch {
                runCatching { dao.upsertCachedPlaylist(CachedPlaylistEntity.fromPlaylist(pl)) }
            }
        }
        return pl
    }

    suspend fun loadYouTubePlaylistById(
        playlistId: String,
        fallbackName: String? = null,
        fallbackCoverUrl: String? = null
    ): Playlist? {
        val extracted = youTubeMusicService.fetchPlaylistById(
            playlistId = playlistId,
            fallbackName = fallbackName,
            fallbackCoverUrl = fallbackCoverUrl
        ) ?: return null
        val enrichedTracks = extracted.tracks.map { applySavedCache(it, extracted.coverUrl) }
        val detectedLang = spotifyService.detectPlaylistLanguageFromTracks(extracted.name, enrichedTracks)
            .takeIf { it != "all" }
            ?.replaceFirstChar { it.uppercase(Locale.US) }
        val pl = Playlist(
            id = "glob-pl-$playlistId",
            name = extracted.name,
            description = extracted.description,
            coverUrl = extracted.coverUrl ?: enrichedTracks.firstOrNull()?.imageUrl,
            accentColor = 0xFF8B5CF6L,
            isYouTubeMusic = true,
            youtubePlaylistId = playlistId,
            youtubeUrl = "https://music.youtube.com/playlist?list=$playlistId",
            sourceNote = "${enrichedTracks.size} tracks · Isai Catalog · Ad-Free",
            songs = enrichedTracks,
            language = detectedLang,
            category = spotifyService.inferCategoryFromPlaylistName(extracted.name)
        )
        directoryCache[pl.id] = pl
        return pl
    }

    suspend fun loadDirectoryPlaylist(dirId: String, forceRefresh: Boolean = false): Playlist? {
        if (!forceRefresh) {
            directoryCache[dirId]?.let { cachedPl ->
                return cachedPl.copy(songs = cachedPl.songs.map { applySavedCache(it, cachedPl.coverUrl) })
            }
            val diskCached = runCatching { dao.getCachedPlaylist(dirId)?.toPlaylist() }.getOrNull()
            if (diskCached != null && diskCached.songs.isNotEmpty()) {
                val enriched = diskCached.copy(songs = diskCached.songs.map { applySavedCache(it, diskCached.coverUrl) })
                directoryCache[dirId] = enriched
                return enriched
            }
        }
        val item = directoryItems.firstOrNull { it.id == dirId } ?: return null
        val itemLang = item.language.trim().lowercase(Locale.US).ifBlank { "tamil" }

        val extracted = spotifyService.fetchEmbedPlaylist(
            spotifyPlaylistId = item.spotifyPlaylistId,
            fallbackAlbumName = item.name,
            fallbackCoverUrl = item.coverUrl,
            language = itemLang
        )

        val spotifyTracks = extracted?.tracks.orEmpty()
        val targetMinTracks = 50
        val mergedWithFallback = when {
            spotifyTracks.size >= targetMinTracks -> spotifyTracks
            spotifyTracks.isNotEmpty() -> {
                val extraNeeded = (targetMinTracks - spotifyTracks.size + 14).coerceAtMost(48)
                val (jioExtra, gaanaExtra) = coroutineScope {
                    val j = async { runCatching { jioSaavnService.searchSongs(item.searchQuery, itemLang, extraNeeded) }.getOrDefault(emptyList()) }
                    val g = async { runCatching { gaanaService.searchSongs(item.searchQuery, itemLang, (extraNeeded / 2).coerceAtLeast(12)) }.getOrDefault(emptyList()) }
                    j.await() to g.await()
                }
                var combined = TamilMatching.deduplicateSongs(spotifyTracks + jioExtra + gaanaExtra)
                if (combined.size < targetMinTracks) {
                    val broad = runCatching { jioSaavnService.searchSongs("$itemLang hits", itemLang, 35) }.getOrDefault(emptyList())
                    combined = TamilMatching.deduplicateSongs(combined + broad)
                }
                combined
            }
            else -> {
                val (jioList, gaanaList) = coroutineScope {
                    val j = async { runCatching { jioSaavnService.searchSongs(item.searchQuery, itemLang, 50) }.getOrDefault(emptyList()) }
                    val g = async { runCatching { gaanaService.searchSongs(item.searchQuery, itemLang, 24) }.getOrDefault(emptyList()) }
                    j.await() to g.await()
                }
                val merged = TamilMatching.deduplicateSongs(jioList + gaanaList)
                if (merged.isNotEmpty()) merged
                else if (itemLang == "tamil") TamilCatalogData.FALLBACK_TAMIL_TRACKS.take(20)
                else emptyList()
            }
        }

        val addedFromSources = mergedWithFallback.size - spotifyTracks.size
        val coverUrl = extracted?.coverUrl ?: item.coverUrl
        val sourceNote = when {
            spotifyTracks.isNotEmpty() && addedFromSources > 0 ->
                "${mergedWithFallback.size} tracks · Spotify + JioSaavn & Gaana"
            spotifyTracks.isNotEmpty() ->
                "${mergedWithFallback.size} tracks · Spotify · JioSaavn & Gaana"
            else ->
                "${mergedWithFallback.size} tracks · JioSaavn & Gaana"
        }

        val enrichedSongs = mergedWithFallback.map { s -> applySavedCache(s, coverUrl) }

        val pl = Playlist(
            id = item.id,
            name = item.name,
            description = item.description,
            coverUrl = coverUrl,
            accentColor = item.accentColor,
            isAuto = false,
            isSpotifyMatched = true,
            spotifyPlaylistId = item.spotifyPlaylistId,
            spotifyUrl = "https://open.spotify.com/playlist/${item.spotifyPlaylistId}",
            sourceNote = sourceNote,
            songs = enrichedSongs
        )
        directoryCache[dirId] = pl
        if (pl.songs.isNotEmpty()) {
            scope.launch {
                runCatching { dao.upsertCachedPlaylist(CachedPlaylistEntity.fromPlaylist(pl)) }
            }
        }
        return pl
    }

    fun preResolveTopTracks(songs: List<Song>, count: Int = 5, playlistCoverUrl: String? = null) {
        hydratePlaylistArtwork(songs, playlistCoverUrl, maxToFetch = count)
    }

    private suspend fun persistResolvedSongsIntoPlaylist(playlistId: String?, playlistCoverUrl: String?) {
        if (playlistId.isNullOrBlank()) return
        runCatching {
            val dirPl = directoryCache[playlistId]
            if (dirPl != null) {
                val updated = dirPl.copy(songs = dirPl.songs.map { applySavedCache(it, playlistCoverUrl ?: dirPl.coverUrl) })
                directoryCache[playlistId] = updated
                dao.upsertCachedPlaylist(CachedPlaylistEntity.fromPlaylist(updated))
                return@runCatching
            }
            val savedCustom = customPlaylists.firstOrNull()?.firstOrNull { it.id == playlistId }
            if (savedCustom != null) {
                val updated = savedCustom.copy(songs = savedCustom.songs.map { applySavedCache(it, playlistCoverUrl ?: savedCustom.coverUrl) })
                dao.upsertPlaylist(CustomPlaylistEntity.fromPlaylist(updated))
            }
        }
    }

    fun hydratePlaylistArtwork(
        songs: List<Song>,
        playlistCoverUrl: String? = null,
        maxToFetch: Int = 60,
        playlistId: String? = null,
        clearAttempted: Boolean = false
    ) {
        if (clearAttempted) {
            for (s in songs) {
                artworkAttemptedKeys.remove(offlineManager.buildTrackKey(s))
            }
        }
        val targets = songs.filter { song ->
            val key = offlineManager.buildTrackKey(song)
            val saved = resolvedStreamCache[key]
            val hasFreshStream = saved != null &&
                saved.streamUrl.isNotBlank() &&
                !TamilMatching.isPreviewAudioUrl(saved.streamUrl) &&
                isCacheEntryFresh(saved)
            val knownArt = _resolvedArtworkMap.value[key] ?: saved?.artworkUrl
            val hasOwnArt = !knownArt.isNullOrBlank() &&
                !TamilMatching.isGenericArtwork(knownArt) &&
                (playlistCoverUrl.isNullOrBlank() || knownArt != playlistCoverUrl)
            val needsWork = !hasFreshStream || !hasOwnArt
            needsWork && artworkAttemptedKeys.putIfAbsent(key, true) == null
        }.take(maxToFetch)
        if (targets.isEmpty()) return
        scope.launch {
            var anyUpdated = false
            for (batch in targets.chunked(4)) {
                val results = batch.map { song ->
                    async {
                        runCatching {
                            resolvePlayableSong(song, forceRefresh = false, playlistCoverUrl = playlistCoverUrl)
                        }.getOrNull()
                    }
                }.awaitAll()
                if (results.any { it != null && it.streamUrl.isNotBlank() }) {
                    anyUpdated = true
                }
            }
            if (anyUpdated) {
                persistResolvedSongsIntoPlaylist(playlistId, playlistCoverUrl)
            }
        }
    }

    private suspend fun detectLanguageBySamplingJioSaavn(tracks: List<Song>): String {
        val sample = tracks.take(5)
        if (sample.isEmpty()) return "all"
        val supported = setOf("tamil", "malayalam", "telugu", "kannada", "hindi", "english")
        val votes = HashMap<String, Int>()
        val results = coroutineScope {
            sample.map { t ->
                async {
                    val primaryArtist = t.artist.substringBefore(",").trim()
                    val q = "${TamilMatching.cleanBaseTrackTitle(t.title)} $primaryArtist".trim()
                    runCatching { jioSaavnService.searchRawCandidates(q, 3) }.getOrDefault(emptyList())
                        .firstOrNull()?.language?.trim()?.lowercase(Locale.US).orEmpty()
                }
            }.awaitAll()
        }
        for (lang in results) {
            if (lang in supported) {
                votes[lang] = (votes[lang] ?: 0) + 1
            }
        }
        return votes.maxByOrNull { it.value }?.key ?: "all"
    }

    suspend fun importSpotifyUrl(input: String): Playlist? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val playlistId = spotifyService.resolvePlaylistIdFromInput(trimmed)
        if (playlistId != null) {
            val extracted = spotifyService.fetchEmbedPlaylist(playlistId, language = null)
            if (extracted != null && extracted.tracks.isNotEmpty()) {
                val cover = extracted.coverUrl ?: extracted.tracks.firstOrNull()?.imageUrl
                val detectedFromMeta = spotifyService.detectPlaylistLanguageFromTracks(extracted.name, extracted.tracks)
                val detectedLang = if (detectedFromMeta != "all") {
                    detectedFromMeta
                } else {
                    detectLanguageBySamplingJioSaavn(extracted.tracks)
                }
                val displayLang = if (detectedLang != "all") {
                    detectedLang.replaceFirstChar { it.uppercase(Locale.US) }
                } else {
                    null
                }
                val detectedCategory = spotifyService.inferCategoryFromPlaylistName(extracted.name)
                val taggedTracks = if (detectedLang != "all") {
                    extracted.tracks.map { it.copy(language = detectedLang) }
                } else {
                    extracted.tracks
                }
                val enrichedTracks = taggedTracks.map { applySavedCache(it, cover) }
                val langSuffix = if (displayLang != null) " · $displayLang" else ""
                val playlist = Playlist(
                    id = "sp-imp-$playlistId-${System.currentTimeMillis()}",
                    name = extracted.name,
                    description = "${enrichedTracks.size} tracks$langSuffix synced from Spotify",
                    coverUrl = cover,
                    accentColor = 0xFF1DB954L,
                    isSpotifyMatched = true,
                    spotifyPlaylistId = playlistId,
                    spotifyUrl = "https://open.spotify.com/playlist/$playlistId",
                    sourceNote = "${enrichedTracks.size} tracks$langSuffix · Spotify · JioSaavn & Gaana",
                    songs = enrichedTracks,
                    language = displayLang,
                    category = detectedCategory
                )
                dao.upsertPlaylist(CustomPlaylistEntity.fromPlaylist(playlist))
                hydratePlaylistArtwork(playlist.songs, playlist.coverUrl, maxToFetch = 12, playlistId = playlist.id)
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

        val songs = searchSongs(trimmed, "all", 25)
        if (songs.isEmpty()) return null
        val playlist = Playlist(
            id = "sp-mix-${System.currentTimeMillis()}",
            name = "$trimmed · Mix",
            description = "Playlist matching \"$trimmed\".",
            coverUrl = songs.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl ?: TamilCatalogData.COVER_TRENDING,
            accentColor = 0xFF1DB954L,
            isSpotifyMatched = true,
            sourceNote = "${songs.size} tracks · JioSaavn & Gaana",
            songs = songs
        )
        dao.upsertPlaylist(CustomPlaylistEntity.fromPlaylist(playlist))
        return playlist
    }

    suspend fun importYouTubeMusicUrl(input: String): Playlist? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null

        val playlistId = youTubeMusicService.parsePlaylistId(trimmed)
        if (playlistId != null) {
            val extracted = youTubeMusicService.fetchPlaylistById(playlistId)
            if (extracted != null && extracted.tracks.isNotEmpty()) {
                val cover = extracted.coverUrl ?: extracted.tracks.firstOrNull()?.imageUrl
                val detectedFromMeta = spotifyService.detectPlaylistLanguageFromTracks(extracted.name, extracted.tracks)
                val detectedLang = if (detectedFromMeta != "all") {
                    detectedFromMeta
                } else {
                    detectLanguageBySamplingJioSaavn(extracted.tracks)
                }
                val displayLang = detectedLang.takeIf { it != "all" }
                    ?.replaceFirstChar { it.uppercase(Locale.US) }
                val detectedCategory = spotifyService.inferCategoryFromPlaylistName(extracted.name)
                val taggedTracks = if (detectedLang != "all") {
                    extracted.tracks.map { it.copy(language = detectedLang) }
                } else {
                    extracted.tracks
                }
                val enrichedTracks = taggedTracks.map { applySavedCache(it, cover) }
                val langSuffix = displayLang?.let { " · $it" }.orEmpty()
                val playlist = Playlist(
                    id = "ytm-imp-$playlistId-${System.currentTimeMillis()}",
                    name = extracted.name,
                    description = "${enrichedTracks.size} tracks$langSuffix · Isai Library",
                    coverUrl = cover,
                    accentColor = 0xFFFF0033L,
                    isYouTubeMusic = true,
                    youtubePlaylistId = playlistId,
                    youtubeUrl = "https://music.youtube.com/playlist?list=$playlistId",
                    sourceNote = "${enrichedTracks.size} tracks$langSuffix · Ad-Free",
                    songs = enrichedTracks,
                    language = displayLang,
                    category = detectedCategory
                )
                dao.upsertPlaylist(CustomPlaylistEntity.fromPlaylist(playlist))
                hydratePlaylistArtwork(playlist.songs, playlist.coverUrl, maxToFetch = 12, playlistId = playlist.id)
                return playlist
            }
        }

        val videoId = youTubeMusicService.parseVideoId(trimmed)
        if (videoId != null) {
            val singleSong = youTubeMusicService.fetchSingleTrackFromUrl(trimmed)
            if (singleSong != null) {
                val resolved = runCatching { resolvePlayableSong(singleSong) }.getOrDefault(singleSong)
                val related = searchSongs("${singleSong.title} ${singleSong.artist}", singleSong.language, 15)
                val tracks = TamilMatching.deduplicateSongs(listOf(resolved) + related)
                val playlist = Playlist(
                    id = "ytm-imp-$videoId-${System.currentTimeMillis()}",
                    name = "${singleSong.title} · Track Radio",
                    description = "Synced track radio · Plays ad-free in Isai",
                    coverUrl = resolved.imageUrl.ifBlank { singleSong.imageUrl },
                    accentColor = 0xFFFF0033L,
                    isYouTubeMusic = true,
                    youtubePlaylistId = videoId,
                    youtubeUrl = "https://music.youtube.com/watch?v=$videoId",
                    sourceNote = "${tracks.size} tracks · Ad-Free",
                    songs = tracks,
                    language = singleSong.language.replaceFirstChar { it.uppercase(Locale.US) }
                )
                dao.upsertPlaylist(CustomPlaylistEntity.fromPlaylist(playlist))
                return playlist
            }
        }

        val matchedDir = youtubeDirectoryItems.firstOrNull {
            it.name.contains(trimmed, ignoreCase = true) || trimmed.contains(it.name, ignoreCase = true)
        }
        if (matchedDir != null) {
            return loadYouTubeDirectoryPlaylist(matchedDir.id)
        }

        if (playlistId != null || videoId != null) {
            return null
        }

        val songs = searchSongs(trimmed, "all", 25)
        if (songs.isEmpty()) return null
        val playlist = Playlist(
            id = "ytm-mix-${System.currentTimeMillis()}",
            name = "$trimmed · Mix",
            description = "Curated mix for \"$trimmed\" · Ad-free playback.",
            coverUrl = songs.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl ?: TamilCatalogData.COVER_TRENDING,
            accentColor = 0xFFFF0033L,
            isYouTubeMusic = true,
            sourceNote = "${songs.size} tracks · Ad-Free",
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

    suspend fun resolvePlayableSong(
        song: Song,
        forceRefresh: Boolean = false,
        playlistCoverUrl: String? = null
    ): Song {
        // 1. Check local/offline download
        val offlineUri = offlineManager.getOfflinePlayableUri(song)
        if (!offlineUri.isNullOrBlank()) {
            val matchKey = offlineManager.buildTrackKey(song)
            val bestArt = resolveDisplayArtwork(song, playlistCoverUrl)
            publishResolvedArtwork(matchKey, bestArt, playlistCoverUrl)
            return song.copy(
                imageUrl = bestArt,
                streamUrl = offlineUri,
                sourceType = "offline-download",
                sourceLabel = "Offline High Quality",
                isPreview = false
            )
        }

        // 2. Keep already valid local SAF or file URI or cached valid non-preview HTTPS stream
        if (!forceRefresh && (song.streamUrl.startsWith("content://") || song.streamUrl.startsWith("file://"))) {
            return song.copy(isPreview = false)
        }
        val matchKey = offlineManager.buildTrackKey(song)
        if (!forceRefresh && song.streamUrl.startsWith("https://") && !song.isPreview && !TamilMatching.isPreviewAudioUrl(song.streamUrl)) {
            val art = resolveDisplayArtwork(song, playlistCoverUrl)
            val hasOwnArt = art.isNotBlank() && !TamilMatching.isGenericArtwork(art) &&
                (playlistCoverUrl.isNullOrBlank() || art != playlistCoverUrl)
            if (hasOwnArt) return song.copy(imageUrl = art)
        }

        val existingCached = resolvedStreamCache[matchKey] ?: dao.getCachedStream(matchKey)
        if (existingCached != null) {
            resolvedStreamCache[matchKey] = existingCached
        }

        if (!forceRefresh && existingCached != null && existingCached.streamUrl.isNotBlank() && !TamilMatching.isPreviewAudioUrl(existingCached.streamUrl)) {
            val bestArt = TamilMatching.preferTrackArtwork(song.imageUrl, existingCached.artworkUrl, playlistCoverUrl)
            val cachedHasOwnArt = bestArt.isNotBlank() &&
                !TamilMatching.isGenericArtwork(bestArt) &&
                (playlistCoverUrl.isNullOrBlank() || bestArt != playlistCoverUrl)
            cacheStreamEntry(existingCached.copy(artworkUrl = bestArt), playlistCoverUrl)
            if (isCacheEntryFresh(existingCached) && cachedHasOwnArt) {
                return applySavedCache(song, playlistCoverUrl)
            }
        }

        // 2b. Fast 1-shot refresh using previously saved JioSaavn ID / Gaana seokey (zero re-searching!)
        if (forceRefresh && existingCached != null && !existingCached.sourceId.isNullOrBlank()) {
            val fastRefresh = if (existingCached.sourceType == "gaana-hls") {
                gaanaService.resolveBySeokey(existingCached.sourceId)
            } else {
                jioSaavnService.resolveById(existingCached.sourceId)
            }
            if (fastRefresh.found && fastRefresh.streamUrl.isNotBlank() && !TamilMatching.isPreviewAudioUrl(fastRefresh.streamUrl)) {
                val isGaana = existingCached.sourceType == "gaana-hls"
                val bestArt = TamilMatching.preferTrackArtwork(song.imageUrl, fastRefresh.artwork ?: existingCached.artworkUrl, playlistCoverUrl)
                val entity = CachedStreamEntity(
                    matchKey = matchKey,
                    streamUrl = fastRefresh.streamUrl,
                    audioFormat = fastRefresh.audioFormat,
                    artworkUrl = bestArt,
                    durationSec = fastRefresh.durationSec ?: existingCached.durationSec,
                    cachedAt = System.currentTimeMillis(),
                    sourceType = if (isGaana) "gaana-hls" else "jiosaavn-aac",
                    sourceLabel = if (isGaana) "Gaana · Full Audio" else "JioSaavn · Full Audio",
                    sourceId = fastRefresh.sourceId ?: existingCached.sourceId,
                    matchedAlbum = fastRefresh.matchedAlbum ?: existingCached.matchedAlbum,
                    matchedYear = fastRefresh.matchedYear ?: existingCached.matchedYear
                )
                dao.upsertCachedStream(entity)
                cacheStreamEntry(entity, playlistCoverUrl)
                return applySavedCache(song, playlistCoverUrl)
            }
        }

        val isCatalogMetadataTrack = song.id.startsWith("sp_") ||
            song.id.startsWith("ytm_") ||
            song.id.startsWith("glob_") ||
            song.sourceType == "spotify-catalog" ||
            song.sourceType == "ytmusic-catalog" ||
            song.sourceType == "global-catalog"
        val primaryLang = song.language.trim().lowercase(Locale.US).ifBlank { "all" }
        val langPasses = if (isCatalogMetadataTrack && primaryLang != "all" && primaryLang != "any" && primaryLang != "global") {
            listOf(primaryLang, "all")
        } else {
            listOf(primaryLang)
        }
        val targetDuration = song.durationSec.takeIf { it > 45 }

        for (langPass in langPasses) {
            // 3. Resolve live full audio via JioSaavn DES-ECB 320kbps engine (primary)
            val jioResolved = jioSaavnService.resolveSongAudio(
                title = song.title,
                artist = song.artist,
                album = song.album,
                targetLanguage = langPass,
                targetDurationSec = targetDuration,
                forceRefresh = forceRefresh
            )

            if (jioResolved.found && jioResolved.streamUrl.isNotBlank() && !jioResolved.isPreview && !TamilMatching.isPreviewAudioUrl(jioResolved.streamUrl)) {
                val bestArt = TamilMatching.preferTrackArtwork(song.imageUrl, jioResolved.artwork, playlistCoverUrl)
                val entity = CachedStreamEntity(
                    matchKey = matchKey,
                    streamUrl = jioResolved.streamUrl,
                    audioFormat = jioResolved.audioFormat,
                    artworkUrl = bestArt,
                    durationSec = jioResolved.durationSec ?: song.durationSec,
                    cachedAt = System.currentTimeMillis(),
                    sourceType = "jiosaavn-aac",
                    sourceLabel = "JioSaavn · Full Audio",
                    sourceId = jioResolved.sourceId,
                    matchedAlbum = jioResolved.matchedAlbum,
                    matchedYear = jioResolved.matchedYear
                )
                dao.upsertCachedStream(entity)
                cacheStreamEntry(entity, playlistCoverUrl)
                return applySavedCache(song, playlistCoverUrl)
            }

            // 4. Fallback to Gaana full-length HLS engine (AES-128-CBC)
            val gaanaResolved = gaanaService.resolveSongAudio(
                title = song.title,
                artist = song.artist,
                album = song.album,
                targetLanguage = langPass,
                targetDurationSec = targetDuration,
                forceRefresh = forceRefresh
            )

            if (gaanaResolved.found && gaanaResolved.streamUrl.isNotBlank() && !TamilMatching.isPreviewAudioUrl(gaanaResolved.streamUrl)) {
                val bestArt = TamilMatching.preferTrackArtwork(song.imageUrl, gaanaResolved.artwork, playlistCoverUrl)
                val entity = CachedStreamEntity(
                    matchKey = matchKey,
                    streamUrl = gaanaResolved.streamUrl,
                    audioFormat = gaanaResolved.audioFormat,
                    artworkUrl = bestArt,
                    durationSec = gaanaResolved.durationSec ?: song.durationSec,
                    cachedAt = System.currentTimeMillis(),
                    sourceType = "gaana-hls",
                    sourceLabel = "Gaana · Full Audio",
                    sourceId = gaanaResolved.sourceId,
                    matchedAlbum = gaanaResolved.matchedAlbum,
                    matchedYear = gaanaResolved.matchedYear
                )
                dao.upsertCachedStream(entity)
                cacheStreamEntry(entity, playlistCoverUrl)
                return applySavedCache(song, playlistCoverUrl)
            }
        }

        // Never fall back to 30s previews; return unresolved cleanly
        return song.copy(streamUrl = "", previewUrl = "", isPreview = false)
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
            description = description.trim().ifBlank { "Custom Tamil playlist created in Isai." },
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

    suspend fun toggleSavePlaylist(playlist: Playlist): Boolean {
        val current = customPlaylists.firstOrNull().orEmpty()
        val existing = current.firstOrNull {
            it.id == playlist.id ||
                it.id == "saved-${playlist.id}" ||
                (!playlist.spotifyPlaylistId.isNullOrBlank() && it.spotifyPlaylistId == playlist.spotifyPlaylistId) ||
                (!playlist.youtubePlaylistId.isNullOrBlank() && it.youtubePlaylistId == playlist.youtubePlaylistId)
        }
        return if (existing != null) {
            dao.deletePlaylistById(existing.id)
            false
        } else {
            val savedId = if (
                playlist.id.startsWith("saved-") ||
                playlist.id.startsWith("custom-") ||
                playlist.id.startsWith("sp-imp-") ||
                playlist.id.startsWith("ytm-imp-")
            ) {
                playlist.id
            } else {
                "saved-${playlist.id}"
            }
            val copy = playlist.copy(
                id = savedId,
                isAuto = false,
                createdAt = System.currentTimeMillis()
            )
            dao.upsertPlaylist(CustomPlaylistEntity.fromPlaylist(copy))
            true
        }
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
