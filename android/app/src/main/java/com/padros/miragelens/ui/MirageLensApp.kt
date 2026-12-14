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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.padros.miragelens.camera.ImageHelpers
import com.padros.miragelens.data.FormPreset
import com.padros.miragelens.data.ModelRepository
import com.padros.miragelens.data.NetworkHelpers
import com.padros.miragelens.data.ScanHistoryEntry
import com.padros.miragelens.data.ScanHistoryStore
import com.padros.miragelens.model.DetectedObjectUi
import com.padros.miragelens.model.MirageJsonParser
import com.padros.miragelens.model.MirageScanResult
import com.padros.miragelens.nativebridge.MirageBridge
import com.padros.miragelens.ui.theme.AccentAmber
import com.padros.miragelens.ui.theme.AccentCyan
import com.padros.miragelens.ui.theme.AccentEmerald
import com.padros.miragelens.ui.theme.AmoledBlack
import com.padros.miragelens.ui.theme.SurfaceElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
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

    var modelReady by remember { mutableStateOf(false) }
    var modelError by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var isLiveMode by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(WatcherSettings()) }

    var lanRunning by remember { mutableStateOf(false) }
    var lanIp by remember { mutableStateOf(NetworkHelpers.getLocalIpv4Address()) }
    var alertBanner by remember { mutableStateOf<String?>(null) }
    var batchProgressText by remember { mutableStateOf<String?>(null) }

    var torchEnabled by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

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

    // Export .json or .jsonl file via Storage Access Framework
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
                formSchemaJson = settings.activeFormSchema()
            )
            val rawJson = withContext(Dispatchers.IO) {
                MirageBridge.nativeDescribeImage(bytes, rotationDegrees, configJson)
            }
            val parsed = MirageJsonParser.parse(rawJson)
            scanResult = parsed
            if (parsed.error == null) {
                history = historyStore.append(parsed)
            }
            isProcessing = false
        }
    }

    // 2-Pass Detail Crop re-scan of a tapped bounding box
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
        }
    }

    // Handle incoming Share -> Padros' Watcher intent once model is ready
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
                    scanResult = MirageScanResult(
                        rawJson = """{"error": "${err.message}"}""",
                        scene = "",
                        objects = emptyList(),
                        text = emptyList(),
                        relations = emptyList(),
                        events = emptyList(),
                        formJson = null,
                        meta = null,
                        error = err.message
                    )
                }
            }
        }
    }

    // Batch Scan (Pick multiple photos -> sequential Rust inference -> export .jsonl)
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
                    batchProgressText = "Toplu tarama: ${idx + 1}/${uris.size}..."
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
                    Toast.makeText(context, "${lines.size} fotoğraf tarandı — .jsonl kaydediliyor", Toast.LENGTH_SHORT).show()
                    exportLauncher.launch("padros-watcher-batch-$stamp.jsonl")
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            settings = settings,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .statusBarsPadding()
    ) {
        // Top status & S25 controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Padros' Watcher",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (lanRunning) {
                        Text(
                            text = "LAN:${settings.lanPort}",
                            color = AmoledBlack,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(AccentEmerald, RoundedCornerShape(6.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                val presetSuffix = if (settings.formPreset != FormPreset.NONE) " · ${settings.formPreset.label}" else ""
                Text(
                    text = when {
                        modelError != null -> "Model hatası: $modelError"
                        modelReady -> "S25 · Mirage 2-bit · ${if (isLiveMode) 4 else settings.threads}T$presetSuffix"
                        else -> "Mirage yükleniyor..."
                    },
                    color = if (modelError != null) Color(0xFFFB7185) else AccentEmerald,
                    fontSize = 11.sp
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isLiveMode,
                    onClick = {
                        if (modelReady) {
                            staticBitmap = null
                            selectedObjectIndex = null
                            alertBanner = null
                            isLiveMode = !isLiveMode
                        }
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Sensors,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Canlı", fontSize = 12.sp) }
                )

                IconButton(
                    onClick = {
                        lanIp = NetworkHelpers.getLocalIpv4Address()
                        showSettings = true
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .background(SurfaceElevated, CircleShape)
                ) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = "Ayarlar",
                        tint = AccentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Camera preview OR selected/captured photo + Interactive Bounding Box Overlay + S25 Zoom/Torch HUD
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.12f)
                .padding(horizontal = 10.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(SurfaceElevated),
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

                            // Watcher target alert check on "entered" events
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
                                    alertBanner = "ALARM: ${hit.name} (#${hit.trackId}) görüldü!"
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
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Kamera izni gerekli", color = Color.White, fontSize = 15.sp)
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(onClick = onRequestCameraPermission) {
                        Text("Kamera İzni Ver")
                    }
                }
            }

            // Interactive bounding box overlay
            scanResult?.objects?.let { objs ->
                if (objs.isNotEmpty()) {
                    DetectionOverlay(
                        objects = objs,
                        selectedIndex = selectedObjectIndex,
                        onSelectObject = { idx -> selectedObjectIndex = idx }
                    )
                }
            }

            // Live Watcher target alert banner
            alertBanner?.let { msg ->
                Text(
                    text = msg,
                    color = AmoledBlack,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .background(AccentAmber, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            // Camera HUD overlays: S25 1x/2x/3x optical zoom + Torch button
            if (shownBitmap == null && hasCameraPermission) {
                IconButton(
                    onClick = { torchEnabled = !torchEnabled },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(38.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = "Fener",
                        tint = if (torchEnabled) AccentAmber else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(1f to "1x", 2f to "2x", 3f to "3x").forEach { (z, label) ->
                        FilterChip(
                            selected = zoomRatio == z,
                            onClick = { zoomRatio = z },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
            }

            if (isProcessing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = AccentEmerald)
                }
            }
        }

        // Action row: Gallery | Batch | Shutter | Reset
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            IconButton(
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .size(46.dp)
                    .background(SurfaceElevated, CircleShape)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = "Galeriden Seç", tint = AccentCyan)
            }

            IconButton(
                enabled = modelReady && !isProcessing,
                onClick = {
                    batchPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .size(46.dp)
                    .background(SurfaceElevated, CircleShape)
            ) {
                Icon(Icons.Default.Collections, contentDescription = "Toplu Tarama (Batch)", tint = AccentAmber)
            }

            IconButton(
                enabled = modelReady && hasCameraPermission && !isProcessing,
                onClick = {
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
                                scanResult = MirageScanResult(
                                    rawJson = """{"error": "${exception.message}"}""",
                                    scene = "",
                                    objects = emptyList(),
                                    text = emptyList(),
                                    relations = emptyList(),
                                    events = emptyList(),
                                    formJson = null,
                                    meta = null,
                                    error = exception.message
                                )
                            }
                        }
                    )
                },
                modifier = Modifier
                    .size(62.dp)
                    .border(3.dp, AccentEmerald, CircleShape)
                    .padding(5.dp)
                    .background(Color.White, CircleShape)
            ) {
                Icon(
                    Icons.Default.CameraAlt,
                    contentDescription = "Fotoğraf Çek ve Analiz Et",
                    tint = AmoledBlack
                )
            }

            IconButton(
                onClick = {
                    staticBitmap = null
                    lastImageBytes = null
                    selectedObjectIndex = null
                    alertBanner = null
                    scanResult = null
                },
                modifier = Modifier
                    .size(46.dp)
                    .background(SurfaceElevated, CircleShape)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Kameraya Dön", tint = Color.White)
            }
        }

        val selectedObj = selectedObjectIndex?.let { idx ->
            scanResult?.objects?.getOrNull(idx)
        }

        // Bottom results, JSON inspector & scan history sheet
        ResultPanel(
            result = scanResult,
            selectedObject = selectedObj,
            canDetailCrop = lastImageBytes != null && !isLiveMode,
            history = history,
            isProcessing = isProcessing,
            batchProgressText = batchProgressText,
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
            modifier = Modifier.weight(0.92f)
        )
    }
}

@Composable
private fun CameraPreviewSurface(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    imageCapture: ImageCapture,
    liveEnabled: Boolean,
    analysisExecutor: java.util.concurrent.Executor,
    onCameraBound: (Camera) -> Unit,
    onLiveFrame: (ImageProxy) -> Unit
) {
    val context = LocalContext.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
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

private fun decodeRotatedBitmap(bytes: ByteArray, rotationDegrees: Int): Bitmap? {
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    if (rotationDegrees % 360 == 0) return raw
    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
}

private fun vibrateShort(context: Context) {
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator.vibrate(VibrationEffect.createOneShot(90L, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
