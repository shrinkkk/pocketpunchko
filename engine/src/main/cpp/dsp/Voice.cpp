#include "dsp/Voice.h"

#include <algorithm>
#include <cmath>

namespace pocketpunch {
namespace {
constexpr double kFadeInSeconds = 0.0005;
constexpr double kReleaseSeconds = 0.004;
constexpr double kSemitonesPerOctave = 12.0;

/** 4-point cubic Hermite interpolation between y1 and y2. */
float hermite(float y0, float y1, float y2, float y3, float t) {
    const float c1 = 0.5f * (y2 - y0);
    const float c2 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3;
    const float c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2);
    return ((c3 * t + c2) * t + c1) * t + y1;
}

int32_t framesFor(double seconds, int32_t rate) {
    return std::max(1, static_cast<int32_t>(seconds * rate));
}
}  // namespace

void Voice::start(const Sample& sample, const TriggerParams& params, int32_t outputRate,
                  uint64_t order) {
    const auto size = static_cast<int32_t>(sample.frames.size());
    start_ = std::clamp(params.startFrame, 0, size);
    const int32_t available = size - start_;
    const int32_t length =
        params.lengthFrames < 0 ? available : std::min(params.lengthFrames, available);
    if (length <= 0 || outputRate <= 0) {
        active_ = false;
        return;
    }
    sample_ = &sample;
    end_ = start_ + length;
    position_ = start_;
    step_ = std::exp2(params.semitones / kSemitonesPerOctave) * sample.sampleRate / outputRate;
    gain_ = params.gain;
    choke_ = params.chokeId();
    order_ = order;
    active_ = true;
    releasing_ = false;
    fadeInDone_ = 0;
    fadeInFrames_ = framesFor(kFadeInSeconds, outputRate);
    gateLeft_ = params.gateFrames;
    filter_.configure(params.filter, params.resonance, outputRate);
    filter_.reset();
    releaseFrames_ = framesFor(kReleaseSeconds, outputRate);
}

void Voice::release() {
    if (!active_ || releasing_) return;
    releasing_ = true;
    releaseLeft_ = releaseFrames_;
}

float Voice::frameAt(int32_t index) const {
    return sample_->frames[static_cast<size_t>(std::clamp(index, start_, end_ - 1))];
}

void Voice::renderAdd(float* out, int32_t frames) {
    for (int32_t i = 0; i < frames && active_; ++i) {
        if (position_ >= end_) {
            active_ = false;
            break;
        }
        const auto index = static_cast<int32_t>(position_);
        const auto fraction = static_cast<float>(position_ - index);
        const float value = filter_.process(hermite(frameAt(index - 1), frameAt(index),
                                                    frameAt(index + 1), frameAt(index + 2),
                                                    fraction));

        if (gateLeft_ > 0 && --gateLeft_ == 0) release();

        float envelope = 1.0f;
        if (fadeInDone_ < fadeInFrames_) {
            envelope = static_cast<float>(fadeInDone_++) / fadeInFrames_;
        }
        if (releasing_) {
            envelope *= static_cast<float>(releaseLeft_) / releaseFrames_;
            if (--releaseLeft_ <= 0) active_ = false;
        }
        out[i] += value * gain_ * envelope;
        position_ += step_;
    }
}

}  // namespace pocketpunch
