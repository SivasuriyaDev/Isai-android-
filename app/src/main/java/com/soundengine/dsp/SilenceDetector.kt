package com.soundengine.dsp

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Detected leading and trailing silence boundaries in milliseconds.
 */
data class SilenceBounds(
    val startAudioMs: Long,
    val endAudioMs: Long,
    val totalDurationMs: Long
) {
    val hasLeadingSilence: Boolean get() = startAudioMs > 150L
    val hasTrailingSilence: Boolean get() = totalDurationMs > 0L && (totalDurationMs - endAudioMs) > 150L
}

/**
 * Pure-Kotlin/Android recreation of Samsung Music's SemSilenceDetector (libsmsd.so).
 *
 * Scans the front and tail windows of an audio track using [MediaExtractor] + [MediaCodec]
 * into 16-bit PCM, evaluates RMS energy in decibels ([shortToDb] / [dbToShort]),
 * and returns exact trim timestamps so the engine can skip dead air between songs.
 */
class SilenceDetector(
    private val scanWindowMs: Long = 15_000L,
    private val frameWindowMs: Int = 20
) {

    /**
     * Converts a 16-bit PCM amplitude (0..32767) to decibels relative to full scale (dBFS).
     */
    fun shortToDb(amplitude: Float): Float {
        if (amplitude <= 1f) return -90.3f
        return (20.0 * log10(amplitude / 32767.0)).toFloat()
    }

    /**
     * Converts a dBFS threshold (e.g. -45 dB) to a 16-bit PCM linear amplitude threshold.
     */
    fun dbToShort(db: Float): Short {
        val linear = (32767.0 * 10.0.pow(db / 20.0)).toInt()
        return linear.coerceIn(0, Short.MAX_VALUE.toInt()).toShort()
    }

    /**
     * Analyzes leading and trailing silence for a local audio [Uri].
     * Runs safely on [Dispatchers.IO] and returns null if the stream cannot be decoded.
     */
    suspend fun detectSilenceBounds(
        context: Context,
        uri: Uri,
        thresholdDb: Float = -45f
    ): SilenceBounds? = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val audioTrackIndex = findAudioTrack(extractor)
            if (audioTrackIndex < 0) return@withContext null

            extractor.selectTrack(audioTrackIndex)
            val format = extractor.getTrackFormat(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext null
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }
            if (durationUs <= 0L) return@withContext null

            val totalDurationMs = durationUs / 1000L
            val thresholdAmp = dbToShort(thresholdDb).toFloat()

            // 1. Scan leading window [0 .. scanWindowMs]
            val startAudioMs = scanLeadingSilence(extractor, format, mime, thresholdAmp)

            // 2. Scan trailing window [max(0, total - scanWindowMs) .. total]
            val tailStartUs = ((totalDurationMs - scanWindowMs).coerceAtLeast(0L)) * 1000L
            val endAudioMs = scanTrailingSilence(
                extractor = extractor,
                format = format,
                mime = mime,
                tailStartUs = tailStartUs,
                totalDurationMs = totalDurationMs,
                thresholdAmp = thresholdAmp
            )

            val safeStart = startAudioMs.coerceIn(0L, (totalDurationMs - 500L).coerceAtLeast(0L))
            val safeEnd = endAudioMs.coerceIn(safeStart + 250L, totalDurationMs)

            SilenceBounds(
                startAudioMs = safeStart,
                endAudioMs = safeEnd,
                totalDurationMs = totalDurationMs
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith("audio/")) return i
        }
        return -1
    }

    private fun scanLeadingSilence(
        extractor: MediaExtractor,
        format: MediaFormat,
        mime: String,
        thresholdAmp: Float
    ): Long {
        extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        val codec = MediaCodec.createDecoderByType(mime)
        try {
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            val maxScanUs = scanWindowMs * 1000L

            while (true) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inputBuf = codec.getInputBuffer(inIdx)
                        if (inputBuf != null) {
                            val sampleSize = extractor.readSampleData(inputBuf, 0)
                            val sampleTimeUs = extractor.sampleTime
                            if (sampleSize < 0 || sampleTimeUs > maxScanUs) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, sampleTimeUs, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        val rms = computeRms16Bit(outBuf, bufferInfo.offset, bufferInfo.size)
                        if (rms >= thresholdAmp) {
                            codec.releaseOutputBuffer(outIdx, false)
                            return (bufferInfo.presentationTimeUs / 1000L).coerceAtLeast(0L)
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    break
                }
            }
            return 0L
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
    }

    private fun scanTrailingSilence(
        extractor: MediaExtractor,
        format: MediaFormat,
        mime: String,
        tailStartUs: Long,
        totalDurationMs: Long,
        thresholdAmp: Float
    ): Long {
        extractor.seekTo(tailStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val codec = MediaCodec.createDecoderByType(mime)
        var lastAudibleMs = totalDurationMs
        var sawAudible = false
        try {
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false

            while (true) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inputBuf = codec.getInputBuffer(inIdx)
                        if (inputBuf != null) {
                            val sampleSize = extractor.readSampleData(inputBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        val rms = computeRms16Bit(outBuf, bufferInfo.offset, bufferInfo.size)
                        if (rms >= thresholdAmp) {
                            sawAudible = true
                            lastAudibleMs = (bufferInfo.presentationTimeUs / 1000L) + frameWindowMs
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    break
                }
            }
            return if (sawAudible) lastAudibleMs.coerceAtMost(totalDurationMs) else totalDurationMs
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
    }

    private fun computeRms16Bit(buffer: java.nio.ByteBuffer, offset: Int, size: Int): Float {
        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        dup.position(offset)
        dup.limit(offset + size)
        val sampleCount = size / 2
        if (sampleCount <= 0) return 0f

        var sumSquares = 0.0
        for (i in 0 until sampleCount) {
            val s = dup.short.toDouble()
            sumSquares += s * s
        }
        return sqrt(sumSquares / sampleCount).toFloat()
    }
}
