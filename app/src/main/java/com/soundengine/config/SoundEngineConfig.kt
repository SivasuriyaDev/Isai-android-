package com.soundengine.config

import android.net.Uri

/**
 * SoundAlive-compatible EQ presets modeled after Samsung Music's SoundAliveCompat.
 */
enum class SoundAlivePreset(val displayName: String, val bandOffsetsDb: FloatArray) {
    NORMAL("Normal", floatArrayOf(0f, 0f, 0f, 0f, 0f)),
    POP("Pop", floatArrayOf(-1.5f, 2.5f, 4.0f, 2.0f, -1.0f)),
    ROCK("Rock", floatArrayOf(4.5f, 2.0f, -1.5f, 2.5f, 4.5f)),
    JAZZ("Jazz", floatArrayOf(3.0f, 1.5f, -1.0f, 2.0f, 3.5f)),
    CLASSIC("Classic", floatArrayOf(3.5f, 2.5f, -1.0f, 1.5f, 3.0f)),
    USER("Custom", floatArrayOf(0f, 0f, 0f, 0f, 0f));

    override fun toString(): String = displayName
}

/**
 * Selects which underlying playback backend to use (mirroring Samsung Music's
 * MediaPlayerImpl + ExoPlayerImpl dual-backend design).
 */
enum class PlaybackBackend {
    /** Automatically uses ExoPlayer for HTTP/HTTPS/HLS streams and MediaPlayer for local files. */
    AUTO,
    /** Forces Android MediaPlayer (best for lightweight local playback + hardware gapless). */
    MEDIA_PLAYER,
    /** Forces Media3 ExoPlayer (best for streaming, HLS/DASH, and real-time skip silence). */
    EXO_PLAYER
}

/**
 * Represents an audio track playable by [com.soundengine.player.SamsungStyleSoundEngine].
 */
data class AudioTrackItem(
    val id: String,
    val title: String,
    val artist: String = "",
    val uri: Uri,
    val durationMs: Long = 0L,
    val headers: Map<String, String> = emptyMap()
) {
    val isRemoteStream: Boolean
        get() {
            val scheme = uri.scheme?.lowercase() ?: ""
            return scheme == "http" || scheme == "https" || scheme == "rtsp"
        }
}

/**
 * Complete Sound Engine configuration mirroring Samsung Music's audio settings.
 */
data class SoundEngineConfig(
    val preferredBackend: PlaybackBackend = PlaybackBackend.AUTO,
    val crossfadeSeconds: Int = 0,
    val skipSilenceEnabled: Boolean = false,
    val silenceThresholdDb: Float = -45f,
    val playSpeed: Float = 1.0f,
    val smartVolumeEnabled: Boolean = false,
    val smartVolumeTargetGainMb: Int = 350,
    val gaplessEnabled: Boolean = true,
    val fadeOnPlayPauseMs: Long = 180L,
    val eqEnabled: Boolean = false,
    val preset: SoundAlivePreset = SoundAlivePreset.NORMAL,
    val customBandLevelsMb: List<Short> = emptyList(),
    val bassBoostStrength: Short = 0,       // 0..1000
    val virtualizerStrength: Short = 0,     // 0..1000
    val useSamsungSoundAliveIfAvailable: Boolean = true
) {
    fun validated(): SoundEngineConfig = copy(
        crossfadeSeconds = crossfadeSeconds.coerceIn(0, 12),
        silenceThresholdDb = silenceThresholdDb.coerceIn(-70f, -20f),
        playSpeed = playSpeed.coerceIn(0.5f, 2.0f),
        smartVolumeTargetGainMb = smartVolumeTargetGainMb.coerceIn(0, 1000),
        fadeOnPlayPauseMs = fadeOnPlayPauseMs.coerceIn(0L, 1000L),
        bassBoostStrength = bassBoostStrength.coerceIn(0, 1000),
        virtualizerStrength = virtualizerStrength.coerceIn(0, 1000)
    )
}

/**
 * High-level playback state exposed as StateFlow.
 */
enum class PlaybackState {
    IDLE,
    PREPARING,
    BUFFERING,
    PLAYING,
    PAUSED,
    COMPLETED,
    ERROR
}

/**
 * Snapshot of current engine state for UI/ViewModel binding.
 */
data class SoundEngineSnapshot(
    val state: PlaybackState = PlaybackState.IDLE,
    val currentTrack: AudioTrackItem? = null,
    val nextTrack: AudioTrackItem? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isBuffering: Boolean = false,
    val audioSessionId: Int = 0,
    val isCrossfading: Boolean = false,
    val activePlaybackBackend: String = "None",
    val activeDspBackend: String = "Standard Android AudioFX",
    val errorMessage: String? = null
)
