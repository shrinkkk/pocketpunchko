#pragma once

#include <atomic>
#include <cstdint>

#include "dsp/TestTone.h"

namespace pocketpunch {

/**
 * The portable audio engine. The platform layer calls render() from the audio
 * thread; every other method may be called from any thread.
 */
class Engine {
public:
    /** Called while no stream is running, before the first render(). */
    void prepare(int32_t sampleRate);
    void render(float* out, int32_t frames);

    void playTestTone();

private:
    TestTone testTone_;
    std::atomic<bool> testToneRequested_{false};
};

}  // namespace pocketpunch
