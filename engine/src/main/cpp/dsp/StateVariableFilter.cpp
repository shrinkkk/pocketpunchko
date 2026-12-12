#include "dsp/StateVariableFilter.h"

#include <algorithm>
#include <cmath>
#include <numbers>

namespace pocketpunch {
namespace {
// Knob layout; must match what the screen shows (LPF / noF / HPF).
constexpr float kLowPassEnd = 0.45f;
constexpr float kHighPassStart = 0.55f;

// Cutoff sweeps, in Hz. Low-pass opens up as the knob nears the middle;
// high-pass cuts more as the knob moves right.
constexpr float kLowPassMinHz = 80.0f;
constexpr float kLowPassMaxHz = 18000.0f;
constexpr float kHighPassMinHz = 20.0f;
constexpr float kHighPassMaxHz = 8000.0f;

constexpr float kMinQ = 0.707f;   // no resonance: flat, no peak
constexpr float kMaxQ = 12.0f;    // full resonance: strong, whistling peak
constexpr float kNyquistGuard = 0.45f;

float sweep(float position, float fromHz, float toHz) {
    return fromHz * std::pow(toHz / fromHz, std::clamp(position, 0.0f, 1.0f));
}
}  // namespace

void StateVariableFilter::configure(float knob, float resonance, int32_t sampleRate) {
    float cutoff = 0.0f;
    if (knob < kLowPassEnd) {
        mode_ = Mode::LowPass;
        cutoff = sweep(knob / kLowPassEnd, kLowPassMinHz, kLowPassMaxHz);
    } else if (knob > kHighPassStart) {
        mode_ = Mode::HighPass;
        cutoff = sweep((knob - kHighPassStart) / (1.0f - kHighPassStart), kHighPassMinHz,
                       kHighPassMaxHz);
    } else {
        mode_ = Mode::Off;
        return;
    }
    cutoff = std::min(cutoff, kNyquistGuard * static_cast<float>(sampleRate));
    const float shaped = std::clamp(resonance, 0.0f, 1.0f);
    const float q = kMinQ + (kMaxQ - kMinQ) * shaped * shaped;
    const float g = std::tan(std::numbers::pi_v<float> * cutoff / static_cast<float>(sampleRate));
    k_ = 1.0f / q;
    a1_ = 1.0f / (1.0f + g * (g + k_));
    a2_ = g * a1_;
    a3_ = g * a2_;
}

void StateVariableFilter::reset() {
    ic1_ = 0.0f;
    ic2_ = 0.0f;
}

float StateVariableFilter::process(float input) {
    if (mode_ == Mode::Off) return input;
    const float v3 = input - ic2_;
    const float v1 = a1_ * ic1_ + a2_ * v3;
    const float v2 = ic2_ + a2_ * ic1_ + a3_ * v3;
    ic1_ = 2.0f * v1 - ic1_;
    ic2_ = 2.0f * v2 - ic2_;
    return mode_ == Mode::LowPass ? v2 : input - k_ * v1 - v2;
}

}  // namespace pocketpunch
