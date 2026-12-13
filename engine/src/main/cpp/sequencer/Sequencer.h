#pragma once

#include <cstdint>

#include "sequencer/PatternData.h"

namespace pocketpunch {

/**
 * Sample-accurate step clock. Audio thread only. Steps are sixteenth notes;
 * swing delays every second step.
 */
class Sequencer {
public:
    void prepare(int32_t sampleRate) { sampleRate_ = sampleRate; }
    void setPlaying(bool playing);
    void setTempo(float bpm) { bpm_ = bpm; }
    /** [amount] 0..1: from straight to a strong shuffle. */
    void setSwing(float amount) { swing_ = amount; }
    /** Steps per sixteenth note: 1 normal, 0.5 half-time, 2 double-time. */
    void setSpeed(float speed) { speed_ = speed; }

    bool playing() const { return playing_; }
    /** Frames before the next step starts; 0 means it is due now. */
    int32_t framesUntilNextStep() const;
    /** Moves on to the step that is due and returns its index (0..15). */
    int32_t takeDueStep();
    void advance(int32_t frames);
    /** The step now sounding, or -1 when stopped. */
    int32_t currentStep() const { return current_; }
    /** How far through the current step we are, 0..1. */
    float stepProgress() const;
    /** Frames in the step now sounding (swing included). */
    double currentStepFrames() const { return currentInterval_; }
    /** Frames in an unswung step at the current tempo and speed. */
    double baseStepFrames() const;

private:
    double stepInterval(int32_t step) const;

    int32_t sampleRate_ = 0;
    float bpm_ = 120.0f;
    float swing_ = 0.0f;
    float speed_ = 1.0f;
    bool playing_ = false;
    int32_t next_ = 0;
    int32_t current_ = -1;
    double untilNext_ = 0.0;
    double currentInterval_ = 1.0;
};

}  // namespace pocketpunch
