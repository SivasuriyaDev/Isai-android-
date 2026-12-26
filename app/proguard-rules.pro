# Keep JNI methods called by C++ DSP native library
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.example.audio.NativeDspBridge { *; }
-keep class com.example.audio.NativeDspBridge$* { *; }
