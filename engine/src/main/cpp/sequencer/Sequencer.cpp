#include "sequencer/Sequencer.h"

#include <algorithm>
#include <cmath>

namespace pocketpunch {
namespace {
constexpr double kSecondsPerMinute = 60.0;
constexpr double kStepsPerBeat = 4.0;
constexpr double kMaxSwingDelay = 0.5;  // full swing delays an off-beat by half a step
constexpr float kMinBpm = 20.0f;
}  // namespace

void Sequencer::setPlaying(bool playing) {
    playing_ = playing;
    next_ = 0;
    current_ = -1;
    untilNext_ = 0.0;
}

int32_t Sequencer::framesUntilNextStep() const {
    return std::max(0, static_cast<int32_t>(std::ceil(untilNext_)));
}

const StepNotes* Sequencer::takeDueStep() {
    current_ = next_;
    currentInterval_ = stepInterval(current_);
    untilNext_ += currentInterval_;
    next_ = (current_ + 1) % kStepCount;
    return pattern_ != nullptr ? &pattern_->steps[static_cast<size_t>(current_)] : nullptr;
}

void Sequencer::advance(int32_t frames) {
    if (playing_) untilNext_ -= frames;
}

float Sequencer::stepProgress() const {
    if (current_ < 0) return 0.0f;
    return static_cast<float>(std::clamp(1.0 - untilNext_ / currentInterval_, 0.0, 1.0));
}

double Sequencer::baseStepFrames() const {
    return sampleRate_ * kSecondsPerMinute / std::max(bpm_, kMinBpm) / kStepsPerBeat;
}

double Sequencer::stepInterval(int32_t step) const {
    const double base = baseStepFrames();
    const double delay = base * kMaxSwingDelay * std::clamp(swing_, 0.0f, 1.0f);
    // Even steps run long and odd steps short, so every off-beat lands late.
    return std::max(1.0, step % 2 == 0 ? base + delay : base - delay);
}

}  // namespace pocketpunch
