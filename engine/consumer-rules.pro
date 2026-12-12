# JNI looks up these methods by name, so they must survive minification.
-keepclasseswithmembernames class com.shrinkkk.pocketpunch.engine.AudioEngine {
    native <methods>;
}
