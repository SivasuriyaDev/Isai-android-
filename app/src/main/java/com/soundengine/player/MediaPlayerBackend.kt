package com.soundengine.player

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import com.soundengine.config.AudioTrackItem

/**
 * Local-first playback backend backed by [MediaPlayer] (mirrors Samsung Music's MediaPlayerImpl).
 * Supports native hardware gapless playback via [MediaPlayer.setNextMediaPlayer].
 */
class MediaPlayerBackend(
    private val context: Context,
    private val audioAttributes: AudioAttributes
) : AudioBackendPlayer {

    override val backendName: String = "MediaPlayer (Local)"
    override val supportsNativeSkipSilence: Boolean = false

    internal var mediaPlayer: MediaPlayer? = null
        private set

    override fun prepare(
        track: AudioTrackItem,
        onPrepared: (durationMs: Long, audioSessionId: Int) -> Unit,
        onAudioSessionIdChanged: (audioSessionId: Int) -> Unit,
        onBufferingChanged: (isBuffering: Boolean) -> Unit,
        onCompletion: () -> Unit,
        onError: (message: String) -> Unit
    ) {
        release()
        val mp = MediaPlayer()
        mediaPlayer = mp

        runCatching {
            mp.setAudioAttributes(audioAttributes)
            if (track.headers.isNotEmpty()) {
                mp.setDataSource(context, track.uri, track.headers)
            } else {
                mp.setDataSource(context, track.uri)
            }
            mp.setOnPreparedListener { readyMp ->
                val dur = readyMp.duration.toLong().coerceAtLeast(0L)
                onPrepared(dur, readyMp.audioSessionId)
            }
            mp.setOnInfoListener { _, what, _ ->
                when (what) {
                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> onBufferingChanged(true)
                    MediaPlayer.MEDIA_INFO_BUFFERING_END -> onBufferingChanged(false)
                }
                false
            }
            mp.setOnCompletionListener { onCompletion() }
            mp.setOnErrorListener { _, what, extra ->
                onError("MediaPlayer error (what=$what, extra=$extra)")
                true
            }
            mp.prepareAsync()
        }.onFailure { err ->
            onError("MediaPlayer prepare failed: ${err.message}")
        }
    }

    override fun start() {
        runCatching { mediaPlayer?.start() }
    }

    override fun pause() {
        runCatching { if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause() }
    }

    override fun stop() {
        runCatching { if (mediaPlayer?.isPlaying == true) mediaPlayer?.stop() }
    }

    override fun seekTo(positionMs: Long) {
        val mp = mediaPlayer ?: return
        val dur = mp.duration.toLong().coerceAtLeast(0L)
        val target = positionMs.coerceIn(0L, dur)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                mp.seekTo(target, MediaPlayer.SEEK_CLOSEST)
            } else {
                mp.seekTo(target.toInt())
            }
        }
    }

    override fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        runCatching { mediaPlayer?.setVolume(v, v) }
    }

    override fun setPlaySpeed(speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val mp = mediaPlayer ?: return
                val params = mp.playbackParams ?: PlaybackParams()
                params.speed = speed.coerceIn(0.5f, 2.0f)
                params.pitch = 1.0f
                mp.playbackParams = params
            }
        }
    }

    override fun setNativeSkipSilence(enabled: Boolean) {
        // Handled externally via SilenceDetector for MediaPlayerBackend
    }

    override fun setNextGaplessBackend(next: AudioBackendPlayer?) {
        val nextMp = (next as? MediaPlayerBackend)?.mediaPlayer
        runCatching { mediaPlayer?.setNextMediaPlayer(nextMp) }
    }

    override fun isPlaying(): Boolean = runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)

    override fun currentPositionMs(): Long =
        runCatching { mediaPlayer?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)

    override fun durationMs(): Long =
        runCatching { mediaPlayer?.duration?.toLong()?.coerceAtLeast(0L) ?: 0L }.getOrDefault(0L)

    override fun audioSessionId(): Int =
        runCatching { mediaPlayer?.audioSessionId ?: 0 }.getOrDefault(0)

    override fun release() {
        mediaPlayer?.let { mp ->
            runCatching {
                mp.setOnPreparedListener(null)
                mp.setOnCompletionListener(null)
                mp.setOnErrorListener(null)
                mp.setOnInfoListener(null)
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
    }
}
