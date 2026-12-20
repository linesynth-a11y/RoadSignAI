package com.example.roadsignai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MainScreen(navController: NavController, isRussian: Boolean) {
    val strings = if (isRussian) StringsRu else StringsEn
    val countries = if (isRussian)
        listOf("Германия", "Россия", "Китай", "Канада")
    else
        listOf("Germany", "Russia", "China", "Canada")
    var country by remember(isRussian) { mutableStateOf(countries[0]) }
    var menuOpen by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Если R.drawable.bg_signs вызывает ошибку AAPT — закомментируйте блок Image
        Image(
            painter = painterResource(id = R.drawable.bg_signs),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().alpha(0.1f),
            contentScale = ContentScale.Crop
        )

        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                strings.appName,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = DromRed
            )
            Spacer(Modifier.height(32.dp))

            Button(
                onClick = { navController.navigate("camera") },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DromRed)
            ) {
                Text(strings.btnStart, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = { navController.navigate("history") },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) { Text(strings.btnHistory) }

            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = { navController.navigate("settings") },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) { Text(strings.btnSettings) }

            Spacer(Modifier.height(32.dp))
            Box {
                TextButton(onClick = { menuOpen = true }) {
                    Text("${strings.countryLabel} $country", color = Color.Gray)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    countries.forEach { c ->
                        DropdownMenuItem(
                            text = { Text(c) },
                            onClick = { country = c; menuOpen = false }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ScreenFrame(
    title: String,
    navController: NavController,
    isRussian: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    val strings = if (isRussian) StringsRu else StringsEn
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        TextButton(onClick = { navController.popBackStack() }) {
            Text(strings.btnBack, color = DromRed)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        content()
    }
}

@Composable
fun HistoryScreen(navController: NavController, isRussian: Boolean) {
    val strings = if (isRussian) StringsRu else StringsEn
    val context = LocalContext.current
    val db = remember { AppDatabase.getDatabase(context) }
    val scope = rememberCoroutineScope()

    val labelsEn = remember {
        try {
            context.assets.open("labels.txt").bufferedReader().readLines().filter { it.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }
    val labelsRu = remember {
        try {
            val ru = context.assets.open("labels_ru.txt").bufferedReader().readLines().filter { it.isNotBlank() }
            if (ru.size == labelsEn.size) ru else labelsEn
        } catch (e: Exception) {
            labelsEn
        }
    }

    val history by db.detectionDao().getAllHistory()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var showClearDialog by remember { mutableStateOf(false) }
    val uniqueCount = history.map { it.classId }.distinct().size

    ScreenFrame(strings.titleHistory, navController, isRussian) {
        if (history.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isRussian)
                        "Всего: ${history.size} | Уникальных: $uniqueCount"
                    else
                        "Total: ${history.size} | Unique: $uniqueCount",
                    color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = { showClearDialog = true }) {
                    Text(
                        text = if (isRussian) "Очистить" else "Clear",
                        color = DromRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (history.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(strings.emptyHistory, style = MaterialTheme.typography.bodyLarge, color = Color.LightGray)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(history) { item ->
                    val label = if (isRussian)
                        labelsRu.getOrElse(item.classId) { "Класс ${item.classId}" }
                    else
                        labelsEn.getOrElse(item.classId) { "Class ${item.classId}" }

                    val rawLabel = labelsEn.getOrElse(item.classId) { "" }
                    val category = categoryOf(rawLabel)
                    val catColor = colorOf(category)
                    val catName = categoryName(category, isRussian)

                    val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                    val timeString = timeFormat.format(Date(item.timestamp))

                    var expanded by remember { mutableStateOf(false) }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clickable { expanded = !expanded },
                        colors = CardDefaults.cardColors(containerColor = DromSurface),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            // Цветная полоса категории
                            Box(
                                modifier = Modifier
                                    .width(6.dp)
                                    .fillMaxHeight()
                                    .background(catColor)
                            )

                            Column(modifier = Modifier.padding(16.dp).weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        color = catColor.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = catName,
                                            color = catColor,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Spacer(Modifier.height(8.dp))

                                LinearProgressIndicator(
                                    progress = { item.score.coerceIn(0f, 1f) },
                                    color = catColor,
                                    trackColor = Color.DarkGray,
                                    modifier = Modifier.fillMaxWidth().height(4.dp)
                                )

                                Spacer(Modifier.height(6.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${strings.confidence} ${(item.score * 100).toInt()}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.LightGray
                                    )
                                    Text(
                                        "${strings.time} $timeString",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.LightGray
                                    )
                                }

                                if (expanded) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = signDescription(rawLabel, isRussian),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(if (isRussian) "Очистить историю?" else "Clear history?") },
            text = {
                Text(
                    if (isRussian) "Все сохранённые распознавания будут удалены."
                    else "All saved recognitions will be deleted."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { db.detectionDao().clearHistory() }
                    showClearDialog = false
                }) {
                    Text(if (isRussian) "Удалить" else "Delete", color = DromRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(if (isRussian) "Отмена" else "Cancel")
                }
            }
        )
    }
}

@Composable
fun SettingsScreen(
    navController: NavController,
    isRussian: Boolean,
    confThreshold: Float,
    speakPhotoResults: Boolean,
    onLanguageChange: (Boolean) -> Unit,
    onThresholdChange: (Float) -> Unit,
    onSpeakPhotoResultsChange: (Boolean) -> Unit
) {
    val strings = if (isRussian) StringsRu else StringsEn

    ScreenFrame(strings.titleSettings, navController, isRussian) {
        Text(
            "${strings.thresholdLabel} ${(confThreshold * 100).toInt()}%",
            color = Color.White
        )
        Slider(
            value = confThreshold,
            onValueChange = { onThresholdChange(it) },
            valueRange = 0.1f..0.9f,
            colors = SliderDefaults.colors(
                thumbColor = DromRed,
                activeTrackColor = DromRed
            )
        )
        Text(
            text = if (isRussian)
                "Ниже порог — больше находок, но возможны ложные рамки. Выше — строже."
            else
                "Lower threshold — more detections, but more false positives. Higher — stricter.",
            color = Color.LightGray,
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(32.dp))
        HorizontalDivider(color = Color.DarkGray)
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(strings.languageLabel, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("RU", color = Color.White)
                Switch(
                    checked = !isRussian,
                    onCheckedChange = { onLanguageChange(!it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = DromRed,
                        checkedTrackColor = DromRed.copy(alpha = 0.5f)
                    )
                )
                Text("EN", color = Color.White)
            }
        }

        Spacer(Modifier.height(24.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                strings.photoVoiceLabel,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = speakPhotoResults,
                onCheckedChange = onSpeakPhotoResultsChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = DromRed,
                    checkedTrackColor = DromRed.copy(alpha = 0.5f)
                )
            )
        }

        Spacer(Modifier.height(32.dp))
        HorizontalDivider(color = Color.DarkGray)
        Spacer(Modifier.height(16.dp))

        // Легенда цветов категорий
        Text(
            text = if (isRussian) "Цвета рамок по категориям:" else "Box colors by category:",
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))

        val legend = listOf(
            SignCategory.FORBIDDING,
            SignCategory.WARNING,
            SignCategory.MANDATORY,
            SignCategory.INFO,
            SignCategory.PRIORITY
        )

        legend.forEach { cat ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(colorOf(cat))
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = categoryName(cat, isRussian),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

    }
}