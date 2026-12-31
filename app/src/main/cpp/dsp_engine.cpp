#include "dsp_engine.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace isaidsp {

namespace {

constexpr double kPi = 3.14159265358979323846;

inline double dbToLinear(double db) {
    return std::pow(10.0, db * 0.05);
}

inline double linearToDb(double lin) {
    return 20.0 * std::log10(std::max(1e-7, lin));
}

inline double sanitizeDouble(double x) {
    if (!(x > -16.0 && x < 16.0)) return 0.0;
    if (x < 1e-24 && x > -1e-24) return 0.0;
    return x;
}

inline float sanitizeFloat(float x) {
    if (!(x > -16.0f && x < 16.0f)) return 0.0f;
    if (x < 1e-20f && x > -1e-20f) return 0.0f;
    return x;
}

enum class FilterType {
    Peaking,
    LowShelf,
    HighShelf,
    HighPass,
    LowPass
};

void designBiquad(Biquad64& out, FilterType type, double freqHz, double sampleRate, double q, double gainDb) {
    double safeFs = std::max(8000.0, sampleRate);
    double clampedF = std::max(12.0, std::min(safeFs * 0.46, freqHz));
    double w0 = (2.0 * kPi * clampedF) / safeFs;
    double cosW0 = std::cos(w0);
    double sinW0 = std::sin(w0);
    double safeQ = std::max(0.25, std::min(10.0, q));
    double A = std::pow(10.0, std::max(-24.0, std::min(24.0, gainDb)) * 0.025);

    double b0 = 1.0, b1 = 0.0, b2 = 0.0;
    double a0 = 1.0, a1 = 0.0, a2 = 0.0;

    switch (type) {
        case FilterType::Peaking: {
            double alpha = sinW0 / (2.0 * safeQ);
            b0 = 1.0 + alpha * A;
            b1 = -2.0 * cosW0;
            b2 = 1.0 - alpha * A;
            a0 = 1.0 + alpha / A;
            a1 = -2.0 * cosW0;
            a2 = 1.0 - alpha / A;
            break;
        }
        case FilterType::LowShelf: {
            double S = std::max(0.3, std::min(2.0, safeQ));
            double inner = std::max(0.0, (A + 1.0 / A) * (1.0 / S - 1.0) + 2.0);
            double alpha = (sinW0 * 0.5) * std::sqrt(inner);
            double twoSqrtAAlpha = 2.0 * std::sqrt(A) * alpha;
            b0 = A * ((A + 1.0) - (A - 1.0) * cosW0 + twoSqrtAAlpha);
            b1 = 2.0 * A * ((A - 1.0) - (A + 1.0) * cosW0);
            b2 = A * ((A + 1.0) - (A - 1.0) * cosW0 - twoSqrtAAlpha);
            a0 = (A + 1.0) + (A - 1.0) * cosW0 + twoSqrtAAlpha;
            a1 = -2.0 * ((A - 1.0) + (A + 1.0) * cosW0);
            a2 = (A + 1.0) + (A - 1.0) * cosW0 - twoSqrtAAlpha;
            break;
        }
        case FilterType::HighShelf: {
            double S = std::max(0.3, std::min(2.0, safeQ));
            double inner = std::max(0.0, (A + 1.0 / A) * (1.0 / S - 1.0) + 2.0);
            double alpha = (sinW0 * 0.5) * std::sqrt(inner);
            double twoSqrtAAlpha = 2.0 * std::sqrt(A) * alpha;
            b0 = A * ((A + 1.0) + (A - 1.0) * cosW0 + twoSqrtAAlpha);
            b1 = -2.0 * A * ((A - 1.0) + (A + 1.0) * cosW0);
            b2 = A * ((A + 1.0) + (A - 1.0) * cosW0 - twoSqrtAAlpha);
            a0 = (A + 1.0) - (A - 1.0) * cosW0 + twoSqrtAAlpha;
            a1 = 2.0 * ((A - 1.0) - (A + 1.0) * cosW0);
            a2 = (A + 1.0) - (A - 1.0) * cosW0 - twoSqrtAAlpha;
            break;
        }
        case FilterType::HighPass: {
            double alpha = sinW0 / (2.0 * safeQ);
            b0 = (1.0 + cosW0) * 0.5;
            b1 = -(1.0 + cosW0);
            b2 = (1.0 + cosW0) * 0.5;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cosW0;
            a2 = 1.0 - alpha;
            break;
        }
        case FilterType::LowPass: {
            double alpha = sinW0 / (2.0 * safeQ);
            b0 = (1.0 - cosW0) * 0.5;
            b1 = 1.0 - cosW0;
            b2 = (1.0 - cosW0) * 0.5;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cosW0;
            a2 = 1.0 - alpha;
            break;
        }
    }

    double invA0 = 1.0 / std::max(1e-12, a0);
    out.b0 = b0 * invA0;
    out.b1 = b1 * invA0;
    out.b2 = b2 * invA0;
    out.a1 = a1 * invA0;
    out.a2 = a2 * invA0;
}

inline double softKneeGainRedDb(double envDb, double threshDb, double ratio, double kneeDb) {
    if (ratio <= 1.01) return 0.0;
    double overDb = envDb - threshDb;
    if (2.0 * overDb > kneeDb) {
        return overDb * (1.0 - 1.0 / ratio);
    } else if (2.0 * std::abs(overDb) <= kneeDb) {
        double tmp = overDb + kneeDb * 0.5;
        return ((1.0 - 1.0 / ratio) * tmp * tmp) / (2.0 * kneeDb);
    }
    return 0.0;
}

inline double tubeWaveshapeFast(double x, double k, double evenCoeff, double biasedZero, double dcOffset, double makeup) {
    double biased = x + biasedZero;
    double symPart = std::tanh(k * biased) / k;
    double asymScale = biased >= 0.0 ? (k * 1.15) : (k * 0.85);
    double asymPart = std::tanh(asymScale * biased) / k;
    double blended = (symPart * (1.0 - evenCoeff) + asymPart * evenCoeff - dcOffset) * makeup;
    return std::max(-1.0, std::min(1.0, sanitizeDouble(blended)));
}

} // namespace

double Biquad64::evalMagnitudeDb(double freqHz, double sampleRate) const {
    double w = (2.0 * kPi * freqHz) / std::max(8000.0, sampleRate);
    double c1 = std::cos(w), s1 = std::sin(w);
    double c2 = std::cos(2.0 * w), s2 = std::sin(2.0 * w);

    double numRe = b0 + b1 * c1 + b2 * c2;
    double numIm = -b1 * s1 - b2 * s2;
    double denRe = 1.0 + a1 * c1 + a2 * c2;
    double denIm = -a1 * s1 - a2 * s2;

    double magSq = (numRe * numRe + numIm * numIm) / std::max(1e-14, denRe * denRe + denIm * denIm);
    return 10.0 * std::log10(std::max(1e-8, magSq));
}

DspEngine::DspEngine() {
    for (auto& b : spectrumBins_) {
        b.store(0.0f, std::memory_order_relaxed);
    }
    for (int i = 0; i < kFftSize; ++i) {
        fftWindow_[i] = 0.5f * (1.0f - std::cos(2.0f * static_cast<float>(kPi) * i / (kFftSize - 1)));
    }
    for (int i = 0; i < kFftSize / 2; ++i) {
        double ang = (-2.0 * kPi * i) / kFftSize;
        fftTwiddleRe_[i] = static_cast<float>(std::cos(ang));
        fftTwiddleIm_[i] = static_cast<float>(std::sin(ang));
    }
    configure(48000, 2);
}

void DspEngine::configure(int sampleRate, int channelCount) {
    sampleRate_ = std::max(8000, std::min(192000, sampleRate));
    channels_ = std::max(1, std::min(2, channelCount));

    // Allocate Freeverb comb & allpass buffers scaled to sample rate
    static constexpr int kCombTuning[kNumCombs] = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
    static constexpr int kAllpassTuning[kNumAllpass] = {556, 441, 341, 225};
    constexpr int kStereoSpread = 23;
    double srScale = static_cast<double>(sampleRate_) / 44100.0;

    for (int i = 0; i < kNumCombs; ++i) {
        int lenL = std::max(64, static_cast<int>(std::round(kCombTuning[i] * srScale)));
        int lenR = std::max(64, static_cast<int>(std::round((kCombTuning[i] + kStereoSpread) * srScale)));
        combsL_[i].buf.assign(lenL, 0.0f);
        combsL_[i].idx = 0;
        combsL_[i].filterStore = 0.0f;
        combsR_[i].buf.assign(lenR, 0.0f);
        combsR_[i].idx = 0;
        combsR_[i].filterStore = 0.0f;
    }

    for (int i = 0; i < kNumAllpass; ++i) {
        int lenL = std::max(32, static_cast<int>(std::round(kAllpassTuning[i] * srScale)));
        int lenR = std::max(32, static_cast<int>(std::round((kAllpassTuning[i] + kStereoSpread) * srScale)));
        allpassL_[i].buf.assign(lenL, 0.0f);
        allpassL_[i].idx = 0;
        allpassR_[i].buf.assign(lenR, 0.0f);
        allpassR_[i].idx = 0;
    }

    preDelayL_.assign(kPreDelayMax, 0.0f);
    preDelayR_.assign(kPreDelayMax, 0.0f);
    limLookaheadSamples_ = std::max(32, std::min(kLimLookaheadMax - 1, static_cast<int>(sampleRate_ * 0.0025)));

    // Precompute log-spaced spectrum bin bounds once per sampleRate change
    int halfBins = kFftSize / 2;
    float binHz = static_cast<float>(sampleRate_) / static_cast<float>(kFftSize);
    for (int b = 0; b < kSpectrumBins; ++b) {
        float t0 = static_cast<float>(b) / kSpectrumBins;
        float t1 = static_cast<float>(b + 1) / kSpectrumBins;
        float f0 = 35.0f * std::pow(18000.0f / 35.0f, t0);
        float f1 = 35.0f * std::pow(18000.0f / 35.0f, t1);
        int k0 = std::max(1, std::min(halfBins - 1, static_cast<int>(f0 / binHz)));
        int k1 = std::max(k0, std::min(halfBins - 1, static_cast<int>(f1 / binHz)));
        specK0_[b] = k0;
        specK1_[b] = k1;
    }

    resetState();
    lastLoudnessContourKey_ = -1.0f;
    paramsDirty_.store(true, std::memory_order_release);
    rebuildCoefficients();
}

