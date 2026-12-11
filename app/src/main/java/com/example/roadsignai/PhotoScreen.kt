package com.example.roadsignai

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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

@Composable
fun PhotoScreen(navController: NavController, isRussian: Boolean) {
    val strings = if (isRussian) StringsRu else StringsEn
    val context = LocalContext.current
    val detector = remember { TrafficSignDetector(context) }
    val scope = rememberCoroutineScope()

    var selectedImage by remember { mutableStateOf<Bitmap?>(null) }
    var detections by remember { mutableStateOf<List<Detection>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    val textPaint = remember {
        android.graphics.Paint().apply {
            color = 0xFFD0021B.toInt() // Красный Drom
            textSize = 42f
            isFakeBoldText = true
            setShadowLayer(6f, 0f, 0f, android.graphics.Color.BLACK)
        }
    }

    // Лаунчер для выбора фото из галереи
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            isLoading = true
            scope.launch {
                // Загружаем картинку в фоновом потоке
                val bitmap = loadBitmapFromUri(context, uri)
                if (bitmap != null) {
                    // Прогоняем через нейросеть
                    val result = withContext(Dispatchers.Default) {
                        detector.detect(bitmap, 0.3f) // 0.3 - порог уверенности
                    }
                    selectedImage = bitmap
                    detections = result
                }
                isLoading = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Верхняя панель
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.height(125.dp))
            TextButton(onClick = { navController.popBackStack() }) {
                Text(strings.btnBack, color = DromRed)
            }
            Text(
                text = if (isRussian) "Распознавание фото" else "Photo Recognition",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            // Пустое место для баланса
            Spacer(modifier = Modifier.width(48.dp))
        }

        // Кнопка выбора фото
        Button(
            onClick = { imagePickerLauncher.launch("image/*") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(50.dp),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DromRed)
        ) {
            Text(if (isRussian) "Выбрать фото из галереи" else "Select Photo from Gallery")
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Область отображения фото
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(color = DromRed)
                Text(if (isRussian) "Нейросеть анализирует..." else "Analyzing...", modifier = Modifier.padding(top = 60.dp), color = Color.White)
            } else if (selectedImage != null) {
                val bmp = selectedImage!!
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Selected Photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )

                // Рисуем рамки поверх фото
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val scale = minOf(size.width / bmp.width, size.height / bmp.height)
                    val offX = (size.width - bmp.width * scale) / 2f
                    val offY = (size.height - bmp.height * scale) / 2f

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
                Text(
                    if (isRussian) "Фото не выбрано" else "No photo selected",
                    color = Color.Gray
                )
            }
        }
    }
}

// Вспомогательная функция для загрузки картинки с правильным поворотом
private fun loadBitmapFromUri(context: android.content.Context, uri: Uri): Bitmap? {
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