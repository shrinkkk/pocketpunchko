#pragma once

#include <cstdint>

#include "core/Sample.h"

namespace pocketpunch {
struct PatternData;
}  // namespace pocketpunch

namespace pocketpunch {

/** Everything needed to start one note. */
struct TriggerParams {
    int32_t slot = 0;
    int32_t startFrame = 0;
    int32_t lengthFrames = -1;  // -1 plays to the end of the sample
    float semitones = 0.0f;
    float gain = 1.0f;
    float filter = 0.5f;     // knob position: low-pass < 0.45 < off < 0.55 < high-pass
    float resonance = 0.0f;  // knob position 0..1
};

enum class CommandType : uint8_t { SetSample, Trigger, SetPattern, SetPlaying, SetTempo, SetSwing };

/** A message from the control thread to the audio thread. */
struct Command {
    CommandType type = CommandType::Trigger;
    int32_t slot = 0;
    Sample* sample = nullptr;         // SetSample: ownership passes to the audio thread
    PatternData* pattern = nullptr;   // SetPattern: likewise
    float value = 0.0f;               // SetPlaying (0/1), SetTempo (bpm), SetSwing (0..1)
    TriggerParams trigger;
};

/** Something the audio thread has finished with, for the control thread to free. */
struct Retired {
    Sample* sample = nullptr;
    PatternData* pattern = nullptr;
};

}  // namespace pocketpunch