void DspEngine::resetState() {
    hpfFilter_.reset();
    lpfFilter_.reset();
    for (auto& f : eqFilters_) f.reset();
    macroLowShelf_.reset();
    macroHighShelf_.reset();
    voiceMidFilter_.reset();
    loudLowShelf_.reset();
    loudHighShelf_.reset();
    uhqDetectHp_.reset();
    uhqDetectLp_.reset();
    uhqAirHp_.reset();
    uhqAirLp_.reset();
    uhqSoftLp_.reset();
    uhqEnv_ = 0.0;
    prevUhqDetL_ = 0.0;
    prevUhqDetR_ = 0.0;
    bassShelfFilter_.reset();
    bassMudDip_.reset();
    bassLpFilter_.reset();
    bassHarmHp_.reset();
    bassHarmLp_.reset();
    clarityAirFilter_.reset();
    mudCutFilter_.reset();
    dialogMidFilter_.reset();
    dialogMudCut_.reset();
    dialogAirFilter_.reset();
    sideHp_.reset();
    sideInstBody_.reset();
    sideVocalPocket_.reset();
    sideInstPresence_.reset();
    sideInstSparkle_.reset();
    deHissHp_.reset();
    deHissSilkShelf_.reset();
    deHissEnv_ = 0.0;
    deHissLpL_ = 0.0;
    deHissLpR_ = 0.0;
    deHissAlpha_ = 1.0;
    sideTransFast_ = 0.0;
    sideTransSlow_ = 0.0;
    haasLpL_.reset();
    haasLpR_.reset();
    haasHpL_.reset();
    haasHpR_.reset();
    adaptTargetFilter_.reset();
    for (auto& f : hearingLeftFilters_) f.reset();
    for (auto& f : hearingRightFilters_) f.reset();
    adaptGainL_ = 1.0;
    adaptGainR_ = 1.0;
    lrLp1_.reset();
    lrLp2_.reset();
    lrHp1_.reset();
    lrHp2_.reset();
    mbLowLp1_.reset();
    mbLowLp2_.reset();
    mbLowHp1_.reset();
    mbLowHp2_.reset();
    mbHiLp1_.reset();
    mbHiLp2_.reset();
    mbHiHp1_.reset();
    mbHiHp2_.reset();
    mbLowAlignLp1_.reset();
    mbLowAlignLp2_.reset();
    mbLowAlignHp1_.reset();
    mbLowAlignHp2_.reset();
    mbEnvLow_ = mbEnvMid_ = mbEnvHigh_ = 0.0;

    prevTubeL_ = prevTubeR_ = 0.0;
    dcX1L_ = dcY1L_ = dcX1R_ = dcY1R_ = 0.0;
    crossBufL_.fill(0.0f);
    crossBufR_.fill(0.0f);
    crossWriteIdx_ = 0;
    haasBufL_.fill(0.0f);
    haasBufR_.fill(0.0f);
    haasWriteIdx_ = 0;
    std::fill(preDelayL_.begin(), preDelayL_.end(), 0.0f);
    std::fill(preDelayR_.begin(), preDelayR_.end(), 0.0f);
    preDelayIdx_ = 0;
    for (auto& c : combsL_) {
        std::fill(c.buf.begin(), c.buf.end(), 0.0f);
        c.filterStore = 0.0f;
    }
    for (auto& c : combsR_) {
        std::fill(c.buf.begin(), c.buf.end(), 0.0f);
        c.filterStore = 0.0f;
    }
    for (auto& a : allpassL_) std::fill(a.buf.begin(), a.buf.end(), 0.0f);
    for (auto& a : allpassR_) std::fill(a.buf.begin(), a.buf.end(), 0.0f);
    compEnv_ = 0.0;
    limEnv_ = 1.0;
    compCtrlCounter_ = 0;
    mbGainLow_ = 1.0;
    mbGainMid_ = 1.0;
    mbGainHigh_ = 1.0;
    compGainSmooth_ = 1.0;
    lastMaxGrDb_ = 0.0;
    limDelayL_.fill(0.0f);
    limDelayR_.fill(0.0f);
    limIdx_ = 0;
    fftRing_.fill(0.0f);
    fftWriteIdx_ = 0;
    fftHopCounter_ = 0;
}

void DspEngine::updateParams(const DspParams& nextParams) {
    while (paramWriteLock_.test_and_set(std::memory_order_acquire)) {}
    pendingParams_ = nextParams;
    paramsDirty_.store(true, std::memory_order_release);
    paramWriteLock_.clear(std::memory_order_release);
}

void DspEngine::setDeviceVolumeFraction(float volumeFraction) {
    float clamped = std::max(0.0f, std::min(1.0f, volumeFraction));
    liveVolumeFraction_.store(clamped, std::memory_order_relaxed);
}

void DspEngine::setTelemetryEnabled(bool enabled) {
    telemetryEnabled_.store(enabled, std::memory_order_relaxed);
}

void DspEngine::rebuildLoudnessCoefficients() {
    const double sr = static_cast<double>(sampleRate_);
    const float vol = liveVolumeFraction_.load(std::memory_order_relaxed);
    const float amt = activeParams_.adaptLoudnessEnabled ? (activeParams_.adaptLoudnessAmount / 100.0f) : 0.0f;
    // Fletcher-Munson contour ramps in smoothly below 80% volume, maxing at low volume.
    float lowVolFactor = std::max(0.0f, std::min(1.0f, (0.82f - vol) / 0.65f));
    float key = amt * lowVolFactor;
    if (std::abs(key - lastLoudnessContourKey_) < 0.015f) return;
    lastLoudnessContourKey_ = key;
    hasLoudness_ = activeParams_.adaptLoudnessEnabled && key > 0.02f;

    double lowBoostDb = key * 4.2;
    double highBoostDb = key * 2.8;
    designBiquad(loudLowShelf_, FilterType::LowShelf, 74.0, sr, 0.72, lowBoostDb);
    designBiquad(loudHighShelf_, FilterType::HighShelf, 10200.0, sr, 0.75, highBoostDb);
}

