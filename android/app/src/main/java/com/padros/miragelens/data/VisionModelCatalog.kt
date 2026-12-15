package com.padros.miragelens.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

enum class VisionBackend(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val approxSizeMb: Int,
    val ggufUrl: String?,
    val ggufFileName: String?,
    val mmprojUrl: String?,
    val mmprojFileName: String?
) {
    MIRAGE(
        id = "mirage",
        displayName = "Cactus Mirage",
        subtitle = "Gömülü · 22 MB · Canlı & Anlık (~90 ms)",
        approxSizeMb = 22,
        ggufUrl = null,
        ggufFileName = null,
        mmprojUrl = null,
        mmprojFileName = null
    ),
    LFM25_VL_450M(
        id = "lfm25_vl_450m",
        displayName = "LFM2.5-VL-450M",
        subtitle = "LiquidAI GGUF Q4_K_M · ~317 MB · Çok Hızlı Hibrit VLM",
        approxSizeMb = 317,
        ggufUrl = "https://huggingface.co/LiquidAI/LFM2.5-VL-450M-GGUF/resolve/main/LFM2.5-VL-450M-Q4_K_M.gguf",
        ggufFileName = "LFM2.5-VL-450M-Q4_K_M.gguf",
        mmprojUrl = "https://huggingface.co/LiquidAI/LFM2.5-VL-450M-GGUF/resolve/main/mmproj-LFM2.5-VL-450m-Q8_0.gguf",
        mmprojFileName = "mmproj-LFM2.5-VL-450m-Q8_0.gguf"
    ),
    VISIONPSY2_490M(
        id = "visionpsy2_490m",
        displayName = "VisionPsy2-490M",
        subtitle = "QVAC GGUF Q4_K_M · ~341 MB · Hızlı VLM",
        approxSizeMb = 341,
        ggufUrl = "https://huggingface.co/qvac/VisionPsy2-490M-GGUF/resolve/main/VisionPsy2-490M-q4_k_m-imat.gguf",
        ggufFileName = "VisionPsy2-490M-q4_k_m-imat.gguf",
        mmprojUrl = "https://huggingface.co/qvac/VisionPsy2-490M-GGUF/resolve/main/mmproj-VisionPsy2-490M-q8.gguf",
        mmprojFileName = "mmproj-VisionPsy2-490M-q8.gguf"
    ),
    VISIONPSY2_850M(
        id = "visionpsy2_850m",
        displayName = "VisionPsy2-850M",
        subtitle = "QVAC GGUF Q4_K_M · ~550 MB · Yüksek Kalite",
        approxSizeMb = 550,
        ggufUrl = "https://huggingface.co/qvac/VisionPsy2-850M-GGUF/resolve/main/VisionPsy2-850M-q4_k_m-imat.gguf",
        ggufFileName = "VisionPsy2-850M-q4_k_m-imat.gguf",
        mmprojUrl = "https://huggingface.co/qvac/VisionPsy2-850M-GGUF/resolve/main/mmproj-VisionPsy2-850M-q8.gguf",
        mmprojFileName = "mmproj-VisionPsy2-850M-q8.gguf"
    ),
    MINICPM_OCR_1_0(
        id = "minicpm_ocr_1_0",
        displayName = "MiniCPM-OCR-1.0",
        subtitle = "OpenBMB GGUF Q4_K_M · ~1.36 GB · Belge & OCR Uzmanı",
        approxSizeMb = 1364,
        ggufUrl = "https://huggingface.co/openbmb/MiniCPM-OCR-1.0-gguf/resolve/main/MiniCPM-OCR-1_0-Q4_K_M.gguf",
        ggufFileName = "MiniCPM-OCR-1_0-Q4_K_M.gguf",
        mmprojUrl = "https://huggingface.co/openbmb/MiniCPM-OCR-1.0-gguf/resolve/main/mmproj-model-f16-4x.gguf",
        mmprojFileName = "mmproj-MiniCPM-OCR-1_0-f16-4x.gguf"
    );

    val isBundled: Boolean get() = this == MIRAGE
}

data class DownloadProgress(
    val backend: VisionBackend,
    val percent: Int,
    val downloadedMb: Int,
    val totalMb: Int
)

