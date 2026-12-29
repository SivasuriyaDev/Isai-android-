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
    AdaptTestBand(8000, "8 kHz"),
    AdaptTestBand(12000, "12 kHz")
)

data class AdaptCalibrationResult(
    val leftBandsDb: List<Float>,
    val rightBandsDb: List<Float>,
    val stereoBalance: Float,
    val leftAvgLiftDb: Float,
    val rightAvgLiftDb: Float,
    val summary: String
)

/**
 * Pure-tone pulsed stereo audiometry & live A/B comparison sample player modeled after
 * Samsung Adapt Sound. Supports 8-band L/R isolated tones + real-time Original vs Personalized L/R
 * stereo preview chord synthesis.
 */
class AdaptSoundTester {

    @Volatile
    private var currentFreqHz: Int = 1000

    @Volatile
    private var currentEar: EarSide = EarSide.LEFT

    @Volatile
    private var currentLevelDb: Float = -30f

    @Volatile
    private var previewOptimized: Boolean = true

    @Volatile
    private var previewLeftDb: List<Float> = List(10) { 0f }

    @Volatile
    private var previewRightDb: List<Float> = List(10) { 0f }

    @Volatile
    private var previewBalance: Float = 0f

    @Volatile
    private var previewStrength: Float = 100f

    @Volatile
    private var previewTargetMode: AdaptTargetMode = AdaptTargetMode.CLEAR

    private var toneJob: Job? = null
    private var previewJob: Job? = null