void DspEngine::rebuildCoefficients() {
    if (paramsDirty_.load(std::memory_order_acquire)) {
        if (!paramWriteLock_.test_and_set(std::memory_order_acquire)) {
            activeParams_ = pendingParams_;
            paramsDirty_.store(false, std::memory_order_release);
            paramWriteLock_.clear(std::memory_order_release);
        }
    }

    const double sr = static_cast<double>(sampleRate_);
    designBiquad(hpfFilter_, FilterType::HighPass, activeParams_.hpfHz, sr, 0.707, 0.0);
    designBiquad(lpfFilter_, FilterType::LowPass, activeParams_.lpfHz, sr, 0.707, 0.0);

    const double adaptScale = std::max(0.0, std::min(1.5, static_cast<double>(activeParams_.adaptSoundStrength) / 100.0));
    double sumHearL = 0.0, sumHearR = 0.0;
    for (int i = 0; i < kNumEqBands; ++i) {
        FilterType ft = FilterType::Peaking;
        if (activeParams_.eqShapes[i] == 1) ft = FilterType::LowShelf;
        else if (activeParams_.eqShapes[i] == 2) ft = FilterType::HighShelf;

        designBiquad(
            eqFilters_[i],
            ft,
            kEqFrequencies[i],
            sr,
            activeParams_.eqQ[i],
            activeParams_.eqGainsDb[i]
        );
        // Smooth 1-octave Q (1.41) blends L/R ear compensation curves cleanly like Samsung Adapt Sound
        double hGainL = std::max(-9.0, std::min(9.0, static_cast<double>(activeParams_.hearingLeftDb[i]) * adaptScale));
        double hGainR = std::max(-9.0, std::min(9.0, static_cast<double>(activeParams_.hearingRightDb[i]) * adaptScale));
        sumHearL += hGainL;
        sumHearR += hGainR;
        designBiquad(hearingLeftFilters_[i], FilterType::Peaking, kEqFrequencies[i], sr, 1.41, hGainL);
        designBiquad(hearingRightFilters_[i], FilterType::Peaking, kEqFrequencies[i], sr, 1.41, hGainR);
    }

    // Center-lock perceived loudness normalization when L/R ears have asymmetric EQ boost
    double avgHearL = sumHearL / kNumEqBands;
    double avgHearR = sumHearR / kNumEqBands;
    adaptGainL_ = dbToLinear(-0.28 * std::max(-2.0, std::min(6.0, avgHearL)));
    adaptGainR_ = dbToLinear(-0.28 * std::max(-2.0, std::min(6.0, avgHearR)));

    // Adapt Sound Target Contour (Clear / Balanced / Soft)
    if (activeParams_.adaptTargetMode == 0) {
        designBiquad(adaptTargetFilter_, FilterType::HighShelf, 3600.0, sr, 0.78, 1.6 * adaptScale);
    } else if (activeParams_.adaptTargetMode == 2) {
        designBiquad(adaptTargetFilter_, FilterType::HighShelf, 6800.0, sr, 0.75, -2.0 * adaptScale);
    } else {
        designBiquad(adaptTargetFilter_, FilterType::HighShelf, 6000.0, sr, 0.75, 0.0);
    }

    // SoundAlive dual-axis tone macros
    double bt = std::max(-1.0, std::min(1.0, static_cast<double>(activeParams_.bassTrebleBalance) / 100.0));
    designBiquad(macroLowShelf_, FilterType::LowShelf, 92.0, sr, 0.72, -bt * 3.8);
    designBiquad(macroHighShelf_, FilterType::HighShelf, 7500.0, sr, 0.75, bt * 3.8);

    double vi = std::max(-1.0, std::min(1.0, static_cast<double>(activeParams_.voiceInstrumentBalance) / 100.0));
    designBiquad(voiceMidFilter_, FilterType::Peaking, 1950.0, sr, 0.90, vi * 3.6);

    // UHQ Upscaler filters (isolate 3.2-10.5kHz musical region -> clean 2x-oversampled 7.8-14.5kHz air)
    designBiquad(uhqDetectHp_, FilterType::HighPass, 3200.0, sr, 0.707, 0.0);
    designBiquad(uhqDetectLp_, FilterType::LowPass, 10500.0, sr, 0.707, 0.0);
    designBiquad(uhqAirHp_, FilterType::HighPass, 7800.0, sr, 0.707, 0.0);
    designBiquad(uhqAirLp_, FilterType::LowPass, 14500.0, sr, 0.707, 0.0);
    designBiquad(uhqSoftLp_, FilterType::LowPass, 16500.0, sr, 0.707, 0.0);

    // MaxxBass Virtual Sub-Bass Engine + 235Hz mud-pocket cleanup
    double bassBlend = std::max(0.0, std::min(1.0, activeParams_.bassBlend / 100.0));
    double subBoostDb = (activeParams_.bassIntensity * 0.048 + activeParams_.bassSubLevel * 0.030) * bassBlend;
    designBiquad(bassShelfFilter_, FilterType::LowShelf, activeParams_.bassFreqHz, sr, 0.76, subBoostDb);
    double mudCutDb = -(activeParams_.bassIntensity / 100.0) * 1.6 * bassBlend;
    designBiquad(bassMudDip_, FilterType::Peaking, 235.0, sr, 1.45, mudCutDb);
    designBiquad(bassLpFilter_, FilterType::LowPass, activeParams_.bassFreqHz * 1.4, sr, 0.707, 0.0);
    designBiquad(bassHarmHp_, FilterType::HighPass, 78.0, sr, 0.707, 0.0);
    designBiquad(bassHarmLp_, FilterType::LowPass, 195.0, sr, 0.707, 0.0);

    // 3-Stem Theater Separation (Subwoofer <105Hz / Center Vocal Mid / Rich Low-Noise Stereo Instruments)
    double instClarity = activeParams_.instrumentClarity / 100.0;
    double subSep = activeParams_.theaterSubSeparation / 100.0;
    double airGain = instClarity * 0.65 + (activeParams_.spatialHeight / 100.0) * 0.45;
    designBiquad(clarityAirFilter_, FilterType::HighShelf, 9200.0, sr, 0.85, airGain);
    designBiquad(mudCutFilter_, FilterType::Peaking, 210.0, sr, 1.35, -2.5 * subSep);

    double dialogDelta = (activeParams_.spatialDialog - 50.0) / 50.0; // -1..+1
    double dialogGain = 0.9 * instClarity + dialogDelta * 1.8;
    designBiquad(dialogMidFilter_, FilterType::Peaking, 2250.0, sr, 1.15, dialogGain);
    designBiquad(dialogMudCut_, FilterType::Peaking, 195.0, sr, 1.45, -1.6 * subSep);
    designBiquad(dialogAirFilter_, FilterType::Peaking, 5400.0, sr, 1.30, 1.0 * instClarity + std::max(0.0, dialogDelta) * 0.8);

    // Side channel: 165Hz HPF locks bass center; 440Hz warms strings/keys/guitar body; 1.95kHz vocal pocket; 3.85kHz pluck detail; 9.2kHz silky air bell (not hiss shelf!)
    designBiquad(sideHp_, FilterType::HighPass, 165.0, sr, 0.707, 0.0);
    designBiquad(sideInstBody_, FilterType::Peaking, 440.0, sr, 0.95, 1.5 * instClarity);
    designBiquad(sideVocalPocket_, FilterType::Peaking, 1950.0, sr, 1.15, -(1.2 * instClarity + 0.5 * subSep));
    designBiquad(sideInstPresence_, FilterType::Peaking, 3850.0, sr, 1.10, 1.9 * instClarity);
    designBiquad(sideInstSparkle_, FilterType::Peaking, 9200.0, sr, 0.85, 1.15 * instClarity);

    // Codec De-Hiss detector (>6.2kHz) + ultra-high anti-fizz silk shelf (>13.8kHz)
    designBiquad(deHissHp_, FilterType::HighPass, 6200.0, sr, 0.707, 0.0);
    designBiquad(deHissSilkShelf_, FilterType::HighShelf, 13800.0, sr, 0.72, -1.8);

    designBiquad(haasHpL_, FilterType::HighPass, 240.0, sr, 0.707, 0.0);
    designBiquad(haasHpR_, FilterType::HighPass, 240.0, sr, 0.707, 0.0);
    designBiquad(haasLpL_, FilterType::LowPass, 3800.0, sr, 0.707, 0.0);
    designBiquad(haasLpR_, FilterType::LowPass, 3800.0, sr, 0.707, 0.0);

    // 105Hz Linkwitz-Riley 4th-order Theater Subwoofer crossover
    designBiquad(lrLp1_, FilterType::LowPass, 105.0, sr, 0.7071, 0.0);
    designBiquad(lrLp2_, FilterType::LowPass, 105.0, sr, 0.7071, 0.0);
    designBiquad(lrHp1_, FilterType::HighPass, 105.0, sr, 0.7071, 0.0);
    designBiquad(lrHp2_, FilterType::HighPass, 105.0, sr, 0.7071, 0.0);

    // 3-Band Multiband Compressor LR4 crossovers (220 Hz & 3.2 kHz) + 3.2 kHz phase alignment
    designBiquad(mbLowLp1_, FilterType::LowPass, 220.0, sr, 0.7071, 0.0);
    designBiquad(mbLowLp2_, FilterType::LowPass, 220.0, sr, 0.7071, 0.0);
    designBiquad(mbLowHp1_, FilterType::HighPass, 220.0, sr, 0.7071, 0.0);
    designBiquad(mbLowHp2_, FilterType::HighPass, 220.0, sr, 0.7071, 0.0);
    designBiquad(mbHiLp1_, FilterType::LowPass, 3200.0, sr, 0.7071, 0.0);
    designBiquad(mbHiLp2_, FilterType::LowPass, 3200.0, sr, 0.7071, 0.0);
    designBiquad(mbHiHp1_, FilterType::HighPass, 3200.0, sr, 0.7071, 0.0);
    designBiquad(mbHiHp2_, FilterType::HighPass, 3200.0, sr, 0.7071, 0.0);
    designBiquad(mbLowAlignLp1_, FilterType::LowPass, 3200.0, sr, 0.7071, 0.0);
    designBiquad(mbLowAlignLp2_, FilterType::LowPass, 3200.0, sr, 0.7071, 0.0);
    designBiquad(mbLowAlignHp1_, FilterType::HighPass, 3200.0, sr, 0.7071, 0.0);
    designBiquad(mbLowAlignHp2_, FilterType::HighPass, 3200.0, sr, 0.7071, 0.0);

    lastLoudnessContourKey_ = -1.0f;
    rebuildLoudnessCoefficients();

    // Cache stage constants so the real-time audio callback runs zero exp()/pow()/tanh(0) setup per buffer
    const bool bypass = activeParams_.masterBypass;
    targetInGain_ = bypass ? 1.0 : dbToLinear(activeParams_.inputGainDb);
    targetOutGain_ = bypass ? 1.0 : dbToLinear(activeParams_.outputGainDb);
    double balNorm = bypass ? 0.0 : std::max(-1.0, std::min(1.0, static_cast<double>(activeParams_.stereoBalance) / 100.0));
    targetBalL_ = (balNorm > 0.0) ? (1.0 - balNorm) : 1.0;
    targetBalR_ = (balNorm < 0.0) ? (1.0 + balNorm) : 1.0;

    targetBassBlend_ = activeParams_.bassBlend / 100.0;
    bassHarmAmt_ = (activeParams_.bassHarmonics / 100.0) * 0.28 * targetBassBlend_;
    bassSatDrive_ = 1.0 + (activeParams_.bassSaturation / 100.0) * 2.8;

    targetTubeBlend_ = activeParams_.tubeBlend / 100.0;
    tubeOutLin_ = dbToLinear(activeParams_.tubeOutputDb);
    double driveNorm = std::max(0.0, std::min(1.0, static_cast<double>(activeParams_.tubeDrive) / 100.0));
    tubeActive_ = activeParams_.tubeEnabled && driveNorm > 0.005;
    if (tubeActive_) {
        double modeMul = 2.3;
        switch (activeParams_.tubeMode) {
            case 1: modeMul = 3.2; break;
            case 2: modeMul = 1.7; break;
            case 3: modeMul = 2.7; break;
            case 4: modeMul = 4.5; break;
            default: modeMul = 2.3; break;
        }
        tubeK_ = 1.0 + driveNorm * modeMul;
        double evenRatio = std::max(0.0, std::min(1.0, static_cast<double>(activeParams_.tubeOddEvenMix) / 100.0));
        tubeEvenCoeff_ = evenRatio * 0.65;
        double clampedBias = std::max(-0.35, std::min(0.35, static_cast<double>(activeParams_.tubeBias)));
        tubeBiasedZero_ = clampedBias * 0.35 * driveNorm;
        double zeroSym = std::tanh(tubeK_ * tubeBiasedZero_) / tubeK_;
        double zeroAsym = std::tanh(tubeK_ * 1.15 * tubeBiasedZero_) / tubeK_;
        tubeDcOffset_ = zeroSym * (1.0 - tubeEvenCoeff_) + zeroAsym * tubeEvenCoeff_;
        tubeMakeup_ = 1.0 + 0.14 * driveNorm;
    }

    const bool uhqActive = activeParams_.uhqEnabled && activeParams_.uhqMode > 0 && activeParams_.uhqAmount > 1.0f;
    targetUhqAmt_ = uhqActive ? (activeParams_.uhqAmount / 100.0) : 0.0;
    uhqModeGain_ = (activeParams_.uhqMode == 3) ? 0.34 : (activeParams_.uhqMode == 2 ? 0.25 : 0.17);
    uhqAttackCoeff_ = std::exp(-1.0 / std::max(1.0, sr * 0.008));
    uhqReleaseCoeff_ = std::exp(-1.0 / std::max(1.0, sr * 0.095));

    targetWidthMul_ = 0.55 + (activeParams_.spatialWidth / 100.0) * 0.90;
    dialogBoost_ = 1.0 + ((activeParams_.spatialDialog - 50.0) / 100.0) * 0.16;
    crossfeedAmt_ = (activeParams_.spatialCrossfeed / 100.0) * 0.19;
    targetSpatialBlend_ = activeParams_.spatialBlend / 100.0;
    subSepMix_ = activeParams_.theaterSubSeparation / 100.0;
    instClarityNorm_ = activeParams_.instrumentClarity / 100.0;
    heightAmbMix_ = (activeParams_.spatialHeight / 100.0) * (activeParams_.spatialMode == 2 ? 0.11 : 0.075);
    crossDelaySamples_ = std::max(4, std::min(kCrossfeedDelayMax - 1, static_cast<int>(sr * 0.00028)));
    haasDelayL_ = std::max(32, std::min(kHaasDelayMax - 1, static_cast<int>(sr * 0.0085)));
    haasDelayR_ = std::max(32, std::min(kHaasDelayMax - 1, static_cast<int>(sr * 0.0117)));
    transFastAtk_ = std::exp(-1.0 / std::max(1.0, sr * 0.002));
    transFastRel_ = std::exp(-1.0 / std::max(1.0, sr * 0.024));
    transSlowC_ = std::exp(-1.0 / std::max(1.0, sr * 0.085));
    deHissAtk_ = std::exp(-1.0 / std::max(1.0, sr * 0.002));
    deHissRel_ = std::exp(-1.0 / std::max(1.0, sr * 0.055));
    deHissAlphaMin_ = 1.0 - std::exp((-2.0 * kPi * 6400.0) / std::max(8000.0, sr));

    revRoom_ = 0.70f + (activeParams_.reverbRoomSize / 100.0f) * 0.265f;
    revDamp_ = 0.10f + (activeParams_.reverbDamping / 100.0f) * 0.58f;
    targetRevMix_ = (activeParams_.reverbEnabled ? std::max(0.0, std::min(0.65, activeParams_.reverbMix / 100.0)) : 0.0);
    preDelaySamples_ = std::max(1, std::min(kPreDelayMax - 1, static_cast<int>(activeParams_.reverbPreDelayMs * 0.001f * sr)));

    compThresh_ = activeParams_.compThresholdDb;
    compRatio_ = std::max(1.0, static_cast<double>(activeParams_.compRatio));
    compKnee_ = std::max(0.5, static_cast<double>(activeParams_.compKneeDb));
    compMakeup_ = dbToLinear(activeParams_.compMakeupDb);
    compAttackCoeff_ = std::exp(-1.0 / std::max(1.0, sr * activeParams_.compAttackMs * 0.001));
    compReleaseCoeff_ = std::exp(-1.0 / std::max(1.0, sr * activeParams_.compReleaseMs * 0.001));
    mbLowRel_ = std::exp(-1.0 / std::max(1.0, sr * 0.190));
    mbMidRel_ = std::exp(-1.0 / std::max(1.0, sr * 0.120));
    mbHiRel_ = std::exp(-1.0 / std::max(1.0, sr * 0.075));

    limCeiling_ = dbToLinear(activeParams_.limiterCeilingDb);
    limAtkCoeff_ = std::exp(-1.0 / std::max(1.0, sr * 0.0004));
    limRelCoeff_ = std::exp(-1.0 / std::max(1.0, sr * activeParams_.limiterReleaseMs * 0.001));

    hasToneMacro_ = std::abs(activeParams_.bassTrebleBalance) > 1.0f;
    hasVoiceMacro_ = std::abs(activeParams_.voiceInstrumentBalance) > 1.0f;
    hasLoudness_ = activeParams_.adaptLoudnessEnabled && lastLoudnessContourKey_ > 0.02f;
    hasAdaptTarget_ = activeParams_.hearingEnabled && activeParams_.adaptTargetMode != 1;
}

