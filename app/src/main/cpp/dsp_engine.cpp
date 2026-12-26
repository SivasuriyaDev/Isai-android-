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
    double A = std::pow(10.0, gainDb * 0.025);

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

inline double tubeWaveshape(double x, int mode, float drivePct, float bias, float oddEvenPct) {
    double driveNorm = std::max(0.0, std::min(1.0, static_cast<double>(drivePct) / 100.0));
    if (driveNorm <= 0.005) return x;

    double modeMul = 2.3;
    switch (mode) {
        case 1: modeMul = 3.2; break; // pentode
        case 2: modeMul = 1.7; break; // class_a
        case 3: modeMul = 2.7; break; // vintage
        case 4: modeMul = 4.5; break; // overdrive
        default: modeMul = 2.3; break; // triode
    }

    double k = 1.0 + driveNorm * modeMul;
    double evenRatio = std::max(0.0, std::min(1.0, static_cast<double>(oddEvenPct) / 100.0));
    double clampedBias = std::max(-0.35, std::min(0.35, static_cast<double>(bias)));

    double biased = x + clampedBias * 0.35 * driveNorm;
    double normTanh = std::tanh(k);
    double symPart = std::tanh(k * biased) / normTanh;
    double asymScale = biased >= 0.0 ? (k * 1.15) : (k * 0.85);
    double asymPart = std::tanh(asymScale * biased) / std::tanh(asymScale);

    // Zero-bias DC offset compensation
    double zeroBiased = clampedBias * 0.35 * driveNorm;
    double zeroSym = std::tanh(k * zeroBiased) / normTanh;
    double zeroAsym = std::tanh(k * 1.15 * zeroBiased) / std::tanh(k * 1.15);
    double dc = zeroSym * (1.0 - evenRatio * 0.65) + zeroAsym * (evenRatio * 0.65);

    double blended = symPart * (1.0 - evenRatio * 0.65) + asymPart * (evenRatio * 0.65) - dc;
    return std::max(-1.0, std::min(1.0, blended));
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

    resetState();
    paramsDirty_.store(true, std::memory_order_release);
    rebuildCoefficients();
}

void DspEngine::resetState() {
    hpfFilter_.reset();
    lpfFilter_.reset();
    for (auto& f : eqFilters_) f.reset();
    bassShelfFilter_.reset();
    bassLpFilter_.reset();
    clarityAirFilter_.reset();
    mudCutFilter_.reset();
    for (auto& f : hearingLeftFilters_) f.reset();
    for (auto& f : hearingRightFilters_) f.reset();
    lrLp1_.reset();
    lrLp2_.reset();
    lrHp1_.reset();
    lrHp2_.reset();

    prevTubeL_ = prevTubeR_ = 0.0;
    dcX1L_ = dcY1L_ = dcX1R_ = dcY1R_ = 0.0;
    crossBufL_.fill(0.0f);
    crossBufR_.fill(0.0f);
    crossWriteIdx_ = 0;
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
    limDelayL_.fill(0.0f);
    limDelayR_.fill(0.0f);
    limIdx_ = 0;
    fftRing_.fill(0.0f);
    fftWriteIdx_ = 0;
    fftHopCounter_ = 0;
}

void DspEngine::updateParams(const DspParams& nextParams) {
    // Simple spinlock guard for tiny struct copy from UI thread
    while (__atomic_test_and_set(&paramWriteLock_, __ATOMIC_ACQUIRE)) {}
    pendingParams_ = nextParams;
    paramsDirty_.store(true, std::memory_order_release);
    __atomic_clear(&paramWriteLock_, __ATOMIC_RELEASE);
}

