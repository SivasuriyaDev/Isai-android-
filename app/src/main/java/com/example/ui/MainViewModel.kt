package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.audio.AudioOutputRoute
import com.example.audio.DetectedAudioOutput
import com.example.audio.DeviceVolumeState
import com.example.audio.DspState
import com.example.audio.NativeDspBridge
import com.example.audio.PlaybackController
import com.example.audio.PlaybackUiState
import com.example.audio.applyOutputOptimization
import com.example.data.MusicRepository
import com.example.data.TamilCatalogData
import com.example.data.TamilMatching
import com.example.data.local.OfflineTrackEntity
import com.example.model.ArtistProfile
import com.example.model.PlayingPlaylistContext
import com.example.model.Playlist
import com.example.model.PlaylistDownloadProgress
import com.example.model.Song
import com.example.model.TamilMood
import com.soundengine.config.SoundEngineConfig
import com.soundengine.config.SoundEngineSnapshot
import com.soundengine.dsp.EqBandInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel(
    private val container: AppContainer
) : ViewModel() {

    val repository: MusicRepository = container.musicRepository
    val playback: PlaybackController = container.playbackController
    private val prefsStore = container.dspPreferencesStore

    val playbackState: StateFlow<PlaybackUiState> = playback.state
    val playbackPositionMs: StateFlow<Long> = playback.positionMs

    val autoPlaylists: StateFlow<List<Playlist>> = repository.autoPlaylists
    val featuredSongs: StateFlow<List<Song>> = repository.featuredSongs
    val isRefreshingFeed: StateFlow<Boolean> = repository.isRefreshingFeed

    val customPlaylists: StateFlow<List<Playlist>> = repository.customPlaylists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val likedSongs: StateFlow<List<Song>> = repository.likedSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSongs: StateFlow<List<Song>> = repository.recentSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val offlineTracksMap: StateFlow<Map<String, OfflineTrackEntity>> =
        repository.offlineManager.offlineTracksMap
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val activeSongDownloads: StateFlow<Set<String>> =
        repository.offlineManager.activeSongDownloads

    val playlistDownloadProgress: StateFlow<PlaylistDownloadProgress?> =
        repository.offlineManager.playlistProgress

    val resolvedArtworkMap: StateFlow<Map<String, String>> =
        repository.resolvedArtworkMap

    val resolvedReadyKeys: StateFlow<Set<String>> =
        repository.resolvedReadyKeys

    val dspState: StateFlow<DspState> = prefsStore.dspStateFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DspState())

    val soundEngineConfig: StateFlow<SoundEngineConfig> = playback.soundEngineConfig
    val soundEngineSnapshot: StateFlow<SoundEngineSnapshot> = playback.soundEngineSnapshot

    val currentAudioOutput: StateFlow<DetectedAudioOutput> =
        container.audioOutputDetector.currentOutput

    val deviceVolume: StateFlow<DeviceVolumeState> =
        container.deviceVolumeController.volumeState

    val autoDspOutputEnabled: StateFlow<Boolean> = prefsStore.autoDspOutputFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private var lastAutoAppliedRoute: AudioOutputRoute? = null

    init {
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                currentAudioOutput,
                prefsStore.autoDspOutputFlow
            ) { output, autoEnabled -> output to autoEnabled }
                .collect { (output, autoEnabled) ->
                    if (!autoEnabled) {
                        lastAutoAppliedRoute = null
                        return@collect
                    }
                    if (lastAutoAppliedRoute != output.route) {
                        val isRouteSwitch = lastAutoAppliedRoute != null
                        lastAutoAppliedRoute = output.route
                        val persisted = prefsStore.dspStateFlow.first()
                        if (isRouteSwitch || persisted.profileId.startsWith("auto_")) {
                            applyAutoOptimizationForRoute(output.route, showToast = isRouteSwitch, baseState = persisted)
                        } else {
                            NativeDspBridge.updateState(persisted)
                        }
                    }
                }
        }
        viewModelScope.launch {
            deviceVolume.collect { vol ->
                NativeDspBridge.setOutputVolumeFraction(vol.fraction)
            }
        }
    }

    // Search
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchLanguage = MutableStateFlow("all")
    val searchLanguage: StateFlow<String> = _searchLanguage.asStateFlow()

    private val _searchResults = MutableStateFlow<List<Song>>(emptyList())
    val searchResults: StateFlow<List<Song>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private var searchJob: Job? = null

    // Active Playlist Detail & Artist Detail
    private val _selectedPlaylist = MutableStateFlow<Playlist?>(null)
    val selectedPlaylist: StateFlow<Playlist?> = _selectedPlaylist.asStateFlow()

    private val _isLoadingPlaylist = MutableStateFlow(false)
    val isLoadingPlaylist: StateFlow<Boolean> = _isLoadingPlaylist.asStateFlow()

    private val _artistProfile = MutableStateFlow<ArtistProfile?>(null)
    val artistProfile: StateFlow<ArtistProfile?> = _artistProfile.asStateFlow()

    private val _isLoadingArtist = MutableStateFlow(false)
    val isLoadingArtist: StateFlow<Boolean> = _isLoadingArtist.asStateFlow()

    // Sheets / Modals
    private val _showFullPlayer = MutableStateFlow(false)
    val showFullPlayer: StateFlow<Boolean> = _showFullPlayer.asStateFlow()

    private val _showDspStudio = MutableStateFlow(false)
    val showDspStudio: StateFlow<Boolean> = _showDspStudio.asStateFlow()

    private val _songForPlaylistModal = MutableStateFlow<Song?>(null)
    val songForPlaylistModal: StateFlow<Song?> = _songForPlaylistModal.asStateFlow()

    private val _showAutoMixModal = MutableStateFlow(false)
    val showAutoMixModal: StateFlow<Boolean> = _showAutoMixModal.asStateFlow()

    private val _showCreatePlaylistModal = MutableStateFlow(false)
    val showCreatePlaylistModal: StateFlow<Boolean> = _showCreatePlaylistModal.asStateFlow()

    private val _showImportSpotifyModal = MutableStateFlow(false)
    val showImportSpotifyModal: StateFlow<Boolean> = _showImportSpotifyModal.asStateFlow()

    private val _isImportingSpotify = MutableStateFlow(false)
    val isImportingSpotify: StateFlow<Boolean> = _isImportingSpotify.asStateFlow()

    private val _isExportingAllOffline = MutableStateFlow(false)
    val isExportingAllOffline: StateFlow<Boolean> = _isExportingAllOffline.asStateFlow()

    private val _offlineExportStatus = MutableStateFlow<String?>(null)
    val offlineExportStatus: StateFlow<String?> = _offlineExportStatus.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    fun isSongLiked(song: Song): Boolean = likedSongs.value.any { it.id == song.id }

    fun isSongOffline(song: Song): Boolean =
        offlineTracksMap.value.containsKey(repository.offlineManager.buildTrackKey(song))

    fun isSongDownloading(song: Song): Boolean = activeSongDownloads.value.contains(song.id)

    fun notify(msg: String) {
        _toastEvents.tryEmit(msg)
    }

    fun refreshFeed() {
        viewModelScope.launch {
            repository.refreshDailyPlaylists(force = true)
            notify("Tamil playlists refreshed")
        }
    }

    fun playSong(song: Song, queue: List<Song>? = null, context: PlayingPlaylistContext? = null) {
        playback.playSong(song, queue, context)
    }

    fun playPlaylist(playlist: Playlist, shuffle: Boolean = false) {
        val songs = playlist.songs
        if (songs.isEmpty()) {
            notify("This playlist has no tracks yet.")
            return
        }
        val list = (if (shuffle) songs.shuffled() else songs).map { song ->
            repository.applySavedCache(song, playlist.coverUrl)
        }
        playback.playSong(list.first(), list, PlayingPlaylistContext(playlist.id, playlist.name))
    }

    fun toggleLike(song: Song) {
        viewModelScope.launch {
            val liked = isSongLiked(song)
            repository.toggleLike(song, liked)
            notify(if (liked) "Removed from Liked Songs" else "Added to Liked Songs")
        }
    }

    fun downloadSong(song: Song) {
        viewModelScope.launch {
            if (isSongOffline(song)) {
                repository.offlineManager.deleteOfflineSong(song)
                notify("Removed offline download")
            } else {
                notify("Downloading ${song.title}...")
                val ok = repository.offlineManager.downloadSong(song)
                notify(if (ok) "Saved \"${song.title}\" for offline playback" else "Offline download failed for \"${song.title}\"")
            }
        }
    }

    fun downloadPlaylistOffline(playlist: Playlist) {
        viewModelScope.launch {
            if (playlistDownloadProgress.value != null) {
                notify("A playlist download is already in progress.")
                return@launch
            }
            notify("Downloading \"${playlist.name}\" for offline listening...")
            val count = repository.offlineManager.downloadPlaylist(playlist)
            notify("Downloaded $count tracks from \"${playlist.name}\"")
        }
    }

    fun deleteOfflinePlaylist(playlistId: String, playlistName: String) {
        viewModelScope.launch {
            repository.offlineManager.deleteOfflinePlaylist(playlistId)
            notify("Removed \"$playlistName\" from offline downloads")
        }
    }

    fun clearAllOfflineDownloads() {
        viewModelScope.launch {
            repository.offlineManager.clearAllDownloads()
            notify("Cleared all offline audio files")
        }
    }

    fun exportAllOfflinePlaylistsToFolder(treeUri: Uri) {
        if (_isExportingAllOffline.value) {
            notify("Export is already in progress...")
            return
        }
        viewModelScope.launch {
            _isExportingAllOffline.value = true
            _offlineExportStatus.value = "Preparing offline playlists..."
            try {
                val namesMap = buildMap {
                    repository.directoryItems.forEach { put(it.id, it.name) }
                    autoPlaylists.value.forEach { put(it.id, it.name) }
                    customPlaylists.value.forEach { put(it.id, it.name) }
                }
                val (tracks, playlists) = repository.offlineManager.exportAllOfflineToTree(
                    treeUri = treeUri,
                    playlistNamesById = namesMap,
                    onProgress = { completed, total ->
                        _offlineExportStatus.value = "Saving $completed / $total tracks..."
                    }
                )
                if (tracks == 0) {
                    notify("No offline audio files found to save.")
                } else {
                    notify("Saved $tracks tracks across $playlists playlist(s) to Isai_Offline_Playlists")
                }
            } catch (e: Throwable) {
                notify("Could not save offline playlists: ${e.message ?: "unknown error"}")
            } finally {
                _isExportingAllOffline.value = false
                _offlineExportStatus.value = null
            }
        }
    }

    // Search
    fun updateSearchLanguage(lang: String) {
        val normalized = lang.trim().lowercase().ifBlank { "all" }
        if (_searchLanguage.value == normalized) return
        _searchLanguage.value = normalized
        val q = _searchQuery.value
        if (q.isNotBlank()) {
            updateSearchQuery(q, immediate = true)
        }
    }

    fun updateSearchQuery(q: String, immediate: Boolean = false) {
        _searchQuery.value = q
        searchJob?.cancel()
        if (q.isBlank()) {
            _searchResults.value = emptyList()
            _isSearching.value = false
            return
        }
        val lang = _searchLanguage.value
        searchJob = viewModelScope.launch {
            if (!immediate) delay(300L)
            _isSearching.value = true
            val found = repository.searchSongs(q, lang, 32)
            _searchResults.value = found
            _isSearching.value = false
        }
    }

    fun saveSearchAsPlaylist(query: String, tracks: List<Song>) {
        if (tracks.isEmpty()) return
        val langLabel = when (_searchLanguage.value) {
            "tamil" -> "Tamil Mix"
            "malayalam" -> "Malayalam Mix"
            "telugu" -> "Telugu Mix"
            "kannada" -> "Kannada Mix"
            "english" -> "English Mix"
            else -> "Isai Mix"
        }
        viewModelScope.launch {
            val pl = repository.createCustomPlaylist(
                name = "${query.trim().replaceFirstChar { it.uppercase() }} · $langLabel",
                description = "Saved from Isai search results.",
                initialSongs = tracks
            )
            notify("Saved \"${pl.name}\" to Your Library")
        }
    }

    // Playlist & Artist opening
    fun openLocalPlaylist(playlist: Playlist) {
        val enriched = playlist.copy(
            songs = playlist.songs.map { repository.applySavedCache(it, playlist.coverUrl) }
        )
        _selectedPlaylist.value = enriched
        if (enriched.isSpotifyMatched || enriched.songs.any { it.streamUrl.isBlank() || it.imageUrl.isBlank() || it.imageUrl == enriched.coverUrl }) {
            repository.hydratePlaylistArtwork(enriched.songs, enriched.coverUrl, maxToFetch = 10, playlistId = enriched.id)
        }
    }

    fun openDirectoryPlaylist(dirId: String, forceRefresh: Boolean = false) {
        val dir = repository.directoryItems.firstOrNull { it.id == dirId }
        if (dir != null && forceRefresh.not()) {
            _selectedPlaylist.value = Playlist(
                id = dir.id,
                name = dir.name,
                description = dir.description,
                coverUrl = dir.coverUrl,
                accentColor = dir.accentColor,
                isSpotifyMatched = true,
                spotifyPlaylistId = dir.spotifyPlaylistId,
                spotifyUrl = "https://open.spotify.com/playlist/${dir.spotifyPlaylistId}",
                sourceNote = "Loading saved ${dir.language} playlist...",
                songs = if (dir.language.equals("Tamil", ignoreCase = true)) {
                    TamilCatalogData.FALLBACK_TAMIL_TRACKS.take(12)
                } else {
                    emptyList()
                }
            )
        }
        viewModelScope.launch {
            _isLoadingPlaylist.value = true
            val loaded = repository.loadDirectoryPlaylist(dirId, forceRefresh = forceRefresh)
            if (loaded != null) {
                _selectedPlaylist.value = loaded
                repository.hydratePlaylistArtwork(
                    loaded.songs,
                    loaded.coverUrl,
                    maxToFetch = if (forceRefresh) 60 else 10,
                    playlistId = loaded.id,
                    clearAttempted = forceRefresh
                )
                if (forceRefresh) notify("Synced \"${loaded.name}\" (${loaded.songs.size} tracks)")
            }
            _isLoadingPlaylist.value = false
        }
    }

    fun resyncPlaylist(playlist: Playlist) {
        val isDirectory = repository.directoryItems.any { it.id == playlist.id }
        if (isDirectory) {
            openDirectoryPlaylist(playlist.id, forceRefresh = true)
        } else {
            repository.hydratePlaylistArtwork(playlist.songs, playlist.coverUrl, maxToFetch = 60, playlistId = playlist.id, clearAttempted = true)
            notify("Syncing missing links for \"${playlist.name}\"...")
        }
    }

    fun openLikedPlaylist() {
        val liked = likedSongs.value
        _selectedPlaylist.value = Playlist(
            id = "liked-songs",
            name = "Liked Songs",
            description = "Your favorite Tamil songs saved locally on device.",
            coverUrl = TamilCatalogData.COVER_MELODY,
            accentColor = 0xFF1DB954L,
            songs = liked
        )
    }

    fun openArtist(artistName: String) {
        viewModelScope.launch {
            _isLoadingArtist.value = true
            _artistProfile.value = repository.getArtistProfile(artistName)
            _isLoadingArtist.value = false
        }
    }

    fun addSongToPlaylist(playlist: Playlist, song: Song) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlist, song)
            _songForPlaylistModal.value = null
            notify("Added \"${song.title}\" to \"${playlist.name}\"")
        }
    }

    fun createCustomPlaylist(name: String, initialSong: Song? = null) {
        viewModelScope.launch {
            val pl = repository.createCustomPlaylist(
                name = name,
                initialSongs = listOfNotNull(initialSong)
            )
            _showCreatePlaylistModal.value = false
            _songForPlaylistModal.value = null
            notify("Created playlist \"${pl.name}\"")
        }
    }

    fun deleteCustomPlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.deleteCustomPlaylist(playlistId)
            notify("Deleted playlist")
        }
    }

    fun isPlaylistSaved(playlist: Playlist, savedList: List<Playlist> = customPlaylists.value): Boolean {
        return savedList.any {
            it.id == playlist.id ||
                it.id == "saved-${playlist.id}" ||
                (!playlist.spotifyPlaylistId.isNullOrBlank() && it.spotifyPlaylistId == playlist.spotifyPlaylistId)
        }
    }

    fun toggleSavePlaylist(playlist: Playlist) {
        if (playlist.id == "liked-songs") return
        viewModelScope.launch {
            val saved = repository.toggleSavePlaylist(playlist)
            notify(if (saved) "Added \"${playlist.name}\" to Your Library" else "Removed \"${playlist.name}\" from Your Library")
        }
    }

    fun generateAutoMix(
        name: String,
        mood: TamilMood,
        composer: String,
        era: String,
        query: String,
        onCreated: (Playlist) -> Unit
    ) {
        viewModelScope.launch {
            val pl = repository.generateAndSaveAutoPlaylist(name, mood, composer, era, query)
            _showAutoMixModal.value = false
            notify("Created smart mix \"${pl.name}\"")
            onCreated(pl)
        }
    }

    fun importSpotifyPlaylist(urlOrQuery: String, onImported: (Playlist) -> Unit) {
        viewModelScope.launch {
            _isImportingSpotify.value = true
            val pl = repository.importSpotifyUrl(urlOrQuery)
            _isImportingSpotify.value = false
            if (pl != null) {
                _showImportSpotifyModal.value = false
                val langTag = pl.language?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                notify("Imported \"${pl.name}\" (${pl.songs.size} tracks$langTag)")
                onImported(pl)
            } else {
                notify("Could not import that Spotify link. Try another playlist URL.")
            }
        }
    }

    fun importLocalAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val pl = repository.importLocalAudioUris(uris)
            if (pl != null) {
                notify("Imported ${pl.songs.size} device tracks into \"${pl.name}\"")
            } else {
                notify("No readable audio files found")
            }
        }
    }

    fun buildM3UExportContent(playlist: Playlist): String =
        TamilMatching.generateM3UPlaylist(playlist.name, playlist.songs)

    // Sheet toggles
    fun setShowFullPlayer(show: Boolean) {
        _showFullPlayer.value = show
        playback.setFullPlayerVisible(show)
    }
    fun setShowDspStudio(show: Boolean) { _showDspStudio.value = show }
    fun setSongForPlaylistModal(song: Song?) { _songForPlaylistModal.value = song }
    fun setShowAutoMixModal(show: Boolean) { _showAutoMixModal.value = show }
    fun setShowCreatePlaylistModal(show: Boolean) { _showCreatePlaylistModal.value = show }
    fun setShowImportSpotifyModal(show: Boolean) { _showImportSpotifyModal.value = show }

    // C++ DSP Studio mutations
    fun updateDsp(transform: (DspState) -> DspState) {
        val next = transform(dspState.value)
        NativeDspBridge.updateState(next)
        viewModelScope.launch {
            prefsStore.saveDspState(next)
        }
    }

    // SamsungStyleSoundEngine v2 mutations
    fun updateSoundEngineConfig(transform: (SoundEngineConfig) -> SoundEngineConfig) {
        playback.updateSoundEngineConfig(transform)
    }

    fun getSoundEngineEqBands(): List<EqBandInfo> = playback.getEqualizerBands()

    fun openSystemSoundAlive() {
        val opened = playback.openSystemSoundAlive()
        if (!opened) {
            notify("Play a track first or no system Equalizer panel found on this device.")
        }
    }

    fun getFineVolume(): Int = playback.getFineVolume()

    fun setFineVolume(level0To150: Int) {
        playback.setFineVolume(level0To150)
    }

    fun toggleAutoDspOutput(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setAutoDspOutput(enabled)
            if (enabled) {
                container.audioOutputDetector.refresh()
                val output = currentAudioOutput.value
                lastAutoAppliedRoute = output.route
                applyAutoOptimizationForRoute(output.route, showToast = true)
            } else {
                notify("Auto DSP output optimization paused")
            }
        }
    }

    fun applyAutoOptimizationForCurrentOutput() {
        container.audioOutputDetector.refresh()
        val output = currentAudioOutput.value
        lastAutoAppliedRoute = output.route
        applyAutoOptimizationForRoute(output.route, showToast = true)
    }

    fun setAppVolumeFraction(fraction: Float) {
        container.deviceVolumeController.setVolumeFraction(fraction)
    }

    fun toggleAppVolumeMute() {
        container.deviceVolumeController.toggleMute()
    }

    fun refreshDeviceVolume() {
        container.deviceVolumeController.refresh()
    }

    private fun applyAutoOptimizationForRoute(
        route: AudioOutputRoute,
        showToast: Boolean,
        baseState: DspState = dspState.value
    ) {
        val next = baseState.applyOutputOptimization(route)
        NativeDspBridge.updateState(next)
        viewModelScope.launch {
            prefsStore.saveDspState(next)
        }
        if (showToast) {
            notify("DSP optimized for ${route.displayName}")
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
