#pragma once

#include <cstdint>
#include <vector>

namespace pocketpunch {

/** Mono audio owned by one slot. Immutable once handed to the engine. */
struct Sample {
    std::vector<float> frames;
    int32_t sampleRate = 0;
};

}  // namespace pocketpunch
