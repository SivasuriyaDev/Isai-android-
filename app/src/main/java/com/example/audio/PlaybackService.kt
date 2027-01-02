package com.example.audio

import android.app.PendingIntent
import android.content.Intent
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.IsaiStreamApp
import com.example.MainActivity
import com.example.R
import com.example.model.RepeatMode
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.soundengine.config.PlaybackState
import com.soundengine.player.SamsungStyleSoundEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * MediaSessionService bridging [SamsungStyleSoundEngine] (dual MediaPlayer + ExoPlayer backend)
 * with Android's system media notification, lock-screen controls, Android Auto, and Bluetooth keys
 * via Media3's [SimpleBasePlayer].
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var sessionPlayer: SoundEngineSessionPlayer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun appContainer() = (application as? IsaiStreamApp)?.container

    override fun onCreate() {
        super.onCreate()
        val container = appContainer() ?: return
        val soundEngine = container.soundEngine
        val playbackController = container.playbackController

        val bridgePlayer = SoundEngineSessionPlayer(soundEngine, playbackController)
        sessionPlayer = bridgePlayer

        // Invalidate MediaSession state only on structural playback transitions (not 200ms position ticks)
        // so SimpleBasePlayer extrapolates smooth lock-screen progress with minimal CPU wakeups.
        serviceScope.launch {
            var prevSignature: String? = null
            combine(
                soundEngine.snapshot,
                playbackController.state,
                soundEngine.config
            ) { snap, ui, cfg ->
                Triple(snap, ui, cfg)
            }.collect { (snap, ui, cfg) ->
                val sig = buildString {
                    append(snap.state.ordinal).append('|')
                    append(ui.currentSong?.id.orEmpty()).append('|')
                    append(snap.durationMs).append('|')
                    append(cfg.playSpeed).append('|')
                    append(ui.repeatMode.ordinal).append('|')
                    append(ui.shuffleEnabled).append('|')
                    append(ui.queue.size)
                }
                val nowElapsed = SystemClock.elapsedRealtime()
                val expectedPosMs = if (bridgePlayer.lastPublishedWasPlaying && bridgePlayer.lastPublishedAtElapsedMs > 0L) {
                    val elapsedMs = (nowElapsed - bridgePlayer.lastPublishedAtElapsedMs).coerceAtLeast(0L)
                    bridgePlayer.lastPublishedPosMs + (elapsedMs * bridgePlayer.lastPublishedPlaySpeed).toLong()
                } else {
                    bridgePlayer.lastPublishedPosMs
                }
                val posJump = kotlin.math.abs(snap.positionMs - expectedPosMs) > 2500L
                if (sig != prevSignature || posJump) {
                    prevSignature = sig
                    bridgePlayer.lastPublishedPosMs = snap.positionMs
                    bridgePlayer.lastPublishedAtElapsedMs = nowElapsed
                    bridgePlayer.lastPublishedWasPlaying = snap.state == PlaybackState.PLAYING
                    bridgePlayer.lastPublishedPlaySpeed = cfg.playSpeed
                    bridgePlayer.notifyStateChanged()
                }
            }
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_stat_isai)
            }
        setMediaNotificationProvider(notificationProvider)

        mediaSession = MediaSession.Builder(this, bridgePlayer)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val snapState = appContainer()?.soundEngine?.snapshot?.value?.state
        val isActive = snapState == PlaybackState.PLAYING ||
            snapState == PlaybackState.BUFFERING ||
            snapState == PlaybackState.PREPARING
        if (!isActive) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        mediaSession?.release()
        mediaSession = null
        sessionPlayer = null
        super.onDestroy()
    }

    private class SoundEngineSessionPlayer(
        private val soundEngine: SamsungStyleSoundEngine,
        private val playbackController: PlaybackController
    ) : SimpleBasePlayer(Looper.getMainLooper()) {

        var lastPublishedPosMs: Long = 0L
        var lastPublishedAtElapsedMs: Long = 0L
        var lastPublishedWasPlaying: Boolean = false
        var lastPublishedPlaySpeed: Float = 1.0f

        private val availableCommands = Player.Commands.Builder()
            .addAll(
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_PREPARE,
                Player.COMMAND_STOP,
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                Player.COMMAND_SEEK_BACK,
                Player.COMMAND_SEEK_FORWARD,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SET_SPEED_AND_PITCH,
                Player.COMMAND_SET_REPEAT_MODE,
                Player.COMMAND_SET_SHUFFLE_MODE,
                Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                Player.COMMAND_GET_TIMELINE,
                Player.COMMAND_GET_MEDIA_ITEMS_METADATA
            )
            .build()

        fun notifyStateChanged() {
            invalidateState()
        }

        override fun getState(): State {
            val snap = soundEngine.snapshot.value
            val ui = playbackController.state.value
            val cfg = soundEngine.config.value
            val currentSong = ui.currentSong

            val mappedPlaybackState = when (snap.state) {
                PlaybackState.IDLE, PlaybackState.ERROR -> {
                    if (currentSong != null) Player.STATE_READY else Player.STATE_IDLE
                }
                PlaybackState.PREPARING, PlaybackState.BUFFERING -> Player.STATE_BUFFERING
                PlaybackState.PLAYING, PlaybackState.PAUSED -> Player.STATE_READY
                PlaybackState.COMPLETED -> Player.STATE_ENDED
            }

            val playWhenReady = snap.state == PlaybackState.PLAYING ||
                snap.state == PlaybackState.BUFFERING ||
                snap.state == PlaybackState.PREPARING

            val posMs = snap.positionMs.coerceAtLeast(0L)
            lastPublishedPosMs = posMs
            lastPublishedAtElapsedMs = SystemClock.elapsedRealtime()
            lastPublishedWasPlaying = snap.state == PlaybackState.PLAYING
            lastPublishedPlaySpeed = cfg.playSpeed

            val durMs = snap.durationMs.takeIf { it > 0L }
                ?: currentSong?.let { it.durationSec * 1000L }
                ?: 0L

            val playlist = if (currentSong != null) {
                val metaBuilder = MediaMetadata.Builder()
                    .setTitle(currentSong.title)
                    .setArtist(currentSong.artist)
                    .setAlbumTitle(currentSong.album)
                if (currentSong.imageUrl.isNotBlank()) {
                    runCatching { currentSong.imageUrl.toUri() }
                        .onSuccess { metaBuilder.setArtworkUri(it) }
                }
                val itemBuilder = MediaItem.Builder()
                    .setMediaId(currentSong.id)
                    .setMediaMetadata(metaBuilder.build())
                if (currentSong.streamUrl.isNotBlank()) {
                    itemBuilder.setUri(currentSong.streamUrl)
                    if (currentSong.streamUrl.contains(".m3u8", ignoreCase = true)) {
                        itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                    }
                }
                val mediaItem = itemBuilder.build()
                val itemData = MediaItemData.Builder(currentSong.id)
                    .setMediaItem(mediaItem)
                    .setMediaMetadata(mediaItem.mediaMetadata)
                    .setIsSeekable(true)
                    .setDurationUs(if (durMs > 0L) durMs * 1000L else C.TIME_UNSET)
                    .build()
                listOf(itemData)
            } else {
                emptyList()
            }

            val repeat = when (ui.repeatMode) {
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            }

            val posSupplier = if (snap.state == PlaybackState.PLAYING) {
                PositionSupplier.getExtrapolating(posMs, cfg.playSpeed)
            } else {
                PositionSupplier.getConstant(posMs)
            }

            return State.Builder()
                .setAvailableCommands(availableCommands)
                .setPlayWhenReady(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(mappedPlaybackState)
                .setRepeatMode(repeat)
                .setShuffleModeEnabled(ui.shuffleEnabled)
                .setPlaybackParameters(PlaybackParameters(cfg.playSpeed, 1.0f))
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setPlaylist(playlist)
                .setCurrentMediaItemIndex(if (playlist.isNotEmpty()) 0 else C.INDEX_UNSET)
                .setContentPositionMs(posSupplier)
                .setContentBufferedPositionMs(PositionSupplier.getConstant(durMs))
                .build()
        }

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            if (playWhenReady) {
                playbackController.resumeOrPlay()
            } else {
                soundEngine.pause()
            }
            return Futures.immediateVoidFuture()
        }

        override fun handlePrepare(): ListenableFuture<*> {
            return Futures.immediateVoidFuture()
        }

        override fun handleStop(): ListenableFuture<*> {
            soundEngine.pause()
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(
            mediaItemIndex: Int,
            positionMs: Long,
            seekCommand: Int
        ): ListenableFuture<*> {
            when (seekCommand) {
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> playbackController.skipNext()
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> playbackController.skipPrevious()
                else -> playbackController.seekTo(positionMs)
            }
            return Futures.immediateVoidFuture()
        }

        override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
            val targetMode = when (repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                else -> RepeatMode.OFF
            }
            playbackController.setRepeatMode(targetMode)
            return Futures.immediateVoidFuture()
        }

        override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
            if (playbackController.state.value.shuffleEnabled != shuffleModeEnabled) {
                playbackController.toggleShuffle()
            }
            return Futures.immediateVoidFuture()
        }

        override fun handleSetPlaybackParameters(
            playbackParameters: PlaybackParameters
        ): ListenableFuture<*> {
            playbackController.updateSoundEngineConfig {
                it.copy(playSpeed = playbackParameters.speed)
            }
            return Futures.immediateVoidFuture()
        }
    }
}
