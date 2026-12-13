#pragma once

#include <array>
#include <cstdint>

#include "dsp/Voice.h"

namespace pocketpunch {

/**
 * Up to eight sounds at once. Spare voice objects let a stolen or cut-off note
 * fade out instead of clicking.
 */
class VoicePool {
public:
    static constexpr int kMaxSounding = 8;

    void prepare(int32_t outputRate) { outputRate_ = outputRate; }
    /** A new note releases any sounding voice with the same choke id (see TriggerParams). */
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
