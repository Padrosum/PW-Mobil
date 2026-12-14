package com.padros.miragelens.nativebridge

/**
 * Direct JNI bridge into Rust `libmirage_core.so` (which links Cactus Compute `libcactus.a`).
 * All inference and image preprocessing run natively on ARM64 (Snapdragon 8 Elite).
 */
object MirageBridge {
    init {
        System.loadLibrary("mirage_core")
    }

    external fun nativeInitModel(modelPath: String, threads: Int): String
    external fun nativeSetThreads(threads: Int)
    external fun nativeIsLoaded(): Boolean
    external fun nativeReset()

    external fun nativeDescribeImage(
        imageBytes: ByteArray,
        rotationDegrees: Int,
        configJson: String
    ): String

    external fun nativeDescribeYuv(
        yPlane: ByteArray,
        uPlane: ByteArray,
        vPlane: ByteArray,
        width: Int,
        height: Int,
        yRowStride: Int,
        uvRowStride: Int,
        uvPixelStride: Int,
        rotationDegrees: Int,
        configJson: String
    ): String
}
