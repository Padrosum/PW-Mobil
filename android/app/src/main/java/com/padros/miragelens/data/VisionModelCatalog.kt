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
    SMOLVLM2_256M(
        id = "smolvlm2_256m",
        displayName = "SmolVLM2-256M",
        subtitle = "HuggingFace GGUF Q8_0 · ~266 MB · Ultra Küçük",
        approxSizeMb = 266,
        ggufUrl = "https://huggingface.co/ggml-org/SmolVLM2-256M-Video-Instruct-GGUF/resolve/main/SmolVLM2-256M-Video-Instruct-Q8_0.gguf",
        ggufFileName = "SmolVLM2-256M-Video-Instruct-Q8_0.gguf",
        mmprojUrl = "https://huggingface.co/ggml-org/SmolVLM2-256M-Video-Instruct-GGUF/resolve/main/mmproj-SmolVLM2-256M-Video-Instruct-Q8_0.gguf",
        mmprojFileName = "mmproj-SmolVLM2-256M-Video-Instruct-Q8_0.gguf"
    ),
    SMOLVLM2_500M(
        id = "smolvlm2_500m",
        displayName = "SmolVLM2-500M",
        subtitle = "HuggingFace GGUF Q8_0 · ~520 MB · Kompakt VLM",
        approxSizeMb = 520,
        ggufUrl = "https://huggingface.co/ggml-org/SmolVLM2-500M-Video-Instruct-GGUF/resolve/main/SmolVLM2-500M-Video-Instruct-Q8_0.gguf",
        ggufFileName = "SmolVLM2-500M-Video-Instruct-Q8_0.gguf",
        mmprojUrl = "https://huggingface.co/ggml-org/SmolVLM2-500M-Video-Instruct-GGUF/resolve/main/mmproj-SmolVLM2-500M-Video-Instruct-Q8_0.gguf",
        mmprojFileName = "mmproj-SmolVLM2-500M-Video-Instruct-Q8_0.gguf"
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
                setRequestProperty("User-Agent", "PadrosWatcher/0.8.0")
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
