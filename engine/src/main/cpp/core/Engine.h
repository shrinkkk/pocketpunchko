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
    /** Replaces one of the 16 patterns; takes effect from its next step. */
    bool setPattern(int32_t index, std::unique_ptr<PatternData> pattern);
    /**
     * Sets the order patterns play in. While playing, the new chain starts when
     * the current bar ends; while stopped, it starts with the next play.
     */
    bool setChain(std::unique_ptr<ChainData> chain);
    bool setPlaying(bool playing);
    bool setTempo(float bpm);
    bool setSwing(float amount);
    /** 1 normal, 0.5 half-time, 2 double-time; gates and retriggers follow. */
    bool setSpeed(float speed);

    /**
     * Where the playhead is: step index plus progress through it (e.g. 4.5 is
     * halfway through step 5), or -1 when stopped. Safe from any thread.
     */
    float playingPosition() const { return playingPosition_.load(std::memory_order_relaxed); }
    /** The pattern now playing (0..15), or -1 when stopped. Safe from any thread. */
    int32_t playingPattern() const { return playingPattern_.load(std::memory_order_relaxed); }

private:
    bool send(const Command& command);
    void collectGarbage();
    void handle(const Command& command);
    void retire(const Retired& item);
    void triggerNote(const TriggerParams& params);
    void startStep();
    void advanceChain();
    int32_t currentPatternIndex() const;
    void fireDueHits();
    int32_t framesUntilNextHit() const;
    void advanceHits(int32_t frames);

    /** A retrigger hit still to come within the current step. */
    struct PendingHit {
        double framesLeft = 0.0;
        TriggerParams params;
    };
    static constexpr int32_t kMaxRetrigger = 8;
    static constexpr int32_t kMaxPendingHits = kMaxNotesPerStep * (kMaxRetrigger - 1);

    static bool validSlot(int32_t slot) { return slot >= 0 && slot < kSlotCount; }

    SpscQueue<Command, 256> commands_;
    SpscQueue<Retired, 64> retired_;
    std::array<Sample*, kSlotCount> slots_{};  // owned by the audio thread
    // Owned by the audio thread.
    std::array<PatternData*, kPatternCount> bank_{};
    ChainData* chain_ = nullptr;         // null plays pattern 1 on its own
    ChainData* pendingChain_ = nullptr;  // waits for the end of the bar
    int32_t chainPosition_ = 0;
    bool firstBar_ = true;
    VoicePool voices_;
    Sequencer sequencer_;
    std::array<PendingHit, kMaxPendingHits> pending_{};
    int32_t pendingCount_ = 0;
    std::atomic<float> playingPosition_{-1.0f};
    std::atomic<int32_t> playingPattern_{-1};
};

}  // namespace pocketpunch
