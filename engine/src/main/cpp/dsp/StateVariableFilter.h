#pragma once

#include <cstdint>

namespace pocketpunch {

/**
 * One knob's worth of filter: low-pass on the left half, off in the middle,
 * high-pass on the right half, plus resonance. Zero-delay state-variable
 * filter, so cutoff and resonance stay stable at any setting.
 */
class StateVariableFilter {
public:
    /** [knob] and [resonance] are 0..1 knob positions. */
    void configure(float knob, float resonance, int32_t sampleRate);
    void reset();
    float process(float input);

private:
    enum class Mode : uint8_t { Off, LowPass, HighPass };

    Mode mode_ = Mode::Off;
    float a1_ = 0.0f;
    float a2_ = 0.0f;
    float a3_ = 0.0f;
    float k_ = 0.0f;
    float ic1_ = 0.0f;
    float ic2_ = 0.0f;
};

}  // namespace pocketpunch
