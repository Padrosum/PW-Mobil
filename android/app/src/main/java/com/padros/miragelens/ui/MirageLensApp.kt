package com.padros.miragelens.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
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
import com.padros.miragelens.data.ModelRepository
import com.padros.miragelens.model.MirageJsonParser
import com.padros.miragelens.model.MirageScanResult
import com.padros.miragelens.nativebridge.MirageBridge
import com.padros.miragelens.ui.theme.AccentCyan
import com.padros.miragelens.ui.theme.AccentEmerald
import com.padros.miragelens.ui.theme.AmoledBlack
import com.padros.miragelens.ui.theme.SurfaceElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun MirageLensApp(
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val repo = remember { ModelRepository(context) }

    var modelReady by remember { mutableStateOf(false) }
    var modelError by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var isLiveMode by remember { mutableStateOf(false) }
    var threadCount by remember { mutableIntStateOf(ModelRepository.S25_FAST_THREADS) }
    var confThreshold by remember { mutableFloatStateOf(0.25f) }

    var staticBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var scanResult by remember { mutableStateOf<MirageScanResult?>(null) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val liveBusy = remember { AtomicBoolean(false) }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    // Load bundled mirage.cact on startup
    LaunchedEffect(Unit) {
        val init = repo.ensureInitialized(threadCount)
        init.onSuccess {
            modelReady = true
            modelError = null
        }.onFailure { err ->
            modelError = err.message ?: "Model yüklenemedi"
        }
    }

    // Adjust threads automatically when toggling Live Mode vs Single Shot on S25
    LaunchedEffect(isLiveMode, threadCount, modelReady) {
        if (modelReady) {
            val targetThreads = if (isLiveMode) ModelRepository.S25_LIVE_THREADS else threadCount
            withContext(Dispatchers.IO) { MirageBridge.nativeSetThreads(targetThreads) }
        }
    }

    fun analyzeEncodedBytes(bytes: ByteArray, rotationDegrees: Int) {
        if (!modelReady || isProcessing) return
        scope.launch {
            isProcessing = true
            isLiveMode = false
            val bitmap = withContext(Dispatchers.Default) {
                decodeRotatedBitmap(bytes, rotationDegrees)
            }
            staticBitmap = bitmap

            val configJson = repo.buildConfigJson(confidenceThreshold = confThreshold)
            val rawJson = withContext(Dispatchers.IO) {
                MirageBridge.nativeDescribeImage(bytes, rotationDegrees, configJson)
            }
            scanResult = MirageJsonParser.parse(rawJson)
            isProcessing = false
        }
    }

    // Android Photo Picker (no extra storage permissions required)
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
                        meta = null,
                        error = err.message
                    )
                }
            }
        }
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
                Text(
                    text = "Padros' Watcher",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        modelError != null -> "Model hatası: $modelError"
                        modelReady -> "S25 · Mirage 2-bit hazır"
                        else -> "Mirage yükleniyor..."
                    },
                    color = if (modelError != null) Color(0xFFFB7185) else AccentEmerald,
                    fontSize = 11.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = isLiveMode,
                    onClick = {
                        if (modelReady) {
                            staticBitmap = null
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
                    label = { Text(if (isLiveMode) "Canlı" else "Canlı") }
                )

                FilterChip(
                    selected = threadCount == ModelRepository.S25_FAST_THREADS,
                    onClick = {
                        threadCount = if (threadCount == ModelRepository.S25_FAST_THREADS) {
                            ModelRepository.S25_LIVE_THREADS
                        } else {
                            ModelRepository.S25_FAST_THREADS
                        }
                    },
                    label = { Text("${threadCount}T") }
                )
            }
        }

        // Camera preview OR selected/captured photo + Bounding Box Overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.15f)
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
                    onLiveFrame = { imageProxy ->
                        if (!liveBusy.compareAndSet(false, true)) {
                            imageProxy.close()
                            return@CameraPreviewSurface
                        }
                        try {
                            val yuv = ImageHelpers.extractYuvFrame(imageProxy)
                            imageProxy.close()
                            val cfg = repo.buildConfigJson(
                                confidenceThreshold = confThreshold,
                                includeText = false,
                                includeRelations = false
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
                            scope.launch(Dispatchers.Main) {
                                scanResult = parsed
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

            // Bounding box overlay
            scanResult?.objects?.let { objs ->
                if (objs.isNotEmpty()) {
                    DetectionOverlay(objects = objs)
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

        // Action row: Gallery | Shutter | Reset to Camera
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 24.dp),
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
                    .size(48.dp)
                    .background(SurfaceElevated, CircleShape)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = "Galeriden Seç", tint = AccentCyan)
            }

            IconButton(
                enabled = modelReady && hasCameraPermission && !isProcessing,
                onClick = {
                    staticBitmap = null
                    isLiveMode = false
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
                                    meta = null,
                                    error = exception.message
                                )
                            }
                        }
                    )
                },
                modifier = Modifier
                    .size(66.dp)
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
                    scanResult = null
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(SurfaceElevated, CircleShape)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Kameraya Dön", tint = Color.White)
            }
        }

        // Bottom results & JSON inspector sheet
        ResultPanel(
            result = scanResult,
            isProcessing = isProcessing,
            modifier = Modifier.weight(0.85f)
        )
    }
}

@Composable
private fun CameraPreviewSurface(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    imageCapture: ImageCapture,
    liveEnabled: Boolean,
    analysisExecutor: java.util.concurrent.Executor,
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
            cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                *useCases.toTypedArray()
            )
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
