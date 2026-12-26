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

    // 10-band EQ + HPF/LPF
    bool eqEnabled = true;
    std::array<float, kNumEqBands> eqGainsDb{2.5f, 3.0f, 1.5f, -1.0f, 0.5f, 1.5f, 2.0f, 2.5f, 3.0f, 2.0f};
    std::array<float, kNumEqBands> eqQ{0.9f, 1.0f, 1.1f, 1.15f, 1.15f, 1.15f, 1.15f, 1.1f, 1.0f, 0.9f};
    std::array<int, kNumEqBands> eqShapes{1, 0, 0, 0, 0, 0, 0, 0, 0, 2};
    bool hpfEnabled = true;
    float hpfHz = 24.0f;
    bool lpfEnabled = false;
    float lpfHz = 18500.0f;

    // Bass Engine
    bool bassEnabled = true;
    int bassMode = 0; // 0=punch, 1=deep_sub, 2=warm, 3=club, 4=cinema
    float bassIntensity = 54.0f;
    float bassFreqHz = 68.0f;
    float bassSubLevel = 44.0f;
    float bassHarmonics = 38.0f;
    float bassSaturation = 22.0f;
    float bassBlend = 75.0f;

    // Tube Amp
    bool tubeEnabled = true;
    int tubeMode = 0; // 0=triode, 1=pentode, 2=class_a, 3=vintage, 4=overdrive
    float tubeDrive = 24.0f;
    float tubeBias = 0.14f;
    float tubeOddEvenMix = 72.0f;
    float tubeOutputDb = 0.5f;
    float tubeBlend = 65.0f;

    // Spatial Stage & Sub Separation
    bool spatialEnabled = true;
    int spatialMode = 0; // 0=wide, 1=binaural, 2=theater, 3=studio, 4=speaker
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

    // Adaptive L/R Hearing Calibration
    bool hearingEnabled = false;
    std::array<float, kNumEqBands> hearingLeftDb{};
    std::array<float, kNumEqBands> hearingRightDb{};

    // Dynamics Compressor
    bool compressorEnabled = true;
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

    // Interleaved float PCM processing (in-place)
    void processFloatInterleaved(float* data, int frameCount, int channels);

    // Interleaved 16-bit PCM processing (in-place, dithering on float->int16)
    void processInt16Interleaved(int16_t* data, int frameCount, int channels);

    // Telemetry: [0]=peakDb, [1]=rmsDb, [2]=gainReductionDb, [3]=stereoCorr, [4..35]=32 FFT bins (0..1)
    void readTelemetry(float* outBuffer, int maxLen) const;

    // Analytical 64-point log frequency response (20Hz..20kHz) in dB
    void computeFrequencyResponse(float* outMagDb, int numPoints) const;

private:
    void rebuildCoefficients();
    void pushFftSample(float monoSample);
    void computeSpectrumBins();

    int sampleRate_ = 48000;
    int channels_ = 2;

    DspParams activeParams_;
    DspParams pendingParams_;
    std::atomic<bool> paramsDirty_{true};
    uint32_t paramWriteLock_{0};

    // Biquad chains
    Biquad64 hpfFilter_;
    Biquad64 lpfFilter_;
    std::array<Biquad64, kNumEqBands> eqFilters_;
    Biquad64 bassShelfFilter_;
    Biquad64 bassLpFilter_;
    Biquad64 clarityAirFilter_;
    Biquad64 mudCutFilter_;
    std::array<Biquad64, kNumEqBands> hearingLeftFilters_;
    std::array<Biquad64, kNumEqBands> hearingRightFilters_;

    // Linkwitz-Riley 100Hz spatial split (two cascaded 2nd-order Butterworth LP/HP)
    Biquad64 lrLp1_, lrLp2_;
    Biquad64 lrHp1_, lrHp2_;

    // 2x oversampled tube state (prev sample + DC blocker)
    double prevTubeL_ = 0.0, prevTubeR_ = 0.0;
    double dcX1L_ = 0.0, dcY1L_ = 0.0;
    double dcX1R_ = 0.0, dcY1R_ = 0.0;

    // Binaural ITD crossfeed delay lines (up to ~1ms @ 96kHz)
    static constexpr int kCrossfeedDelayMax = 128;
    std::array<float, kCrossfeedDelayMax> crossBufL_{};
    std::array<float, kCrossfeedDelayMax> crossBufR_{};
    int crossWriteIdx_ = 0;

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

    // Compressor & Limiter state
    double compEnv_ = 0.0;
    double limEnv_ = 1.0;
    static constexpr int kLimLookaheadMax = 512;
    std::array<float, kLimLookaheadMax> limDelayL_{};
    std::array<float, kLimLookaheadMax> limDelayR_{};
    int limIdx_ = 0;
    int limLookaheadSamples_ = 144;

    // Smoothed master gains
    double smoothInGain_ = 1.0;
    double smoothOutGain_ = 1.0;

    // Real-time FFT & Metering
    std::array<float, kFftSize> fftRing_{};
    std::array<float, kFftSize> fftWindow_{};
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
