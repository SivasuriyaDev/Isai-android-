package com.soundengine.player

import android.content.Context
import com.soundengine.audio.AudioFocusCallback
import com.soundengine.audio.AudioFocusController
import com.soundengine.audio.CrossfadeFadeController
import com.soundengine.config.AudioTrackItem
import com.soundengine.config.PlaybackBackend
import com.soundengine.config.PlaybackState
import com.soundengine.config.SoundEngineConfig
import com.soundengine.config.SoundEngineSnapshot
import com.soundengine.dsp.EqBandInfo
import com.soundengine.dsp.SilenceBounds
import com.soundengine.dsp.SilenceDetector
import com.soundengine.dsp.SoundAliveController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Callback for queue advancement when the active track finishes or crossfades into the next track.
 */
interface SoundEngineListener {
    fun onTrackTransitioned(newCurrentTrack: AudioTrackItem)
    fun onPlaybackCompleted()
    fun onError(message: String)
}

/**
 * SamsungStyleSoundEngine (v2 — Dual Backend: MediaPlayer + Media3 ExoPlayer):
 * A clean, self-contained Android audio engine recreated from Samsung Music's architecture.
 *
 * Core features:
 * - **Dual-Backend Routing**: Auto-selects [MediaPlayerBackend] for local files (native gapless)
 *   and [ExoPlayerBackend] for online MP3/HLS/DASH streams (or force either via [PlaybackBackend]).
 * - **Equal-Power Crossfade** (1..12s) across local-to-local, stream-to-stream, or mixed transitions.
 * - **Skip Silence**: Uses Media3 ExoPlayer's real-time audio processor for streams, and
 *   [SilenceDetector] PCM RMS scanning for local MediaPlayer files.
 * - **Play Speed** (0.5x..2.0x) with pitch preservation.
 * - **SoundAlive / AudioFX DSP** (5-band EQ presets, BassBoost, 3D Virtualizer, Smart Volume).
 * - **Audio Focus**, transient ducking, becoming-noisy auto-pause, and Samsung Fine Volume.
 */
