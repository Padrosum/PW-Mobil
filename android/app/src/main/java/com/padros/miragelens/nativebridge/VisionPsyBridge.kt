package com.padros.miragelens.nativebridge

/**
 * Direct JNI bridge into `libvisionpsy.so` (llama.cpp + libmtmd) for running
 * downloadable VisionPsy2-490M and VisionPsy2-850M GGUF + mmproj models on Galaxy S25.
 */
object VisionPsyBridge {
    init {
        System.loadLibrary("visionpsy")
    }

    external fun nativeInit(
        modelPath: String,
        mmprojPath: String,
        modelName: String,
        threads: Int,
        useGpu: Boolean
    ): String

    external fun nativeUnload()
    external fun nativeIsLoaded(): Boolean

    external fun nativeDescribeImage(
        imageBytes: ByteArray,
        userPrompt: String,
        maxTokens: Int
    ): String
}