class GgufModelManager(private val context: Context) {

    private val modelsDir: File
        get() = File(context.filesDir, "gguf_models").apply { mkdirs() }

    fun modelFile(backend: VisionBackend): File? =
        backend.ggufFileName?.let { File(modelsDir, it) }

    fun mmprojFile(backend: VisionBackend): File? =
        backend.mmprojFileName?.let { File(modelsDir, it) }

    fun isInstalled(backend: VisionBackend): Boolean {
        if (backend.isBundled) return true
        val m = modelFile(backend) ?: return false
        val p = mmprojFile(backend) ?: return false
        return m.exists() && m.length() > 10_000_000L && p.exists() && p.length() > 10_000_000L
    }

    fun delete(backend: VisionBackend) {
        if (backend.isBundled) return
        modelFile(backend)?.delete()
        mmprojFile(backend)?.delete()
    }

    suspend fun download(
        backend: VisionBackend,
        onProgress: (DownloadProgress) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (backend.isBundled) return@withContext Result.success(Unit)
        val gUrl = backend.ggufUrl ?: return@withContext Result.failure(IllegalArgumentException("No GGUF URL"))
        val pUrl = backend.mmprojUrl ?: return@withContext Result.failure(IllegalArgumentException("No mmproj URL"))
        val gFile = modelFile(backend)!!
        val pFile = mmprojFile(backend)!!

        try {
            val totalEstBytes = backend.approxSizeMb.toLong() * 1024L * 1024L
            var downloadedSoFar = 0L

            // 1. Download mmproj (~108 MB)
            if (!pFile.exists() || pFile.length() < 10_000_000L) {
                downloadedSoFar = downloadFile(pUrl, pFile, 0L, totalEstBytes, backend, onProgress)
            } else {
                downloadedSoFar = pFile.length()
            }

            // 2. Download main GGUF
            if (!gFile.exists() || gFile.length() < 10_000_000L) {
                downloadFile(gUrl, gFile, downloadedSoFar, totalEstBytes, backend, onProgress)
            }

            onProgress(DownloadProgress(backend, 100, backend.approxSizeMb, backend.approxSizeMb))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun downloadFile(
        urlStr: String,
        target: File,
        baseDownloaded: Long,
        totalEstBytes: Long,
        backend: VisionBackend,
        onProgress: (DownloadProgress) -> Unit
    ): Long {
        val partFile = File(target.parentFile, target.name + ".part")
        var currentUrl = urlStr
        var redirects = 0
        var conn: HttpURLConnection

        while (true) {
            conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PadrosWatcher/1.2.0")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                    ?: throw IllegalStateException("Redirect without Location header")
                conn.disconnect()
                currentUrl = URL(URL(currentUrl), loc).toString()
                if (++redirects > 8) throw IllegalStateException("Too many redirects")
            } else if (code in 200..299) {
                break
            } else {
                conn.disconnect()
                throw IllegalStateException("HTTP $code")
            }
        }

        var written = 0L
        try {
            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buf = ByteArray(128 * 1024)
                    var lastReport = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        written += read
                        val totalNow = baseDownloaded + written
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 250L) {
                            lastReport = now
                            val pct = ((totalNow * 100L) / totalEstBytes.coerceAtLeast(1L)).toInt().coerceIn(0, 99)
                            onProgress(
                                DownloadProgress(
                                    backend = backend,
                                    percent = pct,
                                    downloadedMb = (totalNow / (1024L * 1024L)).toInt(),
                                    totalMb = backend.approxSizeMb
                                )
                            )
                        }
                    }
                }
            }
            if (target.exists()) target.delete()
            if (!partFile.renameTo(target)) {
                throw IllegalStateException("Dosya kaydedilemedi: ${target.name}")
            }
            return baseDownloaded + written
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Merges fast Cactus Mirage bounding boxes (~90 ms) with deeper GGUF VLM
 * scene/text/relations output into a single unified JSON response.
 */
