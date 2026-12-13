#pragma once

#include <cstdint>

#include "core/Command.h"
#include "core/Sample.h"
#include "dsp/StateVariableFilter.h"

namespace pocketpunch {

/** Plays one region of a sample at any pitch, with click-free start and release. */
class Voice {
public:
    void start(const Sample& sample, const TriggerParams& params, int32_t outputRate,
               uint64_t order);
    /** Fades out quickly, then frees itself. */
    void release();
    /** Stops at once; only for when the sample itself is being replaced. */
    void kill() { active_ = false; }
    void renderAdd(float* out, int32_t frames);

    bool active() const { return active_; }
    bool releasing() const { return releasing_; }
    int32_t chokeId() const { return choke_; }
    uint64_t order() const { return order_; }
    const Sample* sample() const { return sample_; }

private:
    float frameAt(int32_t index) const;

    StateVariableFilter filter_;
    const Sample* sample_ = nullptr;
    double position_ = 0.0;
    double step_ = 1.0;
    int32_t start_ = 0;
    int32_t end_ = 0;
    float gain_ = 1.0f;
    int32_t choke_ = -1;
    uint64_t order_ = 0;
    bool active_ = false;
    bool releasing_ = false;
    int32_t fadeInDone_ = 0;
    int32_t fadeInFrames_ = 1;
    int32_t releaseLeft_ = 0;
    int32_t releaseFrames_ = 1;
    int32_t gateLeft_ = -1;  // frames until a gated note releases; -1 = no gate
};

}  // namespace pocketpunch
