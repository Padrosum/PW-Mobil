package com.padros.miragelens.data

import android.content.Context
import com.padros.miragelens.model.MirageScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ScanHistoryEntry(
    val id: Long,
    val timestampLabel: String,
    val scene: String,
    val objectCount: Int,
    val topObject: String?,
    val inferenceMs: Long,
    val rawJson: String
)

/**
 * Lightweight on-device JSON scan history stored in app internal files directory.
 */
class ScanHistoryStore(private val context: Context) {

    private val historyFile: File
        get() = File(context.filesDir, "scan_history.json")

    private val maxEntries = 50

    suspend fun loadAll(): List<ScanHistoryEntry> = withContext(Dispatchers.IO) {
        val file = historyFile
        if (!file.exists()) return@withContext emptyList()
        try {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        ScanHistoryEntry(
                            id = o.optLong("id", i.toLong()),
                            timestampLabel = o.optString("timestampLabel", ""),
                            scene = o.optString("scene", ""),
                            objectCount = o.optInt("objectCount", 0),
                            topObject = o.optString("topObject").takeIf { it.isNotBlank() },
                            inferenceMs = o.optLong("inferenceMs", 0L),
                            rawJson = o.optString("rawJson", "{}")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun append(result: MirageScanResult): List<ScanHistoryEntry> = withContext(Dispatchers.IO) {
        if (result.error != null) return@withContext loadAll()
        val now = System.currentTimeMillis()
        val label = SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()).format(Date(now))
        val entry = ScanHistoryEntry(
            id = now,
            timestampLabel = label,
            scene = result.scene.ifBlank { "(Sahne açıklaması yok)" },
            objectCount = result.objects.size,
            topObject = result.objects.firstOrNull()?.name,
            inferenceMs = result.meta?.inferenceMs ?: 0L,
            rawJson = result.rawJson
        )
        val updated = (listOf(entry) + loadAll()).take(maxEntries)
        saveAll(updated)
        updated
    }

    suspend fun delete(id: Long): List<ScanHistoryEntry> = withContext(Dispatchers.IO) {
        val updated = loadAll().filterNot { it.id == id }
        saveAll(updated)
        updated
    }

    suspend fun clear(): List<ScanHistoryEntry> = withContext(Dispatchers.IO) {
        if (historyFile.exists()) historyFile.delete()
        emptyList()
    }

    private fun saveAll(entries: List<ScanHistoryEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("timestampLabel", e.timestampLabel)
                    put("scene", e.scene)
                    put("objectCount", e.objectCount)
                    put("topObject", e.topObject ?: "")
                    put("inferenceMs", e.inferenceMs)
                    put("rawJson", e.rawJson)
                }
            )
        }
        historyFile.writeText(arr.toString())
    }
}
