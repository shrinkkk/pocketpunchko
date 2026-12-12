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
        if (command.type == CommandType::SetSample) delete command.sample;
    }
    collectGarbage();
    for (Sample* sample : slots_) delete sample;
}

void Engine::prepare(int32_t outputRate) { voices_.prepare(outputRate); }

void Engine::render(float* out, int32_t frames) {
    Command command;
    while (commands_.pop(command)) handle(command);

    std::fill_n(out, frames, 0.0f);
    voices_.renderAdd(out, frames);
    for (int32_t i = 0; i < frames; ++i) {
        out[i] = std::clamp(out[i], -kOutputLimit, kOutputLimit);
    }
}

bool Engine::setSample(int32_t slot, std::unique_ptr<Sample> sample) {
    collectGarbage();
    if (!validSlot(slot) || !sample || sample->sampleRate <= 0) return false;
    Command command;
    command.type = CommandType::SetSample;
    command.slot = slot;
    command.sample = sample.get();
    if (!commands_.push(command)) return false;
    (void)sample.release();  // the audio thread owns it now
    return true;
}

bool Engine::trigger(const TriggerParams& params) {
    collectGarbage();
    if (!validSlot(params.slot)) return false;
    Command command;
    command.type = CommandType::Trigger;
    command.slot = params.slot;
    command.trigger = params;
    return commands_.push(command);
}

void Engine::collectGarbage() {
    Sample* sample = nullptr;
    while (retired_.pop(sample)) delete sample;
}

void Engine::handle(const Command& command) {
    switch (command.type) {
        case CommandType::SetSample: {
            Sample* old = slots_[command.slot];
            if (old != nullptr) {
                voices_.killUsing(old);
                // Freeing belongs on the control thread; delete here only if that queue is full.
                if (!retired_.push(old)) delete old;
            }
            slots_[command.slot] = command.sample;
            break;
        }
        case CommandType::Trigger: {
            const Sample* sample = slots_[command.slot];
            if (sample != nullptr) voices_.trigger(*sample, command.trigger);
            break;
        }
    }
}

}  // namespace pocketpunch
