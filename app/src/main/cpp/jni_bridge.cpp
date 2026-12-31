#include <jni.h>
#include <cstdint>
#include <memory>
#include "dsp_engine.h"

using namespace isaidsp;

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_example_audio_NativeDspBridge_nativeCreate(JNIEnv* /*env*/, jobject /*thiz*/) {
    auto* engine = new DspEngine();
    return reinterpret_cast<jlong>(engine);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeDspBridge_nativeDestroy(JNIEnv* /*env*/, jobject /*thiz*/, jlong handle) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    delete engine;
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeDspBridge_nativeConfigure(
        JNIEnv* /*env*/, jobject /*thiz*/, jlong handle, jint sampleRate, jint channelCount) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->configure(sampleRate, channelCount);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeDspBridge_nativeReset(JNIEnv* /*env*/, jobject /*thiz*/, jlong handle) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->resetState();
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeDspBridge_nativeSetVolumeFraction(
        JNIEnv* /*env*/, jobject /*thiz*/, jlong handle, jfloat volumeFraction) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setDeviceVolumeFraction(volumeFraction);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeDspBridge_nativeSetTelemetryEnabled(
        JNIEnv* /*env*/, jobject /*thiz*/, jlong handle, jboolean enabled) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setTelemetryEnabled(enabled == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeDspBridge_nativeUpdateParams(
        JNIEnv* env,
        jobject /*thiz*/,
        jlong handle,
        jboolean masterBypass,
        jfloat inputGainDb,
        jfloat outputGainDb,
        jfloat stereoBalance,
        jboolean eqEnabled,
        jfloatArray eqGainsDb,
        jfloatArray eqQ,
        jintArray eqShapes,
        jboolean hpfEnabled,
        jfloat hpfHz,
        jboolean lpfEnabled,
        jfloat lpfHz,
        jfloat bassTrebleBalance,
        jfloat voiceInstrumentBalance,
        jboolean uhqEnabled,
        jint uhqMode,
        jfloat uhqAmount,
        jboolean adaptLoudnessEnabled,
        jfloat adaptLoudnessAmount,
        jboolean bassEnabled,
        jint bassMode,
        jfloat bassIntensity,
        jfloat bassFreqHz,
        jfloat bassSubLevel,
        jfloat bassHarmonics,
        jfloat bassSaturation,
        jfloat bassBlend,
        jboolean tubeEnabled,
        jint tubeMode,
        jfloat tubeDrive,
        jfloat tubeBias,
        jfloat tubeOddEvenMix,
        jfloat tubeOutputDb,
        jfloat tubeBlend,
        jboolean spatialEnabled,
        jint spatialMode,
        jfloat spatialWidth,
        jfloat spatialCrossfeed,
        jfloat spatialHeight,
        jfloat spatialDialog,
        jfloat spatialBlend,
        jfloat theaterSubSeparation,
        jfloat instrumentClarity,
        jboolean reverbEnabled,
        jfloat reverbRoomSize,
        jfloat reverbDamping,
        jfloat reverbPreDelayMs,
        jfloat reverbMix,
        jboolean hearingEnabled,
        jint adaptTargetMode,
        jfloat adaptSoundStrength,
        jfloatArray hearingLeftDb,
        jfloatArray hearingRightDb,
        jboolean compressorEnabled,
        jboolean multibandEnabled,
        jfloat compThresholdDb,
        jfloat compRatio,
        jfloat compAttackMs,
        jfloat compReleaseMs,
        jfloat compKneeDb,
        jfloat compMakeupDb,
        jboolean limiterEnabled,
        jfloat limiterCeilingDb,
        jfloat limiterReleaseMs
) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (!engine) return;

    DspParams p;
    p.masterBypass = masterBypass == JNI_TRUE;
    p.inputGainDb = inputGainDb;
    p.outputGainDb = outputGainDb;
    p.stereoBalance = stereoBalance;
    p.eqEnabled = eqEnabled == JNI_TRUE;
    p.hpfEnabled = hpfEnabled == JNI_TRUE;
    p.hpfHz = hpfHz;
    p.lpfEnabled = lpfEnabled == JNI_TRUE;
    p.lpfHz = lpfHz;
    p.bassTrebleBalance = bassTrebleBalance;
    p.voiceInstrumentBalance = voiceInstrumentBalance;
    p.uhqEnabled = uhqEnabled == JNI_TRUE;
    p.uhqMode = uhqMode;
    p.uhqAmount = uhqAmount;
    p.adaptLoudnessEnabled = adaptLoudnessEnabled == JNI_TRUE;
    p.adaptLoudnessAmount = adaptLoudnessAmount;

    if (eqGainsDb && env->GetArrayLength(eqGainsDb) >= kNumEqBands) {
        env->GetFloatArrayRegion(eqGainsDb, 0, kNumEqBands, p.eqGainsDb.data());
    }
    if (eqQ && env->GetArrayLength(eqQ) >= kNumEqBands) {
        env->GetFloatArrayRegion(eqQ, 0, kNumEqBands, p.eqQ.data());
    }
    if (eqShapes && env->GetArrayLength(eqShapes) >= kNumEqBands) {
        jint tmp[kNumEqBands];
        env->GetIntArrayRegion(eqShapes, 0, kNumEqBands, tmp);
        for (int i = 0; i < kNumEqBands; ++i) p.eqShapes[i] = static_cast<int>(tmp[i]);
    }

    p.bassEnabled = bassEnabled == JNI_TRUE;
    p.bassMode = bassMode;
    p.bassIntensity = bassIntensity;
    p.bassFreqHz = bassFreqHz;
    p.bassSubLevel = bassSubLevel;
    p.bassHarmonics = bassHarmonics;
    p.bassSaturation = bassSaturation;
    p.bassBlend = bassBlend;

    p.tubeEnabled = tubeEnabled == JNI_TRUE;
    p.tubeMode = tubeMode;
    p.tubeDrive = tubeDrive;
    p.tubeBias = tubeBias;
    p.tubeOddEvenMix = tubeOddEvenMix;
    p.tubeOutputDb = tubeOutputDb;
    p.tubeBlend = tubeBlend;

    p.spatialEnabled = spatialEnabled == JNI_TRUE;
    p.spatialMode = spatialMode;
    p.spatialWidth = spatialWidth;
    p.spatialCrossfeed = spatialCrossfeed;
    p.spatialHeight = spatialHeight;
    p.spatialDialog = spatialDialog;
    p.spatialBlend = spatialBlend;
    p.theaterSubSeparation = theaterSubSeparation;
    p.instrumentClarity = instrumentClarity;

    p.reverbEnabled = reverbEnabled == JNI_TRUE;
    p.reverbRoomSize = reverbRoomSize;
    p.reverbDamping = reverbDamping;
    p.reverbPreDelayMs = reverbPreDelayMs;
    p.reverbMix = reverbMix;

    p.hearingEnabled = hearingEnabled == JNI_TRUE;
    p.adaptTargetMode = adaptTargetMode;
    p.adaptSoundStrength = adaptSoundStrength;
    if (hearingLeftDb && env->GetArrayLength(hearingLeftDb) >= kNumEqBands) {
        env->GetFloatArrayRegion(hearingLeftDb, 0, kNumEqBands, p.hearingLeftDb.data());
    }
    if (hearingRightDb && env->GetArrayLength(hearingRightDb) >= kNumEqBands) {
        env->GetFloatArrayRegion(hearingRightDb, 0, kNumEqBands, p.hearingRightDb.data());
    }

    p.compressorEnabled = compressorEnabled == JNI_TRUE;
    p.multibandEnabled = multibandEnabled == JNI_TRUE;
    p.compThresholdDb = compThresholdDb;
    p.compRatio = compRatio;
    p.compAttackMs = compAttackMs;
    p.compReleaseMs = compReleaseMs;
    p.compKneeDb = compKneeDb;
    p.compMakeupDb = compMakeupDb;

    p.limiterEnabled = limiterEnabled == JNI_TRUE;
    p.limiterCeilingDb = limiterCeilingDb;
    p.limiterReleaseMs = limiterReleaseMs;

    engine->updateParams(p);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeDspBridge_nativeProcessFloatDirect(
        JNIEnv* env, jobject /*thiz*/, jlong handle, jobject directBuffer, jint byteOffset, jint frameCount, jint channels) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (!engine || !directBuffer) return;
    auto* base = static_cast<uint8_t*>(env->GetDirectBufferAddress(directBuffer));
    if (!base) return;
    auto* pcm = reinterpret_cast<float*>(base + byteOffset);
    engine->processFloatInterleaved(pcm, frameCount, channels);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeDspBridge_nativeProcessInt16Direct(
        JNIEnv* env, jobject /*thiz*/, jlong handle, jobject directBuffer, jint byteOffset, jint frameCount, jint channels) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (!engine || !directBuffer) return;
    auto* base = static_cast<uint8_t*>(env->GetDirectBufferAddress(directBuffer));
    if (!base) return;
    auto* pcm = reinterpret_cast<int16_t*>(base + byteOffset);
    engine->processInt16Interleaved(pcm, frameCount, channels);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeDspBridge_nativeReadTelemetry(
        JNIEnv* env, jobject /*thiz*/, jlong handle, jfloatArray outArray) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (!engine || !outArray) return;
    jsize len = env->GetArrayLength(outArray);
    if (len <= 0) return;
    float buf[40]{};
    int copyLen = len < 40 ? static_cast<int>(len) : 40;
    engine->readTelemetry(buf, copyLen);
    env->SetFloatArrayRegion(outArray, 0, copyLen, buf);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeDspBridge_nativeComputeFrequencyResponse(
        JNIEnv* env, jobject /*thiz*/, jlong handle, jfloatArray outArray) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (!engine || !outArray) return;
    jsize len = env->GetArrayLength(outArray);
    if (len <= 0 || len > 128) return;
    float buf[128]{};
    engine->computeFrequencyResponse(buf, static_cast<int>(len));
    env->SetFloatArrayRegion(outArray, 0, len, buf);
}

} // extern "C"
