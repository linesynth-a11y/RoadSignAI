package com.example.roadsignai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class ChatMessage {
    data class UserImage(
        val bitmap: Bitmap,
        val detections: List<Detection>
    ) : ChatMessage()

    data class BotText(val text: String) : ChatMessage()
}

@Composable
fun PhotoScreen(
    navController: NavController,
    isRussian: Boolean,
    confThreshold: Float,
    speakResults: Boolean
) {
    val context = LocalContext.current
    val detector = remember { TrafficSignDetector(context) }
    val speaker = remember { SignSpeaker(context) }
    val db = remember { AppDatabase.getDatabase(context) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val messages = remember { mutableStateListOf<ChatMessage>() }
    var isLoading by remember { mutableStateOf(false) }
    var pendingFeedback by remember { mutableStateOf<Detection?>(null) }
    var pendingFeedbackBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectingCorrection by remember { mutableStateOf(false) }
    var correctedClassId by remember { mutableIntStateOf(0) }

    LaunchedEffect(isRussian) {
        speaker.setLanguage(isRussian)
    }

    DisposableEffect(Unit) {
        onDispose {
            detector.close()
            speaker.shutdown()
        }
    }

    LaunchedEffect(messages.size, isLoading) {
        val total = messages.size + if (isLoading) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    val boxTextPaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 34f
            isFakeBoldText = true
            setShadowLayer(6f, 0f, 0f, android.graphics.Color.BLACK)
        }
    }

    val comboTextPaint = remember {
        Paint().apply {
            color = android.graphics.Color.YELLOW
            textSize = 30f
            isFakeBoldText = true
            setShadowLayer(6f, 0f, 0f, android.graphics.Color.BLACK)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isLoading = true
                try {
                    val bitmap = withContext(Dispatchers.IO) { loadBitmapFromUri(context, uri) }
                    val detections = withContext(Dispatchers.Default) {
                        detector.detect(bitmap, confThreshold)
                    }

                    val unique = detections.sortedByDescending { it.score }.distinctBy { it.classId }
                    messages.clear()
                    messages.add(ChatMessage.UserImage(bitmap, unique))
                    unique.forEach { d ->
                        db.detectionDao().insert(DetectionEntity(classId = d.classId, score = d.score))
                    }

                    val reply = buildBotReply(unique, detector, isRussian)
                    messages.add(ChatMessage.BotText(reply))
                    if (speakResults) {
                        speaker.speak(reply.replace("\n", ". "))
                    }

                    pendingFeedback = unique.firstOrNull { it.score < 0.60f }
                    pendingFeedbackBitmap = if (pendingFeedback != null) bitmap else null
                    correctedClassId = pendingFeedback?.classId ?: 0
                } catch (e: Exception) {
                    android.util.Log.e("PhotoScreen", "Failed to load or analyze selected photo", e)
                    messages.add(
                        ChatMessage.BotText(
                            if (isRussian)
                                "Не удалось обработать фото. Выберите другое изображение."
                            else
                                "Could not process the photo. Please choose another image."
                        )
                    )
                } finally {
                    isLoading = false
                }
            }
        }

    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Верхняя панель
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { navController.popBackStack() }) {
                Text(
                    text = if (isRussian) "← Назад" else "← Back",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = if (isRussian) "Распознавание фото" else "Photo recognition",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        HorizontalDivider(color = Color.DarkGray.copy(alpha = 0.5f))

        pendingFeedback?.let { detection ->
            val label = if (isRussian)
                detector.labelsRu.getOrElse(detection.classId) { detection.label }
            else
                detector.labelsEn.getOrElse(detection.classId) { detection.label }
            DetectionFeedbackPrompt(
                isRussian = isRussian,
                detectedLabel = label,
                confidence = (detection.score * 100).toInt(),
                labels = if (isRussian) detector.labelsRu else detector.labelsEn,
                selectedClassId = correctedClassId,
                choosingCorrection = selectingCorrection,
                onSelectedClassChange = { correctedClassId = it },
                onCorrect = {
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
                    selectingCorrection = false
                },
                onIncorrect = { selectingCorrection = true },
                onSaveCorrection = {
                    scope.launch {
                        val imagePath = pendingFeedbackBitmap?.let {
                            TrainingDataCollector.saveCrop(context, it, detection.box)
                        }.orEmpty()
                        db.feedbackDao().insert(
                            DetectionFeedbackEntity(
                                classId = detection.classId,
                                score = detection.score,
                                isCorrect = false,
                                correctedClassId = correctedClassId,
                                imagePath = imagePath
                            )
                        )
                    }
                    pendingFeedback = null
                    pendingFeedbackBitmap = null
                    selectingCorrection = false
                },
                onDismiss = {
                    pendingFeedback = null
                    pendingFeedbackBitmap = null
                    selectingCorrection = false
                }
            )
        }

        // Лента сообщений
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            if (messages.isEmpty() && !isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 60.dp, start = 16.dp, end = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isRussian)
                                "Отправьте фото дорожного знака или их комбинации для распознавания."
                            else
                                "Send a photo of a road sign or a sign combination.",
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }

            }

            items(messages) { msg ->
                when (msg) {
                    is ChatMessage.UserImage ->
                        UserImageBubble(
                            bitmap = msg.bitmap,
                            detections = msg.detections,
                            textPaint = boxTextPaint,
                            comboTextPaint = comboTextPaint,
                            isRussian = isRussian
                        )
                    is ChatMessage.BotText ->
                        BotTextBubble(msg.text)
                }
            }

            if (isLoading) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (isRussian) "Анализ фото..." else "Analyzing photo...",
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Нижняя панель ввода
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { imagePickerLauncher.launch("image/*") },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (isRussian) "📷 Загрузить фото" else "📷 Upload photo",
                        fontSize = MaterialTheme.typography.titleMedium.fontSize,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

}

