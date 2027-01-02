package com.example.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.PowerManager
import androidx.core.net.toUri
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.MusicRepository
import com.example.data.TamilMatching
import com.example.data.local.DspPreferencesStore
import com.example.model.PlayingPlaylistContext
import com.example.model.RepeatMode
import com.example.model.Song
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.soundengine.config.AudioTrackItem
import com.soundengine.config.PlaybackState
import com.soundengine.config.SoundEngineConfig
import com.soundengine.config.SoundEngineSnapshot
import com.soundengine.dsp.EqBandInfo
import com.soundengine.player.SamsungStyleSoundEngine
import com.soundengine.player.SoundEngineListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

data class PlaybackUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val originalQueue: List<Song> = emptyList(),
    val playingPlaylist: PlayingPlaylistContext? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isResolvingStream: Boolean = false,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackError: String? = null
)

class PlaybackController(
    private val context: Context,
    private val repository: MusicRepository,
    private val prefsStore: DspPreferencesStore,
    val soundEngine: SamsungStyleSoundEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    val soundEngineConfig: StateFlow<SoundEngineConfig> = soundEngine.config
    val soundEngineSnapshot: StateFlow<SoundEngineSnapshot> = soundEngine.snapshot

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var resolveJob: Job? = null
    private var preQueueJob: Job? = null
    private var retryJob: Job? = null

    private var retryCountForSongId: String? = null
    private var retryAttempts = 0
    private var consecutiveAutoSkips = 0
    private var lastKnownGoodPositionMs = 0L
    private var isUiForeground = true
    private var isFullPlayerVisible = false
    private var lastSavedPosMs = -1L
    private var lastPosSavedAtMs = 0L
    private var lastPositionEmitAtMs = 0L
    private var preQueuedForSongId: String? = null

    private val wakeLock: PowerManager.WakeLock? by lazy {
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "isai:playback_transition").apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }

    private fun acquireTransitionWakeLock(timeoutMs: Long = 25_000L) {
        runCatching {
            val wl = wakeLock ?: return
            if (!wl.isHeld) {
                wl.acquire(timeoutMs)
            }
        }
    }

    private fun releaseTransitionWakeLock() {
        runCatching {
            val wl = wakeLock ?: return
            if (wl.isHeld) wl.release()
        }
    }

    private val engineListener = object : SoundEngineListener {
        override fun onTrackTransitioned(newCurrentTrack: AudioTrackItem) {
            val s = _state.value
            val nextSong = s.queue.firstOrNull { it.id == newCurrentTrack.id } ?: return
            val snap = soundEngine.snapshot.value
            val dur = snap.durationMs.takeIf { it > 0L } ?: (nextSong.durationSec * 1000L)

            preQueuedForSongId = null
            retryCountForSongId = null
            retryAttempts = 0
            consecutiveAutoSkips = 0
            lastKnownGoodPositionMs = 0L
            lastSavedPosMs = 0L
            lastPosSavedAtMs = System.currentTimeMillis()
            _positionMs.value = 0L

            _state.update {
                it.copy(
                    currentSong = nextSong,
                    durationMs = dur,
                    playbackError = null,
                    isResolvingStream = false
                )
            }

            scope.launch(Dispatchers.IO) {
                repository.recordRecentSong(nextSong)
                prefsStore.saveResumeSnapshot(
                    song = nextSong,
                    queue = _state.value.queue,
                    positionMs = 0L,
                    playlistContext = _state.value.playingPlaylist
                )
            }

            if (isWithinPreQueueWindow(nextSong, 0L, dur)) {
                preQueuedForSongId = nextSong.id
                preQueueUpcomingTrack()
            }
        }

        override fun onPlaybackCompleted() {
            onTrackEnded()
        }

        override fun onError(message: String) {
            val activeSong = _state.value.currentSong ?: return
            val resumePos = maxOf(
                soundEngine.snapshot.value.positionMs,
                _positionMs.value,
                lastKnownGoodPositionMs
            ).coerceAtLeast(0L)

            if (retryCountForSongId != activeSong.id) {
                retryCountForSongId = activeSong.id
                retryAttempts = 0
            }

            if (retryAttempts < 2) {
                retryAttempts++
                val backoffMs = if (retryAttempts == 1) 650L else 1600L
                val isLatePosition = _state.value.durationMs > 10_000L && resumePos > 1_500L &&
                    resumePos < _state.value.durationMs - 5_000L
                val targetSeek = if (isLatePosition) resumePos else 0L

                _state.update { it.copy(isBuffering = true, playbackError = null) }
                retryJob?.cancel()
                retryJob = scope.launch {
                    delay(backoffMs)
                    playResolvedSong(
                        song = activeSong,
                        autoPlay = true,
                        forceRefresh = true,
                        initialSeekMs = targetSeek
                    )
                }
            } else if (consecutiveAutoSkips < 3 && _state.value.queue.size > 1) {
                consecutiveAutoSkips++
                skipNextInternal()
            } else {
                releaseTransitionWakeLock()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        isResolvingStream = false,
                        playbackError = "Stream unavailable right now. Tap Next or try another track."
                    )
                }
            }
        }
    }

    init {
        soundEngine.setListener(engineListener)
        connectSessionService()
        restoreLastSnapshot()
        observePreferences()
        observeSoundEngineSnapshot()
    }

    private fun observePreferences() {
        scope.launch {
            val initialEngineCfg = prefsStore.loadSoundEngineConfig()
            soundEngine.updateConfig { initialEngineCfg }
        }
        scope.launch {
            prefsStore.dspStateFlow.collect { dspState ->
                NativeDspBridge.updateState(dspState)
            }
        }
    }

    private fun observeSoundEngineSnapshot() {
        scope.launch {
            var wasPlaying = false
            soundEngine.snapshot.collect { snap ->
                val isPlayingNow = snap.state == PlaybackState.PLAYING
                val isBufferingNow = snap.isBuffering ||
                    snap.state == PlaybackState.PREPARING ||
                    snap.state == PlaybackState.BUFFERING

                if (isPlayingNow) {
                    consecutiveAutoSkips = 0
                    retryAttempts = 0
                }

                val pos = snap.positionMs.coerceAtLeast(0L)
                if (pos > 0L) lastKnownGoodPositionMs = pos

                val now = System.currentTimeMillis()
                val minEmitGap = if (isFullPlayerVisible) 400L else 850L
                if (isUiForeground && (!isPlayingNow || now - lastPositionEmitAtMs >= minEmitGap || pos == 0L)) {
                    lastPositionEmitAtMs = now
                    _positionMs.value = pos
                }

                if (isPlayingNow) {
                    persistPositionIfNeeded(pos, force = false)
                } else if (wasPlaying && _state.value.currentSong != null) {
                    _positionMs.value = pos
                    persistPositionIfNeeded(pos, force = true)
                }
                wasPlaying = isPlayingNow

                val curUiState = _state.value
                val nextDuration = snap.durationMs.takeIf { it > 0L } ?: curUiState.durationMs
                val nextError = if (snap.state == PlaybackState.PLAYING) null else curUiState.playbackError
                if (curUiState.isPlaying != isPlayingNow ||
                    curUiState.isBuffering != isBufferingNow ||
                    curUiState.durationMs != nextDuration ||
                    curUiState.playbackError != nextError
                ) {
                    _state.update { cur ->
                        val resolvedDur = snap.durationMs.takeIf { it > 0L } ?: cur.durationMs
                        cur.copy(
                            isPlaying = isPlayingNow,
                            isBuffering = isBufferingNow,
                            durationMs = resolvedDur,
                            playbackError = if (snap.state == PlaybackState.PLAYING) null else cur.playbackError
                        )
                    }
                }

                // Lazy next-track preloading: defer resolving & buffering next stream until trailing ~22s + crossfade
                val curSong = _state.value.currentSong
                if (isPlayingNow && curSong != null && snap.currentTrack?.id == curSong.id &&
                    preQueuedForSongId != curSong.id &&
                    isWithinPreQueueWindow(curSong, pos, nextDuration)
                ) {
                    preQueuedForSongId = curSong.id
                    preQueueUpcomingTrack()
                }
            }
        }
    }

    private fun connectSessionService() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            { runCatching { future.get() } },
            MoreExecutors.directExecutor()
        )
    }

    private fun restoreLastSnapshot() {
        scope.launch {
            val snap = prefsStore.loadResumeSnapshot() ?: return@launch
            if (_state.value.currentSong == null) {
                val ctx = if (!snap.playingPlaylistId.isNullOrBlank() && !snap.playingPlaylistName.isNullOrBlank()) {
                    PlayingPlaylistContext(snap.playingPlaylistId, snap.playingPlaylistName)
                } else null
                lastKnownGoodPositionMs = snap.positionMs
                lastSavedPosMs = snap.positionMs
                _positionMs.value = snap.positionMs
                _state.update {
                    it.copy(
                        currentSong = snap.song,
                        queue = snap.queue.ifEmpty { listOf(snap.song) },
                        originalQueue = snap.queue.ifEmpty { listOf(snap.song) },
                        playingPlaylist = ctx,
                        durationMs = snap.song.durationSec * 1000L
                    )
                }
            }
        }
    }

    fun setUiForeground(foreground: Boolean) {
        if (isUiForeground == foreground) return
        isUiForeground = foreground
        soundEngine.setMonitorInteractive(foreground = foreground, fullPlayer = isFullPlayerVisible)
        val pos = soundEngine.snapshot.value.positionMs.coerceAtLeast(0L)
        if (pos > 0L) lastKnownGoodPositionMs = pos
        _positionMs.value = pos
        if (!foreground && _state.value.currentSong != null) {
            persistPositionIfNeeded(pos, force = true)
        }
    }

    fun setFullPlayerVisible(visible: Boolean) {
        if (isFullPlayerVisible == visible) return
        isFullPlayerVisible = visible
        soundEngine.setMonitorInteractive(foreground = isUiForeground, fullPlayer = visible)
        if (visible && isUiForeground) {
            _positionMs.value = soundEngine.snapshot.value.positionMs.coerceAtLeast(0L)
        }
    }

    private fun persistPositionIfNeeded(pos: Long, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force) {
            if (now - lastPosSavedAtMs < 30_000L) return
            if (lastSavedPosMs >= 0L && kotlin.math.abs(pos - lastSavedPosMs) < 1500L) return
        } else if (lastSavedPosMs >= 0L && kotlin.math.abs(pos - lastSavedPosMs) < 1000L) {
            return
        }
        lastSavedPosMs = pos
        lastPosSavedAtMs = now
        scope.launch(Dispatchers.IO) {
            prefsStore.saveResumePosition(pos)
        }
    }

    fun updateSoundEngineConfig(transform: (SoundEngineConfig) -> SoundEngineConfig) {
        val prev = soundEngine.config.value
        soundEngine.updateConfig(transform)
        val updated = soundEngine.config.value
        if (updated.crossfadeSeconds != prev.crossfadeSeconds ||
            updated.gaplessEnabled != prev.gaplessEnabled ||
            updated.skipSilenceEnabled != prev.skipSilenceEnabled
        ) {
            maybeRefreshPreQueue()
        }
        scope.launch(Dispatchers.IO) {
            prefsStore.saveSoundEngineConfig(updated)
        }
    }

    fun getEqualizerBands(): List<EqBandInfo> = soundEngine.getEqualizerBands()

    fun openSystemSoundAlive(): Boolean = soundEngine.openSystemSoundAlive()

    fun getFineVolume(): Int = soundEngine.getFineVolume()

    fun setFineVolume(level0To150: Int) = soundEngine.setFineVolume(level0To150)

    fun playSong(
        song: Song,
        queue: List<Song>? = null,
        playlistContext: PlayingPlaylistContext? = null
    ) {
        retryJob?.cancel()
        retryCountForSongId = null
        retryAttempts = 0
        consecutiveAutoSkips = 0
        lastKnownGoodPositionMs = 0L
        _positionMs.value = 0L

        val newQueue = (queue?.takeIf { it.isNotEmpty() }
            ?: _state.value.queue.takeIf { it.any { q -> q.id == song.id } }
            ?: listOf(song))
        val finalOriginal = queue?.takeIf { it.isNotEmpty() }
            ?: _state.value.originalQueue.takeIf { it.any { q -> q.id == song.id } }
            ?: newQueue

        _state.update {
            it.copy(
                currentSong = song,
                queue = if (it.shuffleEnabled) shuffleWithCurrentFirst(song, finalOriginal) else newQueue,
                originalQueue = finalOriginal,
                playingPlaylist = playlistContext ?: it.playingPlaylist,
                durationMs = song.durationSec * 1000L,
                playbackError = null
            )
        }
        playResolvedSong(song, autoPlay = true, forceRefresh = false, initialSeekMs = 0L)
    }

    fun togglePlayPause() {
        val active = _state.value.currentSong ?: return
        val snapState = soundEngine.snapshot.value.state
        if (snapState == PlaybackState.IDLE || soundEngine.snapshot.value.currentTrack == null) {
            playResolvedSong(
                active,
                autoPlay = true,
                forceRefresh = false,
                initialSeekMs = _positionMs.value
            )
            return
        }
        if (snapState == PlaybackState.COMPLETED) {
            soundEngine.seekTo(0L)
            soundEngine.play()
            return
        }
        soundEngine.togglePlayPause()
    }

    fun resumeOrPlay() {
        val active = _state.value.currentSong ?: return
        val snapState = soundEngine.snapshot.value.state
        if (snapState == PlaybackState.IDLE || soundEngine.snapshot.value.currentTrack == null) {
            playResolvedSong(
                active,
                autoPlay = true,
                forceRefresh = false,
                initialSeekMs = _positionMs.value
            )
            return
        }
        if (snapState == PlaybackState.COMPLETED) {
            soundEngine.seekTo(0L)
        }
        soundEngine.play()
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        lastKnownGoodPositionMs = clamped
        _positionMs.value = clamped
        soundEngine.seekTo(clamped)
    }

    fun skipNext() {
        consecutiveAutoSkips = 0
        skipNextInternal()
    }

    private fun skipNextInternal() {
        val cur = _state.value.currentSong ?: return
        val q = _state.value.queue
        if (q.isEmpty()) return
        val idx = q.indexOfFirst { it.id == cur.id }
        val nextIdx = if (idx < 0 || idx + 1 >= q.size) 0 else idx + 1
        playQueueItem(q[nextIdx])
    }

    fun skipPrevious() {
        val cur = _state.value.currentSong ?: return
        val currentPos = maxOf(soundEngine.snapshot.value.positionMs, _positionMs.value)
        if (currentPos > 3500L) {
            seekTo(0L)
            return
        }
        val q = _state.value.queue
        if (q.isEmpty()) return
        val idx = q.indexOfFirst { it.id == cur.id }
        val prevIdx = if (idx <= 0) q.lastIndex else idx - 1
        consecutiveAutoSkips = 0
        playQueueItem(q[prevIdx])
    }

    private fun playQueueItem(song: Song) {
        retryJob?.cancel()
        retryCountForSongId = null
        retryAttempts = 0
        lastKnownGoodPositionMs = 0L
        _positionMs.value = 0L
        _state.update {
            it.copy(
                currentSong = song,
                durationMs = song.durationSec * 1000L,
                playbackError = null
            )
        }
        playResolvedSong(song, autoPlay = true, forceRefresh = false, initialSeekMs = 0L)
    }

    fun toggleShuffle() {
        _state.update { s ->
            val nextShuffle = !s.shuffleEnabled
            val cur = s.currentSong
            val nextQueue = if (nextShuffle && cur != null) {
                shuffleWithCurrentFirst(cur, s.originalQueue)
            } else {
                s.originalQueue
            }
            s.copy(shuffleEnabled = nextShuffle, queue = nextQueue)
        }
        maybeRefreshPreQueue()
    }

    fun setRepeatMode(mode: RepeatMode) {
        _state.update { it.copy(repeatMode = mode) }
        maybeRefreshPreQueue()
    }

    fun cycleRepeatMode() {
        _state.update { s ->
            val nextMode = when (s.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            s.copy(repeatMode = nextMode)
        }
        maybeRefreshPreQueue()
    }

    fun addToQueue(song: Song) {
        _state.update { s ->
            if (s.queue.any { it.id == song.id }) return@update s
            s.copy(
                queue = s.queue + song,
                originalQueue = s.originalQueue + song
            )
        }
        maybeRefreshPreQueue()
    }

    private fun shuffleWithCurrentFirst(current: Song, base: List<Song>): List<Song> {
        val rest = base.filter { it.id != current.id }.shuffled()
        return listOf(current) + rest
    }

    private fun buildHeadersForHost(host: String): Map<String, String> {
        val lower = host.lowercase(Locale.US)
        return when {
            lower.contains("saavncdn.com") || lower.contains("jiosaavn.com") -> mapOf(
                "Referer" to "https://www.jiosaavn.com/",
                "Origin" to "https://www.jiosaavn.com"
            )
            lower.contains("gaana.com") || lower.contains("gaanacdn.com") ||
                lower.contains("akamaized.net") || lower.contains("akamaihd.net") -> mapOf(
                "Referer" to "https://gaana.com/",
                "Origin" to "https://gaana.com"
            )
            else -> emptyMap()
        }
    }

    private fun buildAudioTrackItem(song: Song): AudioTrackItem {
        val rawUrl = song.streamUrl.trim()
        val uri = if (rawUrl.startsWith("/")) {
            Uri.fromFile(File(rawUrl))
        } else {
            rawUrl.toUri()
        }
        val headers = if (uri.scheme?.lowercase(Locale.US) in listOf("http", "https")) {
            buildHeadersForHost(uri.host.orEmpty())
        } else {
            emptyMap()
        }
        return AudioTrackItem(
            id = song.id,
            title = song.title,
            artist = song.artist,
            uri = uri,
            durationMs = (song.durationSec * 1000L).coerceAtLeast(0L),
            headers = headers
        )
    }

    private fun onTrackEnded() {
        val s = _state.value
        val cur = s.currentSong ?: return
        if (s.repeatMode == RepeatMode.ONE) {
            soundEngine.seekTo(0L)
            soundEngine.play()
            return
        }
        val q = s.queue
        val idx = q.indexOfFirst { it.id == cur.id }
        if (idx >= 0 && idx + 1 < q.size) {
            playQueueItem(q[idx + 1])
        } else if (s.repeatMode == RepeatMode.ALL && q.isNotEmpty()) {
            playQueueItem(q.first())
        } else {
            _positionMs.value = 0L
            _state.update { it.copy(isPlaying = false, isBuffering = false) }
            soundEngine.seekTo(0L)
        }
    }

    private fun isWithinPreQueueWindow(song: Song, positionMs: Long, durationMs: Long): Boolean {
        val effectiveDurationMs = durationMs.takeIf { it > 0L } ?: (song.durationSec * 1000L)
        if (effectiveDurationMs <= 0L) return false
        val crossfadeMs = soundEngine.config.value.crossfadeSeconds * 1000L
        val leadWindowMs = (crossfadeMs + 22_000L).coerceAtLeast(22_000L)
        return (effectiveDurationMs - positionMs) <= leadWindowMs
    }

    private fun maybeRefreshPreQueue() {
        val cur = _state.value.currentSong ?: return
        val snap = soundEngine.snapshot.value
        val dur = snap.durationMs.takeIf { it > 0L } ?: _state.value.durationMs
        if (preQueuedForSongId == cur.id || isWithinPreQueueWindow(cur, snap.positionMs, dur)) {
            preQueuedForSongId = cur.id
            preQueueUpcomingTrack()
        }
    }

    private fun preQueueUpcomingTrack() {
        val snapshotState = _state.value
        val cur = snapshotState.currentSong ?: run {
            soundEngine.prepareNextTrack(null)
            return
        }
        if (snapshotState.repeatMode == RepeatMode.ONE) {
            soundEngine.prepareNextTrack(null)
            return
        }
        val q = snapshotState.queue
        if (q.size <= 1) {
            soundEngine.prepareNextTrack(null)
            return
        }

        val curIdx = q.indexOfFirst { it.id == cur.id }
        if (curIdx < 0) {
            soundEngine.prepareNextTrack(null)
            return
        }

        val nextIdx = curIdx + 1
        val resolvedIdx = when {
            nextIdx < q.size -> nextIdx
            snapshotState.repeatMode == RepeatMode.ALL -> 0
            else -> -1
        }
        if (resolvedIdx < 0 || q[resolvedIdx].id == cur.id) {
            soundEngine.prepareNextTrack(null)
            return
        }

        val candidate = q[resolvedIdx]
        preQueueJob?.cancel()
        preQueueJob = scope.launch {
            if (_state.value.currentSong?.id != cur.id) return@launch

            val cached = repository.getInstantCachedSong(candidate)
            val resolved = if (cached != null && cached.streamUrl.isNotBlank() &&
                !TamilMatching.isPreviewAudioUrl(cached.streamUrl)
            ) {
                cached
            } else {
                runCatching { repository.resolvePlayableSong(candidate, forceRefresh = false) }
                    .getOrNull()
            } ?: return@launch

            if (resolved.streamUrl.isBlank()) return@launch

            _state.update { s ->
                s.copy(
                    queue = s.queue.map { if (it.id == resolved.id) resolved else it },
                    originalQueue = s.originalQueue.map { if (it.id == resolved.id) resolved else it }
                )
            }

            if (_state.value.currentSong?.id == cur.id) {
                soundEngine.prepareNextTrack(buildAudioTrackItem(resolved))
            }
        }
    }

    private fun playResolvedSong(
        song: Song,
        autoPlay: Boolean,
        forceRefresh: Boolean,
        initialSeekMs: Long
    ) {
        resolveJob?.cancel()
        preQueueJob?.cancel()
        val instant = if (!forceRefresh) repository.getInstantCachedSong(song) else null
        val hasInstant = instant != null && instant.streamUrl.isNotBlank() &&
            !TamilMatching.isPreviewAudioUrl(instant.streamUrl)
        if (!hasInstant) {
            acquireTransitionWakeLock()
        }
        resolveJob = scope.launch {
            try {
                val resolved = if (hasInstant) {
                    instant!!
                } else {
                    _state.update { it.copy(isResolvingStream = true, playbackError = null) }
                    repository.resolvePlayableSong(song, forceRefresh = forceRefresh)
                }

                if (resolved.streamUrl.isBlank()) {
                    if (consecutiveAutoSkips < 3 && _state.value.queue.size > 1) {
                        consecutiveAutoSkips++
                        skipNextInternal()
                        return@launch
                    }
                    _state.update {
                        it.copy(
                            isResolvingStream = false,
                            isBuffering = false,
                            isPlaying = false,
                            playbackError = "Could not find a playable stream for \"${song.title}\"."
                        )
                    }
                    return@launch
                }

                _state.update { s ->
                    val updatedQueue = s.queue.map { if (it.id == resolved.id) resolved else it }
                    val updatedOrig = s.originalQueue.map { if (it.id == resolved.id) resolved else it }
                    s.copy(
                        currentSong = resolved,
                        queue = updatedQueue,
                        originalQueue = updatedOrig,
                        durationMs = resolved.durationSec * 1000L,
                        isResolvingStream = false,
                        playbackError = null
                    )
                }

                lastSavedPosMs = initialSeekMs
                lastPosSavedAtMs = System.currentTimeMillis()
                launch(Dispatchers.IO) {
                    repository.recordRecentSong(resolved)
                    prefsStore.saveResumeSnapshot(
                        song = resolved,
                        queue = _state.value.queue,
                        positionMs = initialSeekMs,
                        playlistContext = _state.value.playingPlaylist
                    )
                }

                preQueuedForSongId = null
                soundEngine.playTrack(
                    track = buildAudioTrackItem(resolved),
                    autoPlay = autoPlay,
                    initialPositionMs = initialSeekMs.coerceAtLeast(0L)
                )

                val trackDur = (resolved.durationSec * 1000L).coerceAtLeast(0L)
                if (trackDur > 0L && isWithinPreQueueWindow(resolved, initialSeekMs, trackDur)) {
                    preQueuedForSongId = resolved.id
                    preQueueUpcomingTrack()
                }
            } finally {
                releaseTransitionWakeLock()
            }
        }
    }

    fun release() {
        resolveJob?.cancel()
        preQueueJob?.cancel()
        retryJob?.cancel()
        releaseTransitionWakeLock()
        soundEngine.release()
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }
}
