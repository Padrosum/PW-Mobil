# Keep JNI bridge methods called from Rust libmirage_core.so
-keep class com.padros.miragelens.nativebridge.MirageBridge {
    *;
}
