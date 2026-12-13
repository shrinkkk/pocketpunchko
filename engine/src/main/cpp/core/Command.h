#pragma once

#include <cstdint>

#include "core/Sample.h"

namespace pocketpunch {
struct PatternData;
struct ChainData;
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
    int32_t gateSteps = 0;   // sequenced notes: release after this many steps (0 = play out)
    int32_t retrigger = 1;   // sequenced notes: hits spread evenly across the step
    int32_t gateFrames = -1; // resolved from gateSteps when the note starts (-1 = no gate)
    // A new note cuts off any sounding voice with the same choke id. -1 uses the slot,
    // so a slot plays one sound at a time (the device's behaviour); giving each drum
    // sound its own id lets a slot's sounds layer.
    int32_t choke = -1;

    int32_t chokeId() const { return choke >= 0 ? choke : slot; }
};

enum class CommandType : uint8_t { SetSample, Trigger, SetPattern, SetChain, SetPlaying, SetTempo, SetSwing,
                                   SetSpeed };

/** A message from the control thread to the audio thread. */
struct Command {
    CommandType type = CommandType::Trigger;
    int32_t slot = 0;                 // SetSample: slot; SetPattern: pattern index
    Sample* sample = nullptr;         // SetSample: ownership passes to the audio thread
    PatternData* pattern = nullptr;   // SetPattern: likewise
    ChainData* chain = nullptr;       // SetChain: likewise
    float value = 0.0f;  // SetPlaying (0/1), SetTempo (bpm), SetSwing (0..1), SetSpeed (factor)
    TriggerParams trigger;
};

/** Something the audio thread has finished with, for the control thread to free. */
struct Retired {
    Sample* sample = nullptr;
    PatternData* pattern = nullptr;
    ChainData* chain = nullptr;
};

}  // namespace pocketpunch
