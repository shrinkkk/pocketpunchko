#include <jni.h>

#include <memory>

#include "core/Engine.h"
#include "platform/OboeOutput.h"

namespace {

/** Everything one Kotlin AudioEngine owns on the native side. */
struct NativeEngine {
    pocketpunch::Engine engine;
    // Declared after engine so it is destroyed first: the stream stops before the engine goes.
    pocketpunch::OboeOutput output{engine};
};

NativeEngine* fromHandle(jlong handle) { return reinterpret_cast<NativeEngine*>(handle); }

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeCreate(JNIEnv*, jobject) {
    return reinterpret_cast<jlong>(new NativeEngine());
}

JNIEXPORT void JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeDestroy(JNIEnv*, jobject, jlong handle) {
    delete fromHandle(handle);
}

JNIEXPORT jboolean JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeStart(JNIEnv*, jobject, jlong handle) {
    return fromHandle(handle)->output.start() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeStop(JNIEnv*, jobject, jlong handle) {
    fromHandle(handle)->output.stop();
}

JNIEXPORT jdouble JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeOutputLatencyMillis(JNIEnv*, jobject,
                                                                            jlong handle) {
    return fromHandle(handle)->output.latencyMillis();
}

JNIEXPORT jboolean JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeLoadSample(JNIEnv* env, jobject,
                                                                   jlong handle, jint slot,
                                                                   jfloatArray frames,
                                                                   jint sampleRate) {
    const jsize count = env->GetArrayLength(frames);
    auto sample = std::make_unique<pocketpunch::Sample>();
    sample->sampleRate = sampleRate;
    sample->frames.resize(static_cast<size_t>(count));
    env->GetFloatArrayRegion(frames, 0, count, sample->frames.data());
    return fromHandle(handle)->engine.setSample(slot, std::move(sample)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeTrigger(JNIEnv*, jobject, jlong handle,
                                                                jint slot, jint startFrame,
                                                                jint lengthFrames, jfloat semitones,
                                                                jfloat gain) {
    pocketpunch::TriggerParams params;
    params.slot = slot;
    params.startFrame = startFrame;
    params.lengthFrames = lengthFrames;
    params.semitones = semitones;
    params.gain = gain;
    return fromHandle(handle)->engine.trigger(params) ? JNI_TRUE : JNI_FALSE;
}

}  // extern "C"