object HybridJsonMerger {
    fun merge(
        mirageJson: String,
        vlmJson: String,
        vlmName: String,
        gpuEnabled: Boolean,
        blocks: org.json.JSONArray? = null
    ): String {
        return try {
            val mirage = org.json.JSONObject(mirageJson)
            val vlm = org.json.JSONObject(vlmJson)
            if (mirage.has("error")) return vlmJson

            val out = org.json.JSONObject()

            // Prefer VLM's richer scene description, fallback to Mirage
            val vlmScene = vlm.optString("scene", "").trim()
            val mirageScene = mirage.optString("scene", "").trim()
            out.put("scene", if (vlmScene.isNotEmpty()) vlmScene else mirageScene)

            // Keep all Mirage objects (with accurate bboxes) and append novel VLM labels
            val mergedObjects = org.json.JSONArray()
            val seenNames = HashSet<String>()
            val mirageObjs = mirage.optJSONArray("objects")
            if (mirageObjs != null) {
                for (i in 0 until mirageObjs.length()) {
                    val obj = mirageObjs.optJSONObject(i) ?: continue
                    mergedObjects.put(obj)
                    seenNames.add(obj.optString("name", "").trim().lowercase())
                }
            }
            val vlmObjs = vlm.optJSONArray("objects")
            if (vlmObjs != null) {
                for (i in 0 until vlmObjs.length()) {
                    val obj = vlmObjs.optJSONObject(i) ?: continue
                    val norm = obj.optString("name", "").trim().lowercase()
                    if (norm.isNotEmpty() && seenNames.add(norm)) {
                        mergedObjects.put(obj)
                    }
                }
            }
            out.put("objects", mergedObjects)
            if (blocks != null && blocks.length() > 0) {
                out.put("blocks", blocks)
            }

            // Rebuild summary counts across merged objects
            val counts = LinkedHashMap<String, Int>()
            for (i in 0 until mergedObjects.length()) {
                val n = mergedObjects.optJSONObject(i)?.optString("name", "")?.trim().orEmpty()
                if (n.isNotEmpty()) counts[n] = (counts[n] ?: 0) + 1
            }
            val summary = org.json.JSONObject()
            counts.forEach { (k, v) -> summary.put(k, v) }
            out.put("summary", summary)

            // Merge OCR text lines (VLM first, then Mirage, deduplicated)
            val mergedText = org.json.JSONArray()
            val seenLines = HashSet<String>()
            listOf(vlm.optJSONArray("text"), mirage.optJSONArray("text")).forEach { arr ->
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val line = item.optString("line", "").trim()
                        if (line.isNotEmpty() && seenLines.add(line.lowercase())) {
                            mergedText.put(item)
                        }
                    }
                }
            }
            out.put("text", mergedText)

            // Merge spatial relations
            val mergedRel = org.json.JSONArray()
            val seenRel = HashSet<String>()
            listOf(vlm.optJSONArray("relations"), mirage.optJSONArray("relations")).forEach { arr ->
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val r = arr.optJSONObject(i) ?: continue
                        val key = "${r.optString("subject")}|${r.optString("relation")}|${r.optString("object")}".lowercase()
                        if (seenRel.add(key)) mergedRel.put(r)
                    }
                }
            }
            out.put("relations", mergedRel)

            // Preserve Mirage form/events if present
            if (mirage.has("form")) out.put("form", mirage.get("form"))
            if (mirage.has("events")) out.put("events", mirage.get("events"))

            // Combined metadata
            val mMeta = mirage.optJSONObject("meta")
            val vMeta = vlm.optJSONObject("meta")
            val mMs = mMeta?.optLong("inference_ms", 0L) ?: 0L
            val vMs = vMeta?.optLong("inference_ms", 0L) ?: 0L
            val meta = org.json.JSONObject().apply {
                put("model", "$vlmName + Mirage BBox")
                put("hybrid", true)
                put("vulkan_gpu", gpuEnabled)
                put("inference_ms", mMs + vMs)
                put("mirage_ms", mMs)
                put("vlm_ms", vMs)
                if (mMeta != null && mMeta.has("image_width")) {
                    put("image_width", mMeta.optInt("image_width"))
                    put("image_height", mMeta.optInt("image_height"))
                }
            }
            out.put("meta", meta)
            out.toString(2)
        } catch (_: Exception) {
            vlmJson
        }
    }
}
