package com.padros.miragelens.data

import android.content.Context
import com.padros.miragelens.nativebridge.MirageBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Extracts bundled `assets/mirage.cact` (~21.6 MB) into internal storage once
 * and initializes the Rust/Cactus engine with S25-optimized thread defaults.
 */
class ModelRepository(private val context: Context) {

    companion object {
        const val ASSET_MODEL_NAME = "mirage.cact"
        // Galaxy S25 (Snapdragon 8 Elite: 2 Prime + 6 Performance cores)
        const val S25_FAST_THREADS = 6
        const val S25_LIVE_THREADS = 4
    }

    suspend fun ensureInitialized(threads: Int = S25_FAST_THREADS): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (MirageBridge.nativeIsLoaded()) {
                    MirageBridge.nativeSetThreads(threads)
                    return@withContext Result.success(Unit)
                }

                val targetFile = File(context.filesDir, ASSET_MODEL_NAME)
                if (!targetFile.exists() || targetFile.length() == 0L) {
                    context.assets.open(ASSET_MODEL_NAME).use { input ->
                        FileOutputStream(targetFile).use { output ->
                            input.copyTo(output, bufferSize = 256 * 1024)
                        }
                    }
                }

                val response = MirageBridge.nativeInitModel(targetFile.absolutePath, threads)
                val obj = JSONObject(response)
                if (obj.has("error")) {
                    Result.failure(IllegalStateException(obj.optString("error")))
                } else {
                    Result.success(Unit)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun buildConfigJson(
        confidenceThreshold: Float,
        includeText: Boolean = true,
        includeRelations: Boolean = true,
        language: String? = null,
        keywords: String? = null,
        formSchemaJson: String? = null,
        enhance: Boolean = true,
        deepScan: Boolean = false,
        autoRefine: Boolean = true
    ): String {
        val sections = JSONArray().apply {
            put("scene")
            put("objects")
            if (includeText) put("text")
            if (includeRelations) put("relations")
        }
        return JSONObject().apply {
            put("conf", confidenceThreshold.toDouble())
            put("sections", sections)
            put("max_side", 512)
            put("enhance", enhance)
            put("deep_scan", deepScan)
            put("auto_refine", autoRefine)
            if (!language.isNullOrBlank()) {
                put("language", language.trim())
            }
            if (!keywords.isNullOrBlank()) {
                put("keywords", keywords.trim())
            }
            if (!formSchemaJson.isNullOrBlank()) {
                runCatching { JSONObject(formSchemaJson) }.onSuccess { formObj ->
                    put("form", formObj)
                }
            }
        }.toString()
    }
}
