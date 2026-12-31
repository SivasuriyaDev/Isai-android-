package com.example.audio

import java.nio.ByteBuffer

object NativeDspBridge {
    private val loaded: Boolean = try {
        System.loadLibrary("isaidsp")
        true
    } catch (_: Throwable) {
        false
    }

    @Volatile
    private var nativeHandle: Long = 0L

    @Volatile
    private var masterBypass: Boolean = false

    @Volatile
    private var telemetryEnabled: Boolean = false

    private fun ensureHandle(): Long {
        if (!loaded) return 0L
        var h = nativeHandle
        if (h == 0L) {
            synchronized(this) {
                h = nativeHandle
                if (h == 0L) {
                    h = nativeCreate()
                    nativeHandle = h
                }
            }
        }
        return h
    }

    fun isAvailable(): Boolean = loaded && ensureHandle() != 0L

    fun shouldProcessAudio(): Boolean = isAvailable() && (!masterBypass || telemetryEnabled)

    fun setTelemetryEnabled(enabled: Boolean) {
        telemetryEnabled = enabled
        val h = ensureHandle()
        if (h != 0L) {
            nativeSetTelemetryEnabled(h, enabled)
        }
    }

    fun configure(sampleRate: Int, channelCount: Int) {
        val h = ensureHandle()
        if (h != 0L) {
            nativeConfigure(h, sampleRate, channelCount)
        }
    }

    fun reset() {
        val h = ensureHandle()
        if (h != 0L) {
            nativeReset(h)
        }
    }

    fun setOutputVolumeFraction(fraction: Float) {
        val h = ensureHandle()
        if (h != 0L) {
            nativeSetVolumeFraction(h, fraction.coerceIn(0f, 1f))
        }
    }

    fun updateState(state: DspState) {
        masterBypass = state.masterBypass
        val h = ensureHandle()
        if (h == 0L) return

        val eqGains = FloatArray(10) { idx -> state.eqGainsDb.getOrElse(idx) { 0f } }
        val eqQ = FloatArray(10) { idx -> state.eqQ.getOrElse(idx) { 1f } }
        val eqShapes = IntArray(10) { idx -> state.eqShapes.getOrElse(idx) { EqBandShape.PEAKING }.nativeId }
        val hearingL = FloatArray(10) { idx -> state.hearingLeftDb.getOrElse(idx) { 0f } }
        val hearingR = FloatArray(10) { idx -> state.hearingRightDb.getOrElse(idx) { 0f } }

        nativeUpdateParams(
            handle = h,
            masterBypass = state.masterBypass,
            inputGainDb = state.inputGainDb,
            outputGainDb = state.outputGainDb,
            stereoBalance = state.stereoBalance,
            eqEnabled = state.eqEnabled,
            eqGainsDb = eqGains,
            eqQ = eqQ,
            eqShapes = eqShapes,
            hpfEnabled = state.hpfEnabled,
            hpfHz = state.hpfHz,
            lpfEnabled = state.lpfEnabled,
            lpfHz = state.lpfHz,
            bassTrebleBalance = state.bassTrebleBalance,
            voiceInstrumentBalance = state.voiceInstrumentBalance,
            uhqEnabled = state.uhqEnabled,
            uhqMode = state.uhqMode.nativeId,
            uhqAmount = state.uhqAmount,
            adaptLoudnessEnabled = state.adaptLoudnessEnabled,
            adaptLoudnessAmount = state.adaptLoudnessAmount,
            bassEnabled = state.bassEnabled,
            bassMode = state.bassMode.nativeId,
            bassIntensity = state.bassIntensity,
            bassFreqHz = state.bassFreqHz,
            bassSubLevel = state.bassSubLevel,
            bassHarmonics = state.bassHarmonics,
            bassSaturation = state.bassSaturation,
            bassBlend = state.bassBlend,
            tubeEnabled = state.tubeEnabled,
            tubeMode = state.tubeMode.nativeId,
            tubeDrive = state.tubeDrive,
            tubeBias = state.tubeBias,
            tubeOddEvenMix = state.tubeOddEvenMix,
            tubeOutputDb = state.tubeOutputDb,
            tubeBlend = state.tubeBlend,
            spatialEnabled = state.spatialEnabled,
            spatialMode = state.spatialMode.nativeId,
            spatialWidth = state.spatialWidth,
            spatialCrossfeed = state.spatialCrossfeed,
            spatialHeight = state.spatialHeight,
            spatialDialog = state.spatialDialog,
            spatialBlend = state.spatialBlend,
            theaterSubSeparation = state.theaterSubSeparation,
            instrumentClarity = state.instrumentClarity,
            reverbEnabled = state.reverbEnabled,
            reverbRoomSize = state.reverbRoomSize,
            reverbDamping = state.reverbDamping,
            reverbPreDelayMs = state.reverbPreDelayMs,
            reverbMix = state.reverbMix,
            hearingEnabled = state.hearingEnabled,
            adaptTargetMode = state.adaptTargetMode.nativeId,
            adaptSoundStrength = state.adaptSoundStrength,
            hearingLeftDb = hearingL,
            hearingRightDb = hearingR,
            compressorEnabled = state.compressorEnabled,
            multibandEnabled = state.multibandEnabled,
            compThresholdDb = state.compThresholdDb,
            compRatio = state.compRatio,
            compAttackMs = state.compAttackMs,
            compReleaseMs = state.compReleaseMs,
            compKneeDb = state.compKneeDb,
            compMakeupDb = state.compMakeupDb,
            limiterEnabled = state.limiterEnabled,
            limiterCeilingDb = state.limiterCeilingDb,
            limiterReleaseMs = state.limiterReleaseMs
        )
    }

