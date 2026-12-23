package com.example.roadsignai

import android.content.Context
import android.graphics.Bitmap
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    confThreshold: Float
) {
    val strings = if (isRussian) StringsRu else StringsEn
    val context = LocalContext.current
    val detector = remember { TrafficSignDetector(context) }
    val speaker = remember { SignSpeaker(context) }
    val db = remember { AppDatabase.getDatabase(context) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var isLoading by remember { mutableStateOf(false) }

    val dbMessages by db.chatMessageDao().getMessages("offline")
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val messages = remember(dbMessages) {
        dbMessages.map { entity ->
            when {
                entity.sender == "user" && entity.imagePath != null -> {
                    val bmp = loadBitmapFromPath(entity.imagePath)
                    if (bmp != null) {
                        ChatMessage.UserImage(bmp, detectionsFromJson(entity.detectionsJson))
                    } else {
                        ChatMessage.BotText(entity.text.ifBlank { "Фото" })
                    }
                }
                else -> ChatMessage.BotText(entity.text)
            }
        }
    }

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
                val bitmap = loadBitmapFromUri(context, uri)
                if (bitmap != null) {
                    val detections = withContext(Dispatchers.Default) {
                        detector.detect(bitmap, confThreshold)
                    }

                    val unique = detections
                        .sortedByDescending { it.score }
                        .distinctBy { it.classId }

                    val savedPath = withContext(Dispatchers.IO) {
                        saveBitmapToInternal(context, bitmap)
                    }

                    db.chatMessageDao().insert(
                        ChatMessageEntity(
                            chatType = "offline",
                            sender = "user",
                            text = if (unique.isEmpty()) "Фото" else "Распознано: ${unique.size}",
                            imagePath = savedPath,
                            detectionsJson = detectionsToJson(unique)
                        )
                    )

                    unique.forEach { d ->
                        db.detectionDao().insert(
                            DetectionEntity(classId = d.classId, score = d.score)
                        )
                    }

                    val reply = buildBotReply(unique, detector, isRussian)
                    db.chatMessageDao().insert(
                        ChatMessageEntity(
                            chatType = "offline",
                            sender = "bot",
                            text = reply
                        )
                    )
                    // Автоозвучка отключена — только по кнопке 🎤
                } else {
                    db.chatMessageDao().insert(
                        ChatMessageEntity(
                            chatType = "offline",
                            sender = "bot",
                            text = if (isRussian)
                                "Не удалось открыть изображение. Попробуйте другое фото."
                            else
                                "Could not open the image. Please try another photo."
                        )
                    )
                }
                isLoading = false
            }
        }
    }

    // Автоматически открываем галерею при входе на экран один раз
    var pickerOpened by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!pickerOpened) {
            pickerOpened = true
            imagePickerLauncher.launch("image/*")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { navController.popBackStack() }) {
                Text(
                    text = strings.btnBack,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = strings.titlePhoto,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
            if (messages.isNotEmpty()) {
                TextButton(onClick = {
                    scope.launch { db.chatMessageDao().clearChat("offline") }
                }) {
                    Text(
                        text = if (isRussian) "Очистить" else "Clear",
                        color = DromRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        HorizontalDivider(color = Color.DarkGray.copy(alpha = 0.5f))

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
                                "Выберите фото дорожного знака или их комбинации, и бот расскажет, что распознано."
                            else
                                "Choose a photo of a road sign or their combination, and the bot will tell you what it recognized.",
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
                        BotTextBubble(
                            text = msg.text,
                            onSpeak = { speaker.speak(msg.text.replace("\n", ". ")) },
                            isRussian = isRussian
                        )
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
                                    text = if (isRussian) "Бот анализирует фото..." else "Bot is analyzing...",
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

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
private fun BotTextBubble(
    text: String,
    onSpeak: () -> Unit,
    isRussian: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = text,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onSpeak,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = if (isRussian) "🎤 Озвучить" else "🎤 Speak",
                        color = DromRed,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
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
            val rawLabel = detector.labelsEn.getOrElse(d.classId) { "" }
            val desc = if (isRussian) signDescription(rawLabel, true) else ""
            val descLine = if (desc.isNotEmpty() && index < 3) "\n   ↳ $desc" else ""
            "${index + 1}. $name — $percent%$descLine"
        }
    }

    val tail = if (combinations.size > shown.size) {
        val rest = combinations.size - shown.size
        if (isRussian) "\n...и ещё $rest"
        else "\n...and $rest more"
    } else ""

    return "$header\n${lines.joinToString("\n")}$tail"
}

private fun loadBitmapFromUri(context: Context, uri: Uri): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}