void DspEngine::processFloatInterleaved(float* data, int frameCount, int channels) {
    if (!data || frameCount <= 0) return;
    if (paramsDirty_.load(std::memory_order_acquire)) {
        rebuildCoefficients();
    } else if (activeParams_.adaptLoudnessEnabled) {
        rebuildLoudnessCoefficients();
    }

    const bool bypass = activeParams_.masterBypass;
    const bool telemetryOn = telemetryEnabled_.load(std::memory_order_relaxed);
    if (bypass && !telemetryOn) {
        return;
    }

    const double targetInGain = targetInGain_;
    const double targetOutGain = targetOutGain_;
    const double targetBalL = targetBalL_;
    const double targetBalR = targetBalR_;
    const double targetBassBlend = targetBassBlend_;
    const double bassHarmAmt = bassHarmAmt_;
    const double bassSatDrive = bassSatDrive_;
    const double targetTubeBlend = targetTubeBlend_;
    const double tubeOutLin = tubeOutLin_;
    const double targetUhqAmt = targetUhqAmt_;
    const double uhqModeGain = uhqModeGain_;
    const double uhqAttackCoeff = uhqAttackCoeff_;
    const double uhqReleaseCoeff = uhqReleaseCoeff_;
    const double targetWidthMul = targetWidthMul_;
    const double dialogBoost = dialogBoost_;
    const double crossfeedAmt = crossfeedAmt_;
    const double targetSpatialBlend = targetSpatialBlend_;
    const double subSepMix = subSepMix_;
    const double instClarityNorm = instClarityNorm_;
    const double heightAmbMix = heightAmbMix_;
    const int crossDelaySamples = crossDelaySamples_;
    const int haasDelayL = haasDelayL_;
    const int haasDelayR = haasDelayR_;
    const double transFastAtk = transFastAtk_;
    const double transFastRel = transFastRel_;
    const double transSlowC = transSlowC_;
    const double deHissAtk = deHissAtk_;
    const double deHissRel = deHissRel_;
    const double deHissAlphaMin = deHissAlphaMin_;
    const float revRoom = revRoom_;
    const float revDamp = revDamp_;
    const double targetRevMix = targetRevMix_;
    const int preDelaySamples = preDelaySamples_;
    const double compThresh = compThresh_;
    const double compRatio = compRatio_;
    const double compKnee = compKnee_;
    const double compMakeup = compMakeup_;
    const double compAttackCoeff = compAttackCoeff_;
    const double compReleaseCoeff = compReleaseCoeff_;
    const double mbLowRel = mbLowRel_;
    const double mbMidRel = mbMidRel_;
    const double mbHiRel = mbHiRel_;
    const double limCeiling = limCeiling_;
    const double limAtkCoeff = limAtkCoeff_;
    const double limRelCoeff = limRelCoeff_;
    const bool hasToneMacro = hasToneMacro_;
    const bool hasVoiceMacro = hasVoiceMacro_;
    const bool hasLoudness = hasLoudness_;
    const bool hasAdaptTarget = hasAdaptTarget_;

    double blockPeak = 0.0;
    double blockSumSq = 0.0;
    double blockSumLR = 0.0;
    double blockSumLL = 0.0;
    double blockSumRR = 0.0;
    double maxGrDb = 0.0;

    if (bypass) {
        for (int i = 0; i < frameCount; ++i) {
            double l = sanitizeDouble(static_cast<double>(data[i * channels]));
            double r = (channels > 1) ? sanitizeDouble(static_cast<double>(data[i * channels + 1])) : l;
            double p = std::max(std::abs(l), std::abs(r));
            if (p > blockPeak) blockPeak = p;
            double mono = 0.5 * (l + r);
            blockSumSq += mono * mono;
            blockSumLR += l * r;
            blockSumLL += l * l;
            blockSumRR += r * r;
            pushFftSample(static_cast<float>(mono));
        }
        double rms = std::sqrt(blockSumSq / std::max(1, frameCount));
        meterPeakDb_.store(static_cast<float>(linearToDb(blockPeak)), std::memory_order_relaxed);
        meterRmsDb_.store(static_cast<float>(linearToDb(rms)), std::memory_order_relaxed);
        meterGainReductionDb_.store(0.0f, std::memory_order_relaxed);
        double denom = std::sqrt(std::max(1e-12, blockSumLL * blockSumRR));
        float corr = static_cast<float>(std::max(-1.0, std::min(1.0, blockSumLR / denom)));
        meterStereoCorr_.store(corr, std::memory_order_relaxed);
        return;
    }

    for (int i = 0; i < frameCount; ++i) {
        double l = sanitizeDouble(static_cast<double>(data[i * channels]));
        double r = (channels > 1) ? sanitizeDouble(static_cast<double>(data[i * channels + 1])) : l;

        // Per-sample parameter smoothing (zero zipper noise / clicks)
        smoothInGain_ += 0.004 * (targetInGain - smoothInGain_);
        smoothOutGain_ += 0.004 * (targetOutGain - smoothOutGain_);
        smoothBalL_ += 0.004 * (targetBalL - smoothBalL_);
        smoothBalR_ += 0.004 * (targetBalR - smoothBalR_);
        smoothBassBlend_ += 0.003 * (targetBassBlend - smoothBassBlend_);
        smoothTubeBlend_ += 0.003 * (targetTubeBlend - smoothTubeBlend_);
        smoothSpatialBlend_ += 0.003 * (targetSpatialBlend - smoothSpatialBlend_);
        smoothSpatialWidth_ += 0.003 * (targetWidthMul - smoothSpatialWidth_);
        smoothReverbMix_ += 0.002 * (targetRevMix - smoothReverbMix_);
        smoothUhqAmt_ += 0.003 * (targetUhqAmt - smoothUhqAmt_);

        if (!bypass) {
            l *= smoothInGain_;
            r *= smoothInGain_;

            // 1. 10-Band 64-bit Constant-Q EQ + HPF/LPF + SoundAlive Dual-Axis Tone Macros
            if (activeParams_.eqEnabled) {
                if (activeParams_.hpfEnabled) {
                    hpfFilter_.processStereo(l, r);
                }
                for (int b = 0; b < kNumEqBands; ++b) {
                    if (std::abs(activeParams_.eqGainsDb[b]) > 0.05f) {
                        eqFilters_[b].processStereo(l, r);
                    }
                }
                if (hasToneMacro) {
                    macroLowShelf_.processStereo(l, r);
                    macroHighShelf_.processStereo(l, r);
                }
                if (hasVoiceMacro) {
                    voiceMidFilter_.processStereo(l, r);
                }
                if (activeParams_.lpfEnabled) {
                    lpfFilter_.processStereo(l, r);
                }
            }

            // 2. Adaptive Equal-Loudness (ISO 226 Fletcher-Munson contour tied to live device volume)
            if (hasLoudness) {
                loudLowShelf_.processStereo(l, r);
                loudHighShelf_.processStereo(l, r);
            }

            // 3. MaxxBass Virtual Sub-Bass Engine (zero-DC harmonic punch + 235Hz mud cleanup)
            if (activeParams_.bassEnabled) {
                bassShelfFilter_.processStereo(l, r);
                bassMudDip_.processStereo(l, r);
                if (bassHarmAmt > 0.001) {
                    double lowL = l, lowR = r;
                    bassLpFilter_.processStereo(lowL, lowR);
                    // Pure zero-DC odd + full-wave harmonic synthesis focused cleanly in 78-195 Hz
                    double fwL = std::abs(lowL) * 0.25;
                    double fwR = std::abs(lowR) * 0.25;
                    double harmL = std::tanh((lowL + fwL) * bassSatDrive) - lowL * 0.45;
                    double harmR = std::tanh((lowR + fwR) * bassSatDrive) - lowR * 0.45;
                    bassHarmHp_.processStereo(harmL, harmR);
                    bassHarmLp_.processStereo(harmL, harmR);
                    l += sanitizeDouble(harmL) * bassHarmAmt;
                    r += sanitizeDouble(harmR) * bassHarmAmt;
                }
            }

            // 4. Samsung UHQ Upscaler (2x-oversampled zero-linear upper-harmonic air reconstruction 7.8-14.5kHz)
            if (smoothUhqAmt_ > 0.005) {
                double detL = l, detR = r;
                uhqDetectHp_.processStereo(detL, detR);
                uhqDetectLp_.processStereo(detL, detR);
                double detPeak = std::max(std::abs(detL), std::abs(detR));
                double envC = (detPeak > uhqEnv_) ? uhqAttackCoeff : uhqReleaseCoeff;
                uhqEnv_ = sanitizeDouble(envC * uhqEnv_ + (1.0 - envC) * detPeak);

                // Quiet gate below -43 dBFS stops streaming noise/hiss from ever triggering UHQ synthesis
                double dynGate = std::max(0.0, std::min(1.0, (uhqEnv_ - 0.0068) * 38.0));

                // 2x oversampled soft odd-harmonic generator (u - tanh(u)) eliminates Nyquist aliasing grain
                double midDetL = 0.5 * (prevUhqDetL_ + detL);
                double midDetR = 0.5 * (prevUhqDetR_ + detR);
                prevUhqDetL_ = detL;
                prevUhqDetR_ = detR;

                double u1L = midDetL * 1.15;
                double u2L = detL * 1.15;
                double airL = 0.5 * ((u1L - std::tanh(u1L)) + (u2L - std::tanh(u2L)));

                double u1R = midDetR * 1.15;
                double u2R = detR * 1.15;
                double airR = 0.5 * ((u1R - std::tanh(u1R)) + (u2R - std::tanh(u2R)));

                uhqAirHp_.processStereo(airL, airR);
                uhqAirLp_.processStereo(airL, airR);
                double mix = smoothUhqAmt_ * uhqModeGain * dynGate;
                l += sanitizeDouble(airL) * mix;
                r += sanitizeDouble(airR) * mix;
                if (activeParams_.uhqMode == 1) {
                    uhqSoftLp_.processStereo(l, r);
                }
            }

            // 5. 2x Oversampled Tube Amp Pro Stage (level-matched triode/pentode warmth)
            if (tubeActive_ && smoothTubeBlend_ > 0.01) {
                double midL = 0.5 * (prevTubeL_ + l);
                double midR = 0.5 * (prevTubeR_ + r);
                prevTubeL_ = l;
                prevTubeR_ = r;

                double s1L = tubeWaveshapeFast(midL, tubeK_, tubeEvenCoeff_, tubeBiasedZero_, tubeDcOffset_, tubeMakeup_);
                double s2L = tubeWaveshapeFast(l, tubeK_, tubeEvenCoeff_, tubeBiasedZero_, tubeDcOffset_, tubeMakeup_);
                double satL = 0.5 * (s1L + s2L) * tubeOutLin;

                double s1R = tubeWaveshapeFast(midR, tubeK_, tubeEvenCoeff_, tubeBiasedZero_, tubeDcOffset_, tubeMakeup_);
                double s2R = tubeWaveshapeFast(r, tubeK_, tubeEvenCoeff_, tubeBiasedZero_, tubeDcOffset_, tubeMakeup_);
                double satR = 0.5 * (s1R + s2R) * tubeOutLin;

                double dcL = sanitizeDouble(satL - dcX1L_ + 0.995 * dcY1L_);
                dcX1L_ = satL; dcY1L_ = dcL;
                double dcR = sanitizeDouble(satR - dcX1R_ + 0.995 * dcY1R_);
                dcX1R_ = satR; dcY1R_ = dcR;

                l = l * (1.0 - smoothTubeBlend_) + dcL * smoothTubeBlend_;
                r = r * (1.0 - smoothTubeBlend_) + dcR * smoothTubeBlend_;
            }

            // 6. Dolby Atmos-Style 3D Spatial Stage & 3-Stem Theater Separation (<105Hz Sub / Vocal Mid / Stereo Instruments)
            if (activeParams_.spatialEnabled && channels > 1) {
                double origL = l, origR = r;
                clarityAirFilter_.processStereo(l, r);
                mudCutFilter_.processStereo(l, r);

                // Split <105Hz dedicated Theater LFE Sub vs >105Hz Vocal/Instrument Stage (LR4)
                double subL = l, subR = r;
                lrLp1_.processStereo(subL, subR);
                lrLp2_.processStereo(subL, subR);

                double hiL = l, hiR = r;
                lrHp1_.processStereo(hiL, hiR);
                lrHp2_.processStereo(hiL, hiR);

                // Independent Subwoofer LFE channel: lock mono center + subtle theater sub-punch separation
                double subMono = 0.5 * (subL + subR);
                double subLfeGain = 1.0 + 0.16 * subSepMix; // +1.3 dB detached LFE weight
                subL = (subL * (1.0 - subSepMix) + subMono * subSepMix) * subLfeGain;
                subR = (subR * (1.0 - subSepMix) + subMono * subSepMix) * subLfeGain;

                // Center Vocal Stem (Mid): clean 195Hz mud trim + crisp 2.25kHz & 5.4kHz vocal focus
                double mid = 0.5 * (hiL + hiR);
                mid = dialogMudCut_.processLeft(mid);
                mid = dialogMidFilter_.processLeft(mid);
                mid = dialogAirFilter_.processLeft(mid) * dialogBoost;

                // Wide Instrument Stem (Side): <165Hz bass lock, 440Hz body warmth, 1.95kHz vocal pocket, 3.85kHz pluck detail, 9.2kHz silky air + transient pop
                double sideRaw = 0.5 * (hiL - hiR);
                if (subSepMix > 0.15) {
                    double sideTight = sideHp_.processRight(sideRaw);
                    sideRaw = sideRaw * (1.0 - subSepMix * 0.85) + sideTight * (subSepMix * 0.85);
                }
                sideRaw = sideInstBody_.processRight(sideRaw);
                sideRaw = sideVocalPocket_.processRight(sideRaw);
                sideRaw = sideInstPresence_.processRight(sideRaw);
                sideRaw = sideInstSparkle_.processRight(sideRaw);

                double sideMag = std::abs(sideRaw);
                double tCoeff = (sideMag > sideTransFast_) ? transFastAtk : transFastRel;
                sideTransFast_ = sanitizeDouble(tCoeff * sideTransFast_ + (1.0 - tCoeff) * sideMag);
                sideTransSlow_ = sanitizeDouble(transSlowC * sideTransSlow_ + (1.0 - transSlowC) * sideMag);
                double transDelta = std::max(0.0, std::min(1.0, (sideTransFast_ - sideTransSlow_ * 1.12) / std::max(0.008, sideTransSlow_)));
                double transLift = 1.0 + transDelta * instClarityNorm * 0.14;

                double side = sideRaw * smoothSpatialWidth_ * transLift;

                double stageL = mid + side;
                double stageR = mid - side;

                // Atmos-style damped early reflections (240Hz..3.8kHz band-limited so zero comb-ringing)
                if (heightAmbMix > 0.004) {
                    int hReadL = (haasWriteIdx_ - haasDelayL + kHaasDelayMax) % kHaasDelayMax;
                    int hReadR = (haasWriteIdx_ - haasDelayR + kHaasDelayMax) % kHaasDelayMax;
                    double hTapL = haasLpL_.processLeft(haasHpL_.processLeft(static_cast<double>(haasBufL_[hReadL])));
                    double hTapR = haasLpR_.processRight(haasHpR_.processRight(static_cast<double>(haasBufR_[hReadR])));
                    haasBufL_[haasWriteIdx_] = sanitizeFloat(static_cast<float>(side));
                    haasBufR_[haasWriteIdx_] = sanitizeFloat(static_cast<float>(-side));
                    haasWriteIdx_ = (haasWriteIdx_ + 1) % kHaasDelayMax;

                    stageL += sanitizeDouble(hTapR) * heightAmbMix;
                    stageR += sanitizeDouble(hTapL) * heightAmbMix;
                }

                // Binaural ITD crossfeed
                crossBufL_[crossWriteIdx_] = sanitizeFloat(static_cast<float>(stageL));
                crossBufR_[crossWriteIdx_] = sanitizeFloat(static_cast<float>(stageR));
                int readIdx = (crossWriteIdx_ - crossDelaySamples + kCrossfeedDelayMax) % kCrossfeedDelayMax;
                double delL = static_cast<double>(crossBufL_[readIdx]);
                double delR = static_cast<double>(crossBufR_[readIdx]);
                crossWriteIdx_ = (crossWriteIdx_ + 1) % kCrossfeedDelayMax;

                stageL += delR * crossfeedAmt;
                stageR += delL * crossfeedAmt;

                double wetL = subL + stageL;
                double wetR = subR + stageR;
                l = origL * (1.0 - smoothSpatialBlend_) + wetL * smoothSpatialBlend_;
                r = origR * (1.0 - smoothSpatialBlend_) + wetR * smoothSpatialBlend_;
            }

            // 7. Concert Hall Freeverb Schroeder Reverb
            if (smoothReverbMix_ > 0.005) {
                int pRead = (preDelayIdx_ - preDelaySamples + kPreDelayMax) % kPreDelayMax;
                float inL = preDelayL_[pRead];
                float inR = preDelayR_[pRead];
                preDelayL_[preDelayIdx_] = sanitizeFloat(static_cast<float>(l));
                preDelayR_[preDelayIdx_] = sanitizeFloat(static_cast<float>(r));
                preDelayIdx_ = (preDelayIdx_ + 1) % kPreDelayMax;

                float monoSend = (inL + inR) * 0.015f;
                float outL = 0.0f, outR = 0.0f;

                for (int c = 0; c < kNumCombs; ++c) {
                    auto& cL = combsL_[c];
                    float yL = cL.buf[cL.idx];
                    cL.filterStore = sanitizeFloat(yL * (1.0f - revDamp) + cL.filterStore * revDamp);
                    cL.buf[cL.idx] = sanitizeFloat(monoSend + cL.filterStore * revRoom);
                    cL.idx = (cL.idx + 1) % static_cast<int>(cL.buf.size());
                    outL += yL;

                    auto& cR = combsR_[c];
                    float yR = cR.buf[cR.idx];
                    cR.filterStore = sanitizeFloat(yR * (1.0f - revDamp) + cR.filterStore * revDamp);
                    cR.buf[cR.idx] = sanitizeFloat(monoSend + cR.filterStore * revRoom);
                    cR.idx = (cR.idx + 1) % static_cast<int>(cR.buf.size());
                    outR += yR;
                }

                for (int a = 0; a < kNumAllpass; ++a) {
                    auto& aL = allpassL_[a];
                    float bufOutL = aL.buf[aL.idx];
                    float nextOutL = -outL + bufOutL;
                    aL.buf[aL.idx] = sanitizeFloat(outL + bufOutL * 0.5f);
                    aL.idx = (aL.idx + 1) % static_cast<int>(aL.buf.size());
                    outL = nextOutL;

                    auto& aR = allpassR_[a];
                    float bufOutR = aR.buf[aR.idx];
                    float nextOutR = -outR + bufOutR;
                    aR.buf[aR.idx] = sanitizeFloat(outR + bufOutR * 0.5f);
                    aR.idx = (aR.idx + 1) % static_cast<int>(aR.buf.size());
                    outR = nextOutR;
                }

                l = l * (1.0 - smoothReverbMix_ * 0.35) + static_cast<double>(sanitizeFloat(outL)) * smoothReverbMix_;
                r = r * (1.0 - smoothReverbMix_ * 0.35) + static_cast<double>(sanitizeFloat(outR)) * smoothReverbMix_;
            }

            // 7b. Silky Codec Anti-Fizz Shelf (>13.8kHz) + Dynamic Program-Adaptive De-Hisser
            {
                deHissSilkShelf_.processStereo(l, r);
                double detHissL = l, detHissR = r;
                deHissHp_.processStereo(detHissL, detHissR);
                double hissPeak = std::max(std::abs(detHissL), std::abs(detHissR));
                double hC = (hissPeak > deHissEnv_) ? deHissAtk : deHissRel;
                deHissEnv_ = sanitizeDouble(hC * deHissEnv_ + (1.0 - hC) * hissPeak);

                double keepBright = std::max(0.0, std::min(1.0, (deHissEnv_ - 0.0025) / 0.0125));
                double targetAlpha = deHissAlphaMin + (1.0 - deHissAlphaMin) * keepBright;
                deHissAlpha_ += 0.008 * (targetAlpha - deHissAlpha_);

                deHissLpL_ = sanitizeDouble(deHissLpL_ + deHissAlpha_ * (l - deHissLpL_));
                deHissLpR_ = sanitizeDouble(deHissLpR_ + deHissAlpha_ * (r - deHissLpR_));
                l = deHissLpL_;
                r = deHissLpR_;
            }

            // 8. Samsung Adapt Sound L/R Ear Calibration + Target Sound Contour + Center-Lock Gain + Balance
            if (activeParams_.hearingEnabled) {
                for (int b = 0; b < kNumEqBands; ++b) {
                    if (std::abs(activeParams_.hearingLeftDb[b]) > 0.05f) {
                        l = hearingLeftFilters_[b].processLeft(l);
                    }
                    if (std::abs(activeParams_.hearingRightDb[b]) > 0.05f) {
                        r = hearingRightFilters_[b].processRight(r);
                    }
                }
                l *= adaptGainL_;
                r *= adaptGainR_;
                if (hasAdaptTarget) {
                    adaptTargetFilter_.processStereo(l, r);
                }
            }
            l *= smoothBalL_;
            r *= smoothBalR_;

            // 9. Phase-Aligned 3-Band LR4 Multiband Mastering Compressor OR Broadband Soft-Knee
            // Control-rate log10/pow evaluation (1/8 sample rate = 6kHz @ 48kHz) cuts transcendental CPU by 87.5%
            if (activeParams_.compressorEnabled && compRatio > 1.01) {
                const bool evalGainCtrl = ((compCtrlCounter_++ & 7) == 0);
                if (activeParams_.multibandEnabled) {
                    double loL = l, loR = r;
                    mbLowLp1_.processStereo(loL, loR);
                    mbLowLp2_.processStereo(loL, loR);
                    // Align <220Hz band with 3.2kHz LR4 allpass so Low+Mid+High sums 0.00 dB flat
                    double loAlignLpL = loL, loAlignLpR = loR;
                    mbLowAlignLp1_.processStereo(loAlignLpL, loAlignLpR);
                    mbLowAlignLp2_.processStereo(loAlignLpL, loAlignLpR);
                    double loAlignHpL = loL, loAlignHpR = loR;
                    mbLowAlignHp1_.processStereo(loAlignHpL, loAlignHpR);
                    mbLowAlignHp2_.processStereo(loAlignHpL, loAlignHpR);
                    loL = loAlignLpL + loAlignHpL;
                    loR = loAlignLpR + loAlignHpR;

                    double restL = l, restR = r;
                    mbLowHp1_.processStereo(restL, restR);
                    mbLowHp2_.processStereo(restL, restR);

                    double midL = restL, midR = restR;
                    mbHiLp1_.processStereo(midL, midR);
                    mbHiLp2_.processStereo(midL, midR);

                    double hiL = restL, hiR = restR;
                    mbHiHp1_.processStereo(hiL, hiR);
                    mbHiHp2_.processStereo(hiL, hiR);

                    double dLo = std::max(std::abs(loL), std::abs(loR));
                    double dMid = std::max(std::abs(midL), std::abs(midR));
                    double dHi = std::max(std::abs(hiL), std::abs(hiR));

                    mbEnvLow_ = (dLo > mbEnvLow_) ? (compAttackCoeff * mbEnvLow_ + (1.0 - compAttackCoeff) * dLo)
                                                    : (mbLowRel * mbEnvLow_ + (1.0 - mbLowRel) * dLo);
                    mbEnvMid_ = (dMid > mbEnvMid_) ? (compAttackCoeff * mbEnvMid_ + (1.0 - compAttackCoeff) * dMid)
                                                     : (mbMidRel * mbEnvMid_ + (1.0 - mbMidRel) * dMid);
                    mbEnvHigh_ = (dHi > mbEnvHigh_) ? (compAttackCoeff * mbEnvHigh_ + (1.0 - compAttackCoeff) * dHi)
                                                      : (mbHiRel * mbEnvHigh_ + (1.0 - mbHiRel) * dHi);

                    if (evalGainCtrl) {
                        double grLo = softKneeGainRedDb(linearToDb(mbEnvLow_), compThresh - 1.5, compRatio, compKnee);
                        double grMid = softKneeGainRedDb(linearToDb(mbEnvMid_), compThresh + 1.5, std::max(1.2, compRatio * 0.85), compKnee);
                        double grHi = softKneeGainRedDb(linearToDb(mbEnvHigh_), compThresh - 0.8, std::max(1.25, compRatio * 0.92), compKnee);

                        mbGainLow_ = dbToLinear(-grLo);
                        mbGainMid_ = dbToLinear(-grMid);
                        mbGainHigh_ = dbToLinear(-grHi);
                        lastMaxGrDb_ = std::max(grLo, std::max(grMid, grHi));
                    }
                    if (lastMaxGrDb_ > maxGrDb) maxGrDb = lastMaxGrDb_;

                    l = (loL * mbGainLow_ + midL * mbGainMid_ + hiL * mbGainHigh_) * compMakeup;
                    r = (loR * mbGainLow_ + midR * mbGainMid_ + hiR * mbGainHigh_) * compMakeup;
                } else {
                    double det = std::max(std::abs(l), std::abs(r));
                    double coeff = (det > compEnv_) ? compAttackCoeff : compReleaseCoeff;
                    compEnv_ = sanitizeDouble(coeff * compEnv_ + (1.0 - coeff) * det);
                    if (evalGainCtrl) {
                        double gainRedDb = softKneeGainRedDb(linearToDb(compEnv_), compThresh, compRatio, compKnee);
                        compGainSmooth_ = dbToLinear(-gainRedDb) * compMakeup;
                        lastMaxGrDb_ = gainRedDb;
                    }
                    if (lastMaxGrDb_ > maxGrDb) maxGrDb = lastMaxGrDb_;
                    l *= compGainSmooth_;
                    r *= compGainSmooth_;
                }
            }

            l *= smoothOutGain_;
            r *= smoothOutGain_;

            // 10. Smooth Lookahead True-Peak Limiter (-0.4 dBTP transparent protection)
            if (activeParams_.limiterEnabled) {
                double peakAbs = std::max(std::abs(l), std::abs(r));
                double targetLim = (peakAbs > limCeiling) ? (limCeiling / peakAbs) : 1.0;
                if (targetLim < limEnv_) {
                    limEnv_ = limAtkCoeff * limEnv_ + (1.0 - limAtkCoeff) * targetLim;
                } else {
                    limEnv_ = limRelCoeff * limEnv_ + (1.0 - limRelCoeff) * 1.0;
                }
                if (!(limEnv_ >= 0.0 && limEnv_ <= 1.0)) limEnv_ = 1.0;

                int readIdx = (limIdx_ - limLookaheadSamples_ + kLimLookaheadMax) % kLimLookaheadMax;
                double outLimL = static_cast<double>(limDelayL_[readIdx]) * limEnv_;
                double outLimR = static_cast<double>(limDelayR_[readIdx]) * limEnv_;
                limDelayL_[limIdx_] = sanitizeFloat(static_cast<float>(l));
                limDelayR_[limIdx_] = sanitizeFloat(static_cast<float>(r));
                limIdx_ = (limIdx_ + 1) % kLimLookaheadMax;

                // Soft safety saturation guard right at ceiling prevents hard sample clipping
                double softCap = std::min(0.992, limCeiling * 1.02);
                if (std::abs(outLimL) > limCeiling) {
                    outLimL = std::copysign(limCeiling + (softCap - limCeiling) * std::tanh((std::abs(outLimL) - limCeiling) / std::max(1e-4, softCap - limCeiling)), outLimL);
                }
                if (std::abs(outLimR) > limCeiling) {
                    outLimR = std::copysign(limCeiling + (softCap - limCeiling) * std::tanh((std::abs(outLimR) - limCeiling) / std::max(1e-4, softCap - limCeiling)), outLimR);
                }

                l = std::max(-0.995, std::min(0.995, sanitizeDouble(outLimL)));
                r = std::max(-0.995, std::min(0.995, sanitizeDouble(outLimR)));
            }
        }

        l = sanitizeDouble(l);
        r = sanitizeDouble(r);

        data[i * channels] = static_cast<float>(l);
        if (channels > 1) {
            data[i * channels + 1] = static_cast<float>(r);
        }

        if (telemetryOn) {
            double p = std::max(std::abs(l), std::abs(r));
            if (p > blockPeak) blockPeak = p;
            double mono = 0.5 * (l + r);
            blockSumSq += mono * mono;
            blockSumLR += l * r;
            blockSumLL += l * l;
            blockSumRR += r * r;

            pushFftSample(static_cast<float>(mono));
        }
    }

    // Periodically flush tiny denormals inside biquad states to keep CPU flat under -ffast-math
    hpfFilter_.sanitizeState();
    lpfFilter_.sanitizeState();
    for (auto& f : eqFilters_) f.sanitizeState();
    macroLowShelf_.sanitizeState();
    macroHighShelf_.sanitizeState();
    voiceMidFilter_.sanitizeState();
    loudLowShelf_.sanitizeState();
    loudHighShelf_.sanitizeState();
    uhqDetectHp_.sanitizeState();
    uhqDetectLp_.sanitizeState();
    uhqAirHp_.sanitizeState();
    uhqAirLp_.sanitizeState();
    uhqSoftLp_.sanitizeState();
    bassShelfFilter_.sanitizeState();
    bassMudDip_.sanitizeState();
    bassLpFilter_.sanitizeState();
    bassHarmHp_.sanitizeState();
    bassHarmLp_.sanitizeState();
    clarityAirFilter_.sanitizeState();
    mudCutFilter_.sanitizeState();
    dialogMidFilter_.sanitizeState();
    dialogMudCut_.sanitizeState();
    dialogAirFilter_.sanitizeState();
    sideHp_.sanitizeState();
    sideInstBody_.sanitizeState();
    sideVocalPocket_.sanitizeState();
    sideInstPresence_.sanitizeState();
    sideInstSparkle_.sanitizeState();
    deHissHp_.sanitizeState();
    deHissSilkShelf_.sanitizeState();
    haasLpL_.sanitizeState();
    haasLpR_.sanitizeState();
    haasHpL_.sanitizeState();
    haasHpR_.sanitizeState();
    adaptTargetFilter_.sanitizeState();
    for (auto& f : hearingLeftFilters_) f.sanitizeState();
    for (auto& f : hearingRightFilters_) f.sanitizeState();
    lrLp1_.sanitizeState();
    lrLp2_.sanitizeState();
    lrHp1_.sanitizeState();
    lrHp2_.sanitizeState();
    mbLowLp1_.sanitizeState();
    mbLowLp2_.sanitizeState();
    mbLowHp1_.sanitizeState();
    mbLowHp2_.sanitizeState();
    mbHiLp1_.sanitizeState();
    mbHiLp2_.sanitizeState();
    mbHiHp1_.sanitizeState();
    mbHiHp2_.sanitizeState();
    mbLowAlignLp1_.sanitizeState();
    mbLowAlignLp2_.sanitizeState();
    mbLowAlignHp1_.sanitizeState();
    mbLowAlignHp2_.sanitizeState();

    if (telemetryOn) {
        double rms = std::sqrt(blockSumSq / std::max(1, frameCount));
        meterPeakDb_.store(static_cast<float>(linearToDb(blockPeak)), std::memory_order_relaxed);
        meterRmsDb_.store(static_cast<float>(linearToDb(rms)), std::memory_order_relaxed);
        meterGainReductionDb_.store(static_cast<float>(maxGrDb), std::memory_order_relaxed);

        double denom = std::sqrt(std::max(1e-12, blockSumLL * blockSumRR));
        float corr = static_cast<float>(std::max(-1.0, std::min(1.0, blockSumLR / denom)));
        meterStereoCorr_.store(corr, std::memory_order_relaxed);
    }
}

