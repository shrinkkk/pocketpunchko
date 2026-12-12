#pragma once

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>

#include "core/Command.h"
#include "core/Sample.h"
#include "core/SpscQueue.h"
#include "dsp/VoicePool.h"
#include "sequencer/PatternData.h"
#include "sequencer/Sequencer.h"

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

    // Each returns false if its argument is invalid or the command queue is full.
    bool setSample(int32_t slot, std::unique_ptr<Sample> sample);
    bool trigger(const TriggerParams& params);
    bool setPattern(std::unique_ptr<PatternData> pattern);
    bool setPlaying(bool playing);
    bool setTempo(float bpm);
    bool setSwing(float amount);

    /** The step now playing, or -1 when stopped. Safe from any thread. */
    int32_t playingStep() const { return playingStep_.load(std::memory_order_relaxed); }

private:
    bool send(const Command& command);
    void collectGarbage();
    void handle(const Command& command);
    void retire(const Retired& item);
    void triggerNote(const TriggerParams& params);

    static bool validSlot(int32_t slot) { return slot >= 0 && slot < kSlotCount; }

    SpscQueue<Command, 256> commands_;
    SpscQueue<Retired, 64> retired_;
    std::array<Sample*, kSlotCount> slots_{};  // owned by the audio thread
    PatternData* pattern_ = nullptr;          // owned by the audio thread
    VoicePool voices_;
    Sequencer sequencer_;
    std::atomic<int32_t> playingStep_{-1};
};

}  // namespace pocketpunch
