#include <jni.h>

#include "core/Engine.h"
#include "platform/OboeOutput.h"

namespace {

/** Everything one Kotlin AudioEngine owns on the native side. */
struct NativeEngine {
    pocketpunch::Engine engine;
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

JNIEXPORT void JNICALL
Java_com_shrinkkk_pocketpunch_engine_AudioEngine_nativePlayTestTone(JNIEnv*, jobject,
                                                                     jlong handle) {
    fromHandle(handle)->engine.playTestTone();
}

}  // extern "C"