void DspEngine::rebuildCoefficients() {
    if (paramsDirty_.load(std::memory_order_acquire)) {
        if (!__atomic_test_and_set(&paramWriteLock_, __ATOMIC_ACQUIRE)) {
            activeParams_ = pendingParams_;
            paramsDirty_.store(false, std::memory_order_release);
            __atomic_clear(&paramWriteLock_, __ATOMIC_RELEASE);
        }
    }

    const double sr = static_cast<double>(sampleRate_);
    designBiquad(hpfFilter_, FilterType::HighPass, activeParams_.hpfHz, sr, 0.707, 0.0);
    designBiquad(lpfFilter_, FilterType::LowPass, activeParams_.lpfHz, sr, 0.707, 0.0);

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
        designBiquad(
            hearingLeftFilters_[i],
            FilterType::Peaking,
            kEqFrequencies[i],
            sr,
            1.15,
            activeParams_.hearingLeftDb[i]
        );
        designBiquad(
            hearingRightFilters_[i],
            FilterType::Peaking,
            kEqFrequencies[i],
            sr,
            1.15,
            activeParams_.hearingRightDb[i]
        );
    }

    double bassBlend = std::max(0.0, std::min(1.0, activeParams_.bassBlend / 100.0));
    double subBoostDb = (activeParams_.bassIntensity * 0.055 + activeParams_.bassSubLevel * 0.035) * bassBlend;
    designBiquad(bassShelfFilter_, FilterType::LowShelf, activeParams_.bassFreqHz, sr, 0.75, subBoostDb);
    designBiquad(bassLpFilter_, FilterType::LowPass, activeParams_.bassFreqHz * 1.45, sr, 0.707, 0.0);

    double airGain = (activeParams_.instrumentClarity / 100.0) * 2.4 + (activeParams_.spatialHeight / 100.0) * 1.4;
    designBiquad(clarityAirFilter_, FilterType::HighShelf, 6500.0, sr, 0.85, airGain);
    double subSep = activeParams_.theaterSubSeparation / 100.0;
    designBiquad(mudCutFilter_, FilterType::Peaking, 205.0, sr, 1.5, -2.2 * subSep);

    // 100Hz Linkwitz-Riley crossover for theater sub-bass separation
    designBiquad(lrLp1_, FilterType::LowPass, 100.0, sr, 0.7071, 0.0);
    designBiquad(lrLp2_, FilterType::LowPass, 100.0, sr, 0.7071, 0.0);
    designBiquad(lrHp1_, FilterType::HighPass, 100.0, sr, 0.7071, 0.0);
    designBiquad(lrHp2_, FilterType::HighPass, 100.0, sr, 0.7071, 0.0);
}

