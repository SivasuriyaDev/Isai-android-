#pragma once

#include <array>
#include <atomic>
#include <cstdint>
#include <vector>

namespace isaidsp {

constexpr int kNumEqBands = 10;
constexpr int kSpectrumBins = 32;
constexpr int kFftSize = 512;
constexpr float kEqFrequencies[kNumEqBands] = {
    31.0f, 62.0f, 125.0f, 250.0f, 500.0f,
    1000.0f, 2000.0f, 4000.0f, 8000.0f, 16000.0f
};

enum class EqShape : int {
    Peaking = 0,
    LowShelf = 1,
    HighShelf = 2
};

struct DspParams {
    bool masterBypass = false;
    float inputGainDb = 0.0f;
    float outputGainDb = 0.0f;
    float stereoBalance = 0.0f; // -100 (L) .. 0 (C) .. +100 (R)

    // 10-band EQ + HPF/LPF
    bool eqEnabled = true;
    std::array<float, kNumEqBands> eqGainsDb{2.5f, 3.0f, 1.5f, -1.0f, 0.5f, 1.5f, 2.0f, 2.5f, 3.0f, 2.0f};
    std::array<float, kNumEqBands> eqQ{0.9f, 1.0f, 1.1f, 1.15f, 1.15f, 1.15f, 1.15f, 1.1f, 1.0f, 0.9f};
    std::array<int, kNumEqBands> eqShapes{1, 0, 0, 0, 0, 0, 0, 0, 0, 2};
    bool hpfEnabled = true;
    float hpfHz = 24.0f;
    bool lpfEnabled = false;
    float lpfHz = 18500.0f;

    // Samsung SoundAlive Dual-Axis Tone Macros
    float bassTrebleBalance = 0.0f;      // -100 (Bass Heavy) .. +100 (Treble Crisp)
    float voiceInstrumentBalance = 0.0f; // -100 (Instruments) .. +100 (Vocals)

    // Samsung UHQ Upscaler (Bit & Bandwidth Extension)
    bool uhqEnabled = true;
    int uhqMode = 2;          // 0=off, 1=bit_restore, 2=bandwidth_extend, 3=hires_air
    float uhqAmount = 48.0f;  // 0..100

    // Adaptive Equal-Loudness (Fletcher-Munson contour driven by real device volume)
    bool adaptLoudnessEnabled = true;
    float adaptLoudnessAmount = 55.0f; // 0..100
    float deviceVolumeFraction = 0.7f; // 0..1 live from AudioManager

    // MaxxBass Virtual Sub-Bass Engine
    bool bassEnabled = true;
    int bassMode = 0; // 0=punch, 1=deep_sub, 2=warm, 3=club, 4=cinema
    float bassIntensity = 54.0f;
    float bassFreqHz = 68.0f;
    float bassSubLevel = 44.0f;
    float bassHarmonics = 38.0f;
    float bassSaturation = 22.0f;
    float bassBlend = 75.0f;

    // Tube Amp Pro (2x Oversampled)
    bool tubeEnabled = true;
    int tubeMode = 0; // 0=triode, 1=pentode, 2=class_a, 3=vintage, 4=overdrive
    float tubeDrive = 24.0f;
    float tubeBias = 0.14f;
    float tubeOddEvenMix = 72.0f;
    float tubeOutputDb = 0.5f;
    float tubeBlend = 65.0f;

    // Dolby Atmos-Style 3D Spatial Stage & Sub Separation
    bool spatialEnabled = true;
    int spatialMode = 0; // 0=wide, 1=binaural, 2=theater, 3=studio, 4=speaker, 5=voice
    float spatialWidth = 66.0f;
    float spatialCrossfeed = 26.0f;
    float spatialHeight = 54.0f;
    float spatialDialog = 62.0f;
    float spatialBlend = 78.0f;
    float theaterSubSeparation = 78.0f;
    float instrumentClarity = 74.0f;

    // Concert Hall Reverb
    bool reverbEnabled = false;
    float reverbRoomSize = 28.0f;
    float reverbDamping = 62.0f;
    float reverbPreDelayMs = 8.0f;
    float reverbMix = 14.0f;

    // Adapt Sound L/R Hearing Calibration
    bool hearingEnabled = false;
    int adaptTargetMode = 0; // 0=clear, 1=balanced, 2=soft
    float adaptSoundStrength = 100.0f; // 0..150%
    std::array<float, kNumEqBands> hearingLeftDb{};
    std::array<float, kNumEqBands> hearingRightDb{};

