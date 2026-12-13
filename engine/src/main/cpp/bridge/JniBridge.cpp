#include <jni.h>

#include <algorithm>
#include <memory>
#include <vector>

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
                                                                jfloat gain, jfloat filter,
                                                                jfloat resonance, jint choke) {
    pocketpunch::TriggerParams params;
    params.slot = slot;
    params.startFrame = startFrame;
    params.lengthFrames = lengthFrames;
    params.semitones = semitones;
    params.gain = gain;
    params.filter = filter;
    params.resonance = resonance;
    params.choke = choke;
    return fromHandle(handle)->engine.trigger(params) ? JNI_TRUE : JNI_FALSE;
}

/**
 * Builds a pattern from parallel arrays, one entry per note. Notes beyond a
 * step's limit, or with an invalid step or slot, are dropped.
 */
JNIEXPORT jboolean JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeSetPattern(
    JNIEnv* env, jobject, jlong handle, jint index, jintArray steps, jintArray slots, jintArray starts,
    jintArray lengths, jfloatArray semitones, jfloatArray gains, jfloatArray filters,
    jfloatArray resonances, jintArray gateSteps, jintArray retriggers, jintArray chokes) {
    const jsize count = env->GetArrayLength(steps);
    std::vector<jint> step(count), slot(count), start(count), length(count), gate(count), hits(count),
        choke(count);
    std::vector<jfloat> pitch(count), gain(count), filter(count), resonance(count);
    env->GetIntArrayRegion(steps, 0, count, step.data());
    env->GetIntArrayRegion(slots, 0, count, slot.data());
    env->GetIntArrayRegion(starts, 0, count, start.data());
    env->GetIntArrayRegion(lengths, 0, count, length.data());
    env->GetFloatArrayRegion(semitones, 0, count, pitch.data());
    env->GetFloatArrayRegion(gains, 0, count, gain.data());
    env->GetFloatArrayRegion(filters, 0, count, filter.data());
    env->GetFloatArrayRegion(resonances, 0, count, resonance.data());
    env->GetIntArrayRegion(gateSteps, 0, count, gate.data());
    env->GetIntArrayRegion(retriggers, 0, count, hits.data());
    env->GetIntArrayRegion(chokes, 0, count, choke.data());

    auto pattern = std::make_unique<pocketpunch::PatternData>();
    for (jsize i = 0; i < count; ++i) {
        if (step[i] < 0 || step[i] >= pocketpunch::kStepCount) continue;
        if (slot[i] < 0 || slot[i] >= pocketpunch::Engine::kSlotCount) continue;
        auto& notes = pattern->steps[static_cast<size_t>(step[i])];
        if (notes.count >= pocketpunch::kMaxNotesPerStep) continue;
        auto& note = notes.notes[static_cast<size_t>(notes.count++)];
        note.slot = slot[i];
        note.startFrame = start[i];
        note.lengthFrames = length[i];
        note.semitones = pitch[i];
        note.gain = gain[i];
        note.filter = filter[i];
        note.resonance = resonance[i];
        note.gateSteps = gate[i];
        note.retrigger = hits[i];
        note.choke = choke[i];
    }
    return fromHandle(handle)->engine.setPattern(index, std::move(pattern)) ? JNI_TRUE : JNI_FALSE;
}

/** Pattern indexes (0..15) in playing order; extra entries past the maximum are ignored. */
JNIEXPORT jboolean JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeSetChain(JNIEnv* env, jobject, jlong handle,
                                                                 jintArray patterns) {
    const jsize count = std::min<jsize>(env->GetArrayLength(patterns), pocketpunch::kMaxChainLength);
    std::vector<jint> order(static_cast<size_t>(count));
    env->GetIntArrayRegion(patterns, 0, count, order.data());
    auto chain = std::make_unique<pocketpunch::ChainData>();
    chain->length = count;
    for (jsize i = 0; i < count; ++i) chain->patterns[static_cast<size_t>(i)] = static_cast<int8_t>(order[i]);
    return fromHandle(handle)->engine.setChain(std::move(chain)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeSetSpeed(JNIEnv*, jobject, jlong handle,
                                                                 jfloat speed) {
    return fromHandle(handle)->engine.setSpeed(speed) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativePlayingPattern(JNIEnv*, jobject,
                                                                       jlong handle) {
    return fromHandle(handle)->engine.playingPattern();
}

JNIEXPORT jboolean JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeSetPlaying(JNIEnv*, jobject, jlong handle,
                                                                   jboolean playing) {
    return fromHandle(handle)->engine.setPlaying(playing == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeSetTempo(JNIEnv*, jobject, jlong handle,
                                                                 jfloat bpm) {
    return fromHandle(handle)->engine.setTempo(bpm) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativeSetSwing(JNIEnv*, jobject, jlong handle,
                                                                 jfloat amount) {
    return fromHandle(handle)->engine.setSwing(amount) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativePlayingPosition(JNIEnv*, jobject,
                                                                        jlong handle) {
    return fromHandle(handle)->engine.playingPosition();
}

}  // extern "C"
