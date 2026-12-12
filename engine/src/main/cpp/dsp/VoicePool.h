#pragma once

#include <array>
#include <cstdint>

#include "dsp/Voice.h"

namespace pocketpunch {

/**
 * Up to four sounds at once, like the device. Spare voice objects let a stolen
 * or replaced note fade out instead of clicking.
 */
class VoicePool {
public:
    static constexpr int kMaxSounding = 4;

    void prepare(int32_t outputRate) { outputRate_ = outputRate; }
    /** A slot plays one sound at a time: a new note on it releases the old one. */
    void trigger(const Sample& sample, const TriggerParams& params);
    void killUsing(const Sample* sample);
    void renderAdd(float* out, int32_t frames);

private:
    static constexpr int kVoiceObjects = kMaxSounding * 2;

    Voice* findIdle();
    Voice* oldest(bool releasing);

    std::array<Voice, kVoiceObjects> voices_{};
    int32_t outputRate_ = 0;
    uint64_t nextOrder_ = 0;
};

}  // namespace pocketpunch
