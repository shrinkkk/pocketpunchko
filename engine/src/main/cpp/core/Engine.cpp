#include "core/Engine.h"

#include <algorithm>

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
        if (sequencer_.playing() && sequencer_.framesUntilNextStep() == 0) {
            if (const StepNotes* step = sequencer_.takeDueStep()) {
                for (int32_t i = 0; i < step->count; ++i) triggerNote(step->notes[i]);
            }
            playingStep_.store(sequencer_.currentStep(), std::memory_order_relaxed);
        }
        int32_t chunk = frames - done;
        if (sequencer_.playing()) chunk = std::min(chunk, sequencer_.framesUntilNextStep());
        voices_.renderAdd(out + done, chunk);
        sequencer_.advance(chunk);
        done += chunk;
    }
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
            if (!playing) playingStep_.store(-1, std::memory_order_relaxed);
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
