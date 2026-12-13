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

constexpr int32_t kPatternCount = 16;
constexpr int32_t kMaxChainLength = 128;

/** The order patterns play in, one bar each; loops back to the start. Immutable once handed over. */
struct ChainData {
    int32_t length = 0;
    std::array<int8_t, kMaxChainLength> patterns{};
};

}  // namespace pocketpunch
