package com.padros.miragelens.data

import android.content.Context
import com.padros.miragelens.ui.WatcherSettings

/**
 * Persists WatcherSettings across app restarts using SharedPreferences.
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("padros_watcher_prefs", Context.MODE_PRIVATE)

    fun load(): WatcherSettings {
        val backendId = prefs.getString("active_backend", VisionBackend.MIRAGE.id)
        val backend = VisionBackend.entries.firstOrNull { it.id == backendId } ?: VisionBackend.MIRAGE

        val presetName = prefs.getString("form_preset", FormPreset.NONE.name)
        val preset = FormPreset.entries.firstOrNull { it.name == presetName } ?: FormPreset.NONE

        return WatcherSettings(
            activeBackend = backend,
            useVulkanGpu = prefs.getBoolean("use_vulkan_gpu", false),
            hybridBbox = prefs.getBoolean("hybrid_bbox", true),
            blockCaptionMode = prefs.getBoolean("block_caption_mode", true),
            confidenceThreshold = prefs.getFloat("confidence_threshold", 0.25f),
            threads = prefs.getInt("threads", 6),
            includeText = prefs.getBoolean("include_text", true),
            includeRelations = prefs.getBoolean("include_relations", true),
            enhance = prefs.getBoolean("enhance", true),
            autoRefine = prefs.getBoolean("auto_refine", true),
            deepScan = prefs.getBoolean("deep_scan", false),
            language = prefs.getString("language", "") ?: "",
            keywords = prefs.getString("keywords", "") ?: "",
            formPreset = preset,
            customFormJson = prefs.getString("custom_form_json", FormPreset.CUSTOM.schemaJson ?: "") ?: "",
            watchTargets = prefs.getString("watch_targets", "") ?: "",
            lanServerEnabled = prefs.getBoolean("lan_server_enabled", false),
            lanPort = prefs.getInt("lan_port", 8765)
        )
    }

    fun save(settings: WatcherSettings) {
        prefs.edit()
            .putString("active_backend", settings.activeBackend.id)
            .putBoolean("use_vulkan_gpu", settings.useVulkanGpu)
            .putBoolean("hybrid_bbox", settings.hybridBbox)
            .putBoolean("block_caption_mode", settings.blockCaptionMode)
            .putFloat("confidence_threshold", settings.confidenceThreshold)
            .putInt("threads", settings.threads)
            .putBoolean("include_text", settings.includeText)
            .putBoolean("include_relations", settings.includeRelations)
            .putBoolean("enhance", settings.enhance)
            .putBoolean("auto_refine", settings.autoRefine)
            .putBoolean("deep_scan", settings.deepScan)
            .putString("language", settings.language)
            .putString("keywords", settings.keywords)
            .putString("form_preset", settings.formPreset.name)
            .putString("custom_form_json", settings.customFormJson)
            .putString("watch_targets", settings.watchTargets)
            .putBoolean("lan_server_enabled", settings.lanServerEnabled)
            .putInt("lan_port", settings.lanPort)
            .apply()
    }
}
