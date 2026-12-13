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
        delete command.chain;
    }
    collectGarbage();
    for (Sample* sample : slots_) delete sample;
    for (PatternData* pattern : bank_) delete pattern;
    delete chain_;
    delete pendingChain_;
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

bool Engine::setPattern(int32_t index, std::unique_ptr<PatternData> pattern) {
    if (!pattern || index < 0 || index >= kPatternCount) return false;
    Command command;
    command.type = CommandType::SetPattern;
    command.slot = index;
    command.pattern = pattern.get();
    if (!send(command)) return false;
    (void)pattern.release();  // the audio thread owns it now
    return true;
}

bool Engine::setChain(std::unique_ptr<ChainData> chain) {
    if (!chain || chain->length < 1 || chain->length > kMaxChainLength) return false;
    for (int32_t i = 0; i < chain->length; ++i) {
        const int32_t pattern = chain->patterns[static_cast<size_t>(i)];
        if (pattern < 0 || pattern >= kPatternCount) return false;
    }
    Command command;
    command.type = CommandType::SetChain;
    command.chain = chain.get();
    if (!send(command)) return false;
    (void)chain.release();  // the audio thread owns it now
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

bool Engine::setSpeed(float speed) {
    if (speed <= 0.0f) return false;
    Command command;
    command.type = CommandType::SetSpeed;
    command.value = speed;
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
        delete item.chain;
    }
}

void Engine::retire(const Retired& item) {
    // Freeing belongs on the control thread; delete here only if that queue is full.
    if (!retired_.push(item)) {
        delete item.sample;
        delete item.pattern;
        delete item.chain;
    }
}

void Engine::startStep() {
    const int32_t index = sequencer_.takeDueStep();
    pendingCount_ = 0;  // hits are spread within one step, so any left over are dropped
    if (index == 0) {
        if (!firstBar_) advanceChain();
        firstBar_ = false;
    }
    const int32_t patternIndex = currentPatternIndex();
    playingPattern_.store(patternIndex, std::memory_order_relaxed);
    const PatternData* pattern = bank_[static_cast<size_t>(patternIndex)];
    if (pattern == nullptr) return;
    const StepNotes& step = pattern->steps[static_cast<size_t>(index)];
    for (int32_t i = 0; i < step.count; ++i) {
        TriggerParams params = step.notes[static_cast<size_t>(i)];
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

/** Called as a new bar starts: a waiting chain takes over, else the chain moves on. */
void Engine::advanceChain() {
    if (pendingChain_ != nullptr) {
        if (chain_ != nullptr) retire({.chain = chain_});
        chain_ = pendingChain_;
        pendingChain_ = nullptr;
        chainPosition_ = 0;
    } else if (chain_ != nullptr) {
        chainPosition_ = (chainPosition_ + 1) % chain_->length;
    }
}

int32_t Engine::currentPatternIndex() const {
    return chain_ != nullptr ? chain_->patterns[static_cast<size_t>(chainPosition_)] : 0;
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
        case CommandType::SetPattern: {
            PatternData*& entry = bank_[static_cast<size_t>(command.slot)];
            if (entry != nullptr) retire({.pattern = entry});
            entry = command.pattern;
            break;
        }
        case CommandType::SetChain:
            if (sequencer_.playing()) {
                if (pendingChain_ != nullptr) retire({.chain = pendingChain_});
                pendingChain_ = command.chain;
            } else {
                if (chain_ != nullptr) retire({.chain = chain_});
                chain_ = command.chain;
                chainPosition_ = 0;
            }
            break;
        case CommandType::SetPlaying: {
            const bool playing = command.value > 0.5f;
            sequencer_.setPlaying(playing);
            pendingCount_ = 0;
            if (playing) {
                if (pendingChain_ != nullptr) {
                    if (chain_ != nullptr) retire({.chain = chain_});
                    chain_ = pendingChain_;
                    pendingChain_ = nullptr;
                }
                chainPosition_ = 0;
                firstBar_ = true;
            } else {
                playingPattern_.store(-1, std::memory_order_relaxed);
            }
            break;
        }
        case CommandType::SetTempo:
            sequencer_.setTempo(command.value);
            break;
        case CommandType::SetSwing:
            sequencer_.setSwing(command.value);
            break;
        case CommandType::SetSpeed:
            sequencer_.setSpeed(command.value);
            break;
    }
}

}  // namespace pocketpunch
