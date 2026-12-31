package com.soundengine.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/**
 * Callbacks invoked when system audio focus or output routing changes.
 */
interface AudioFocusCallback {
    fun onPlayByAudioFocus()
    fun onPauseByAudioFocus(permanent: Boolean)
    fun onDuckVolume(ducked: Boolean)
    fun onBecomingNoisy()
}

/**
 * Recreation of Samsung Music's AudioFocus manager + AudioManagerCompat.
 *
 * Handles:
 * - Standard Android AudioFocus (API 26+ [AudioFocusRequest] with legacy fallback)
 * - Transient ducking & automatic resume after notifications/calls (`playByAudioFocus` / `pauseByAudioFocus`)
 * - Headphone / Bluetooth disconnect (`ACTION_AUDIO_BECOMING_NOISY`)
 * - Samsung Fine Volume (0..150 steps via reflection when available, falling back cleanly to system volume)
 */
class AudioFocusController(
    private val context: Context,
    private val callback: AudioFocusCallback
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var focusRequest: AudioFocusRequest? = null
    private var hasAudioFocus: Boolean = false
    private var resumeOnFocusGain: Boolean = false
    private var noisyReceiverRegistered: Boolean = false

    val musicAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                callback.onBecomingNoisy()
            }
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                callback.onDuckVolume(false)
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    callback.onPlayByAudioFocus()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                callback.onDuckVolume(true)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeOnFocusGain = true
                callback.onPauseByAudioFocus(permanent = false)
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                resumeOnFocusGain = false
                callback.onPauseByAudioFocus(permanent = true)
            }
        }
    }

    /**
     * Requests exclusive music playback focus and registers the becoming-noisy receiver.
     */
    fun requestFocus(): Boolean {
        if (hasAudioFocus) return true

        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(musicAudioAttributes)
                .setAcceptsDelayedFocusGain(true)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }

        hasAudioFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        if (hasAudioFocus) {
            registerNoisyReceiver()
        }
        return hasAudioFocus
    }

    /**
     * Abandons audio focus and unregisters the noisy receiver.
     */
    fun abandonFocus() {
        unregisterNoisyReceiver()
        if (!hasAudioFocus) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusChangeListener)
        }
        hasAudioFocus = false
        resumeOnFocusGain = false
    }

    /**
     * Gets Samsung's 0..150 fine media volume if supported on One UI,
     * otherwise maps standard Android media volume into the 0..150 scale.
     */
    fun getFineMediaVolume(): Int {
        val samsungFine = runCatching {
            val method = audioManager.javaClass.getMethod(
                "semGetFineVolume",
                Int::class.javaPrimitiveType
            )
            (method.invoke(audioManager, AudioManager.STREAM_MUSIC) as? Int)
        }.getOrNull()

        if (samsungFine != null && samsungFine in 0..150) return samsungFine

        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return ((current.toFloat() / max) * 150f).toInt().coerceIn(0, 150)
    }

    /**
     * Sets Samsung's 0..150 fine media volume on One UI, or falls back to standard volume steps.
     */
    fun setFineMediaVolume(level0To150: Int, flags: Int = 0) {
        val clamped = level0To150.coerceIn(0, 150)
        val appliedSamsung = runCatching {
            val method = audioManager.javaClass.getMethod(
                "semSetFineVolume",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            )
            method.invoke(audioManager, AudioManager.STREAM_MUSIC, clamped, flags)
            true
        }.getOrDefault(false)

        if (!appliedSamsung) {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val stdVol = ((clamped / 150f) * max).toInt().coerceIn(0, max)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, stdVol, flags)
        }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(noisyReceiver, filter)
        }
        noisyReceiverRegistered = true
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { context.unregisterReceiver(noisyReceiver) }
        noisyReceiverRegistered = false
    }
}