void DspEngine::processInt16Interleaved(int16_t* data, int frameCount, int channels) {
    if (!data || frameCount <= 0) return;
    if (paramsDirty_.load(std::memory_order_acquire)) {
        rebuildCoefficients();
    }
    if (activeParams_.masterBypass && !telemetryEnabled_.load(std::memory_order_relaxed)) {
        return;
    }

    constexpr int kChunkFrames = 512;
    float tmp[kChunkFrames * 2];

    int remaining = frameCount;
    int offset = 0;
    while (remaining > 0) {
        int chunk = std::min(remaining, kChunkFrames);
        int samples = chunk * channels;
        for (int i = 0; i < samples; ++i) {
            tmp[i] = static_cast<float>(data[offset + i]) * (1.0f / 32768.0f);
        }

        processFloatInterleaved(tmp, chunk, channels);

        if (!activeParams_.masterBypass) {
            for (int i = 0; i < samples; ++i) {
                prngState_ = prngState_ * 1664525u + 1013904223u;
                float r1 = static_cast<float>(prngState_ >> 16) * (1.0f / 65536.0f) - 0.5f;
                float scaled = sanitizeFloat(tmp[i]) * 32767.0f + r1 * 0.5f;
                int val = static_cast<int>(std::lrintf(scaled));
                data[offset + i] = static_cast<int16_t>(std::max(-32768, std::min(32767, val)));
            }
        }

        offset += samples;
        remaining -= chunk;
    }
}