class SamsungStyleSoundEngine(
    context: Context,
    initialConfig: SoundEngineConfig = SoundEngineConfig(),
    private var listener: SoundEngineListener? = null
) : AudioFocusCallback {

    private val appContext = context.applicationContext
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val focusController = AudioFocusController(appContext, this)
    private val fadeController = CrossfadeFadeController(engineScope)
    private val soundAliveController = SoundAliveController(appContext)
    private val silenceDetector = SilenceDetector()

    private val _config = MutableStateFlow(initialConfig.validated())
    val config: StateFlow<SoundEngineConfig> = _config.asStateFlow()

    private val _snapshot = MutableStateFlow(SoundEngineSnapshot())
    val snapshot: StateFlow<SoundEngineSnapshot> = _snapshot.asStateFlow()

    private var currentPlayer: AudioBackendPlayer? = null
    private var nextPlayer: AudioBackendPlayer? = null
    private var currentTrack: AudioTrackItem? = null
    private var nextTrack: AudioTrackItem? = null

    private var currentSilenceBounds: SilenceBounds? = null
    private var nextSilenceBounds: SilenceBounds? = null
    private var isCrossfading: Boolean = false
    private var isDucked: Boolean = false
    private var isNextPrepared: Boolean = false

    private var monitorJob: Job? = null
    private var silenceScanJob: Job? = null
    private var nextSilenceScanJob: Job? = null

    @Volatile
    private var monitorForeground: Boolean = true

    @Volatile
    private var monitorFullPlayer: Boolean = false

    fun setMonitorInteractive(foreground: Boolean, fullPlayer: Boolean) {
        val wasForeground = monitorForeground
        monitorForeground = foreground
        monitorFullPlayer = fullPlayer
        if (!wasForeground && foreground && currentPlayer?.isPlaying() == true) {
            // Wake immediately when UI returns to foreground so seekbar/time snaps fresh
            startMonitor()
        }
    }

    fun setListener(soundEngineListener: SoundEngineListener?) {
        this.listener = soundEngineListener
    }

    private fun masterGain(): Float = if (isDucked) 0.22f else 1.0f

    /**
     * Loads and optionally starts playing [track].
     */
    fun playTrack(track: AudioTrackItem, autoPlay: Boolean = true, initialPositionMs: Long = 0L) {
        fadeController.cancelAll()
        stopMonitor()
        silenceScanJob?.cancel()
        nextSilenceScanJob?.cancel()
        releaseNextPlayer()
        releaseCurrentPlayer()

        isCrossfading = false
        currentTrack = track
        nextTrack = null
        currentSilenceBounds = null
        nextSilenceBounds = null

        val backend = createBackendFor(track)
        currentPlayer = backend

        _snapshot.update {
            it.copy(
                state = PlaybackState.PREPARING,
                currentTrack = track,
                nextTrack = null,
                positionMs = initialPositionMs.coerceAtLeast(0L),
                durationMs = track.durationMs,
                isBuffering = track.isRemoteStream,
                isCrossfading = false,
                activePlaybackBackend = backend.backendName,
                errorMessage = null
            )
        }

        backend.prepare(
            track = track,
            onPrepared = { durationMs, sessionId ->
                if (backend !== currentPlayer) return@prepare
                val cfg = _config.value
                backend.setPlaySpeed(cfg.playSpeed)
                if (backend.supportsNativeSkipSilence) {
                    backend.setNativeSkipSilence(cfg.skipSilenceEnabled)
                }
                if (sessionId > 0) {
                    soundAliveController.attachToSession(sessionId, cfg)
                }

                val safeInitialPos = if (initialPositionMs > 0L) {
                    if (durationMs > 0L) initialPositionMs.coerceIn(0L, durationMs) else initialPositionMs
                } else {
                    0L
                }
                if (safeInitialPos > 0L) {
                    backend.seekTo(safeInitialPos)
                }

                _snapshot.update {
                    it.copy(
                        positionMs = safeInitialPos,
                        durationMs = durationMs,
                        isBuffering = false,
                        audioSessionId = sessionId,
                        activeDspBackend = soundAliveController.activeBackendName
                    )
                }

                if (cfg.skipSilenceEnabled && !backend.supportsNativeSkipSilence && !track.isRemoteStream) {
                    scanCurrentTrackSilence(track, backend)
                }

                if (autoPlay) {
                    startPlaybackInternal(backend, fadeIn = true)
                } else {
                    _snapshot.update { it.copy(state = PlaybackState.PAUSED) }
                }

                nextTrack?.let { prepareNextTrack(it) }
            },
            onAudioSessionIdChanged = { newSessionId ->
                if (backend === currentPlayer && newSessionId > 0) {
                    soundAliveController.attachToSession(newSessionId, _config.value)
                    _snapshot.update {
                        it.copy(
                            audioSessionId = newSessionId,
                            activeDspBackend = soundAliveController.activeBackendName
                        )
                    }
                }
            },
            onBufferingChanged = { buffering ->
                if (backend === currentPlayer) {
                    _snapshot.update { snap ->
                        val nextState = when {
                            buffering && snap.state == PlaybackState.PLAYING -> PlaybackState.BUFFERING
                            !buffering && snap.state == PlaybackState.BUFFERING -> PlaybackState.PLAYING
                            else -> snap.state
                        }
                        snap.copy(isBuffering = buffering, state = nextState)
                    }
                }
            },
            onCompletion = {
                if (backend === currentPlayer) handlePrimaryCompletion()
            },
            onError = { message ->
                if (backend === currentPlayer) handleEngineError(message)
            }
        )
    }

    /**
     * Preloads [track] into the secondary backend for Gapless or Crossfade transition.
     */
    fun prepareNextTrack(track: AudioTrackItem?) {
        nextSilenceScanJob?.cancel()
        releaseNextPlayer()
        nextTrack = track
        nextSilenceBounds = null
        isNextPrepared = false

        _snapshot.update { it.copy(nextTrack = track) }
        if (track == null) return

        val backend = createBackendFor(track)
        nextPlayer = backend

        backend.prepare(
            track = track,
            onPrepared = { _, _ ->
                if (backend !== nextPlayer) return@prepare
                isNextPrepared = true
                val cfg = _config.value
                backend.setPlaySpeed(cfg.playSpeed)
                if (backend.supportsNativeSkipSilence) {
                    backend.setNativeSkipSilence(cfg.skipSilenceEnabled)
                }

                // Native hardware gapless when both primary & next are MediaPlayer and crossfade == 0
                if (cfg.crossfadeSeconds == 0 && cfg.gaplessEnabled && !cfg.skipSilenceEnabled) {
                    currentPlayer?.setNextGaplessBackend(backend)
                }

                if (cfg.skipSilenceEnabled && !backend.supportsNativeSkipSilence && !track.isRemoteStream) {
                    nextSilenceScanJob = engineScope.launch {
                        nextSilenceBounds = silenceDetector.detectSilenceBounds(
                            appContext,
                            track.uri,
                            cfg.silenceThresholdDb
                        )
                    }
                }
            },
            onAudioSessionIdChanged = { /* Attached upon promotion */ },
            onBufferingChanged = { /* Pre-buffering silently */ },
            onCompletion = {
                if (backend === currentPlayer) handlePrimaryCompletion()
            },
            onError = {
                if (backend === nextPlayer) releaseNextPlayer()
            }
        )
    }

    fun play() {
        val player = currentPlayer ?: return
        if (player.isPlaying()) return
        startPlaybackInternal(player, fadeIn = true)
    }

    fun pause() {
        val player = currentPlayer ?: return
        if (!player.isPlaying()) return
        val fadeMs = _config.value.fadeOnPlayPauseMs
        fadeController.fadeVolume(player, masterGain(), 0f, fadeMs) {
            player.pause()
            stopMonitor()
            _snapshot.update { it.copy(state = PlaybackState.PAUSED) }
        }
    }

    fun togglePlayPause() {
        val st = _snapshot.value.state
        if (st == PlaybackState.PLAYING || st == PlaybackState.BUFFERING) pause() else play()
    }

    fun seekTo(positionMs: Long) {
        val player = currentPlayer ?: return
        player.seekTo(positionMs)
        _snapshot.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    /**
     * Updates any sound engine setting live (Backend preference, Crossfade, Skip Silence,
     * Play Speed, EQ, BassBoost, Virtualizer, Smart Volume).
     */
    fun updateConfig(transform: (SoundEngineConfig) -> SoundEngineConfig) {
        val updated = transform(_config.value).validated()
        val previous = _config.value
        _config.value = updated

        if (updated.playSpeed != previous.playSpeed) {
            currentPlayer?.setPlaySpeed(updated.playSpeed)
            nextPlayer?.setPlaySpeed(updated.playSpeed)
        }

        soundAliveController.applyConfig(updated)

        if (updated.skipSilenceEnabled != previous.skipSilenceEnabled) {
            currentPlayer?.let { cur ->
                if (cur.supportsNativeSkipSilence) {
                    cur.setNativeSkipSilence(updated.skipSilenceEnabled)
                } else if (updated.skipSilenceEnabled) {
                    val track = currentTrack
                    if (track != null && !track.isRemoteStream) {
                        scanCurrentTrackSilence(track, cur)
                    }
                }
            }
            nextPlayer?.let { nxt ->
                if (nxt.supportsNativeSkipSilence) {
                    nxt.setNativeSkipSilence(updated.skipSilenceEnabled)
                }
            }
        }

        if (updated.crossfadeSeconds != previous.crossfadeSeconds ||
            updated.gaplessEnabled != previous.gaplessEnabled ||
            updated.skipSilenceEnabled != previous.skipSilenceEnabled
        ) {
            val cur = currentPlayer
            val nxt = nextPlayer
            if (cur != null && nxt != null && isNextPrepared) {
                val useNativeGapless =
                    updated.crossfadeSeconds == 0 && updated.gaplessEnabled && !updated.skipSilenceEnabled
                cur.setNextGaplessBackend(if (useNativeGapless) nxt else null)
            }
        }
    }

    fun getEqualizerBands(): List<EqBandInfo> = soundAliveController.getBandInfoList()

    fun openSystemSoundAlive(): Boolean {
        val sessionId = currentPlayer?.audioSessionId() ?: return false
        if (sessionId == 0) return false
        return soundAliveController.openSystemSoundAliveUi(sessionId)
    }

    fun getFineVolume(): Int = focusController.getFineMediaVolume()

    fun setFineVolume(level0To150: Int) = focusController.setFineMediaVolume(level0To150)

    fun release() {
        fadeController.cancelAll()
        stopMonitor()
        silenceScanJob?.cancel()
        nextSilenceScanJob?.cancel()
        releaseNextPlayer()
        releaseCurrentPlayer()
        soundAliveController.release()
        focusController.abandonFocus()
        engineScope.cancel()
        _snapshot.value = SoundEngineSnapshot(state = PlaybackState.IDLE)
    }

    // --- AudioFocusCallback ---

    override fun onPlayByAudioFocus() {
        play()
    }

    override fun onPauseByAudioFocus(permanent: Boolean) {
        val player = currentPlayer ?: return
        if (player.isPlaying()) {
            player.pause()
            stopMonitor()
            _snapshot.update { it.copy(state = PlaybackState.PAUSED) }
        }
        if (permanent) focusController.abandonFocus()
    }

    override fun onDuckVolume(ducked: Boolean) {
        isDucked = ducked
        val player = currentPlayer ?: return
        if (!isCrossfading) {
            fadeController.fadeVolume(
                player = player,
                fromVol = if (ducked) 1.0f else 0.22f,
                toVol = masterGain(),
                durationMs = 150L
            )
        }
    }

    override fun onBecomingNoisy() {
        pause()
    }

    // --- Internal Helpers ---

    private fun createBackendFor(track: AudioTrackItem): AudioBackendPlayer {
        val useExo = when (_config.value.preferredBackend) {
            PlaybackBackend.EXO_PLAYER -> true
            PlaybackBackend.MEDIA_PLAYER -> false
            PlaybackBackend.AUTO -> track.isRemoteStream
        }
        return if (useExo) {
            ExoPlayerBackend(appContext)
        } else {
            MediaPlayerBackend(appContext, focusController.musicAudioAttributes)
        }
    }

    private fun startPlaybackInternal(player: AudioBackendPlayer, fadeIn: Boolean) {
        if (!focusController.requestFocus()) {
            handleEngineError("Audio focus request was denied.")
            return
        }
        val targetGain = masterGain()
        val fadeMs = if (fadeIn) _config.value.fadeOnPlayPauseMs else 0L

        if (fadeMs > 0L) player.setVolume(0f) else player.setVolume(targetGain)
        player.start()
        if (fadeMs > 0L) {
            fadeController.fadeVolume(player, 0f, targetGain, fadeMs)
        }
        _snapshot.update { it.copy(state = PlaybackState.PLAYING) }
        startMonitor()
    }

    private fun scanCurrentTrackSilence(track: AudioTrackItem, player: AudioBackendPlayer) {
        silenceScanJob?.cancel()
        silenceScanJob = engineScope.launch {
            val bounds = silenceDetector.detectSilenceBounds(
                appContext,
                track.uri,
                _config.value.silenceThresholdDb
            )
            currentSilenceBounds = bounds
            if (bounds != null && bounds.hasLeadingSilence) {
                if (player.currentPositionMs() < bounds.startAudioMs) {
                    seekTo(bounds.startAudioMs)
                }
            }
        }
    }

    private fun startMonitor() {
        monitorJob?.cancel()
        monitorJob = engineScope.launch {
            while (isActive) {
                val player = currentPlayer
                var nextDelayMs = if (monitorForeground) 800L else 3_500L
                if (player != null && player.isPlaying()) {
                    val pos = player.currentPositionMs()
                    val dur = player.durationMs()
                    _snapshot.update { cur ->
                        if (cur.positionMs == pos && cur.durationMs == dur) cur
                        else cur.copy(positionMs = pos, durationMs = dur)
                    }
                    checkTransitionTrigger(pos, dur)
                    nextDelayMs = computeNextMonitorDelayMs(pos, dur)
                }
                delay(nextDelayMs)
            }
        }
    }

    private fun computeNextMonitorDelayMs(positionMs: Long, durationMs: Long): Long {
        val cfg = _config.value
        val cur = currentPlayer
        val useLocalTrim = cfg.skipSilenceEnabled &&
            cur != null &&
            !cur.supportsNativeSkipSilence &&
            currentSilenceBounds != null

        val effectiveEndMs = if (useLocalTrim && durationMs > 0L) {
            currentSilenceBounds!!.endAudioMs.coerceAtMost(durationMs)
        } else {
            durationMs
        }

        val remainingMs = if (effectiveEndMs > 0L) {
            (effectiveEndMs - positionMs).coerceAtLeast(0L)
        } else {
            Long.MAX_VALUE
        }

        val crossfadeMs = cfg.crossfadeSeconds * 1000L
        val transitionWindowMs = maxOf(crossfadeMs, if (useLocalTrim) 500L else 0L)

        // Tight polling near crossfade / local-silence end so transitions execute accurately
        if (transitionWindowMs > 0L && remainingMs <= transitionWindowMs + 1_200L) {
            return if (isCrossfading) 200L else 250L
        }

        if (!monitorForeground) {
            val preQueueLeadMs = if (nextTrack == null && !isNextPrepared) 24_000L else Long.MAX_VALUE
            val nextPreQueueWaitMs = if (preQueueLeadMs != Long.MAX_VALUE && remainingMs > preQueueLeadMs) {
                remainingMs - preQueueLeadMs
            } else {
                Long.MAX_VALUE
            }
            val nextTransitionWaitMs = if (transitionWindowMs > 0L && remainingMs > transitionWindowMs + 500L) {
                remainingMs - transitionWindowMs - 500L
            } else {
                Long.MAX_VALUE
            }
            val nextEventMs = minOf(nextPreQueueWaitMs, nextTransitionWaitMs)
            return if (nextEventMs == Long.MAX_VALUE) {
                3_500L
            } else {
                nextEventMs.coerceIn(300L, 3_500L)
            }
        }

        return if (monitorFullPlayer) 350L else 800L
    }

    private fun stopMonitor() {
        monitorJob?.cancel()
        monitorJob = null
    }

    private fun checkTransitionTrigger(positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L || isCrossfading) return

        val cfg = _config.value
        val curBackend = currentPlayer ?: return
        val useLocalTrim = cfg.skipSilenceEnabled && !curBackend.supportsNativeSkipSilence && currentSilenceBounds != null

        val effectiveEndMs = if (useLocalTrim) {
            currentSilenceBounds!!.endAudioMs.coerceAtMost(durationMs)
        } else {
            durationMs
        }

        val remainingMs = effectiveEndMs - positionMs
        val crossfadeMs = cfg.crossfadeSeconds * 1000L

        if (crossfadeMs > 0L && nextPlayer != null && isNextPrepared && remainingMs <= crossfadeMs) {
            triggerCrossfadeTransition(crossfadeMs.coerceAtMost(remainingMs.coerceAtLeast(300L)))
            return
        }

        if (useLocalTrim && currentSilenceBounds?.hasTrailingSilence == true && remainingMs <= 120L) {
            if (nextPlayer != null && isNextPrepared) {
                promoteNextPlayerImmediately()
            } else {
                handlePrimaryCompletion()
            }
        }
    }

    private fun triggerCrossfadeTransition(actualDurationMs: Long) {
        val outgoing = currentPlayer ?: return
        val incoming = nextPlayer ?: return
        val upcomingTrack = nextTrack ?: return

        isCrossfading = true
        _snapshot.update { it.copy(isCrossfading = true) }

        if (_config.value.skipSilenceEnabled && !incoming.supportsNativeSkipSilence) {
            nextSilenceBounds?.let { bounds ->
                if (bounds.hasLeadingSilence) incoming.seekTo(bounds.startAudioMs)
            }
        }

        incoming.setVolume(0f)
        incoming.start()

        fadeController.startCrossfade(
            outgoing = outgoing,
            incoming = incoming,
            durationMs = actualDurationMs,
            masterGainProvider = { masterGain() }
        ) {
            finishTransitionToIncoming(outgoing, incoming, upcomingTrack)
        }
    }

    private fun promoteNextPlayerImmediately() {
        val outgoing = currentPlayer ?: return
        val incoming = nextPlayer ?: return
        val upcomingTrack = nextTrack ?: return

        if (_config.value.skipSilenceEnabled && !incoming.supportsNativeSkipSilence) {
            nextSilenceBounds?.let { bounds ->
                if (bounds.hasLeadingSilence) incoming.seekTo(bounds.startAudioMs)
            }
        }

        incoming.setVolume(masterGain())
        incoming.start()
        finishTransitionToIncoming(outgoing, incoming, upcomingTrack)
    }

    private fun finishTransitionToIncoming(
        outgoing: AudioBackendPlayer,
        incoming: AudioBackendPlayer,
        upcomingTrack: AudioTrackItem
    ) {
        outgoing.release()

        currentPlayer = incoming
        nextPlayer = null
        currentTrack = upcomingTrack
        nextTrack = null
        currentSilenceBounds = nextSilenceBounds
        nextSilenceBounds = null
        isNextPrepared = false
        isCrossfading = false

        val sessionId = incoming.audioSessionId()
        if (sessionId > 0) {
            soundAliveController.attachToSession(sessionId, _config.value)
        }

        _snapshot.update {
            it.copy(
                state = PlaybackState.PLAYING,
                currentTrack = upcomingTrack,
                nextTrack = null,
                positionMs = incoming.currentPositionMs(),
                durationMs = incoming.durationMs().takeIf { d -> d > 0L } ?: upcomingTrack.durationMs,
                audioSessionId = sessionId,
                activePlaybackBackend = incoming.backendName,
                isCrossfading = false
            )
        }

        listener?.onTrackTransitioned(upcomingTrack)
    }

    private fun handlePrimaryCompletion() {
        if (isCrossfading) return

        val nxt = nextPlayer
        val upcomingTrack = nextTrack
        val outgoing = currentPlayer
        if (nxt != null && isNextPrepared && upcomingTrack != null && outgoing != null) {
            if (!nxt.isPlaying()) {
                nxt.setVolume(masterGain())
                nxt.start()
            }
            finishTransitionToIncoming(outgoing, nxt, upcomingTrack)
            return
        }

        stopMonitor()
        _snapshot.update { it.copy(state = PlaybackState.COMPLETED, positionMs = it.durationMs) }
        listener?.onPlaybackCompleted()
    }

    private fun releaseCurrentPlayer() {
        currentPlayer?.release()
        currentPlayer = null
    }

    private fun releaseNextPlayer() {
        nextPlayer?.release()
        nextPlayer = null
        isNextPrepared = false
    }

    private fun handleEngineError(message: String) {
        stopMonitor()
        _snapshot.update {
            it.copy(state = PlaybackState.ERROR, isBuffering = false, errorMessage = message)
        }
        listener?.onError(message)
    }
}