void DspEngine::processFloatInterleaved(float* data, int frameCount, int channels) {
    if (!data || frameCount <= 0) return;
    if (paramsDirty_.load(std::memory_order_acquire)) {
        rebuildCoefficients();
    }

    const bool bypass = activeParams_.masterBypass;
    const double targetInGain = bypass ? 1.0 : dbToLinear(activeParams_.inputGainDb);
    const double targetOutGain = bypass ? 1.0 : dbToLinear(activeParams_.outputGainDb);
    const double sr = static_cast<double>(sampleRate_);

    // Precomputed stage constants
    const double bassBlend = activeParams_.bassBlend / 100.0;
    const double bassHarmAmt = (activeParams_.bassHarmonics / 100.0) * 0.24 * bassBlend;
    const double bassSatDrive = 1.0 + (activeParams_.bassSaturation / 100.0) * 2.5;

    const double tubeBlend = activeParams_.tubeBlend / 100.0;
    const double tubeOutLin = dbToLinear(activeParams_.tubeOutputDb);

    // Spatial constants
    const double widthMul = 0.55 + (activeParams_.spatialWidth / 100.0) * 0.95; // 0.55 .. 1.50
    const double dialogBoost = 1.0 + ((activeParams_.spatialDialog - 50.0) / 100.0) * 0.22;
    const double crossfeedAmt = (activeParams_.spatialCrossfeed / 100.0) * 0.22;
    const double spatialBlend = activeParams_.spatialBlend / 100.0;
    const double subSepMix = activeParams_.theaterSubSeparation / 100.0;
    const int crossDelaySamples = std::max(4, std::min(kCrossfeedDelayMax - 1, static_cast<int>(sr * 0.00028)));

    // Reverb constants
    const float revRoom = 0.70f + (activeParams_.reverbRoomSize / 100.0f) * 0.265f;
    const float revDamp = 0.10f + (activeParams_.reverbDamping / 100.0f) * 0.58f;
    const float revMix = std::max(0.0f, std::min(0.65f, activeParams_.reverbMix / 100.0f));
    const int preDelaySamples = std::max(1, std::min(kPreDelayMax - 1, static_cast<int>(activeParams_.reverbPreDelayMs * 0.001f * sr)));

    // Compressor constants
    const double compThresh = activeParams_.compThresholdDb;
    const double compRatio = std::max(1.0, static_cast<double>(activeParams_.compRatio));
    const double compKnee = std::max(0.5, static_cast<double>(activeParams_.compKneeDb));
    const double compMakeup = dbToLinear(activeParams_.compMakeupDb);
    const double compAttackCoeff = std::exp(-1.0 / std::max(1.0, sr * activeParams_.compAttackMs * 0.001));
    const double compReleaseCoeff = std::exp(-1.0 / std::max(1.0, sr * activeParams_.compReleaseMs * 0.001));

    // Limiter constants
    const double limCeiling = dbToLinear(activeParams_.limiterCeilingDb);
    const double limRelCoeff = std::exp(-1.0 / std::max(1.0, sr * activeParams_.limiterReleaseMs * 0.001));

    double blockPeak = 0.0;
    double blockSumSq = 0.0;
    double blockSumLR = 0.0;
    double blockSumLL = 0.0;
    double blockSumRR = 0.0;
    double maxGrDb = 0.0;

    for (int i = 0; i < frameCount; ++i) {
        double l = static_cast<double>(data[i * channels]);
        double r = (channels > 1) ? static_cast<double>(data[i * channels + 1]) : l;

        // Smooth input & output trim
        smoothInGain_ += 0.005 * (targetInGain - smoothInGain_);
        smoothOutGain_ += 0.005 * (targetOutGain - smoothOutGain_);

        if (!bypass) {
            l *= smoothInGain_;
            r *= smoothInGain_;

            // 1. 10-Band 64-bit RBJ Parametric EQ + HPF/LPF
            if (activeParams_.eqEnabled) {
                if (activeParams_.hpfEnabled) {
                    hpfFilter_.processStereo(l, r);
                }
                for (int b = 0; b < kNumEqBands; ++b) {
                    if (std::abs(activeParams_.eqGainsDb[b]) > 0.05f) {
                        eqFilters_[b].processStereo(l, r);
                    }
                }
                if (activeParams_.lpfEnabled) {
                    lpfFilter_.processStereo(l, r);
                }
            }

            // 2. Bass Engine & Sub-Harmonic Exciter
            if (activeParams_.bassEnabled) {
                bassShelfFilter_.processStereo(l, r);
                if (bassHarmAmt > 0.001) {
                    double lowL = l, lowR = r;
                    bassLpFilter_.processStereo(lowL, lowR);
                    double excL = std::tanh(lowL * bassSatDrive) - lowL * 0.5;
                    double excR = std::tanh(lowR * bassSatDrive) - lowR * 0.5;
                    l += excL * bassHarmAmt;
                    r += excR * bassHarmAmt;
                }
            }

            // 3. 2x Oversampled Triode Tube Amplifier Stage
            if (activeParams_.tubeEnabled && activeParams_.tubeDrive > 0.5f && tubeBlend > 0.01) {
                double midL = 0.5 * (prevTubeL_ + l);
                double midR = 0.5 * (prevTubeR_ + r);
                prevTubeL_ = l;
                prevTubeR_ = r;

                double s1L = tubeWaveshape(midL, activeParams_.tubeMode, activeParams_.tubeDrive, activeParams_.tubeBias, activeParams_.tubeOddEvenMix);
                double s2L = tubeWaveshape(l, activeParams_.tubeMode, activeParams_.tubeDrive, activeParams_.tubeBias, activeParams_.tubeOddEvenMix);
                double satL = 0.5 * (s1L + s2L) * tubeOutLin;

                double s1R = tubeWaveshape(midR, activeParams_.tubeMode, activeParams_.tubeDrive, activeParams_.tubeBias, activeParams_.tubeOddEvenMix);
                double s2R = tubeWaveshape(r, activeParams_.tubeMode, activeParams_.tubeDrive, activeParams_.tubeBias, activeParams_.tubeOddEvenMix);
                double satR = 0.5 * (s1R + s2R) * tubeOutLin;

                // 1-pole DC blocker (R = 0.995)
                double dcL = satL - dcX1L_ + 0.995 * dcY1L_;
                dcX1L_ = satL; dcY1L_ = dcL;
                double dcR = satR - dcX1R_ + 0.995 * dcY1R_;
                dcX1R_ = satR; dcY1R_ = dcR;

                l = l * (1.0 - tubeBlend) + dcL * tubeBlend;
                r = r * (1.0 - tubeBlend) + dcR * tubeBlend;
            }

            // 4. Spatial Stage & Theater <100Hz Sub Separation
            if (activeParams_.spatialEnabled && channels > 1) {
                double origL = l, origR = r;
                clarityAirFilter_.processStereo(l, r);
                mudCutFilter_.processStereo(l, r);

                // Split <100Hz sub vs >100Hz stereo stage
                double subL = l, subR = r;
                lrLp1_.processStereo(subL, subR);
                lrLp2_.processStereo(subL, subR);

                double hiL = l, hiR = r;
                lrHp1_.processStereo(hiL, hiR);
                lrHp2_.processStereo(hiL, hiR);

                // Tight mono/centered sub-bass below 100Hz when sub separation is active
                double subMono = 0.5 * (subL + subR);
                subL = subL * (1.0 - subSepMix) + subMono * subSepMix;
                subR = subR * (1.0 - subSepMix) + subMono * subSepMix;

                // Mid/Side width + vocal center focus above 100Hz
                double mid = 0.5 * (hiL + hiR) * dialogBoost;
                double side = 0.5 * (hiL - hiR) * widthMul;
                double stageL = mid + side;
                double stageR = mid - side;

                // Binaural ITD crossfeed
                crossBufL_[crossWriteIdx_] = static_cast<float>(stageL);
                crossBufR_[crossWriteIdx_] = static_cast<float>(stageR);
                int readIdx = (crossWriteIdx_ - crossDelaySamples + kCrossfeedDelayMax) % kCrossfeedDelayMax;
                double delL = static_cast<double>(crossBufL_[readIdx]);
                double delR = static_cast<double>(crossBufR_[readIdx]);
                crossWriteIdx_ = (crossWriteIdx_ + 1) % kCrossfeedDelayMax;

                stageL += delR * crossfeedAmt;
                stageR += delL * crossfeedAmt;

                double wetL = subL + stageL;
                double wetR = subR + stageR;
                l = origL * (1.0 - spatialBlend) + wetL * spatialBlend;
                r = origR * (1.0 - spatialBlend) + wetR * spatialBlend;
            }

            // 5. Concert Hall Freeverb Schroeder Reverb
            if (activeParams_.reverbEnabled && revMix > 0.005f) {
                int pRead = (preDelayIdx_ - preDelaySamples + kPreDelayMax) % kPreDelayMax;
                float inL = preDelayL_[pRead];
                float inR = preDelayR_[pRead];
                preDelayL_[preDelayIdx_] = static_cast<float>(l);
                preDelayR_[preDelayIdx_] = static_cast<float>(r);
                preDelayIdx_ = (preDelayIdx_ + 1) % kPreDelayMax;

                float monoSend = (inL + inR) * 0.015f;
                float outL = 0.0f, outR = 0.0f;

                for (int c = 0; c < kNumCombs; ++c) {
                    auto& cL = combsL_[c];
                    float yL = cL.buf[cL.idx];
                    cL.filterStore = yL * (1.0f - revDamp) + cL.filterStore * revDamp;
                    cL.buf[cL.idx] = monoSend + cL.filterStore * revRoom;
                    cL.idx = (cL.idx + 1) % static_cast<int>(cL.buf.size());
                    outL += yL;

                    auto& cR = combsR_[c];
                    float yR = cR.buf[cR.idx];
                    cR.filterStore = yR * (1.0f - revDamp) + cR.filterStore * revDamp;
                    cR.buf[cR.idx] = monoSend + cR.filterStore * revRoom;
                    cR.idx = (cR.idx + 1) % static_cast<int>(cR.buf.size());
                    outR += yR;
                }

                for (int a = 0; a < kNumAllpass; ++a) {
                    auto& aL = allpassL_[a];
                    float bufOutL = aL.buf[aL.idx];
                    float nextOutL = -outL + bufOutL;
                    aL.buf[aL.idx] = outL + bufOutL * 0.5f;
                    aL.idx = (aL.idx + 1) % static_cast<int>(aL.buf.size());
                    outL = nextOutL;

                    auto& aR = allpassR_[a];
                    float bufOutR = aR.buf[aR.idx];
                    float nextOutR = -outR + bufOutR;
                    aR.buf[aR.idx] = outR + bufOutR * 0.5f;
                    aR.idx = (aR.idx + 1) % static_cast<int>(aR.buf.size());
                    outR = nextOutR;
                }

                l = l * (1.0 - revMix * 0.35) + static_cast<double>(outL) * revMix;
                r = r * (1.0 - revMix * 0.35) + static_cast<double>(outR) * revMix;
            }

            // 6. Adaptive L/R Ear Calibration
            if (activeParams_.hearingEnabled) {
                for (int b = 0; b < kNumEqBands; ++b) {
                    if (std::abs(activeParams_.hearingLeftDb[b]) > 0.05f) {
                        l = hearingLeftFilters_[b].processLeft(l);
                    }
                    if (std::abs(activeParams_.hearingRightDb[b]) > 0.05f) {
                        r = hearingRightFilters_[b].processRight(r);
                    }
                }
            }

            // 7. RMS/Peak Soft-Knee Dynamics Compressor
            if (activeParams_.compressorEnabled && compRatio > 1.01) {
                double det = std::max(std::abs(l), std::abs(r));
                double coeff = (det > compEnv_) ? compAttackCoeff : compReleaseCoeff;
                compEnv_ = coeff * compEnv_ + (1.0 - coeff) * det;
                double envDb = linearToDb(compEnv_);

                double overDb = envDb - compThresh;
                double gainRedDb = 0.0;
                if (2.0 * overDb > compKnee) {
                    gainRedDb = overDb * (1.0 - 1.0 / compRatio);
                } else if (2.0 * std::abs(overDb) <= compKnee) {
                    double tmp = overDb + compKnee * 0.5;
                    gainRedDb = ((1.0 - 1.0 / compRatio) * tmp * tmp) / (2.0 * compKnee);
                }

                maxGrDb = std::max(maxGrDb, gainRedDb);
                double compGain = dbToLinear(-gainRedDb) * compMakeup;
                l *= compGain;
                r *= compGain;
            }

            l *= smoothOutGain_;
            r *= smoothOutGain_;

            // 8. True-Peak Lookahead Limiter (-0.5 dBTP protection)
            if (activeParams_.limiterEnabled) {
                double peakAbs = std::max(std::abs(l), std::abs(r));
                double targetLim = (peakAbs > limCeiling) ? (limCeiling / peakAbs) : 1.0;
                if (targetLim < limEnv_) {
                    limEnv_ = targetLim; // Instant lookahead catch
                } else {
                    limEnv_ = limRelCoeff * limEnv_ + (1.0 - limRelCoeff) * 1.0;
                }

                int readIdx = (limIdx_ - limLookaheadSamples_ + kLimLookaheadMax) % kLimLookaheadMax;
                double outLimL = static_cast<double>(limDelayL_[readIdx]) * limEnv_;
                double outLimR = static_cast<double>(limDelayR_[readIdx]) * limEnv_;
                limDelayL_[limIdx_] = static_cast<float>(l);
                limDelayR_[limIdx_] = static_cast<float>(r);
                limIdx_ = (limIdx_ + 1) % kLimLookaheadMax;

                l = std::max(-0.995, std::min(0.995, outLimL));
                r = std::max(-0.995, std::min(0.995, outLimR));
            }
        }

        data[i * channels] = static_cast<float>(l);
        if (channels > 1) {
            data[i * channels + 1] = static_cast<float>(r);
        }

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
    meterGainReductionDb_.store(static_cast<float>(maxGrDb), std::memory_order_relaxed);

    double denom = std::sqrt(std::max(1e-12, blockSumLL * blockSumRR));
    float corr = static_cast<float>(std::max(-1.0, std::min(1.0, blockSumLR / denom)));
    meterStereoCorr_.store(corr, std::memory_order_relaxed);
}

void DspEngine::processInt16Interleaved(int16_t* data, int frameCount, int channels) {
    if (!data || frameCount <= 0) return;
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

        for (int i = 0; i < samples; ++i) {
            // TPDF-like light dither for crisp 16-bit quantization floor
            prngState_ = prngState_ * 1664525u + 1013904223u;
            float r1 = static_cast<float>(prngState_ >> 16) * (1.0f / 65536.0f) - 0.5f;
            float scaled = tmp[i] * 32767.0f + r1 * 0.5f;
            int val = static_cast<int>(std::lrintf(scaled));
            data[offset + i] = static_cast<int16_t>(std::max(-32768, std::min(32767, val)));
        }

        offset += samples;
        remaining -= chunk;
    }
}

