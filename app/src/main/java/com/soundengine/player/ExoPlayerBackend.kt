package com.soundengine.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.example.audio.CppDspAudioProcessor
import com.soundengine.config.AudioTrackItem

/**
 * Streaming & high-compatibility playback backend backed by Media3 [ExoPlayer]
 * (mirrors Samsung Music's ExoPlayerImpl).
 *
 * Supports:
 * - Online MP3 / AAC / FLAC / OGG / HLS (.m3u8) / DASH (.mpd) streams with custom HTTP headers
 * - Built-in real-time `skipSilenceEnabled` audio processor (works live on streams)
 * - Dynamic audioSessionId reporting for SoundAlive / AudioFX attachment
 * - C++ DSP Studio audio sink processor (`CppDspAudioProcessor`) & local wake-mode efficiency
 */
@OptIn(UnstableApi::class)
class ExoPlayerBackend(
    private val context: Context
) : AudioBackendPlayer {

    override val backendName: String = "Media3 ExoPlayer (Stream)"
    override val supportsNativeSkipSilence: Boolean = true

    private var exoPlayer: ExoPlayer? = null
    private var preparedDispatched: Boolean = false

    override fun prepare(
        track: AudioTrackItem,
        onPrepared: (durationMs: Long, audioSessionId: Int) -> Unit,
        onAudioSessionIdChanged: (audioSessionId: Int) -> Unit,
        onBufferingChanged: (isBuffering: Boolean) -> Unit,
        onCompletion: () -> Unit,
        onError: (message: String) -> Unit
    ) {
        release()
        preparedDispatched = false

        val dspProcessor = CppDspAudioProcessor()
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(dspProcessor))
                    .build()
            }
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .apply {
                if (track.headers.isNotEmpty()) {
                    setDefaultRequestProperties(track.headers)
                }
            }

        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 30_000,
                /* maxBufferMs = */ 120_000,
                /* bufferForPlaybackMs = */ 2_500,
                /* bufferForPlaybackAfterRebufferMs = */ 5_000
            )
            .setBackBuffer(/* backBufferDurationMs = */ 30_000, /* retainBackBufferFromKeyframe = */ true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ false)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        exoPlayer = player

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> onBufferingChanged(true)
                    Player.STATE_READY -> {
                        onBufferingChanged(false)
                        if (!preparedDispatched) {
                            preparedDispatched = true
                            val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                                ?: track.durationMs
                            onPrepared(dur, player.audioSessionId)
                        }
                    }
                    Player.STATE_ENDED -> {
                        onBufferingChanged(false)
                        onCompletion()
                    }
                    Player.STATE_IDLE -> onBufferingChanged(false)
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                    onAudioSessionIdChanged(audioSessionId)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                onBufferingChanged(false)
                onError("ExoPlayer error (${error.errorCodeName}): ${error.message}")
            }
        })

        player.playWhenReady = false
        player.setMediaItem(MediaItem.fromUri(track.uri))
        player.prepare()
    }

    override fun start() {
        exoPlayer?.let {
            it.playWhenReady = true
            it.play()
        }
    }

    override fun pause() {
        exoPlayer?.let {
            it.playWhenReady = false
            it.pause()
        }
    }

    override fun stop() {
        exoPlayer?.stop()
    }

    override fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val dur = durationMs()
        val target = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        player.seekTo(target)
    }

    override fun setVolume(volume: Float) {
        exoPlayer?.volume = volume.coerceIn(0f, 1f)
    }

    override fun setPlaySpeed(speed: Float) {
        exoPlayer?.playbackParameters = PlaybackParameters(speed.coerceIn(0.5f, 2.0f), 1.0f)
    }

    override fun setNativeSkipSilence(enabled: Boolean) {
        exoPlayer?.skipSilenceEnabled = enabled
    }

    override fun setNextGaplessBackend(next: AudioBackendPlayer?) {
        // Crossfade / seamless promotion is orchestrated by SamsungStyleSoundEngine
    }

    override fun isPlaying(): Boolean = exoPlayer?.isPlaying == true

    override fun currentPositionMs(): Long =
        exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L

    override fun durationMs(): Long {
        val dur = exoPlayer?.duration ?: C.TIME_UNSET
        return if (dur == C.TIME_UNSET || dur < 0L) 0L else dur
    }

    override fun audioSessionId(): Int {
        val id = exoPlayer?.audioSessionId ?: C.AUDIO_SESSION_ID_UNSET
        return if (id == C.AUDIO_SESSION_ID_UNSET) 0 else id
    }

    override fun release() {
        exoPlayer?.let { player ->
            runCatching {
                player.stop()
                player.release()
            }
        }
        exoPlayer = null
    }
}
