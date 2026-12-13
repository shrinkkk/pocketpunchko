#include "dsp/VoicePool.h"

namespace pocketpunch {

void VoicePool::trigger(const Sample& sample, const TriggerParams& params) {
    int sounding = 0;
    for (Voice& voice : voices_) {
        if (!voice.active() || voice.releasing()) continue;
        if (voice.chokeId() == params.chokeId()) {
            voice.release();
        } else {
            ++sounding;
        }
    }
    while (sounding >= kMaxSounding) {
        oldest(false)->release();
        --sounding;
    }
    Voice* voice = findIdle();
    if (voice == nullptr) voice = oldest(true);
    voice->start(sample, params, outputRate_, nextOrder_++);
}

void VoicePool::killUsing(const Sample* sample) {
    for (Voice& voice : voices_) {
        if (voice.active() && voice.sample() == sample) voice.kill();
    }
}

void VoicePool::renderAdd(float* out, int32_t frames) {
    for (Voice& voice : voices_) {
        if (voice.active()) voice.renderAdd(out, frames);
    }
}

Voice* VoicePool::findIdle() {
    for (Voice& voice : voices_) {
        if (!voice.active()) return &voice;
    }
    return nullptr;
}

Voice* VoicePool::oldest(bool releasing) {
    Voice* found = nullptr;
    for (Voice& voice : voices_) {
        if (!voice.active() || voice.releasing() != releasing) continue;
        if (found == nullptr || voice.order() < found->order()) found = &voice;
    }
    return found;
}

}  // namespace pocketpunch
