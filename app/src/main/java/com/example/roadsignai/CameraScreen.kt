package com.example.roadsignai

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import androidx.compose.material3.SwitchDefaults
import java.util.concurrent.Executors

@Composable
fun CameraScreen(navController: NavController, isRussian: Boolean) {
    val strings = if (isRussian) StringsRu else StringsEn
    val context = LocalContext.current
    val lifecycleOwner = context as LifecycleOwner
    val mainExecutor = ContextCompat.getMainExecutor(context)
    val scope = rememberCoroutineScope()
    val db = remember { AppDatabase.getDatabase(context) }

    val speaker = remember { SignSpeaker(context) }
    val detector = remember { TrafficSignDetector(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    // Сохраняем провайдер камеры, чтобы в onDispose не дергать .get() на main-потоке
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    // Используем mutableIntStateOf для целых чисел (убирает предупреждения)
    var detections by remember { mutableStateOf<List<Detection>>(emptyList()) }
    var frameW by remember { mutableIntStateOf(1) }
    var frameH by remember { mutableIntStateOf(1) }
    var fps by remember { mutableIntStateOf(0) }
    var voiceOn by remember { mutableStateOf(true) }

    LaunchedEffect(isRussian) {
        speaker.setLanguage(isRussian)
    }

    val announcer = remember(isRussian) {
        SignAnnouncer(
            speaker = speaker,
            displayName = { d ->
                val dictionary = if (isRussian) detector.labelsRu else detector.labelsEn
                dictionary.getOrElse(d.classId) { d.label }
            },
            onStableDetection = { d ->
                scope.launch {
                    db.detectionDao().insert(DetectionEntity(classId = d.classId, score = d.score))
                }
            }
        )
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    DisposableEffect(Unit) {
        onDispose {
            try { cameraProvider?.unbindAll() } catch (_: Exception) {}
            analysisExecutor.shutdown()
            detector.close()
            speaker.shutdown()
        }
    }

    val textPaint = remember {
        android.graphics.Paint().apply {
            color = 0xFFD0021B.toInt()
            textSize = 42f
            isFakeBoldText = true
            setShadowLayer(6f, 0f, 0f, android.graphics.Color.BLACK)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (hasPermission) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    previewView.scaleType = PreviewView.ScaleType.FIT_CENTER
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
                        cameraProvider = provider

                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }

                        val resolutionSelector = ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    android.util.Size(detector.inputWidth, detector.inputHeight),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                                )
                            ).build()

                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                            .setResolutionSelector(resolutionSelector)
                            .build()

                        // --- переиспользуемые объекты для поворота ---
                        var rotated: Bitmap? = null
                        val rotCanvas = android.graphics.Canvas()
                        val rotMatrix = Matrix()

                        fun rotateReuse(src: Bitmap, deg: Int): Bitmap {
                            if (deg == 0) return src
                            val w = if (deg % 180 == 0) src.width else src.height
                            val h = if (deg % 180 == 0) src.height else src.width
                            if (rotated == null || rotated!!.width != w || rotated!!.height != h) {
                                rotated = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                rotCanvas.setBitmap(rotated)
                            }
                            rotMatrix.reset()
                            when (deg) {
                                90 -> { rotMatrix.postRotate(90f); rotMatrix.postTranslate(src.height.toFloat(), 0f) }
                                180 -> { rotMatrix.postRotate(180f); rotMatrix.postTranslate(src.width.toFloat(), src.height.toFloat()) }
                                270 -> { rotMatrix.postRotate(270f); rotMatrix.postTranslate(0f, src.width.toFloat()) }
                            }
                            rotCanvas.drawBitmap(src, rotMatrix, null)
                            return rotated!!
                        }

                        // --- сглаживание FPS по 10 кадрам ---
                        var lastTime = System.nanoTime()
                        var fpsAccum = 0L
                        var fpsCount = 0
                        var lastFps = 0

                        analysis.setAnalyzer(analysisExecutor) { proxy ->
                            try {
                                val srcBmp = proxy.toBitmap()
                                val bmp = rotateReuse(srcBmp, proxy.imageInfo.rotationDegrees)
                                val result = detector.detect(bmp, 0.4f)

                                val now = System.nanoTime()
                                fpsAccum += (now - lastTime)
                                fpsCount++
                                lastTime = now
                                if (fpsCount >= 10) {
                                    lastFps = (1_000_000_000.0 * fpsCount / fpsAccum).toInt()
                                    fpsAccum = 0L
                                    fpsCount = 0
                                }

                                val w = bmp.width
                                val h = bmp.height
                                announcer.onDetections(result) // в analysisExecutor
                                mainExecutor.execute {
                                    detections = result
                                    frameW = w
                                    frameH = h
                                    fps = lastFps
                                }
                            } catch (e: Exception) {
                                Log.e("SignDetector", "Ошибка анализа кадра", e)
                            } finally {
                                proxy.close()
                            }
                        }

                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                }
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val scale = minOf(size.width / frameW.toFloat(), size.height / frameH.toFloat())
                val offX = (size.width - frameW * scale) / 2f
                val offY = (size.height - frameH * scale) / 2f

                detections.forEach { d ->
                    val left = offX + d.box.left * scale
                    val top = offY + d.box.top * scale

                    val displayLabel = if (isRussian) detector.labelsRu.getOrElse(d.classId) { d.label }
                    else detector.labelsEn.getOrElse(d.classId) { d.label }

                    drawRect(
                        color = DromRed,
                        topLeft = Offset(left, top),
                        size = Size(d.box.width() * scale, d.box.height() * scale),
                        style = Stroke(width = 5f)
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        "$displayLabel ${(d.score * 100).toInt()}%",
                        left, maxOf(top - 10f, 45f), textPaint
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Нужен доступ к камере")
                Spacer(Modifier.height(12.dp))
                Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("Разрешить") }
            }
        }

        Text(
            "FPS: $fps",
            color = Color.White,
            modifier = Modifier.align(Alignment.TopStart).padding(top = 40.dp, start = 16.dp)
                .background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 4.dp)
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 40.dp, end = 16.dp)
                .background(Color(0x99000000), shape = RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(strings.voiceLabel, color = Color.White)
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = voiceOn,
                onCheckedChange = {
                    voiceOn = it
                    announcer.enabled = it
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = DromRed,
                    checkedTrackColor = DromRed.copy(alpha = 0.5f),
                    uncheckedThumbColor = Color.LightGray,
                    uncheckedTrackColor = Color.DarkGray
                )
            )
        }

        Column(modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp).fillMaxWidth()) {
            OutlinedButton(
                onClick = { speaker.speak(if (isRussian) "Ограничение скорости 50" else "Speed limit 50") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            ) { Text(strings.btnTestVoice, color = Color.White) }

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = { navController.popBackStack() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DromRed)
            ) { Text(strings.btnStop, fontWeight = FontWeight.Bold) }
            Text(strings.voiceLabel, color = Color.White)
        }
    }
}