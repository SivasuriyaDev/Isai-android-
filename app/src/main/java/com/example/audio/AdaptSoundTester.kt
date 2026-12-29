package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

enum class EarSide(val label: String) {
    LEFT("Left Ear"),
    RIGHT("Right Ear")
}

data class AdaptTestBand(
    val freqHz: Int,
    val label: String
)

val ADAPT_TEST_BANDS = listOf(
    AdaptTestBand(125, "125 Hz"),
    AdaptTestBand(250, "250 Hz"),
    AdaptTestBand(500, "500 Hz"),
    AdaptTestBand(1000, "1 kHz"),
    AdaptTestBand(2000, "2 kHz"),
    AdaptTestBand(4000, "4 kHz"),
    AdaptTestBand(8000, "8 kHz")
)

data class AdaptCalibrationResult(
    val leftBandsDb: List<Float>,
    val rightBandsDb: List<Float>,
    val stereoBalance: Float
)

/**
 * Pure-tone pulsed stereo audiometry generator modeled after Samsung Adapt Sound.
 * Synthesizes click-free raised-cosine sine pulses exclusively to Left or Right ear
 * on a dedicated AudioTrack and maps thresholds to 10-band L/R DSP curves.
 */
class AdaptSoundTester {

    @Volatile
    private var currentFreqHz: Int = 1000

    @Volatile
    private var currentEar: EarSide = EarSide.LEFT

    @Volatile
    private var currentLevelDb: Float = -28f

    private var toneJob: Job? = null

    fun startTone(
        scope: CoroutineScope,
        freqHz: Int,
        ear: EarSide,
        levelDb: Float = -28f
    ) {
        currentFreqHz = freqHz
        currentEar = ear
        currentLevelDb = levelDb.coerceIn(-44f, -10f)
        if (toneJob?.isActive == true) return

        toneJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 48_000
            val minBufBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBufBytes * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val pulseFrames = (sampleRate * 0.22f).toInt()
            val fadeFrames = (sampleRate * 0.03f).toInt()
            val gapFrames = (sampleRate * 0.16f).toInt()
            val totalCycleFrames = pulseFrames + gapFrames
            val chunkFrames = 1024
            val pcm = ShortArray(chunkFrames * 2)

            var cyclePos = 0
            var phase = 0.0
            var smoothedAmp = 0.0

            try {
                track.play()
                while (isActive) {
                    val freq = currentFreqHz.toDouble()
                    val earSide = currentEar
                    val targetAmp = 10.0.pow((currentLevelDb.toDouble()) / 20.0).coerceIn(0.004, 0.35)
                    val phaseInc = (2.0 * PI * freq) / sampleRate

                    for (i in 0 until chunkFrames) {
                        val env = when {
                            cyclePos < fadeFrames -> {
                                val t = cyclePos.toDouble() / fadeFrames
                                0.5 * (1.0 - cos(PI * t))
                            }
                            cyclePos < pulseFrames - fadeFrames -> 1.0
                            cyclePos < pulseFrames -> {
                                val t = (pulseFrames - cyclePos).toDouble() / fadeFrames
                                0.5 * (1.0 - cos(PI * t))
                            }
                            else -> 0.0
                        }

                        smoothedAmp += 0.015 * (targetAmp - smoothedAmp)
                        val sample = (sin(phase) * smoothedAmp * env * 32767.0)
                            .roundToInt()
                            .coerceIn(-32767, 32767)
                            .toShort()

                        if (earSide == EarSide.LEFT) {
                            pcm[i * 2] = sample
                            pcm[i * 2 + 1] = 0
                        } else {
                            pcm[i * 2] = 0
                            pcm[i * 2 + 1] = sample
                        }

                        phase += phaseInc
                        if (phase >= 2.0 * PI) phase -= 2.0 * PI
                        cyclePos = (cyclePos + 1) % totalCycleFrames
                    }
                    track.write(pcm, 0, pcm.size)
                }
            } catch (_: Throwable) {
                // Ignore AudioTrack tear-down interruptions
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.stop()
                    track.release()
                }
            }
        }
    }

    fun updateTone(freqHz: Int, ear: EarSide, levelDb: Float) {
        currentFreqHz = freqHz
        currentEar = ear
        currentLevelDb = levelDb.coerceIn(-44f, -10f)
    }

    fun stop() {
        toneJob?.cancel()
        toneJob = null
    }

    companion object {
        /**
         * Maps 7 tested audiometric band thresholds (in dBFS, e.g. -34 = sharp, -16 = weak)
         * for Left and Right ears into smooth 10-band compensation curves and L/R ear balance.
         */
        fun buildCalibrationResult(
            leftThresholdsDb: List<Float>,
            rightThresholdsDb: List<Float>
        ): AdaptCalibrationResult {
            val safeL = if (leftThresholdsDb.size == 7) leftThresholdsDb else List(7) { -28f }
            val safeR = if (rightThresholdsDb.size == 7) rightThresholdsDb else List(7) { -28f }

            val allVals = (safeL + safeR).sorted()
            val refDb = allVals[allVals.size / 4].coerceIn(-38f, -18f)

            fun mapSevenToTen(src: List<Float>): List<Float> {
                val diffs = src.map { thresh ->
                    val rawLift = ((thresh - refDb) * 0.45f).coerceIn(-1.5f, 6.0f)
                    (rawLift * 2f).roundToInt() / 2f
                }
                // 7 tested: [0]=125, [1]=250, [2]=500, [3]=1k, [4]=2k, [5]=4k, [6]=8k
                val b31 = ((diffs[0] * 0.55f) * 2f).roundToInt() / 2f
                val b62 = ((diffs[0] * 0.78f) * 2f).roundToInt() / 2f
                val b16k = ((diffs[6] * 0.85f) * 2f).roundToInt() / 2f
                return listOf(
                    b31,
                    b62,
                    diffs[0],
                    diffs[1],
                    diffs[2],
                    diffs[3],
                    diffs[4],
                    diffs[5],
                    diffs[6],
                    b16k
                )
            }

            val avgL = safeL.average().toFloat()
            val avgR = safeR.average().toFloat()
            // Positive stereoBalance favors Right ear if Right needed louder thresholds
            val balance = ((avgR - avgL) * 1.4f).coerceIn(-25f, 25f)

            return AdaptCalibrationResult(
                leftBandsDb = mapSevenToTen(safeL),
                rightBandsDb = mapSevenToTen(safeR),
                stereoBalance = (balance * 2f).roundToInt() / 2f
            )
        }
    }
}
