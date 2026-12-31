package com.soundengine.audio

import com.soundengine.player.AudioBackendPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * Smooth volume ramp & equal-power crossfade controller.
 *
 * Works across any [AudioBackendPlayer] combination (MediaPlayer <-> MediaPlayer,
 * ExoPlayer <-> ExoPlayer, or Local <-> Online Stream).
 */
class CrossfadeFadeController(
    private val scope: CoroutineScope
) {
    private var fadeJob: Job? = null
    private var crossfadeJob: Job? = null

    /**
     * Smoothly ramps [player] volume from [fromVol] to [toVol] over [durationMs].
     */
    fun fadeVolume(
        player: AudioBackendPlayer,
        fromVol: Float,
        toVol: Float,
        durationMs: Long,
        onComplete: (() -> Unit)? = null
    ) {
        fadeJob?.cancel()
        if (durationMs <= 0L) {
            player.setVolume(toVol)
            onComplete?.invoke()
            return
        }

        fadeJob = scope.launch {
            val steps = (durationMs / 16L).toInt().coerceAtLeast(1)
            val stepDelay = durationMs / steps
            for (i in 0..steps) {
                if (!isActive) return@launch
                val t = i.toFloat() / steps.toFloat()
                val vol = (fromVol + (toVol - fromVol) * t).coerceIn(0f, 1f)
                player.setVolume(vol)
                if (i < steps) delay(stepDelay)
            }
            onComplete?.invoke()
        }
    }

    /**
     * Performs an equal-power crossfade from [outgoing] to [incoming] over [durationMs].
     *
     * Outgoing follows `cos(t * pi/2)` and incoming follows `sin(t * pi/2)`,
     * scaled by [masterGainProvider] (e.g., 1.0f normally or 0.22f when ducked).
     */
    fun startCrossfade(
        outgoing: AudioBackendPlayer,
        incoming: AudioBackendPlayer,
        durationMs: Long,
        masterGainProvider: () -> Float,
        onComplete: () -> Unit
    ) {
        crossfadeJob?.cancel()
        fadeJob?.cancel()

        val safeDuration = durationMs.coerceAtLeast(200L)
        crossfadeJob = scope.launch {
            val steps = (safeDuration / 20L).toInt().coerceAtLeast(1)
            val stepDelay = safeDuration / steps
            val halfPi = Math.PI / 2.0

            for (i in 0..steps) {
                if (!isActive) return@launch
                val t = i.toFloat() / steps.toFloat()
                val gain = masterGainProvider().coerceIn(0f, 1f)
                val outVol = (cos(t * halfPi).toFloat() * gain).coerceIn(0f, 1f)
                val inVol = (sin(t * halfPi).toFloat() * gain).coerceIn(0f, 1f)

                outgoing.setVolume(outVol)
                incoming.setVolume(inVol)

                if (i < steps) delay(stepDelay)
            }
            outgoing.setVolume(0f)
            incoming.setVolume(masterGainProvider().coerceIn(0f, 1f))
            onComplete()
        }
    }

    fun cancelAll() {
        fadeJob?.cancel()
        crossfadeJob?.cancel()
        fadeJob = null
        crossfadeJob = null
    }
}
