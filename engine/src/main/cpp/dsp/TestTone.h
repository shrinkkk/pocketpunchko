#pragma once

#include <cstdint>

namespace pocketpunch {

/** Short sine beep used to prove the audio path works. Removed in phase 1. */
class TestTone {
public:
    void prepare(int32_t sampleRate);
    void trigger();
    /** Adds the tone into `out`. Audio thread only. */
    void renderAdd(float* out, int32_t frames);

private:
    double phase_ = 0.0;
    double phaseStep_ = 0.0;
    int32_t framesLeft_ = 0;
    int32_t totalFrames_ = 0;
    int32_t fadeFrames_ = 0;
};

}  // namespace pocketpunch
