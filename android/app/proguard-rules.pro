# Keep JNI bridge methods called from Rust libmirage_core.so and C++ libvisionpsy.so
-keep class com.padros.visora.nativebridge.MirageBridge {
    *;
}
-keep class com.padros.visora.nativebridge.VisionPsyBridge {
    *;
}
