#pragma once

#include <oboe/Oboe.h>

#include <memory>
#include <mutex>

#include "core/Engine.h"

namespace pocketpunch {

/** Low-latency mono output stream that pulls audio from the Engine. */
class OboeOutput : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    explicit OboeOutput(Engine& engine) : engine_(engine) {}
    ~OboeOutput() override;

    bool start();
    void stop();
    /** Estimated time from render() to the speaker, or -1 if unknown. */
    double latencyMillis();

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* stream, void* audioData,
                                          int32_t numFrames) override;
    /** Reopens the stream when the output device changes (e.g. headphones). */
    void onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) override;

private:
    bool openAndStartLocked();
    void closeLocked();

    Engine& engine_;
    std::shared_ptr<oboe::AudioStream> stream_;
    std::mutex mutex_;
    bool wantRunning_ = false;
};

}  // namespace pocketpunch