void DspEngine::pushFftSample(float monoSample) {
    fftRing_[fftWriteIdx_] = sanitizeFloat(monoSample);
    fftWriteIdx_ = (fftWriteIdx_ + 1) % kFftSize;
    fftHopCounter_++;
    if (fftHopCounter_ >= kFftSize / 2) {
        fftHopCounter_ = 0;
        computeSpectrumBins();
    }
}

void DspEngine::computeSpectrumBins() {
    std::array<float, kFftSize> re{};
    std::array<float, kFftSize> im{};
    for (int i = 0; i < kFftSize; ++i) {
        int idx = (fftWriteIdx_ + i) % kFftSize;
        re[i] = fftRing_[idx] * fftWindow_[i];
    }

    int j = 0;
    for (int i = 1; i < kFftSize; ++i) {
        int bit = kFftSize >> 1;
        for (; j & bit; bit >>= 1) j ^= bit;
        j ^= bit;
        if (i < j) {
            std::swap(re[i], re[j]);
            std::swap(im[i], im[j]);
        }
    }

    for (int len = 2; len <= kFftSize; len <<= 1) {
        int half = len >> 1;
        int stride = kFftSize / len;
        for (int i = 0; i < kFftSize; i += len) {
            for (int k = 0; k < half; ++k) {
                float wRe = fftTwiddleRe_[k * stride];
                float wIm = fftTwiddleIm_[k * stride];
                float uRe = re[i + k];
                float uIm = im[i + k];
                float vRe = re[i + k + half] * wRe - im[i + k + half] * wIm;
                float vIm = re[i + k + half] * wIm + im[i + k + half] * wRe;
                re[i + k] = uRe + vRe;
                im[i + k] = uIm + vIm;
                re[i + k + half] = uRe - vRe;
                im[i + k + half] = uIm - vIm;
            }
        }
    }

    for (int b = 0; b < kSpectrumBins; ++b) {
        int k0 = specK0_[b];
        int k1 = specK1_[b];

        float maxMagSq = 0.0f;
        for (int k = k0; k <= k1; ++k) {
            float magSq = re[k] * re[k] + im[k] * im[k];
            if (magSq > maxMagSq) maxMagSq = magSq;
        }
        float mag = std::sqrt(maxMagSq) / (kFftSize * 0.25f);
        float db = 20.0f * std::log10(std::max(1e-5f, mag));
        float norm = std::max(0.0f, std::min(1.0f, (db + 64.0f) / 64.0f));
        float prev = spectrumBins_[b].load(std::memory_order_relaxed);
        float smoothed = (norm > prev) ? (0.65f * norm + 0.35f * prev) : (0.22f * norm + 0.78f * prev);
        spectrumBins_[b].store(sanitizeFloat(smoothed), std::memory_order_relaxed);
    }
}