    fun startTone(
        scope: CoroutineScope,
        freqHz: Int,
        ear: EarSide,
        levelDb: Float = -30f
    ) {
        stopPreview()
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

    fun startPreviewSample(
        scope: CoroutineScope,
        optimized: Boolean,
        leftBandsDb: List<Float>,
        rightBandsDb: List<Float>,
        stereoBalance: Float,
        targetMode: AdaptTargetMode,
        strength: Float
    ) {
        stopToneOnly()
        updatePreview(optimized, leftBandsDb, rightBandsDb, stereoBalance, targetMode, strength)
        if (previewJob?.isActive == true) return

        previewJob = scope.launch(Dispatchers.IO) {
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

            // Harmonic preview partials aligned near EQ bands so L/R ear shaping is unmistakably audible
            val harmonicFreqs = doubleArrayOf(125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0)
            val baseAmps = doubleArrayOf(0.24, 0.20, 0.18, 0.16, 0.13, 0.09, 0.06)
            val eqBandMap = intArrayOf(2, 3, 4, 5, 6, 7, 8)
            val phases = DoubleArray(harmonicFreqs.size)

            val chunkFrames = 1024
            val pcm = ShortArray(chunkFrames * 2)
            var frameIndex = 0L

            try {
                track.play()
                while (isActive) {
                    val opt = previewOptimized
                    val lCurve = previewLeftDb
                    val rCurve = previewRightDb
                    val str = (previewStrength / 100.0).coerceIn(0.0, 1.5)
                    val targetAirBoost = when {
                        !opt -> 0.0
                        previewTargetMode == AdaptTargetMode.CLEAR -> 1.6 * str
                        previewTargetMode == AdaptTargetMode.SOFT -> -2.0 * str
                        else -> 0.0
                    }
                    val balNorm = if (opt) (previewBalance / 100.0).coerceIn(-1.0, 1.0) else 0.0
                    val balL = if (balNorm > 0.0) (1.0 - balNorm) else 1.0
                    val balR = if (balNorm < 0.0) (1.0 + balNorm) else 1.0

                    val gainL = DoubleArray(harmonicFreqs.size)
                    val gainR = DoubleArray(harmonicFreqs.size)
                    for (h in harmonicFreqs.indices) {
                        val bandIdx = eqBandMap[h]
                        val airExtra = if (harmonicFreqs[h] >= 4000.0) targetAirBoost else 0.0
                        val dbL = if (opt) (lCurve.getOrElse(bandIdx) { 0f } * str + airExtra) else 0.0
                        val dbR = if (opt) (rCurve.getOrElse(bandIdx) { 0f } * str + airExtra) else 0.0
                        gainL[h] = baseAmps[h] * 10.0.pow(dbL / 20.0) * balL * 0.24
                        gainR[h] = baseAmps[h] * 10.0.pow(dbR / 20.0) * balR * 0.24
                    }

                    for (i in 0 until chunkFrames) {
                        // Gentle 1.5s warm chord breathing envelope
                        val tSec = (frameIndex + i).toDouble() / sampleRate
                        val pulseEnv = 0.65 + 0.35 * sin(2.0 * PI * 0.65 * tSec)
                        var sumL = 0.0
                        var sumR = 0.0
                        for (h in harmonicFreqs.indices) {
                            val s = sin(phases[h])
                            sumL += s * gainL[h]
                            sumR += s * gainR[h]
                            phases[h] += (2.0 * PI * harmonicFreqs[h]) / sampleRate
                            if (phases[h] >= 2.0 * PI) phases[h] -= 2.0 * PI
                        }
                        pcm[i * 2] = (sumL * pulseEnv * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                        pcm[i * 2 + 1] = (sumR * pulseEnv * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    }
                    frameIndex += chunkFrames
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

    fun updatePreview(
        optimized: Boolean,
        leftBandsDb: List<Float>,
        rightBandsDb: List<Float>,
        stereoBalance: Float,
        targetMode: AdaptTargetMode,
        strength: Float
    ) {
        previewOptimized = optimized
        previewLeftDb = leftBandsDb
        previewRightDb = rightBandsDb
        previewBalance = stereoBalance
        previewTargetMode = targetMode
        previewStrength = strength
    }

    private fun stopToneOnly() {
        toneJob?.cancel()
        toneJob = null
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
    }

    fun stop() {
        stopToneOnly()
        stopPreview()
    }

    companion object {
        /**
         * Maps 8 tested audiometric band thresholds (125..12k Hz, in dBFS)
         * for Left and Right ears into smooth 10-band compensation curves, L/R ear balance,
         * and a clear Samsung-style optimization summary.
         */
        fun buildCalibrationResult(
            leftThresholdsDb: List<Float>,
            rightThresholdsDb: List<Float>
        ): AdaptCalibrationResult {
            val safeL = if (leftThresholdsDb.size == 8) leftThresholdsDb else List(8) { -30f }
            val safeR = if (rightThresholdsDb.size == 8) rightThresholdsDb else List(8) { -30f }

            val allVals = (safeL + safeR).sorted()
            val refDb = allVals[allVals.size / 4].coerceIn(-39f, -18f)

            fun mapEightToTen(src: List<Float>): List<Float> {
                val diffs = src.map { thresh ->
                    val rawLift = ((thresh - refDb) * 0.48f).coerceIn(-1.5f, 7.5f)
                    (rawLift * 2f).roundToInt() / 2f
                }
                // 8 tested: [0]=125, [1]=250, [2]=500, [3]=1k, [4]=2k, [5]=4k, [6]=8k, [7]=12k
                val b31 = ((diffs[0] * 0.55f) * 2f).roundToInt() / 2f
                val b62 = ((diffs[0] * 0.78f) * 2f).roundToInt() / 2f
                val b16k = ((diffs[7] * 0.92f) * 2f).roundToInt() / 2f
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

            val leftBands = mapEightToTen(safeL)
            val rightBands = mapEightToTen(safeR)

            val avgL = safeL.average().toFloat()
            val avgR = safeR.average().toFloat()
            val rawBalance = ((avgR - avgL) * 1.15f).coerceIn(-22f, 22f)
            val balance = (rawBalance * 2f).roundToInt() / 2f

            val leftAvgLift = ((leftBands.average().toFloat()) * 10f).roundToInt() / 10f
            val rightAvgLift = ((rightBands.average().toFloat()) * 10f).roundToInt() / 10f

            val dominantSide = when {
                kotlin.math.abs(leftAvgLift - rightAvgLift) < 0.4f -> "Balanced L/R ears"
                leftAvgLift > rightAvgLift -> "Left ear clarity boosted (+${String.format(java.util.Locale.US, "%.1f", leftAvgLift - rightAvgLift)} dB)"
                else -> "Right ear clarity boosted (+${String.format(java.util.Locale.US, "%.1f", rightAvgLift - leftAvgLift)} dB)"
            }
            val summary = "L avg +${leftAvgLift} dB · R avg +${rightAvgLift} dB · $dominantSide"

            return AdaptCalibrationResult(
                leftBandsDb = leftBands,
                rightBandsDb = rightBands,
                stereoBalance = balance,
                leftAvgLiftDb = leftAvgLift,
                rightAvgLiftDb = rightAvgLift,
                summary = summary
            )
        }
    }
}