    // Dynamics Compressor (3-band LR4 multiband mastering option)
    bool compressorEnabled = true;
    bool multibandEnabled = true;
    float compThresholdDb = -18.0f;
    float compRatio = 2.0f;
    float compAttackMs = 24.0f;
    float compReleaseMs = 180.0f;
    float compKneeDb = 10.0f;
    float compMakeupDb = 1.5f;

    // True-Peak Limiter
    bool limiterEnabled = true;
    float limiterCeilingDb = -0.5f;
    float limiterReleaseMs = 80.0f;
};

struct Biquad64 {
    double b0 = 1.0, b1 = 0.0, b2 = 0.0;
    double a1 = 0.0, a2 = 0.0;
    double z1L = 0.0, z2L = 0.0;
    double z1R = 0.0, z2R = 0.0;

    void reset() {
        z1L = z2L = z1R = z2R = 0.0;
    }

    inline void sanitizeState() {
        if (!(z1L > -1e4 && z1L < 1e4)) z1L = 0.0;
        if (!(z2L > -1e4 && z2L < 1e4)) z2L = 0.0;
        if (!(z1R > -1e4 && z1R < 1e4)) z1R = 0.0;
        if (!(z2R > -1e4 && z2R < 1e4)) z2R = 0.0;
        if (z1L < 1e-24 && z1L > -1e-24) z1L = 0.0;
        if (z2L < 1e-24 && z2L > -1e-24) z2L = 0.0;
        if (z1R < 1e-24 && z1R > -1e-24) z1R = 0.0;
        if (z2R < 1e-24 && z2R > -1e-24) z2R = 0.0;
    }

    inline void processStereo(double& l, double& r) {
        double outL = b0 * l + z1L;
        z1L = b1 * l - a1 * outL + z2L;
        z2L = b2 * l - a2 * outL;
        l = outL;

        double outR = b0 * r + z1R;
        z1R = b1 * r - a1 * outR + z2R;
        z2R = b2 * r - a2 * outR;
        r = outR;
    }

    inline double processLeft(double l) {
        double out = b0 * l + z1L;
        z1L = b1 * l - a1 * out + z2L;
        z2L = b2 * l - a2 * out;
        return out;
    }

    inline double processRight(double r) {
        double out = b0 * r + z1R;
        z1R = b1 * r - a1 * out + z2R;
        z2R = b2 * r - a2 * out;
        return out;
    }

    double evalMagnitudeDb(double freqHz, double sampleRate) const;
};

class DspEngine {
public:
    DspEngine();

    void configure(int sampleRate, int channelCount);
    void resetState();
    void updateParams(const DspParams& nextParams);
    void setDeviceVolumeFraction(float volumeFraction);
    void setTelemetryEnabled(bool enabled);

    // Interleaved float PCM processing (in-place)
    void processFloatInterleaved(float* data, int frameCount, int channels);

    // Interleaved 16-bit PCM processing (in-place, TPDF dither on float->int16)
    void processInt16Interleaved(int16_t* data, int frameCount, int channels);

    // Telemetry: [0]=peakDb, [1]=rmsDb, [2]=gainReductionDb, [3]=stereoCorr, [4..35]=32 FFT bins (0..1)
    void readTelemetry(float* outBuffer, int maxLen) const;

    // Analytical 64-point log frequency response (20Hz..20kHz) in dB
    void computeFrequencyResponse(float* outMagDb, int numPoints) const;

private:
    void rebuildCoefficients();
    void rebuildLoudnessCoefficients();
    void pushFftSample(float monoSample);
    void computeSpectrumBins();

    int sampleRate_ = 48000;
    int channels_ = 2;

    DspParams activeParams_;
    DspParams pendingParams_;
    std::atomic<bool> paramsDirty_{true};
    std::atomic<bool> telemetryEnabled_{false};
    std::atomic<float> liveVolumeFraction_{0.7f};
    std::atomic_flag paramWriteLock_ = ATOMIC_FLAG_INIT;

    // Biquad chains
    Biquad64 hpfFilter_;
    Biquad64 lpfFilter_;
    std::array<Biquad64, kNumEqBands> eqFilters_;

    // SoundAlive dual-axis tone & loudness contour filters
    Biquad64 macroLowShelf_;
    Biquad64 macroHighShelf_;
    Biquad64 voiceMidFilter_;
    Biquad64 loudLowShelf_;
    Biquad64 loudHighShelf_;
    float lastLoudnessContourKey_ = -1.0f;

