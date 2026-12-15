package com.padros.miragelens.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.padros.miragelens.camera.ImageHelpers
import com.padros.miragelens.data.DownloadProgress
import com.padros.miragelens.data.GgufModelManager
import com.padros.miragelens.data.ModelRepository
import com.padros.miragelens.data.NetworkHelpers
import com.padros.miragelens.data.ScanHistoryEntry
import com.padros.miragelens.data.ScanHistoryStore
import com.padros.miragelens.data.VisionBackend
import com.padros.miragelens.model.DetectedObjectUi
import com.padros.miragelens.model.MirageJsonParser
import com.padros.miragelens.model.MirageScanResult
import com.padros.miragelens.nativebridge.MirageBridge
import com.padros.miragelens.nativebridge.VisionPsyBridge
import com.padros.miragelens.ui.components.CleanActionButton
import com.padros.miragelens.ui.components.GlassIconButton
import com.padros.miragelens.ui.components.darkGlassStyle
import com.padros.miragelens.ui.theme.AlertRed
import com.padros.miragelens.ui.theme.InkMuted
import com.padros.miragelens.ui.theme.InkPrimary
import com.padros.miragelens.ui.theme.InkSecondary
import com.padros.miragelens.ui.theme.SignalOrange
import com.padros.miragelens.ui.theme.TelemetryGreen
import com.padros.miragelens.ui.theme.VoidBlack
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun MirageLensApp(
    hasCameraPermission: Boolean,
    incomingSharedUri: Uri?,
    onConsumeSharedUri: () -> Unit,
    onRequestCameraPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val repo = remember { ModelRepository(context) }
    val historyStore = remember { ScanHistoryStore(context) }
    val ggufManager = remember { GgufModelManager(context) }
    val settingsStore = remember { com.padros.miragelens.data.SettingsStore(context) }
    val hazeState = remember { HazeState() }

    var installedBackends by remember {
        mutableStateOf(VisionBackend.entries.filter { ggufManager.isInstalled(it) }.toSet())
    }
    var loadedGgufBackend by remember { mutableStateOf<VisionBackend?>(null) }
    var loadedGgufGpu by remember { mutableStateOf<Boolean?>(null) }
    var downloadProgress by remember { mutableStateOf<DownloadProgress?>(null) }

    var modelReady by remember { mutableStateOf(false) }
    var modelError by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var isLiveMode by remember { mutableStateOf(false) }

    var showSettings by remember { mutableStateOf(false) }
    var showResultSheet by remember { mutableStateOf(false) }
    var resultSheetTab by remember { mutableIntStateOf(0) }
    var settings by remember {
        mutableStateOf(
            settingsStore.load().let { loaded ->
                if (loaded.activeBackend.isBundled || ggufManager.isInstalled(loaded.activeBackend)) {
                    loaded
                } else {
                    loaded.copy(activeBackend = VisionBackend.MIRAGE)
                }
            }
        )
    }

    LaunchedEffect(settings) {
        settingsStore.save(settings)
    }

    var lanRunning by remember { mutableStateOf(false) }
    var lanIp by remember { mutableStateOf(NetworkHelpers.getLocalIpv4Address()) }
    var alertBanner by remember { mutableStateOf<String?>(null) }
    var batchProgressText by remember { mutableStateOf<String?>(null) }

    var torchEnabled by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }

    var staticBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lastImageBytes by remember { mutableStateOf<ByteArray?>(null) }
    var lastImageRotation by remember { mutableIntStateOf(0) }
    var selectedObjectIndex by remember { mutableStateOf<Int?>(null) }

    var scanResult by remember { mutableStateOf<MirageScanResult?>(null) }
    var history by remember { mutableStateOf<List<ScanHistoryEntry>>(emptyList()) }
    var pendingExportText by remember { mutableStateOf<String?>(null) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val liveBusy = remember { AtomicBoolean(false) }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
            MirageBridge.nativeStopLanServer()
            runCatching { VisionPsyBridge.nativeUnload() }
        }
    }

    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(950)
            focusPoint = null
        }
    }

    LaunchedEffect(Unit) {
        history = historyStore.loadAll()
        lanRunning = MirageBridge.nativeIsLanServerRunning()
        val init = repo.ensureInitialized(settings.threads)
        init.onSuccess {
            modelReady = true
            modelError = null
        }.onFailure { err ->
            modelError = err.message ?: "Model yüklenemedi"
        }
    }

    LaunchedEffect(isLiveMode, settings.threads, modelReady) {
        if (modelReady) {
            val targetThreads = if (isLiveMode) ModelRepository.S25_LIVE_THREADS else settings.threads
            withContext(Dispatchers.IO) {
                MirageBridge.nativeSetThreads(targetThreads)
                if (isLiveMode) MirageBridge.nativeResetTracker()
            }
        }
    }

    LaunchedEffect(boundCamera, torchEnabled) {
        boundCamera?.cameraControl?.enableTorch(torchEnabled)
    }

    LaunchedEffect(boundCamera, zoomRatio) {
        boundCamera?.cameraControl?.setZoomRatio(zoomRatio)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val content = pendingExportText
        pendingExportText = null
        if (uri != null && content != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Dosya kaydedildi", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure { err ->
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Kayıt hatası: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    fun analyzeEncodedBytes(bytes: ByteArray, rotationDegrees: Int) {
        if (!modelReady || isProcessing) return
        scope.launch {
            isProcessing = true
            isLiveMode = false
            selectedObjectIndex = null
            lastImageBytes = bytes
            lastImageRotation = rotationDegrees

            val bitmap = withContext(Dispatchers.Default) {
                decodeRotatedBitmap(bytes, rotationDegrees)
            }
            staticBitmap = bitmap

            val configJson = repo.buildConfigJson(
                confidenceThreshold = settings.confidenceThreshold,
                includeText = settings.includeText,
                includeRelations = settings.includeRelations,
                language = settings.language.ifBlank { null },
                keywords = settings.keywords.ifBlank { null },
                formSchemaJson = settings.activeFormSchema(),
                enhance = settings.enhance,
                deepScan = settings.deepScan,
                autoRefine = settings.autoRefine
            )
            val rawJson = withContext(Dispatchers.IO) {
                if (settings.activeBackend == VisionBackend.MIRAGE) {
                    MirageBridge.nativeDescribeImage(bytes, rotationDegrees, configJson)
                } else {
                    val backend = settings.activeBackend
                    val mFile = ggufManager.modelFile(backend)
                    val pFile = ggufManager.mmprojFile(backend)
                    if (mFile == null || pFile == null || !ggufManager.isInstalled(backend)) {
                        """{"error":"${backend.displayName} henüz indirilmedi. Ayarlar'dan indirin."}"""
                    } else {
                        if (loadedGgufBackend != backend ||
                            loadedGgufGpu != settings.useVulkanGpu ||
                            !VisionPsyBridge.nativeIsLoaded()
                        ) {
                            val initRes = VisionPsyBridge.nativeInit(
                                mFile.absolutePath,
                                pFile.absolutePath,
                                backend.displayName,
                                settings.threads,
                                settings.useVulkanGpu
                            )
                            if (initRes.contains("\"error\"")) {
                                return@withContext initRes
                            }
                            loadedGgufBackend = backend
                            loadedGgufGpu = settings.useVulkanGpu
                        }
                        val extraPrompt = buildString {
                            append("Identify all visible objects, read any visible text, and describe the scene in JSON.")
                            if (settings.keywords.isNotBlank()) {
                                append(" Pay special attention to: ${settings.keywords}.")
                            }
                            if (settings.language == "tr") {
                                append(" Write the scene description in Turkish.")
                            }
                        }
                        val vlmBytes = bitmap?.let { encodeScaledJpeg(it, maxEdge = 512, quality = 88) } ?: bytes
                        val vlmJson = try {
                            VisionPsyBridge.nativeDescribeImage(vlmBytes, extraPrompt, 384)
                        } catch (t: Throwable) {
                            """{"error":"VLM çalıştırma hatası: ${t.message ?: t.javaClass.simpleName}"}"""
                        }
                        if (settings.hybridBbox && !vlmJson.contains("\"error\"")) {
                            val mirageJson = MirageBridge.nativeDescribeImage(bytes, rotationDegrees, configJson)
                            val blocksArr = if (settings.blockCaptionMode && bitmap != null) {
                                buildBlockDescriptions(
                                    bitmap = bitmap,
                                    mirageJson = mirageJson,
                                    language = settings.language,
                                    maxBlocks = 4
                                )
                            } else null
                            com.padros.miragelens.data.HybridJsonMerger.merge(
                                mirageJson = mirageJson,
                                vlmJson = vlmJson,
                                vlmName = backend.displayName,
                                gpuEnabled = settings.useVulkanGpu,
                                blocks = blocksArr
                            )
                        } else {
                            vlmJson
                        }
                    }
                }
            }
            val parsed = MirageJsonParser.parse(rawJson)
            scanResult = parsed
            if (parsed.error == null) {
                history = historyStore.append(parsed)
            }
            isProcessing = false
            resultSheetTab = 0
            showResultSheet = true
        }
    }

    fun runDetailCrop(obj: DetectedObjectUi) {
        val bytes = lastImageBytes ?: return
        val bbox = obj.bbox ?: return
        if (!modelReady || isProcessing) return
        scope.launch {
            isProcessing = true
            val configJson = repo.buildConfigJson(
                confidenceThreshold = (settings.confidenceThreshold * 0.8f).coerceAtLeast(0.10f),
                includeText = true,
                includeRelations = settings.includeRelations,
                language = settings.language.ifBlank { null },
                keywords = settings.keywords.ifBlank { null },
                formSchemaJson = settings.activeFormSchema()
            )
            val rawJson = withContext(Dispatchers.IO) {
                MirageBridge.nativeDescribeCrop(
                    bytes,
                    lastImageRotation,
                    bbox[0],
                    bbox[1],
                    bbox[2],
                    bbox[3],
                    configJson
                )
            }
            val parsed = MirageJsonParser.parse(rawJson)
            scanResult = parsed
            selectedObjectIndex = null
            if (parsed.error == null) {
                history = historyStore.append(parsed)
            }
            isProcessing = false
            resultSheetTab = 0
            showResultSheet = true
        }
    }

    LaunchedEffect(incomingSharedUri, modelReady) {
        if (incomingSharedUri != null && modelReady) {
            val uri = incomingSharedUri
            onConsumeSharedUri()
            runCatching {
                withContext(Dispatchers.IO) {
                    ImageHelpers.readImageBytesAndRotation(context, uri)
                }
            }.onSuccess { (bytes, rotation) ->
                analyzeEncodedBytes(bytes, rotation)
            }.onFailure { err ->
                Toast.makeText(context, "Paylaşılan fotoğraf açılamadı: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        ImageHelpers.readImageBytesAndRotation(context, uri)
                    }
                }.onSuccess { (bytes, rotation) ->
                    analyzeEncodedBytes(bytes, rotation)
                }.onFailure { err ->
                    Toast.makeText(context, "Fotoğraf okunamadı: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val batchPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(50)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty() && modelReady && !isProcessing) {
            scope.launch {
                isProcessing = true
                isLiveMode = false
                val lines = mutableListOf<String>()
                val configJson = repo.buildConfigJson(
                    confidenceThreshold = settings.confidenceThreshold,
                    includeText = settings.includeText,
                    includeRelations = settings.includeRelations,
                    language = settings.language.ifBlank { null },
                    keywords = settings.keywords.ifBlank { null },
                    formSchemaJson = settings.activeFormSchema()
                )
                uris.forEachIndexed { idx, uri ->
                    batchProgressText = "Toplu tarama ${idx + 1}/${uris.size}..."
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val (bytes, rot) = ImageHelpers.readImageBytesAndRotation(context, uri)
                            val raw = MirageBridge.nativeDescribeImage(bytes, rot, configJson)
                            val compact = JSONObject(raw).apply {
                                put("batch_index", idx)
                                put("source_uri", uri.toString())
                            }.toString()
                            compact to raw
                        }
                    }.onSuccess { (jsonlLine, raw) ->
                        lines.add(jsonlLine)
                        scanResult = MirageJsonParser.parse(raw)
                    }
                }
                batchProgressText = null
                isProcessing = false
                if (lines.isNotEmpty()) {
                    pendingExportText = lines.joinToString("\n") + "\n"
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                    Toast.makeText(context, "${lines.size} fotoğraf tarandı", Toast.LENGTH_SHORT).show()
                    exportLauncher.launch("padros-watcher-batch-$stamp.jsonl")
                }
            }
        }
    }

    // Full-screen edge-to-edge camera & Haze HUD container
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
    ) {
        // Layer 1: Full-screen camera preview or analyzed photo (Haze blur source)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState),
            contentAlignment = Alignment.Center
        ) {
            val shownBitmap = staticBitmap
            if (shownBitmap != null) {
                Image(
                    bitmap = shownBitmap.asImageBitmap(),
                    contentDescription = "Analiz edilen fotoğraf",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (hasCameraPermission) {
                CameraPreviewSurface(
                    lifecycleOwner = lifecycleOwner,
                    imageCapture = imageCapture,
                    liveEnabled = isLiveMode && modelReady,
                    analysisExecutor = analysisExecutor,
                    onPreviewReady = { previewViewRef = it },
                    onCameraBound = { boundCamera = it },
                    onLiveFrame = { imageProxy ->
                        if (!liveBusy.compareAndSet(false, true)) {
                            imageProxy.close()
                            return@CameraPreviewSurface
                        }
                        try {
                            val yuv = ImageHelpers.extractYuvFrame(imageProxy)
                            imageProxy.close()
                            val cfg = repo.buildConfigJson(
                                confidenceThreshold = settings.confidenceThreshold,
                                includeText = false,
                                includeRelations = false,
                                language = settings.language.ifBlank { null },
                                keywords = settings.keywords.ifBlank { null }
                            )
                            val rawJson = MirageBridge.nativeDescribeYuv(
                                yuv.y,
                                yuv.u,
                                yuv.v,
                                yuv.width,
                                yuv.height,
                                yuv.yRowStride,
                                yuv.uvRowStride,
                                yuv.uvPixelStride,
                                yuv.rotationDegrees,
                                cfg
                            )
                            val parsed = MirageJsonParser.parse(rawJson)

                            val targets = settings.watchTargets
                                .split(",")
                                .map { it.trim().lowercase() }
                                .filter { it.isNotEmpty() }
                            val hit = if (targets.isNotEmpty()) {
                                parsed.events.firstOrNull { ev ->
                                    ev.kind == "entered" && targets.any { t -> ev.name.lowercase().contains(t) }
                                }
                            } else null

                            scope.launch(Dispatchers.Main) {
                                scanResult = parsed
                                if (hit != null) {
                                    alertBanner = "Hedef görüldü: ${hit.name} (#${hit.trackId})"
                                    vibrateShort(context)
                                }
                            }
                        } catch (_: Exception) {
                            imageProxy.close()
                        } finally {
                            liveBusy.set(false)
                        }
                    }
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Kamera izni gerekli", color = InkPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    CleanActionButton(label = "Kamera İzni Ver", accent = true, onClick = onRequestCameraPermission)
                }
            }
        }

        // Layer 2: Interactive bounding boxes + subtle optical corner brackets + tap-to-focus
        DetectionOverlay(
            objects = scanResult?.objects ?: emptyList(),
            selectedIndex = selectedObjectIndex,
            focusPoint = focusPoint,
            showViewfinderTicks = staticBitmap == null && hasCameraPermission,
            onSelectObject = { idx ->
                selectedObjectIndex = idx
                if (idx != null) {
                    resultSheetTab = 0
                    showResultSheet = true
                }
            },
            onTapEmpty = { offset, _, _ ->
                if (staticBitmap == null && hasCameraPermission) {
                    val pv = previewViewRef
                    val cam = boundCamera
                    if (pv != null && cam != null) {
                        val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                        val action = FocusMeteringAction.Builder(
                            point,
                            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                        )
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        cam.cameraControl.startFocusAndMetering(action)
                        focusPoint = offset
                    }
                }
            }
        )

        // Layer 3: Top Floating Frosted-Glass HUD (plenty of breathing room on 360dp screens)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Compact status pill
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .hazeEffect(state = hazeState, style = darkGlassStyle(0.62f))
                        .border(1.dp, InkPrimary.copy(alpha = 0.14f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                when {
                                    modelError != null -> AlertRed
                                    isLiveMode -> SignalOrange
                                    modelReady -> TelemetryGreen
                                    else -> InkMuted
                                },
                                CircleShape
                            )
                    )
                    Text(
                        text = when {
                            modelError != null -> "Hata"
                            !modelReady -> "Yükleniyor..."
                            lanRunning -> "Watcher · LAN"
                            isLiveMode -> "Canlı · 4T"
                            settings.activeBackend == VisionBackend.LFM25_VL_450M -> "LFM2.5 450M"
                            settings.activeBackend == VisionBackend.VISIONPSY2_490M -> "Psy2 490M"
                            settings.activeBackend == VisionBackend.VISIONPSY2_850M -> "Psy2 850M"
                            settings.activeBackend == VisionBackend.MINICPM_OCR_1_0 -> "MiniCPM OCR"
                            else -> "Watcher · ${settings.threads}T"
                        },
                        color = InkPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 3 crisp circular icon controls
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (staticBitmap == null && hasCameraPermission) {
                        GlassIconButton(
                            icon = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = "Fener",
                            hazeState = hazeState,
                            active = torchEnabled,
                            onClick = { torchEnabled = !torchEnabled }
                        )
                    }
                    GlassIconButton(
                        icon = Icons.Default.Sensors,
                        contentDescription = "Canlı Tarama",
                        hazeState = hazeState,
                        active = isLiveMode,
                        enabled = modelReady,
                        onClick = {
                            staticBitmap = null
                            selectedObjectIndex = null
                            alertBanner = null
                            isLiveMode = !isLiveMode
                        }
                    )
                    GlassIconButton(
                        icon = Icons.Default.Tune,
                        contentDescription = "Ayarlar",
                        hazeState = hazeState,
                        onClick = {
                            lanIp = NetworkHelpers.getLocalIpv4Address()
                            showSettings = true
                        }
                    )
                }
            }

            // Optional alert or batch progress pill
            val topNotice = batchProgressText ?: alertBanner ?: modelError
            if (topNotice != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (modelError != null) AlertRed else SignalOrange)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = topNotice,
                        color = VoidBlack,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Layer 4: Bottom Camera Control Deck (Frosted Glass over Full-Screen Viewfinder)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Floating summary pill when a scan result exists
            scanResult?.takeIf { it.error == null }?.let { res ->
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .hazeEffect(state = hazeState, style = darkGlassStyle(0.72f))
                        .border(1.dp, InkPrimary.copy(alpha = 0.18f), CircleShape)
                        .clickable {
                            resultSheetTab = 0
                            showResultSheet = true
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${res.objects.size} eşya",
                        color = InkPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    res.meta?.let { m ->
                        Text(
                            text = "${m.inferenceMs} ms",
                            color = TelemetryGreen,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = "JSON Gör ↑",
                        color = SignalOrange,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Optical 1x / 2x / 3x zoom pill (only when live camera is active)
            if (staticBitmap == null && hasCameraPermission) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .hazeEffect(state = hazeState, style = darkGlassStyle(0.58f))
                        .border(1.dp, InkPrimary.copy(alpha = 0.14f), CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(1f to "1×", 2f to "2×", 3f to "3×").forEach { (z, label) ->
                        val active = zoomRatio == z
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) InkPrimary else Color.Transparent)
                                .clickable { zoomRatio = z }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) VoidBlack else InkSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Balanced 5-slot camera deck
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GlassIconButton(
                    icon = Icons.Default.PhotoLibrary,
                    contentDescription = "Galeri",
                    hazeState = hazeState,
                    size = 46.dp,
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )

                GlassIconButton(
                    icon = Icons.Default.Collections,
                    contentDescription = "Toplu Tarama",
                    hazeState = hazeState,
                    size = 44.dp,
                    enabled = modelReady && !isProcessing,
                    onClick = {
                        batchPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )

                // Tactile flagship camera shutter
                val shutterEnabled = modelReady && hasCameraPermission && !isProcessing
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .border(3.dp, if (shutterEnabled) InkPrimary else InkMuted, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(if (shutterEnabled) InkPrimary else InkMuted.copy(alpha = 0.35f))
                        .clickable(enabled = shutterEnabled) {
                            vibrateShort(context, 25L)
                            staticBitmap = null
                            isLiveMode = false
                            selectedObjectIndex = null
                            imageCapture.takePicture(
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        val rot = image.imageInfo.rotationDegrees
                                        val buf = image.planes[0].buffer
                                        val bytes = ByteArray(buf.remaining())
                                        buf.get(bytes)
                                        image.close()
                                        analyzeEncodedBytes(bytes, rot)
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        Toast.makeText(context, "Çekim hatası: ${exception.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            color = VoidBlack,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                GlassIconButton(
                    icon = Icons.Default.History,
                    contentDescription = "Geçmiş",
                    hazeState = hazeState,
                    size = 44.dp,
                    badgeCount = history.size,
                    onClick = {
                        resultSheetTab = 2
                        showResultSheet = true
                    }
                )

                if (staticBitmap != null) {
                    GlassIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Kameraya Dön",
                        hazeState = hazeState,
                        size = 46.dp,
                        onClick = {
                            staticBitmap = null
                            lastImageBytes = null
                            selectedObjectIndex = null
                            alertBanner = null
                            scanResult = null
                        }
                    )
                } else {
                    GlassIconButton(
                        icon = Icons.Default.DataObject,
                        contentDescription = "JSON Çıktısı",
                        hazeState = hazeState,
                        size = 46.dp,
                        enabled = scanResult != null,
                        active = scanResult != null,
                        onClick = {
                            resultSheetTab = 1
                            showResultSheet = true
                        }
                    )
                }
            }
        }
    }

    // Conditionally composed sheets (never swallow touches when closed)
    if (showResultSheet) {
        val selectedObj = selectedObjectIndex?.let { idx ->
            scanResult?.objects?.getOrNull(idx)
        }
        ResultSheet(
            initialTab = resultSheetTab,
            result = scanResult,
            selectedObject = selectedObj,
            canDetailCrop = lastImageBytes != null && !isLiveMode,
            history = history,
            onDetailCrop = { obj -> runDetailCrop(obj) },
            onExportJson = { json ->
                pendingExportText = json
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                exportLauncher.launch("padros-watcher-$stamp.json")
            },
            onSelectHistory = { entry ->
                staticBitmap = null
                lastImageBytes = null
                selectedObjectIndex = null
                isLiveMode = false
                scanResult = MirageJsonParser.parse(entry.rawJson)
            },
            onDeleteHistory = { id ->
                scope.launch { history = historyStore.delete(id) }
            },
            onClearHistory = {
                scope.launch { history = historyStore.clear() }
            },
            onDismiss = { showResultSheet = false }
        )
    }

    if (showSettings) {
        SettingsSheet(
            settings = settings,
            installedBackends = installedBackends,
            downloadProgress = downloadProgress,
            onSelectBackend = { backend ->
                if (backend == VisionBackend.MIRAGE || ggufManager.isInstalled(backend)) {
                    settings = settings.copy(activeBackend = backend)
                    Toast.makeText(context, "${backend.displayName} seçildi", Toast.LENGTH_SHORT).show()
                }
            },
            onDownloadBackend = { backend ->
                if (downloadProgress == null) {
                    scope.launch {
                        downloadProgress = DownloadProgress(backend, 0, 0, backend.approxSizeMb)
                        val res = ggufManager.download(backend) { prog ->
                            scope.launch(Dispatchers.Main) { downloadProgress = prog }
                        }
                        downloadProgress = null
                        res.onSuccess {
                            installedBackends = VisionBackend.entries.filter { ggufManager.isInstalled(it) }.toSet()
                            settings = settings.copy(activeBackend = backend)
                            Toast.makeText(context, "${backend.displayName} indirildi ve aktif edildi", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            Toast.makeText(context, "İndirme hatası: ${err.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            },
            onDeleteBackend = { backend ->
                scope.launch(Dispatchers.IO) {
                    if (loadedGgufBackend == backend) {
                        runCatching { VisionPsyBridge.nativeUnload() }
                        loadedGgufBackend = null
                    }
                    ggufManager.delete(backend)
                    val refreshed = VisionBackend.entries.filter { ggufManager.isInstalled(it) }.toSet()
                    withContext(Dispatchers.Main) {
                        installedBackends = refreshed
                        if (settings.activeBackend == backend) {
                            settings = settings.copy(activeBackend = VisionBackend.MIRAGE)
                        }
                        Toast.makeText(context, "${backend.displayName} silindi", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            lanIpAddress = lanIp,
            lanRunning = lanRunning,
            onToggleLan = { enable ->
                scope.launch(Dispatchers.IO) {
                    if (enable) {
                        val port = MirageBridge.nativeStartLanServer(settings.lanPort)
                        val ip = NetworkHelpers.getLocalIpv4Address()
                        withContext(Dispatchers.Main) {
                            lanIp = ip
                            lanRunning = port > 0
                            settings = settings.copy(lanServerEnabled = lanRunning)
                            if (!lanRunning) {
                                Toast.makeText(context, "LAN sunucusu başlatılamadı", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else {
                        MirageBridge.nativeStopLanServer()
                        withContext(Dispatchers.Main) {
                            lanRunning = false
                            settings = settings.copy(lanServerEnabled = false)
                        }
                    }
                }
            },
            onUpdate = { settings = it },
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
private fun CameraPreviewSurface(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    imageCapture: ImageCapture,
    liveEnabled: Boolean,
    analysisExecutor: java.util.concurrent.Executor,
    onPreviewReady: (PreviewView) -> Unit,
    onCameraBound: (Camera) -> Unit,
    onLiveFrame: (ImageProxy) -> Unit
) {
    val context = LocalContext.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }.also { onPreviewReady(it) }
    }

    LaunchedEffect(liveEnabled) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val cameraProvider = providerFuture.get()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }

            val useCases = mutableListOf(preview, imageCapture)
            if (liveEnabled) {
                val resSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                analysis.setAnalyzer(analysisExecutor, onLiveFrame)
                useCases.add(analysis)
            }

            cameraProvider.unbindAll()
            val camera = cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                *useCases.toTypedArray()
            )
            onCameraBound(camera)
        }, ContextCompat.getMainExecutor(context))
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize()
    )
}

private fun buildBlockDescriptions(
    bitmap: Bitmap,
    mirageJson: String,
    language: String,
    maxBlocks: Int = 4
): org.json.JSONArray? {
    return try {
        val mirage = org.json.JSONObject(mirageJson)
        val objs = mirage.optJSONArray("objects") ?: return null
        if (objs.length() == 0) return null

        val candidates = mutableListOf<Triple<String, Float, FloatArray>>()
        for (i in 0 until objs.length()) {
            val o = objs.optJSONObject(i) ?: continue
            val b = o.optJSONArray("bbox") ?: continue
            if (b.length() != 4) continue
            val bbox = floatArrayOf(
                b.optDouble(0).toFloat(),
                b.optDouble(1).toFloat(),
                b.optDouble(2).toFloat(),
                b.optDouble(3).toFloat()
            )
            // Skip tiny degenerate boxes
            if ((bbox[2] - bbox[0]) < 45f || (bbox[3] - bbox[1]) < 45f) continue
            candidates.add(Triple(o.optString("name", "blok"), o.optDouble("score", 0.0).toFloat(), bbox))
        }
        val selected = candidates.sortedByDescending { it.second }.take(maxBlocks)
        if (selected.isEmpty()) return null

        val out = org.json.JSONArray()
        selected.forEachIndexed { idx, (label, score, bbox) ->
            val cropBytes = cropBlockJpeg(bitmap, bbox, maxEdge = 384, quality = 86) ?: return@forEachIndexed
            val prompt = buildString {
                append("Describe only this cropped region ('$label') concisely in 1-2 sentences and read any visible text on it in JSON.")
                if (language == "tr") {
                    append(" Write the description in Turkish.")
                }
            }
            val raw = runCatching {
                VisionPsyBridge.nativeDescribeImage(cropBytes, prompt, 128)
            }.getOrNull() ?: return@forEachIndexed

            val parsed = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return@forEachIndexed
            if (parsed.has("error")) return@forEachIndexed

            val desc = parsed.optString("scene", "").trim()
            val textLines = org.json.JSONArray()
            val tArr = parsed.optJSONArray("text")
            if (tArr != null) {
                for (j in 0 until tArr.length()) {
                    val line = tArr.optJSONObject(j)?.optString("line", "")?.trim().orEmpty()
                    if (line.isNotEmpty()) textLines.put(line)
                }
            }

            val blockObj = org.json.JSONObject().apply {
                put("id", idx + 1)
                put("label", label)
                put("score", score.toDouble())
                put("bbox", org.json.JSONArray().apply {
                    bbox.forEach { put(it.toDouble()) }
                })
                put("description", desc)
                put("text", textLines)
            }
            out.put(blockObj)
        }
        if (out.length() > 0) out else null
    } catch (_: Exception) {
        null
    }
}

private fun cropBlockJpeg(
    bitmap: Bitmap,
    bbox: FloatArray,
    maxEdge: Int = 384,
    quality: Int = 86
): ByteArray? {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 16 || h < 16) return null
    val ymin = (bbox[0] / 1000f).coerceIn(0f, 1f)
    val xmin = (bbox[1] / 1000f).coerceIn(0f, 1f)
    val ymax = (bbox[2] / 1000f).coerceIn(0f, 1f)
    val xmax = (bbox[3] / 1000f).coerceIn(0f, 1f)
    val padY = (ymax - ymin) * 0.12f
    val padX = (xmax - xmin) * 0.12f
    val left = ((xmin - padX).coerceIn(0f, 1f) * w).toInt().coerceIn(0, w - 1)
    val top = ((ymin - padY).coerceIn(0f, 1f) * h).toInt().coerceIn(0, h - 1)
    val right = ((xmax + padX).coerceIn(0f, 1f) * w).toInt().coerceIn(left + 1, w)
    val bottom = ((ymax + padY).coerceIn(0f, 1f) * h).toInt().coerceIn(top + 1, h)
    val cw = right - left
    val ch = bottom - top
    if (cw < 16 || ch < 16) return null
    val cropped = Bitmap.createBitmap(bitmap, left, top, cw, ch)
    val bytes = encodeScaledJpeg(cropped, maxEdge = maxEdge, quality = quality)
    cropped.recycle()
    return bytes
}

private fun encodeScaledJpeg(bitmap: Bitmap, maxEdge: Int = 768, quality: Int = 88): ByteArray {
    val w = bitmap.width
    val h = bitmap.height
    val longest = maxOf(w, h)
    val scaled = if (longest > maxEdge) {
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val nw = (w * ratio).toInt().coerceAtLeast(32)
        val nh = (h * ratio).toInt().coerceAtLeast(32)
        Bitmap.createScaledBitmap(bitmap, nw, nh, true)
    } else {
        bitmap
    }
    val baos = java.io.ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
    if (scaled !== bitmap) {
        scaled.recycle()
    }
    return baos.toByteArray()
}

private fun decodeRotatedBitmap(bytes: ByteArray, rotationDegrees: Int): Bitmap? {
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    if (rotationDegrees % 360 == 0) return raw
    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
}

private fun vibrateShort(context: Context, durationMs: Long = 80L) {
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
