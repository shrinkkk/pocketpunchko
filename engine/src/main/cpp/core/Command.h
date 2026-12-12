#pragma once

#include <cstdint>

#include "core/Sample.h"

namespace pocketpunch {

/** Everything needed to start one note. */
struct TriggerParams {
    int32_t slot = 0;
    int32_t startFrame = 0;
    int32_t lengthFrames = -1;  // -1 plays to the end of the sample
    float semitones = 0.0f;
    float gain = 1.0f;
};

enum class CommandType : uint8_t { SetSample, Trigger };

/** A message from the control thread to the audio thread. */
struct Command {
    CommandType type = CommandType::Trigger;
    int32_t slot = 0;
    Sample* sample = nullptr;  // SetSample: ownership passes to the audio thread
    TriggerParams trigger;
};

}  // namespace pocketpunch