    // UHQ Upscaler filters & dynamic envelope
    Biquad64 uhqDetectHp_;
    Biquad64 uhqDetectLp_;
    Biquad64 uhqAirHp_;
    Biquad64 uhqAirLp_;
    Biquad64 uhqSoftLp_;
    double uhqEnv_ = 0.0;
    double prevUhqDetL_ = 0.0;
    double prevUhqDetR_ = 0.0;

    // MaxxBass Virtual Sub-Bass filters
    Biquad64 bassShelfFilter_;
    Biquad64 bassMudDip_;
    Biquad64 bassLpFilter_;
    Biquad64 bassHarmHp_;
    Biquad64 bassHarmLp_;

    // Spatial clarity, 3-stem separation & Dynamic De-Hiss
    Biquad64 clarityAirFilter_;
    Biquad64 mudCutFilter_;
    Biquad64 dialogMidFilter_;
    Biquad64 dialogMudCut_;
    Biquad64 dialogAirFilter_;
    Biquad64 sideHp_;
    Biquad64 sideInstBody_;
    Biquad64 sideVocalPocket_;
    Biquad64 sideInstPresence_;
    Biquad64 sideInstSparkle_;
    Biquad64 deHissHp_;
    Biquad64 deHissSilkShelf_;
    double deHissEnv_ = 0.0;
    double deHissLpL_ = 0.0;
    double deHissLpR_ = 0.0;
    double deHissAlpha_ = 1.0;
    double sideTransFast_ = 0.0;
    double sideTransSlow_ = 0.0;
    Biquad64 haasLpL_, haasLpR_;
    Biquad64 haasHpL_, haasHpR_;
    Biquad64 adaptTargetFilter_;
    std::array<Biquad64, kNumEqBands> hearingLeftFilters_;
    std::array<Biquad64, kNumEqBands> hearingRightFilters_;
    double adaptGainL_ = 1.0;
    double adaptGainR_ = 1.0;

    // Linkwitz-Riley 105Hz Theater Sub-Bass crossover (two cascaded 2nd-order Butterworth LP/HP)
    Biquad64 lrLp1_, lrLp2_;
    Biquad64 lrHp1_, lrHp2_;

    // 3-Band Linkwitz-Riley 4th-order Multiband Compressor crossovers (220 Hz & 3.2 kHz)
    // Plus 3.2 kHz LR4 allpass alignment pair on the Low band for 0.00 dB phase-coherent summation
    Biquad64 mbLowLp1_, mbLowLp2_;
    Biquad64 mbLowHp1_, mbLowHp2_;
    Biquad64 mbHiLp1_, mbHiLp2_;
    Biquad64 mbHiHp1_, mbHiHp2_;
    Biquad64 mbLowAlignLp1_, mbLowAlignLp2_;
    Biquad64 mbLowAlignHp1_, mbLowAlignHp2_;
    double mbEnvLow_ = 0.0;
    double mbEnvMid_ = 0.0;
    double mbEnvHigh_ = 0.0;

    // 2x oversampled tube state (prev sample + DC blocker)
    double prevTubeL_ = 0.0, prevTubeR_ = 0.0;
    double dcX1L_ = 0.0, dcY1L_ = 0.0;
    double dcX1R_ = 0.0, dcY1R_ = 0.0;

    // Binaural ITD crossfeed delay lines (up to ~1ms @ 96kHz)
    static constexpr int kCrossfeedDelayMax = 128;
    std::array<float, kCrossfeedDelayMax> crossBufL_{};
    std::array<float, kCrossfeedDelayMax> crossBufR_{};
    int crossWriteIdx_ = 0;

    // Atmos-style Haas velvet side reflection buffer (up to ~12ms @ 96kHz)
    static constexpr int kHaasDelayMax = 1536;
    std::array<float, kHaasDelayMax> haasBufL_{};
    std::array<float, kHaasDelayMax> haasBufR_{};
    int haasWriteIdx_ = 0;

    // Schroeder/Freeverb Concert Hall Reverb
    static constexpr int kNumCombs = 8;
    static constexpr int kNumAllpass = 4;
    static constexpr int kPreDelayMax = 8192;
    std::vector<float> preDelayL_, preDelayR_;
    int preDelayIdx_ = 0;

    struct CombFilter {
        std::vector<float> buf;
        int idx = 0;
        float filterStore = 0.0f;
    };
    struct AllpassFilter {
        std::vector<float> buf;
        int idx = 0;
    };
    std::array<CombFilter, kNumCombs> combsL_, combsR_;
    std::array<AllpassFilter, kNumAllpass> allpassL_, allpassR_;

