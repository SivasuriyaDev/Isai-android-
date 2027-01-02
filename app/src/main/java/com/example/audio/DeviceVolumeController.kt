package com.example.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

data class DeviceVolumeState(
    val currentStep: Int = 10,
    val minStep: Int = 0,
    val maxStep: Int = 15,
    val isMuted: Boolean = false
) {
    val fraction: Float
        get() {
            if (isMuted) return 0f
            val span = (maxStep - minStep).coerceAtLeast(1)
            return ((currentStep - minStep).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }

    val percent: Int
        get() = (fraction * 100f).roundToInt().coerceIn(0, 100)
}

/**
 * Keeps the in-app volume state strictly synchronized 1:1 with the Android device's
 * STREAM_MUSIC media volume (hardware volume buttons, Bluetooth AVRCP, Quick Settings,
 * output route changes, and in-app slider adjustments).
 */
class DeviceVolumeController(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var lastNonZeroStep: Int = 0

    private val _volumeState = MutableStateFlow(readDeviceVolume())
    val volumeState: StateFlow<DeviceVolumeState> = _volumeState.asStateFlow()

    private val volumeBroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == ACTION_VOLUME_CHANGED || action == ACTION_STREAM_MUTE_CHANGED) {
                val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_MUSIC)
                if (streamType != AudioManager.STREAM_MUSIC) return
            }
            refresh()
        }
    }

    private val settingsObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            refresh()
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }
    }

    init {
        val initial = _volumeState.value
        if (!initial.isMuted && initial.currentStep > initial.minStep) {
            lastNonZeroStep = initial.currentStep
        } else {
            lastNonZeroStep = ((initial.maxStep - initial.minStep) * 0.5f).roundToInt() + initial.minStep
        }

        val filter = IntentFilter().apply {
            addAction(ACTION_VOLUME_CHANGED)
            addAction(ACTION_STREAM_MUTE_CHANGED)
            addAction(ACTION_STREAM_DEVICES_CHANGED)
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                volumeBroadcastReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        }

        runCatching {
            val musicVolumeUri = Settings.System.getUriFor("volume_music_speaker")
            if (musicVolumeUri != null) {
                appContext.contentResolver.registerContentObserver(
                    musicVolumeUri,
                    false,
                    settingsObserver
                )
            }
        }

        runCatching {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        }
    }

    fun refresh() {
        val updated = readDeviceVolume()
        if (!updated.isMuted && updated.currentStep > updated.minStep) {
            lastNonZeroStep = updated.currentStep
        }
        if (updated != _volumeState.value) {
            _volumeState.value = updated
        }
    }

    fun setVolumeFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val bounds = readBounds()
        val span = (bounds.second - bounds.first).coerceAtLeast(1)
        val targetStep = (bounds.first + (clamped * span).roundToInt()).coerceIn(bounds.first, bounds.second)

        runCatching {
            if (targetStep > bounds.first && audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            }
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
        }

        if (targetStep > bounds.first) {
            lastNonZeroStep = targetStep
        }
        refresh()
    }

    fun toggleMute() {
        val current = readDeviceVolume()
        runCatching {
            if (current.isMuted || current.currentStep <= current.minStep) {
                if (audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                }
                val afterUnmute = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (afterUnmute <= current.minStep) {
                    val fallbackStep = ((current.maxStep - current.minStep) * 0.5f).roundToInt() + current.minStep
                    val restoreStep = lastNonZeroStep
                        .takeIf { it > current.minStep }
                        ?: fallbackStep.coerceAtLeast(current.minStep + 1)
                    audioManager.setStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        restoreStep.coerceIn(current.minStep, current.maxStep),
                        0
                    )
                }
            } else {
                lastNonZeroStep = current.currentStep
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, current.minStep, 0)
            }
        }
        refresh()
    }

    fun release() {
        runCatching { appContext.unregisterReceiver(volumeBroadcastReceiver) }
        runCatching { appContext.contentResolver.unregisterContentObserver(settingsObserver) }
        runCatching { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) }
    }

    private fun readBounds(): Pair<Int, Int> {
        val max = runCatching {
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        }.getOrDefault(15).coerceAtLeast(1)

        val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
            }.getOrDefault(0).coerceIn(0, max - 1)
        } else {
            0
        }
        return min to max
    }

    private fun readDeviceVolume(): DeviceVolumeState {
        val (min, max) = readBounds()
        val step = runCatching {
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        }.getOrDefault(max / 2).coerceIn(min, max)

        val streamMuted = runCatching {
            audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
        }.getOrDefault(false)

        return DeviceVolumeState(
            currentStep = step,
            minStep = min,
            maxStep = max,
            isMuted = streamMuted || step <= min
        )
    }

    private companion object {
        const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val ACTION_STREAM_MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION"
        const val ACTION_STREAM_DEVICES_CHANGED = "android.media.STREAM_DEVICES_CHANGED_ACTION"
        const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    }
}
