package com.soundengine.player

import com.soundengine.config.AudioTrackItem

/**
 * Unified backend contract so [SamsungStyleSoundEngine] can seamlessly run and crossfade
 * between [MediaPlayerBackend] (local files) and [ExoPlayerBackend] (online/HLS streams),
 * mirroring Samsung Music's MediaPlayerImpl + ExoPlayerImpl architecture.
 */
interface AudioBackendPlayer {
    val backendName: String
    val supportsNativeSkipSilence: Boolean

    fun prepare(
        track: AudioTrackItem,
        onPrepared: (durationMs: Long, audioSessionId: Int) -> Unit,
        onAudioSessionIdChanged: (audioSessionId: Int) -> Unit,
        onBufferingChanged: (isBuffering: Boolean) -> Unit,
        onCompletion: () -> Unit,
        onError: (message: String) -> Unit
    )

    fun start()
    fun pause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun setVolume(volume: Float)
    fun setPlaySpeed(speed: Float)
    fun setNativeSkipSilence(enabled: Boolean)

    /** Links a secondary player for native hardware gapless (supported by MediaPlayerBackend). */
    fun setNextGaplessBackend(next: AudioBackendPlayer?)

    fun isPlaying(): Boolean
    fun currentPositionMs(): Long
    fun durationMs(): Long
    fun audioSessionId(): Int
    fun release()
}
