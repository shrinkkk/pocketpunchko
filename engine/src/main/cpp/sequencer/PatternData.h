#pragma once

#include <array>
#include <cstdint>

#include "core/Command.h"

namespace pocketpunch {

constexpr int32_t kStepCount = 16;
constexpr int32_t kMaxNotesPerStep = 8;  // matches the voice pool

/** The notes one step starts, already resolved to sample regions and settings. */
struct StepNotes {
    int32_t count = 0;
    std::array<TriggerParams, kMaxNotesPerStep> notes{};
};

/** A 16-step pattern as the audio thread plays it. Immutable once handed over. */
struct PatternData {
    std::array<StepNotes, kStepCount> steps{};
};

}  // namespace pocketpunch
