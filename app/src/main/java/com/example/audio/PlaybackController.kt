package com.example.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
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
    val positionMs: Long = 0L,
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

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var resolveJob: Job? = null
    private var retryAttemptedForSongId: String? = null
    private var pendingAutoPlayResume = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startProgressLoop()
            } else {
                progressJob?.cancel()
                val pos = mediaController?.currentPosition ?: _state.value.positionMs
                _state.value.currentSong?.let { song ->
                    scope.launch(Dispatchers.IO) {
                        prefsStore.saveResumePosition(pos)
                    }
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.update { it.copy(isBuffering = true) }
                Player.STATE_READY -> {
                    val dur = controller.duration.takeIf { it > 0L }
                        ?: ((_state.value.currentSong?.durationSec ?: 210) * 1000L)
                    _state.update { it.copy(isBuffering = false, durationMs = dur, playbackError = null) }
                }
                Player.STATE_ENDED -> {
                    _state.update { it.copy(isBuffering = false) }
                    onTrackEnded()
                }
                Player.STATE_IDLE -> _state.update { it.copy(isBuffering = false) }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val activeSong = _state.value.currentSong
            if (activeSong != null && retryAttemptedForSongId != activeSong.id) {
                retryAttemptedForSongId = activeSong.id
                playResolvedSong(activeSong, autoPlay = true, forceRefresh = true, initialSeekMs = 0L)
            } else {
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

    private fun connectController() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { controller ->
                    mediaController = controller
                    controller.addListener(playerListener)
                    if (pendingAutoPlayResume) {
                        pendingAutoPlayResume = false
                        _state.value.currentSong?.let {
                            playResolvedSong(it, autoPlay = true, forceRefresh = false, initialSeekMs = _state.value.positionMs)
                        }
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
                _state.update {
                    it.copy(
                        currentSong = snap.song,
                        queue = snap.queue.ifEmpty { listOf(snap.song) },
                        originalQueue = snap.queue.ifEmpty { listOf(snap.song) },
                        playingPlaylist = ctx,
                        positionMs = snap.positionMs,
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
        retryAttemptedForSongId = null
        val newQueue = (queue?.takeIf { it.isNotEmpty() } ?: _state.value.queue.takeIf { it.any { q -> q.id == song.id } } ?: listOf(song))
        val finalOriginal = queue?.takeIf { it.isNotEmpty() } ?: _state.value.originalQueue.takeIf { it.any { q -> q.id == song.id } } ?: newQueue

        _state.update {
            it.copy(
                currentSong = song,
                queue = if (it.shuffleEnabled) shuffleWithCurrentFirst(song, finalOriginal) else newQueue,
                originalQueue = finalOriginal,
                playingPlaylist = playlistContext ?: it.playingPlaylist,
                positionMs = 0L,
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
                initialSeekMs = _state.value.positionMs
            )
            return
        }
        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _state.update { it.copy(positionMs = clamped) }
        mediaController?.seekTo(clamped)
    }

    fun skipNext() {
        val cur = _state.value.currentSong ?: return
        val q = _state.value.queue
        if (q.isEmpty()) return
        val idx = q.indexOfFirst { it.id == cur.id }
        val nextIdx = if (idx < 0 || idx + 1 >= q.size) 0 else idx + 1
        playQueueItem(q[nextIdx])
    }

    fun skipPrevious() {
        val cur = _state.value.currentSong ?: return
        val controller = mediaController
        if ((controller?.currentPosition ?: _state.value.positionMs) > 3500L) {
            seekTo(0L)
            return
        }
        val q = _state.value.queue
        if (q.isEmpty()) return
        val idx = q.indexOfFirst { it.id == cur.id }
        val prevIdx = if (idx <= 0) q.lastIndex else idx - 1
        playQueueItem(q[prevIdx])
    }

    private fun playQueueItem(song: Song) {
        retryAttemptedForSongId = null
        _state.update {
            it.copy(
                currentSong = song,
                positionMs = 0L,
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
    }

    fun cycleRepeatMode() {
        _state.update { s ->
            val next = when (s.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            s.copy(repeatMode = next)
        }
    }

    fun addToQueue(song: Song) {
        _state.update { s ->
            if (s.queue.any { it.id == song.id }) return@update s
            s.copy(
                queue = s.queue + song,
                originalQueue = s.originalQueue + song
            )
        }
    }

    private fun shuffleWithCurrentFirst(current: Song, base: List<Song>): List<Song> {
        val rest = base.filter { it.id != current.id }.shuffled()
        return listOf(current) + rest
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
            _state.update { it.copy(isPlaying = false, positionMs = 0L) }
            mediaController?.seekTo(0L)
            mediaController?.pause()
        }
    }

    private fun playResolvedSong(
        song: Song,
        autoPlay: Boolean,
        forceRefresh: Boolean,
        initialSeekMs: Long
    ) {
        resolveJob?.cancel()
        resolveJob = scope.launch {
            val instant = if (!forceRefresh) repository.getInstantCachedSong(song) else null
            val resolved = if (instant != null && instant.streamUrl.isNotBlank() && !TamilMatching.isPreviewAudioUrl(instant.streamUrl)) {
                instant
            } else {
                _state.update { it.copy(isResolvingStream = true, playbackError = null) }
                repository.resolvePlayableSong(song, forceRefresh = forceRefresh)
            }
            if (resolved.streamUrl.isBlank()) {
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
                    isResolvingStream = false
                )
            }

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

            val metaBuilder = MediaMetadata.Builder()
                .setTitle(resolved.title)
                .setArtist(resolved.artist)
                .setAlbumTitle(resolved.album)
            if (resolved.imageUrl.isNotBlank()) {
                runCatching { Uri.parse(resolved.imageUrl) }.onSuccess { metaBuilder.setArtworkUri(it) }
            }

            val itemBuilder = MediaItem.Builder()
                .setMediaId(resolved.id)
                .setUri(resolved.streamUrl)
                .setMediaMetadata(metaBuilder.build())
            if (resolved.streamUrl.contains(".m3u8", ignoreCase = true)) {
                itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            val item = itemBuilder.build()

            controller.setMediaItem(item, initialSeekMs)
            controller.prepare()
            controller.playWhenReady = autoPlay

            // Pre-resolve the next track silently in background for instant transitions
            val q = _state.value.queue
            val idx = q.indexOfFirst { it.id == resolved.id }
            if (idx >= 0 && idx + 1 < q.size) {
                val nextSong = q[idx + 1]
                if (nextSong.streamUrl.isBlank()) {
                    launch(Dispatchers.IO) {
                        repository.resolvePlayableSong(nextSong, forceRefresh = false)
                    }
                }
            }
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.update { it.copy(positionMs = pos, durationMs = dur) }
                    tickCount++
                    if (tickCount % 10 == 0) {
                        launch(Dispatchers.IO) { prefsStore.saveResumePosition(pos) }
                    }
                }
                delay(400L)
            }
        }
    }

    fun release() {
        progressJob?.cancel()
        resolveJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }
}
