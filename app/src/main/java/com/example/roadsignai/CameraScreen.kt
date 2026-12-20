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
import java.util.concurrent.Executors
import androidx.compose.animation.core.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.sp

@Composable
fun CameraScreen(
    navController: NavController,
    isRussian: Boolean,
    confThreshold: Float
) {
    val strings = if (isRussian) StringsRu else StringsEn
    val context = LocalContext.current
    val lifecycleOwner = context as LifecycleOwner
    val mainExecutor = ContextCompat.getMainExecutor(context)
    val scope = rememberCoroutineScope()
    val db = remember { AppDatabase.getDatabase(context) }

    val speaker = remember { SignSpeaker(context) }
    val detector = remember { TrafficSignDetector(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val infinite = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.75f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "pulseAlpha"
    )

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    var detections by remember { mutableStateOf<List<Detection>>(emptyList()) }
    var frameW by remember { mutableIntStateOf(1) }
    var frameH by remember { mutableIntStateOf(1) }
    var fps by remember { mutableIntStateOf(0) }
    var voiceOn by remember { mutableStateOf(true) }
    var pendingFeedback by remember { mutableStateOf<Detection?>(null) }
    var pendingFeedbackBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lastFeedbackTime by remember { mutableLongStateOf(0L) }
    var showCorrectionDialog by remember { mutableStateOf(false) }
    var correctedClassId by remember { mutableIntStateOf(0) }
    var correctionMenuOpen by remember { mutableStateOf(false) }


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
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch {
                    db.detectionDao().insert(DetectionEntity(classId = d.classId, score = d.score))
                }
            }
        )
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            } catch (_: Exception) {}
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

    val comboTextPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.YELLOW
            textSize = 36f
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
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }

                        val resolutionSelector = ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    android.util.Size(640, 640),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                )
                            ).build()

                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                            .setResolutionSelector(resolutionSelector)
                            .build()

                        var lastTime = System.nanoTime()
                        analysis.setAnalyzer(analysisExecutor) { proxy ->
                            try {
                                var bmp: Bitmap = proxy.toBitmap()
                                val rotation = proxy.imageInfo.rotationDegrees
                                if (rotation != 0) {
                                    val m = Matrix().apply { postRotate(rotation.toFloat()) }
                                    bmp = Bitmap.createBitmap(
                                        bmp, 0, 0, bmp.width, bmp.height, m, true
                                    )
                                }

                                val result = detector.detect(bmp, confThreshold)

                                val now = System.nanoTime()
                                val currentFps = (1_000_000_000.0 / (now - lastTime)).toInt()
                                lastTime = now
                                val w = bmp.width
                                val h = bmp.height

                                mainExecutor.execute {
                                    detections = result
                                    frameW = w
                                    frameH = h
                                    fps = currentFps
                                    announcer.onDetections(result)
                                    val uncertain = result.firstOrNull { it.score < 0.60f }
                                    val feedbackNow = System.currentTimeMillis()
                                    if (uncertain != null &&
                                        pendingFeedback == null &&
                                        feedbackNow - lastFeedbackTime > 15_000L
                                    ) {
                                        pendingFeedback = uncertain
                                        pendingFeedbackBitmap = bmp
                                        lastFeedbackTime = feedbackNow
                                    }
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
                val scale = minOf(
                    size.width / frameW.toFloat(),
                    size.height / frameH.toFloat()
                )
                val offX = (size.width - frameW * scale) / 2f
                val offY = (size.height - frameH * scale) / 2f

                // Одиночные знаки
                detections.forEach { d ->
                    val left = offX + d.box.left * scale
                    val top = offY + d.box.top * scale
                    val displayLabel = if (isRussian)
                        detector.labelsRu.getOrElse(d.classId) { d.label }
                    else
                        detector.labelsEn.getOrElse(d.classId) { d.label }

                    val rawLabel = detector.labelsEn.getOrElse(d.classId) { d.label }
                    val boxColor = colorOfLabel(rawLabel)

                    drawRect(
                        color = boxColor,
                        topLeft = Offset(left, top),
                        size = Size(d.box.width() * scale, d.box.height() * scale),
                        style = Stroke(width = 5f)
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        "$displayLabel ${(d.score * 100).toInt()}%",
                        left, maxOf(top - 10f, 45f), textPaint
                    )
                }

                // Комбинации
                val combinations = groupDetections(detections)
                combinations.filter { it.isCombination }.forEach { combo ->
                    val left = offX + combo.boundingBox.left * scale
                    val top = offY + combo.boundingBox.top * scale
                    val right = offX + combo.boundingBox.right * scale
                    val bottom = offY + combo.boundingBox.bottom * scale

                    drawRect(
                        color = Color(0xFFFFC107),
                        topLeft = Offset(left, top),
                        size = Size(right - left, bottom - top),
                        style = Stroke(width = 6f)
                    )

                    val comboLabel = if (isRussian) "Комбинация" else "Combo"
                    drawContext.canvas.nativeCanvas.drawText(
                        comboLabel,
                        left,
                        maxOf(top - 14f, 80f),
                        comboTextPaint
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Нужен доступ к камере", color = Color.White)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                    Text("Разрешить")
                }
            }
        }
        // Ищем знак ограничения скорости среди детекций
        val speedLimit = detections
            .map { detector.labelsEn.getOrElse(it.classId) { "" } }
            .mapNotNull { speedLimitOf(it) }
            .maxOrNull()

        if (speedLimit != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 90.dp)
                    .size(110.dp)
                    .alpha(pulseAlpha)
                    .background(Color.White, CircleShape)
                    .border(10.dp, DromRed, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = speedLimit.toString(),
                    color = Color.Black,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 42.sp
                )
            }
        }

        Text(
            "FPS: $fps",
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 56.dp, start = 16.dp)
                .background(Color(0x99000000))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 56.dp, end = 16.dp)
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

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(24.dp)
                .fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = { navController.navigate("photo") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(if (isRussian) "Загрузить фото" else "Upload photo", color = Color.White)
            }

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = { navController.popBackStack() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DromRed)
            ) {
                Text(strings.btnStop, fontWeight = FontWeight.Bold)
            }
        }
    }

    pendingFeedback?.let { detection ->
        val label = if (isRussian)
            detector.labelsRu.getOrElse(detection.classId) { detection.label }
        else
            detector.labelsEn.getOrElse(detection.classId) { detection.label }

        AlertDialog(
            onDismissRequest = { pendingFeedback = null },
            title = { Text(if (isRussian) "Проверьте результат" else "Check the result") },
            text = {
                Text(
                    if (isRussian)
                        "Модель распознала «$label» с уверенностью ${(detection.score * 100).toInt()}%. Результат верный?"
                    else
                        "The model recognized \"$label\" with ${(detection.score * 100).toInt()}% confidence. Is this result correct?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val imagePath = pendingFeedbackBitmap?.let {
                            TrainingDataCollector.saveCrop(context, it, detection.box)
                        }.orEmpty()
                        db.feedbackDao().insert(
                            DetectionFeedbackEntity(
                                classId = detection.classId,
                                score = detection.score,
                                isCorrect = true,
                                correctedClassId = detection.classId,
                                imagePath = imagePath
                            )
                        )
                    }
                    pendingFeedback = null
                    pendingFeedbackBitmap = null
                }) { Text(if (isRussian) "Да" else "Yes", color = DromRed) }
            },
            dismissButton = {
                TextButton(onClick = {
                    correctedClassId = detection.classId
                    showCorrectionDialog = true
                }) { Text(if (isRussian) "Нет" else "No") }
            }
        )
    }

    if (showCorrectionDialog) {
        val labelOptions = if (isRussian) detector.labelsRu else detector.labelsEn
        AlertDialog(
            onDismissRequest = { showCorrectionDialog = false },
            title = { Text(if (isRussian) "Укажите правильный знак" else "Select the correct sign") },
            text = {
                Box {
                    TextButton(onClick = { correctionMenuOpen = true }) {
                        Text(
                            labelOptions.getOrElse(correctedClassId) {
                                if (isRussian) "Выбрать знак" else "Select sign"
                            },
                            color = DromRed
                        )
                    }
                    DropdownMenu(
                        expanded = correctionMenuOpen,
                        onDismissRequest = { correctionMenuOpen = false }
                    ) {
                        labelOptions.forEachIndexed { index, label ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    correctedClassId = index
                                    correctionMenuOpen = false
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val predicted = pendingFeedback
                    val frame = pendingFeedbackBitmap
                    scope.launch {
                        val imagePath = if (predicted != null && frame != null)
                            TrainingDataCollector.saveCrop(context, frame, predicted.box)
                        else ""
                        db.feedbackDao().insert(
                            DetectionFeedbackEntity(
                                classId = predicted?.classId ?: correctedClassId,
                                score = predicted?.score ?: 0f,
                                isCorrect = false,
                                correctedClassId = correctedClassId,
                                imagePath = imagePath
                            )
                        )
                    }
                    pendingFeedbackBitmap = null
                    pendingFeedback = null
                    showCorrectionDialog = false
                }) { Text(if (isRussian) "Сохранить" else "Save", color = DromRed) }
            }
        )
    }
}