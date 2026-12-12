#pragma once

#include <array>
#include <cstdint>
#include <memory>

#include "core/Command.h"
#include "core/Sample.h"
#include "core/SpscQueue.h"
#include "dsp/VoicePool.h"

namespace pocketpunch {

/**
 * The portable audio engine.
 *
 * Threads: render() runs on the audio thread. All other public methods must be
 * called from one control thread (the app's main thread). The two talk only
 * through lock-free queues, so the audio thread never waits, locks or frees.
 */
class Engine {
public:
    static constexpr int32_t kSlotCount = 16;

    Engine() = default;
    Engine(const Engine&) = delete;
    Engine& operator=(const Engine&) = delete;
    ~Engine();

    /** Called while no stream is running, before render(). */
    void prepare(int32_t outputRate);
    void render(float* out, int32_t frames);

    /** Replaces a slot's sample. Returns false if the slot is invalid or the queue is full. */
    bool setSample(int32_t slot, std::unique_ptr<Sample> sample);
    bool trigger(const TriggerParams& params);

private:
    void collectGarbage();
    void handle(const Command& command);

    static bool validSlot(int32_t slot) { return slot >= 0 && slot < kSlotCount; }

    SpscQueue<Command, 256> commands_;
    SpscQueue<Sample*, 64> retired_;  // samples the audio thread no longer uses
    std::array<Sample*, kSlotCount> slots_{};  // owned by the audio thread
    VoicePool voices_;
};

}  // namespace pocketpunch