    // Broadband Compressor & True-Peak Limiter state
    double compEnv_ = 0.0;
    double limEnv_ = 1.0;
    static constexpr int kLimLookaheadMax = 512;
    std::array<float, kLimLookaheadMax> limDelayL_{};
    std::array<float, kLimLookaheadMax> limDelayR_{};
    int limIdx_ = 0;
    int limLookaheadSamples_ = 144;

    // Control-rate compressor gain interpolation state
    int compCtrlCounter_ = 0;
    double mbGainLow_ = 1.0;
    double mbGainMid_ = 1.0;
    double mbGainHigh_ = 1.0;
    double compGainSmooth_ = 1.0;
    double lastMaxGrDb_ = 0.0;

    // Cached stage constants (computed in rebuildCoefficients / rebuildLoudnessCoefficients)
    double targetInGain_ = 1.0;
    double targetOutGain_ = 1.0;
    double targetBalL_ = 1.0;
    double targetBalR_ = 1.0;
    double targetBassBlend_ = 0.75;
    double bassHarmAmt_ = 0.0;
    double bassSatDrive_ = 1.0;
    double targetTubeBlend_ = 0.65;
    double tubeOutLin_ = 1.0;
    bool tubeActive_ = false;
    double tubeK_ = 1.0;
    double tubeEvenCoeff_ = 0.0;
    double tubeBiasedZero_ = 0.0;
    double tubeDcOffset_ = 0.0;
    double tubeMakeup_ = 1.0;
    double targetUhqAmt_ = 0.48;
    double uhqModeGain_ = 0.25;
    double uhqAttackCoeff_ = 0.99;
    double uhqReleaseCoeff_ = 0.999;
    double targetWidthMul_ = 1.15;
    double dialogBoost_ = 1.0;
    double crossfeedAmt_ = 0.0;
    double targetSpatialBlend_ = 0.78;
    double subSepMix_ = 0.78;
    double instClarityNorm_ = 0.74;
    double heightAmbMix_ = 0.05;
    int crossDelaySamples_ = 14;
    int haasDelayL_ = 408;
    int haasDelayR_ = 561;
    double transFastAtk_ = 0.99;
    double transFastRel_ = 0.999;
    double transSlowC_ = 0.999;
    double deHissAtk_ = 0.99;
    double deHissRel_ = 0.999;
    double deHissAlphaMin_ = 0.5;
    float revRoom_ = 0.77f;
    float revDamp_ = 0.46f;
    double targetRevMix_ = 0.0;
    int preDelaySamples_ = 384;
    double compThresh_ = -18.0;
    double compRatio_ = 2.0;
    double compKnee_ = 10.0;
    double compMakeup_ = 1.188;
    double compAttackCoeff_ = 0.99;
    double compReleaseCoeff_ = 0.999;
    double mbLowRel_ = 0.999;
    double mbMidRel_ = 0.999;
    double mbHiRel_ = 0.999;
    double limCeiling_ = 0.944;
    double limAtkCoeff_ = 0.95;
    double limRelCoeff_ = 0.999;
    bool hasToneMacro_ = false;
    bool hasVoiceMacro_ = false;
    bool hasLoudness_ = false;
    bool hasAdaptTarget_ = false;

    // Smoothed parameters (eliminates zipper noise & clicks on live slider drags)
    double smoothInGain_ = 1.0;
    double smoothOutGain_ = 1.0;
    double smoothBalL_ = 1.0;
    double smoothBalR_ = 1.0;
    double smoothBassBlend_ = 0.75;
    double smoothTubeBlend_ = 0.65;
    double smoothSpatialBlend_ = 0.78;
    double smoothSpatialWidth_ = 1.15;
    double smoothReverbMix_ = 0.0;
    double smoothUhqAmt_ = 0.48;

    // Real-time FFT & Metering (precomputed twiddles + bin mapping)
    std::array<float, kFftSize> fftRing_{};
    std::array<float, kFftSize> fftWindow_{};
    std::array<float, kFftSize / 2> fftTwiddleRe_{};
    std::array<float, kFftSize / 2> fftTwiddleIm_{};
    std::array<int, kSpectrumBins> specK0_{};
    std::array<int, kSpectrumBins> specK1_{};
    int fftWriteIdx_ = 0;
    int fftHopCounter_ = 0;
    uint32_t prngState_ = 0x9E3779B9u;

    std::atomic<float> meterPeakDb_{-90.0f};
    std::atomic<float> meterRmsDb_{-90.0f};
    std::atomic<float> meterGainReductionDb_{0.0f};
    std::atomic<float> meterStereoCorr_{1.0f};
    std::array<std::atomic<float>, kSpectrumBins> spectrumBins_;
};

} // namespace isaidsp