    fun processFloatDirect(buffer: ByteBuffer, byteOffset: Int, frameCount: Int, channels: Int) {
        val h = ensureHandle()
        if (h != 0L && buffer.isDirect && frameCount > 0) {
            nativeProcessFloatDirect(h, buffer, byteOffset, frameCount, channels)
        }
    }

    fun processInt16Direct(buffer: ByteBuffer, byteOffset: Int, frameCount: Int, channels: Int) {
        val h = ensureHandle()
        if (h != 0L && buffer.isDirect && frameCount > 0) {
            nativeProcessInt16Direct(h, buffer, byteOffset, frameCount, channels)
        }
    }

    fun readTelemetry(): DspTelemetry {
        val h = ensureHandle()
        if (h == 0L) return DspTelemetry()
        val arr = FloatArray(36)
        nativeReadTelemetry(h, arr)
        return DspTelemetry(
            peakDb = arr[0],
            rmsDb = arr[1],
            gainReductionDb = arr[2],
            stereoCorrelation = arr[3],
            spectrumBins = List(32) { idx -> arr[4 + idx].coerceIn(0f, 1f) }
        )
    }

    fun computeFrequencyResponse(numPoints: Int = 64): List<Float> {
        val h = ensureHandle()
        if (h == 0L) return List(numPoints) { 0f }
        val arr = FloatArray(numPoints.coerceIn(8, 128))
        nativeComputeFrequencyResponse(h, arr)
        return arr.toList()
    }

    private external fun nativeCreate(): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeConfigure(handle: Long, sampleRate: Int, channelCount: Int)
    private external fun nativeReset(handle: Long)
    private external fun nativeSetVolumeFraction(handle: Long, volumeFraction: Float)
    private external fun nativeSetTelemetryEnabled(handle: Long, enabled: Boolean)
    private external fun nativeUpdateParams(
        handle: Long,
        masterBypass: Boolean,
        inputGainDb: Float,
        outputGainDb: Float,
        stereoBalance: Float,
        eqEnabled: Boolean,
        eqGainsDb: FloatArray,
        eqQ: FloatArray,
        eqShapes: IntArray,
        hpfEnabled: Boolean,
        hpfHz: Float,
        lpfEnabled: Boolean,
        lpfHz: Float,
        bassTrebleBalance: Float,
        voiceInstrumentBalance: Float,
        uhqEnabled: Boolean,
        uhqMode: Int,
        uhqAmount: Float,
        adaptLoudnessEnabled: Boolean,
        adaptLoudnessAmount: Float,
        bassEnabled: Boolean,
        bassMode: Int,
        bassIntensity: Float,
        bassFreqHz: Float,
        bassSubLevel: Float,
        bassHarmonics: Float,
        bassSaturation: Float,
        bassBlend: Float,
        tubeEnabled: Boolean,
        tubeMode: Int,
        tubeDrive: Float,
        tubeBias: Float,
        tubeOddEvenMix: Float,
        tubeOutputDb: Float,
        tubeBlend: Float,
        spatialEnabled: Boolean,
        spatialMode: Int,
        spatialWidth: Float,
        spatialCrossfeed: Float,
        spatialHeight: Float,
        spatialDialog: Float,
        spatialBlend: Float,
        theaterSubSeparation: Float,
        instrumentClarity: Float,
        reverbEnabled: Boolean,
        reverbRoomSize: Float,
        reverbDamping: Float,
        reverbPreDelayMs: Float,
        reverbMix: Float,
        hearingEnabled: Boolean,
        adaptTargetMode: Int,
        adaptSoundStrength: Float,
        hearingLeftDb: FloatArray,
        hearingRightDb: FloatArray,
        compressorEnabled: Boolean,
        multibandEnabled: Boolean,
        compThresholdDb: Float,
        compRatio: Float,
        compAttackMs: Float,
        compReleaseMs: Float,
        compKneeDb: Float,
        compMakeupDb: Float,
        limiterEnabled: Boolean,
        limiterCeilingDb: Float,
        limiterReleaseMs: Float
    )

    private external fun nativeProcessFloatDirect(
        handle: Long,
        directBuffer: ByteBuffer,
        byteOffset: Int,
        frameCount: Int,
        channels: Int
    )

    private external fun nativeProcessInt16Direct(
        handle: Long,
        directBuffer: ByteBuffer,
        byteOffset: Int,
        frameCount: Int,
        channels: Int
    )

    private external fun nativeReadTelemetry(handle: Long, outArray: FloatArray)
    private external fun nativeComputeFrequencyResponse(handle: Long, outArray: FloatArray)
}
