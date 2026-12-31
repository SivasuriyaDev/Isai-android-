package com.example.audio

import android.content.ComponentName
import android.content.Context
import android.os.PowerManager
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    private val prefsStore: DspPreferencesStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var resolveJob: Job? = null
    private var preQueueJob: Job? = null
    private var retryJob: Job? = null

    private var retryCountForSongId: String? = null
    private var retryAttempts = 0
    private var consecutiveAutoSkips = 0
    private var lastKnownGoodPositionMs = 0L
    private var pendingAutoPlayResume = false
    private var isUiForeground = true
    private var isFullPlayerVisible = false
    private var lastSavedPosMs = -1L
    private var lastPosSavedAtMs = 0L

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

    fun setUiForeground(foreground: Boolean) {
        if (isUiForeground == foreground) return
        isUiForeground = foreground
        val controller = mediaController
        if (foreground) {
            if (controller != null) {
                val pos = controller.currentPosition.coerceAtLeast(0L)
                if (pos > 0L) lastKnownGoodPositionMs = pos
                _positionMs.value = pos
                if (controller.isPlaying) {
                    startProgressLoop()
                }
            }
        } else {
            progressJob?.cancel()
            progressJob = null
            if (_state.value.currentSong != null) {
                val pos = (controller?.currentPosition ?: _positionMs.value).coerceAtLeast(0L)
                if (pos > 0L) lastKnownGoodPositionMs = pos
                _positionMs.value = pos
                persistPositionIfNeeded(pos, force = true)
            }
        }
    }

    fun setFullPlayerVisible(visible: Boolean) {
        if (isFullPlayerVisible == visible) return
        isFullPlayerVisible = visible
        if (isUiForeground && mediaController?.isPlaying == true) {
            startProgressLoop()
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

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                consecutiveAutoSkips = 0
                if (isUiForeground) {
                    startProgressLoop()
                }
            } else {
                progressJob?.cancel()
                progressJob = null
                val pos = (mediaController?.currentPosition ?: _positionMs.value).coerceAtLeast(0L)
                if (pos > 0L) lastKnownGoodPositionMs = pos
                _positionMs.value = pos
                if (_state.value.currentSong != null) {
                    persistPositionIfNeeded(pos, force = true)
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.update { it.copy(isBuffering = true) }
                Player.STATE_READY -> {
                    retryAttempts = 0
                    val dur = controller.duration.takeIf { it > 0L }
                        ?: ((_state.value.currentSong?.durationSec ?: 210) * 1000L)
                    _state.update {
                        it.copy(isBuffering = false, durationMs = dur, playbackError = null)
                    }
                    // Keep upcoming tracks pre-appended natively in ExoPlayer for gapless background play.
                    preQueueUpcomingTracks()
                }
                Player.STATE_ENDED -> {
                    _state.update { it.copy(isBuffering = false) }
                    onTrackEnded()
                }
                Player.STATE_IDLE -> _state.update { it.copy(isBuffering = false) }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val itemId = mediaItem?.mediaId ?: return
            val s = _state.value
            if (s.currentSong?.id == itemId) return
            val nextSong = s.queue.firstOrNull { it.id == itemId } ?: return
            val controller = mediaController
            val dur = controller?.duration?.takeIf { it > 0L } ?: (nextSong.durationSec * 1000L)
            retryCountForSongId = null
            retryAttempts = 0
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

            // Immediately resolve and append the following track into ExoPlayer's native queue.
            preQueueUpcomingTracks()
        }

        override fun onPlayerError(error: PlaybackException) {
            val activeSong = _state.value.currentSong ?: return
            val controller = mediaController
            val resumePos = maxOf(
                controller?.currentPosition?.takeIf { it > 0L } ?: 0L,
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
                skipNextInternal(fromAutoError = true)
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
        connectController()
        restoreLastSnapshot()
        observeDspPreferences()
    }

    private fun observeDspPreferences() {
        scope.launch {
            prefsStore.dspStateFlow.collect { dspState ->
                NativeDspBridge.updateState(dspState)
            }
        }
    }

    private fun syncControllerRepeatMode(controller: MediaController?, mode: RepeatMode) {
        controller ?: return
        controller.repeatMode = when (mode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
    }

    private fun connectController() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { controller ->
                    mediaController = controller
                    controller.addListener(playerListener)
                    syncControllerRepeatMode(controller, _state.value.repeatMode)
                    if (pendingAutoPlayResume) {
                        pendingAutoPlayResume = false
                        _state.value.currentSong?.let {
                            playResolvedSong(
                                song = it,
                                autoPlay = true,
                                forceRefresh = false,
                                initialSeekMs = _positionMs.value
                            )
                        }
                    } else if (controller.currentMediaItem != null) {
                        preQueueUpcomingTracks()
                    }
                }
            },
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
        val controller = mediaController
        val active = _state.value.currentSong ?: return
        if (controller == null) {
            pendingAutoPlayResume = true
            return
        }
        if (controller.playbackState == Player.STATE_IDLE || controller.mediaItemCount == 0) {
            playResolvedSong(
                active,
                autoPlay = true,
                forceRefresh = false,
                initialSeekMs = _positionMs.value
            )
            return
        }
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
            }
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        lastKnownGoodPositionMs = clamped
        _positionMs.value = clamped
        mediaController?.seekTo(clamped)
    }

    fun skipNext() {
        consecutiveAutoSkips = 0
        skipNextInternal(fromAutoError = false)
    }

    private fun skipNextInternal(fromAutoError: Boolean) {
        val cur = _state.value.currentSong ?: return
        val q = _state.value.queue
        if (q.isEmpty()) return
        val idx = q.indexOfFirst { it.id == cur.id }
        val nextIdx = if (idx < 0 || idx + 1 >= q.size) 0 else idx + 1
        val target = q[nextIdx]

        // If the next item is already buffered in ExoPlayer, skip natively for instant playback!
        val controller = mediaController
        if (!fromAutoError && controller != null) {
            val nextMediaIdx = controller.currentMediaItemIndex + 1
            if (nextMediaIdx in 0 until controller.mediaItemCount &&
                controller.getMediaItemAt(nextMediaIdx).mediaId == target.id
            ) {
                retryJob?.cancel()
                retryCountForSongId = null
                retryAttempts = 0
                lastKnownGoodPositionMs = 0L
                _positionMs.value = 0L
                controller.seekTo(nextMediaIdx, 0L)
                controller.playWhenReady = true
                return
            }
        }
        playQueueItem(target)
    }

    fun skipPrevious() {
        val cur = _state.value.currentSong ?: return
        val controller = mediaController
        if ((controller?.currentPosition ?: _positionMs.value) > 3500L) {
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
        rebuildUpcomingExoItemsOnly()
        preQueueUpcomingTracks()
    }

    fun cycleRepeatMode() {
        var nextMode = RepeatMode.OFF
        _state.update { s ->
            nextMode = when (s.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            s.copy(repeatMode = nextMode)
        }
        syncControllerRepeatMode(mediaController, nextMode)
        preQueueUpcomingTracks()
    }

    fun addToQueue(song: Song) {
        _state.update { s ->
            if (s.queue.any { it.id == song.id }) return@update s
            s.copy(
                queue = s.queue + song,
                originalQueue = s.originalQueue + song
            )
        }
        preQueueUpcomingTracks()
    }

    private fun shuffleWithCurrentFirst(current: Song, base: List<Song>): List<Song> {
        val rest = base.filter { it.id != current.id }.shuffled()
        return listOf(current) + rest
    }

    private fun rebuildUpcomingExoItemsOnly() {
        val controller = mediaController ?: return
        val curIdx = controller.currentMediaItemIndex
        val count = controller.mediaItemCount
        if (curIdx >= 0 && curIdx + 1 < count) {
            controller.removeMediaItems(curIdx + 1, count)
        }
    }

    private fun buildMediaItem(song: Song): MediaItem {
        val metaBuilder = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
        if (song.imageUrl.isNotBlank()) {
            runCatching { song.imageUrl.toUri() }.onSuccess { metaBuilder.setArtworkUri(it) }
        }
        val itemBuilder = MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(song.streamUrl)
            .setMediaMetadata(metaBuilder.build())
        if (song.streamUrl.contains(".m3u8", ignoreCase = true)) {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return itemBuilder.build()
    }

    private fun onTrackEnded() {
        val s = _state.value
        val cur = s.currentSong ?: return
        if (s.repeatMode == RepeatMode.ONE) {
            seekTo(0L)
            mediaController?.play()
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
            _state.update { it.copy(isPlaying = false) }
            mediaController?.seekTo(0L)
            mediaController?.pause()
        }
    }

    private fun preQueueUpcomingTracks() {
        val controller = mediaController ?: return
        val snapshotState = _state.value
        val cur = snapshotState.currentSong ?: return
        val q = snapshotState.queue
        if (q.size <= 1) return

        val curIdx = q.indexOfFirst { it.id == cur.id }
        if (curIdx < 0) return

        val upcomingCandidates = buildList<Song> {
            for (offset in 1..2) {
                val targetIdx = curIdx + offset
                val resolvedIdx = when {
                    targetIdx < q.size -> targetIdx
                    snapshotState.repeatMode == RepeatMode.ALL -> targetIdx % q.size
                    else -> -1
                }
                if (resolvedIdx >= 0 && q[resolvedIdx].id != cur.id && none { it.id == q[resolvedIdx].id }) {
                    add(q[resolvedIdx])
                }
            }
        }
        if (upcomingCandidates.isEmpty()) return

        preQueueJob?.cancel()
        preQueueJob = scope.launch {
            for (candidate in upcomingCandidates) {
                // Re-check queue & ExoPlayer state before resolving/appending
                val activeCur = _state.value.currentSong ?: return@launch
                if (activeCur.id != cur.id) return@launch

                val alreadyQueued = (0 until controller.mediaItemCount).any { idx ->
                    idx > controller.currentMediaItemIndex &&
                        controller.getMediaItemAt(idx).mediaId == candidate.id
                }
                if (alreadyQueued) continue

                val cached = repository.getInstantCachedSong(candidate)
                val resolved = if (cached != null && cached.streamUrl.isNotBlank() &&
                    !TamilMatching.isPreviewAudioUrl(cached.streamUrl)
                ) {
                    cached
                } else {
                    runCatching { repository.resolvePlayableSong(candidate, forceRefresh = false) }
                        .getOrNull()
                } ?: continue

                if (resolved.streamUrl.isBlank()) continue

                // Update queue metadata silently with enriched stream/art
                _state.update { s ->
                    s.copy(
                        queue = s.queue.map { if (it.id == resolved.id) resolved else it },
                        originalQueue = s.originalQueue.map { if (it.id == resolved.id) resolved else it }
                    )
                }

                // Append into ExoPlayer's native playlist ONLY if the queue head still matches
                if (_state.value.currentSong?.id == cur.id) {
                    val stillMissing = (0 until controller.mediaItemCount).none { idx ->
                        idx > controller.currentMediaItemIndex &&
                            controller.getMediaItemAt(idx).mediaId == resolved.id
                    }
                    if (stillMissing) {
                        controller.addMediaItem(buildMediaItem(resolved))
                    }
                }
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
                        skipNextInternal(fromAutoError = true)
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

                // Update queue and currentSong with enriched artwork/bitrate/stream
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

                val controller = mediaController
                if (controller == null) {
                    pendingAutoPlayResume = autoPlay
                    return@launch
                }

                syncControllerRepeatMode(controller, _state.value.repeatMode)
                controller.setMediaItem(buildMediaItem(resolved), initialSeekMs.coerceAtLeast(0L))
                controller.prepare()
                controller.playWhenReady = autoPlay

                // Pre-resolve & append the next 2 tracks natively into ExoPlayer for seamless
                // background / lock-screen transitions.
                preQueueUpcomingTracks()
            } finally {
                releaseTransitionWakeLock()
            }
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        if (!isUiForeground) return
        progressJob = scope.launch {
            while (isActive && isUiForeground) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    if (pos > 0L) lastKnownGoodPositionMs = pos
                    _positionMs.value = pos
                    val dur = controller.duration.takeIf { it > 0L }
                    if (dur != null && dur != _state.value.durationMs) {
                        _state.update { it.copy(durationMs = dur) }
                    }
                    persistPositionIfNeeded(pos, force = false)
                }
                delay(if (isFullPlayerVisible) 500L else 1000L)
            }
        }
    }

    fun release() {
        progressJob?.cancel()
        resolveJob?.cancel()
        preQueueJob?.cancel()
        retryJob?.cancel()
        releaseTransitionWakeLock()
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }
}
