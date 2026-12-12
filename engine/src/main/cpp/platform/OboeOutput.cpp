#include "platform/OboeOutput.h"

#include <android/log.h>

namespace pocketpunch {
namespace {
constexpr const char* kLogTag = "PocketPunchEngine";
constexpr int32_t kBuffersOfBurst = 2;
}  // namespace

OboeOutput::~OboeOutput() { stop(); }

bool OboeOutput::start() {
    std::lock_guard lock(mutex_);
    wantRunning_ = true;
    return openAndStartLocked();
}

void OboeOutput::stop() {
    std::lock_guard lock(mutex_);
    wantRunning_ = false;
    closeLocked();
}

double OboeOutput::latencyMillis() {
    std::lock_guard lock(mutex_);
    if (!stream_) return -1.0;
    const auto latency = stream_->calculateLatencyMillis();
    return latency ? latency.value() : -1.0;
}

oboe::DataCallbackResult OboeOutput::onAudioReady(oboe::AudioStream* /*stream*/, void* audioData,
                                                  int32_t numFrames) {
    engine_.render(static_cast<float*>(audioData), numFrames);
    return oboe::DataCallbackResult::Continue;
}

void OboeOutput::onErrorAfterClose(oboe::AudioStream* /*stream*/, oboe::Result error) {
    __android_log_print(ANDROID_LOG_WARN, kLogTag, "Stream closed: %s", oboe::convertToText(error));
    std::lock_guard lock(mutex_);
    stream_.reset();
    if (wantRunning_) openAndStartLocked();
}

bool OboeOutput::openAndStartLocked() {
    if (stream_) return true;
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Exclusive)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Mono)
        ->setDataCallback(this)
        ->setErrorCallback(this);

    if (builder.openStream(stream_) != oboe::Result::OK) {
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Could not open output stream");
        stream_.reset();
        return false;
    }
    engine_.prepare(stream_->getSampleRate());
    stream_->setBufferSizeInFrames(stream_->getFramesPerBurst() * kBuffersOfBurst);
    if (stream_->requestStart() != oboe::Result::OK) {
        closeLocked();
        return false;
    }
    return true;
}

void OboeOutput::closeLocked() {
    if (!stream_) return;
    stream_->stop();
    stream_->close();
    stream_.reset();
}

}  // namespace pocketpunch