void DspEngine::readTelemetry(float* outBuffer, int maxLen) const {
    if (!outBuffer || maxLen < 4) return;
    outBuffer[0] = meterPeakDb_.load(std::memory_order_relaxed);
    outBuffer[1] = meterRmsDb_.load(std::memory_order_relaxed);
    outBuffer[2] = meterGainReductionDb_.load(std::memory_order_relaxed);
    outBuffer[3] = meterStereoCorr_.load(std::memory_order_relaxed);
    int bins = std::min(kSpectrumBins, maxLen - 4);
    for (int i = 0; i < bins; ++i) {
        outBuffer[4 + i] = spectrumBins_[i].load(std::memory_order_relaxed);
    }
}

void DspEngine::computeFrequencyResponse(float* outMagDb, int numPoints) const {
    if (!outMagDb || numPoints <= 0) return;
    if (activeParams_.masterBypass) {
        std::fill(outMagDb, outMagDb + numPoints, 0.0f);
        return;
    }

    const double sr = static_cast<double>(sampleRate_);
    const double trimDb = activeParams_.inputGainDb * 0.25 + activeParams_.outputGainDb;
    const bool hasToneMacro = std::abs(activeParams_.bassTrebleBalance) > 1.0f;
    const bool hasVoiceMacro = std::abs(activeParams_.voiceInstrumentBalance) > 1.0f;
    const bool hasLoudness = activeParams_.adaptLoudnessEnabled && lastLoudnessContourKey_ > 0.02f;

    for (int i = 0; i < numPoints; ++i) {
        double t = static_cast<double>(i) / std::max(1, numPoints - 1);
        double f = 20.0 * std::pow(20000.0 / 20.0, t);
        double sum = trimDb;

        if (activeParams_.eqEnabled) {
            if (activeParams_.hpfEnabled) sum += hpfFilter_.evalMagnitudeDb(f, sr);
            if (activeParams_.lpfEnabled) sum += lpfFilter_.evalMagnitudeDb(f, sr);
            for (int b = 0; b < kNumEqBands; ++b) {
                if (std::abs(activeParams_.eqGainsDb[b]) > 0.05f) {
                    sum += eqFilters_[b].evalMagnitudeDb(f, sr);
                }
            }
            if (hasToneMacro) {
                sum += macroLowShelf_.evalMagnitudeDb(f, sr);
                sum += macroHighShelf_.evalMagnitudeDb(f, sr);
            }
            if (hasVoiceMacro) {
                sum += voiceMidFilter_.evalMagnitudeDb(f, sr);
            }
        }
        if (hasLoudness) {
            sum += loudLowShelf_.evalMagnitudeDb(f, sr);
            sum += loudHighShelf_.evalMagnitudeDb(f, sr);
        }
        if (activeParams_.bassEnabled) {
            sum += bassShelfFilter_.evalMagnitudeDb(f, sr);
            sum += bassMudDip_.evalMagnitudeDb(f, sr);
        }
        if (activeParams_.uhqEnabled && activeParams_.uhqMode > 0 && f > 7800.0) {
            double airFactor = (activeParams_.uhqAmount / 100.0) * (activeParams_.uhqMode == 3 ? 1.8 : 1.15);
            double normF = std::min(1.0, (f - 7800.0) / 6800.0);
            sum += airFactor * normF;
        }
        if (activeParams_.spatialEnabled) {
            sum += clarityAirFilter_.evalMagnitudeDb(f, sr);
            sum += mudCutFilter_.evalMagnitudeDb(f, sr);
        }
        sum += deHissSilkShelf_.evalMagnitudeDb(f, sr);
        if (activeParams_.hearingEnabled) {
            for (int b = 0; b < kNumEqBands; ++b) {
                double avgDb = 0.5 * (std::abs(activeParams_.hearingLeftDb[b]) + std::abs(activeParams_.hearingRightDb[b]));
                if (avgDb > 0.05) {
                    sum += 0.5 * (hearingLeftFilters_[b].evalMagnitudeDb(f, sr) + hearingRightFilters_[b].evalMagnitudeDb(f, sr));
                }
            }
            if (activeParams_.adaptTargetMode != 1) {
                sum += adaptTargetFilter_.evalMagnitudeDb(f, sr);
            }
        }
        outMagDb[i] = static_cast<float>(std::max(-18.0, std::min(18.0, sum)));
    }
}

} // namespace isaidsp