void DspEngine::pushFftSample(float monoSample) {
    fftRing_[fftWriteIdx_] = monoSample;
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

    // In-place radix-2 Cooley-Tukey FFT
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
        double ang = -2.0 * kPi / len;
        float wlenRe = static_cast<float>(std::cos(ang));
        float wlenIm = static_cast<float>(std::sin(ang));
        for (int i = 0; i < kFftSize; i += len) {
            float wRe = 1.0f, wIm = 0.0f;
            int half = len >> 1;
            for (int k = 0; k < half; ++k) {
                float uRe = re[i + k];
                float uIm = im[i + k];
                float vRe = re[i + k + half] * wRe - im[i + k + half] * wIm;
                float vIm = re[i + k + half] * wIm + im[i + k + half] * wRe;
                re[i + k] = uRe + vRe;
                im[i + k] = uIm + vIm;
                re[i + k + half] = uRe - vRe;
                im[i + k + half] = uIm - vIm;
                float nextWRe = wRe * wlenRe - wIm * wlenIm;
                wIm = wRe * wlenIm + wIm * wlenRe;
                wRe = nextWRe;
            }
        }
    }

    // Map FFT bins logarithmically (30Hz..18kHz) into 32 smooth UI bars
    int halfBins = kFftSize / 2;
    float binHz = static_cast<float>(sampleRate_) / static_cast<float>(kFftSize);
    for (int b = 0; b < kSpectrumBins; ++b) {
        float t0 = static_cast<float>(b) / kSpectrumBins;
        float t1 = static_cast<float>(b + 1) / kSpectrumBins;
        float f0 = 35.0f * std::pow(18000.0f / 35.0f, t0);
        float f1 = 35.0f * std::pow(18000.0f / 35.0f, t1);
        int k0 = std::max(1, std::min(halfBins - 1, static_cast<int>(f0 / binHz)));
        int k1 = std::max(k0, std::min(halfBins - 1, static_cast<int>(f1 / binHz)));

        float maxMag = 0.0f;
        for (int k = k0; k <= k1; ++k) {
            float mag = std::sqrt(re[k] * re[k] + im[k] * im[k]) / (kFftSize * 0.25f);
            if (mag > maxMag) maxMag = mag;
        }
        float db = 20.0f * std::log10(std::max(1e-5f, maxMag));
        float norm = std::max(0.0f, std::min(1.0f, (db + 64.0f) / 64.0f));
        float prev = spectrumBins_[b].load(std::memory_order_relaxed);
        float smoothed = (norm > prev) ? (0.65f * norm + 0.35f * prev) : (0.22f * norm + 0.78f * prev);
        spectrumBins_[b].store(smoothed, std::memory_order_relaxed);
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
        }
        if (activeParams_.bassEnabled) {
            sum += bassShelfFilter_.evalMagnitudeDb(f, sr);
        }
        if (activeParams_.spatialEnabled) {
            sum += clarityAirFilter_.evalMagnitudeDb(f, sr);
            sum += mudCutFilter_.evalMagnitudeDb(f, sr);
        }
        outMagDb[i] = static_cast<float>(std::max(-18.0, std::min(18.0, sum)));
    }
}

} // namespace isaidsp
