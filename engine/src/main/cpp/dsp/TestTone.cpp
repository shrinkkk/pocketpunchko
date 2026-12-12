#include "dsp/TestTone.h"

#include <algorithm>
#include <cmath>
#include <numbers>

namespace pocketpunch {
namespace {
constexpr double kFrequencyHz = 880.0;
constexpr double kDurationSeconds = 0.3;
constexpr double kFadeSeconds = 0.01;
constexpr float kAmplitude = 0.3f;
}  // namespace

void TestTone::prepare(int32_t sampleRate) {
    phaseStep_ = 2.0 * std::numbers::pi * kFrequencyHz / sampleRate;
    totalFrames_ = static_cast<int32_t>(kDurationSeconds * sampleRate);
    fadeFrames_ = static_cast<int32_t>(kFadeSeconds * sampleRate);
    framesLeft_ = 0;
}

void TestTone::trigger() {
    phase_ = 0.0;
    framesLeft_ = totalFrames_;
}

void TestTone::renderAdd(float* out, int32_t frames) {
    const int32_t count = std::min(frames, framesLeft_);
    for (int32_t i = 0; i < count; ++i) {
        const int32_t played = totalFrames_ - framesLeft_;
        const float fadeIn = std::min(1.0f, static_cast<float>(played) / fadeFrames_);
        const float fadeOut = std::min(1.0f, static_cast<float>(framesLeft_) / fadeFrames_);
        out[i] += kAmplitude * fadeIn * fadeOut * static_cast<float>(std::sin(phase_));
        phase_ += phaseStep_;
        --framesLeft_;
    }
}

}  // namespace pocketpunch