@Composable
private fun UserImageBubble(
    bitmap: Bitmap,
    detections: List<Detection>,
    textPaint: Paint,
    comboTextPaint: Paint,
    isRussian: Boolean
) {
    val combinations = remember(detections) { groupDetections(detections) }
    val comboCount = combinations.count { it.isCombination }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                )
            ) {
                Box(
                    modifier = Modifier
                        .padding(6.dp)
                        .fillMaxWidth()
                        .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "User photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val scale = minOf(
                            size.width / bitmap.width.toFloat(),
                            size.height / bitmap.height.toFloat()
                        )
                        val dispW = bitmap.width * scale
                        val dispH = bitmap.height * scale
                        val offX = (size.width - dispW) / 2f
                        val offY = (size.height - dispH) / 2f

                        // Одиночные рамки знаков
                        detections.forEach { d ->
                            val left = offX + d.box.left * scale
                            val top = offY + d.box.top * scale
                            val right = offX + d.box.right * scale
                            val bottom = offY + d.box.bottom * scale

                            drawRect(
                                color = Color(0xFFFF3B30),
                                topLeft = Offset(left, top),
                                size = Size(right - left, bottom - top),
                                style = Stroke(width = 4f)
                            )

                            drawContext.canvas.nativeCanvas.drawText(
                                "${(d.score * 100).toInt()}%",
                                left,
                                maxOf(top - 8f, 34f),
                                textPaint
                            )
                        }

                        // Жёлтые рамки комбинаций
                        combinations.filter { it.isCombination }.forEach { combo ->
                            val left = offX + combo.boundingBox.left * scale
                            val top = offY + combo.boundingBox.top * scale
                            val right = offX + combo.boundingBox.right * scale
                            val bottom = offY + combo.boundingBox.bottom * scale

                            drawRect(
                                color = Color(0xFFFFC107),
                                topLeft = Offset(left, top),
                                size = Size(right - left, bottom - top),
                                style = Stroke(width = 5f)
                            )

                            val comboLabel = if (isRussian) "Комбинация" else "Combo"
                            drawContext.canvas.nativeCanvas.drawText(
                                comboLabel,
                                left,
                                maxOf(top - 12f, 65f),
                                comboTextPaint
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    detections.isEmpty() -> if (isRussian) "Ваше фото" else "Your photo"
                    comboCount > 0 -> if (isRussian)
                        "Распознано: ${detections.size} (комбинаций: $comboCount)"
                    else
                        "Recognized: ${detections.size} (combos: $comboCount)"
                    else -> if (isRussian)
                        "Распознано: ${detections.size}"
                    else
                        "Recognized: ${detections.size}"
                },
                color = Color.Gray,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(end = 4.dp)
            )
        }
    }
}

@Composable
private fun BotTextBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                text = text,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

private fun buildBotReply(
    uniqueDetections: List<Detection>,
    detector: TrafficSignDetector,
    isRussian: Boolean
): String {
    if (uniqueDetections.isEmpty()) {
        return if (isRussian)
            "На фото знаки не распознаны.\nПопробуйте другое изображение или снизьте порог уверенности в настройках."
        else
            "No road signs recognized on this photo.\nTry another image or lower the confidence threshold in settings."
    }

    val combinations = groupDetections(uniqueDetections)
    val hasCombos = combinations.any { it.isCombination }

    val header = if (isRussian) {
        if (hasCombos) "Распознаны следующие знаки (и их комбинации):"
        else "Распознаны следующие знаки:"
    } else {
        if (hasCombos) "Recognized signs (and combinations):"
        else "Recognized signs:"
    }

    val shown = combinations.take(8)

    val lines = shown.mapIndexed { index, combo ->
        if (combo.isCombination) {
            val names = combo.detections.joinToString(" + ") { d ->
                val name = if (isRussian)
                    detector.labelsRu.getOrElse(d.classId) { d.label }
                else
                    detector.labelsEn.getOrElse(d.classId) { d.label }
                val percent = (d.score * 100).toInt()
                "$name ($percent%)"
            }
            val prefix = if (isRussian) "Комбинация" else "Combination"
            "${index + 1}. [$prefix] $names"
        } else {
            val d = combo.detections.first()
            val name = if (isRussian)
                detector.labelsRu.getOrElse(d.classId) { d.label }
            else
                detector.labelsEn.getOrElse(d.classId) { d.label }
            val percent = (d.score * 100).toInt()
            "${index + 1}. $name — $percent%"
        }
    }

    val tail = if (combinations.size > shown.size) {
        val rest = combinations.size - shown.size
        if (isRussian) "\n...и ещё $rest"
        else "\n...and $rest more"
    } else ""

    return "$header\n${lines.joinToString("\n")}$tail"
}

private fun loadBitmapFromUri(context: Context, uri: Uri): Bitmap {
    val maxDimension = 1280
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = minOf(
                1f,
                maxDimension.toFloat() / maxOf(info.size.width, info.size.height)
            )
            if (scale < 1f) {
                decoder.setTargetSize(
                    (info.size.width * scale).toInt().coerceAtLeast(1),
                    (info.size.height * scale).toInt().coerceAtLeast(1)
                )
            }
        }
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri).use { stream ->
        requireNotNull(stream) { "Unable to open selected image" }
        BitmapFactory.decodeStream(stream, null, bounds)
    }
    var sampleSize = 1
    while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDimension) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return context.contentResolver.openInputStream(uri).use { stream ->
        requireNotNull(stream) { "Unable to open selected image" }
        requireNotNull(BitmapFactory.decodeStream(stream, null, options)) {
            "Unable to decode selected image"
        }
    }
}