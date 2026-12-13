#include "core/Engine.h"

#include <algorithm>
#include <climits>
#include <cmath>

namespace pocketpunch {
namespace {
constexpr float kOutputLimit = 1.0f;
}  // namespace

Engine::~Engine() {
    // Only called once the audio stream has stopped, so every queue is ours now.
    Command command;
    while (commands_.pop(command)) {
        delete command.sample;
        delete command.pattern;
    }
    collectGarbage();
    for (Sample* sample : slots_) delete sample;
    delete pattern_;
}

void Engine::prepare(int32_t outputRate) {
    voices_.prepare(outputRate);
    sequencer_.prepare(outputRate);
}

void Engine::render(float* out, int32_t frames) {
    Command command;
    while (commands_.pop(command)) handle(command);

    std::fill_n(out, frames, 0.0f);
    int32_t done = 0;
    while (done < frames) {
        if (sequencer_.playing() && sequencer_.framesUntilNextStep() == 0) startStep();
        fireDueHits();
        int32_t chunk = frames - done;
        if (sequencer_.playing()) {
            chunk = std::min({chunk, sequencer_.framesUntilNextStep(), framesUntilNextHit()});
        }
        voices_.renderAdd(out + done, chunk);
        sequencer_.advance(chunk);
        advanceHits(chunk);
        done += chunk;
    }
    const float position = sequencer_.currentStep() < 0
                               ? -1.0f
                               : static_cast<float>(sequencer_.currentStep()) + sequencer_.stepProgress();
    playingPosition_.store(position, std::memory_order_relaxed);
    for (int32_t i = 0; i < frames; ++i) {
        out[i] = std::clamp(out[i], -kOutputLimit, kOutputLimit);
    }
}

bool Engine::setSample(int32_t slot, std::unique_ptr<Sample> sample) {
    if (!validSlot(slot) || !sample || sample->sampleRate <= 0) return false;
    Command command;
    command.type = CommandType::SetSample;
    command.slot = slot;
    command.sample = sample.get();
    if (!send(command)) return false;
    (void)sample.release();  // the audio thread owns it now
    return true;
}

bool Engine::trigger(const TriggerParams& params) {
    if (!validSlot(params.slot)) return false;
    Command command;
    command.type = CommandType::Trigger;
    command.trigger = params;
    return send(command);
}

bool Engine::setPattern(std::unique_ptr<PatternData> pattern) {
    if (!pattern) return false;
    Command command;
    command.type = CommandType::SetPattern;
    command.pattern = pattern.get();
    if (!send(command)) return false;
    (void)pattern.release();  // the audio thread owns it now
    return true;
}

bool Engine::setPlaying(bool playing) {
    Command command;
    command.type = CommandType::SetPlaying;
    command.value = playing ? 1.0f : 0.0f;
    return send(command);
}

bool Engine::setTempo(float bpm) {
    if (bpm <= 0.0f) return false;
    Command command;
    command.type = CommandType::SetTempo;
    command.value = bpm;
    return send(command);
}

bool Engine::setSwing(float amount) {
    Command command;
    command.type = CommandType::SetSwing;
    command.value = std::clamp(amount, 0.0f, 1.0f);
    return send(command);
}

bool Engine::send(const Command& command) {
    collectGarbage();
    return commands_.push(command);
}

void Engine::collectGarbage() {
    Retired item;
    while (retired_.pop(item)) {
        delete item.sample;
        delete item.pattern;
    }
}

void Engine::retire(const Retired& item) {
    // Freeing belongs on the control thread; delete here only if that queue is full.
    if (!retired_.push(item)) {
        delete item.sample;
        delete item.pattern;
    }
}

void Engine::startStep() {
    const StepNotes* step = sequencer_.takeDueStep();
    pendingCount_ = 0;  // hits are spread within one step, so any left over are dropped
    if (step == nullptr) return;
    for (int32_t i = 0; i < step->count; ++i) {
        TriggerParams params = step->notes[static_cast<size_t>(i)];
        if (params.gateSteps > 0) {
            params.gateFrames = static_cast<int32_t>(params.gateSteps * sequencer_.baseStepFrames());
        }
        triggerNote(params);
        const int32_t hits = std::clamp(params.retrigger, 1, kMaxRetrigger);
        const double spacing = sequencer_.currentStepFrames() / hits;
        for (int32_t hit = 1; hit < hits && pendingCount_ < kMaxPendingHits; ++hit) {
            pending_[static_cast<size_t>(pendingCount_++)] = {spacing * hit, params};
        }
    }
}

void Engine::fireDueHits() {
    for (int32_t i = 0; i < pendingCount_;) {
        if (pending_[static_cast<size_t>(i)].framesLeft <= 0.0) {
            triggerNote(pending_[static_cast<size_t>(i)].params);
            pending_[static_cast<size_t>(i)] = pending_[static_cast<size_t>(--pendingCount_)];
        } else {
            ++i;
        }
    }
}

int32_t Engine::framesUntilNextHit() const {
    int32_t frames = INT32_MAX;
    for (int32_t i = 0; i < pendingCount_; ++i) {
        const auto left = static_cast<int32_t>(std::ceil(pending_[static_cast<size_t>(i)].framesLeft));
        frames = std::min(frames, std::max(1, left));
    }
    return frames;
}

void Engine::advanceHits(int32_t frames) {
    for (int32_t i = 0; i < pendingCount_; ++i) pending_[static_cast<size_t>(i)].framesLeft -= frames;
}

void Engine::triggerNote(const TriggerParams& params) {
    const Sample* sample = slots_[static_cast<size_t>(params.slot)];
    if (sample != nullptr) voices_.trigger(*sample, params);
}

void Engine::handle(const Command& command) {
    switch (command.type) {
        case CommandType::SetSample: {
            Sample* old = slots_[static_cast<size_t>(command.slot)];
            if (old != nullptr) {
                voices_.killUsing(old);
                retire({.sample = old});
            }
            slots_[static_cast<size_t>(command.slot)] = command.sample;
            break;
        }
        case CommandType::Trigger:
            triggerNote(command.trigger);
            break;
        case CommandType::SetPattern:
            if (pattern_ != nullptr) retire({.pattern = pattern_});
            pattern_ = command.pattern;
            sequencer_.setPattern(pattern_);
            break;
        case CommandType::SetPlaying: {
            const bool playing = command.value > 0.5f;
            sequencer_.setPlaying(playing);
            pendingCount_ = 0;
            break;
        }
        case CommandType::SetTempo:
            sequencer_.setTempo(command.value);
            break;
        case CommandType::SetSwing:
            sequencer_.setSwing(command.value);
            break;
    }
}

}  // namespace pocketpunch
