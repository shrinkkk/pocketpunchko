#include "core/Engine.h"

#include <algorithm>

namespace pocketpunch {

void Engine::prepare(int32_t sampleRate) { testTone_.prepare(sampleRate); }

void Engine::render(float* out, int32_t frames) {
    std::fill_n(out, frames, 0.0f);
    if (testToneRequested_.exchange(false, std::memory_order_acquire)) {
        testTone_.trigger();
    }
    testTone_.renderAdd(out, frames);
}

void Engine::playTestTone() { testToneRequested_.store(true, std::memory_order_release); }

}  // namespace pocketpunch
