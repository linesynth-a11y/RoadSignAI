package com.example.roadsignai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MainScreen(navController: NavController) {
    val countries = listOf("Германия", "Россия", "Китай", "Канада")
    var country by remember { mutableStateOf(countries[0]) }
    var menuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("RoadSign AI", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(32.dp))

        Button(onClick = { navController.navigate("camera") }, modifier = Modifier.fillMaxWidth()) { Text("Начать распознавание") }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { }, modifier = Modifier.fillMaxWidth()) { Text("Фото") }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { navController.navigate("history") }, modifier = Modifier.fillMaxWidth()) { Text("История") }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { navController.navigate("settings") }, modifier = Modifier.fillMaxWidth()) { Text("Настройки") }

        Spacer(Modifier.height(24.dp))
        Box {
            TextButton(onClick = { menuOpen = true }) { Text("Страна знаков: $country") }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                countries.forEach { c ->
                    DropdownMenuItem(text = { Text(c) }, onClick = { country = c; menuOpen = false })
                }
            }
        }
    }
}

@Composable
fun ScreenFrame(title: String, navController: NavController, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        TextButton(onClick = { navController.popBackStack() }) { Text("← Назад") }
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        content()
    }
}

@Composable
fun HistoryScreen(navController: NavController, isRussian: Boolean) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getDatabase(context) }

    val labelsEn = remember {
        try { context.assets.open("labels.txt").bufferedReader().readLines().filter { it.isNotBlank() } } catch (e: Exception) { emptyList() }
    }
    val labelsRu = remember {
        try {
            val ru = context.assets.open("labels_ru.txt").bufferedReader().readLines().filter { it.isNotBlank() }
            if (ru.size == labelsEn.size) ru else labelsEn
        } catch (e: Exception) { labelsEn }
    }

    val history by db.detectionDao().getAllHistory().collectAsStateWithLifecycle(initialValue = emptyList())

    ScreenFrame("История", navController) {
        if (history.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Пока нет распознанных знаков", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(history) { item ->
                    val label = if (isRussian) labelsRu.getOrElse(item.classId) { "Класс ${item.classId}" }
                    else labelsEn.getOrElse(item.classId) { "Class ${item.classId}" }
                    val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                    val timeString = timeFormat.format(Date(item.timestamp))

                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(label, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Уверенность: ${(item.score * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                                Text("Время: $timeString", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(navController: NavController, isRussian: Boolean, onLanguageChange: (Boolean) -> Unit) {
    var threshold by remember { mutableStateOf(0.5f) }
    ScreenFrame("Настройки", navController) {
        Text("Порог уверенности: ${(threshold * 100).toInt()}%")
        Slider(value = threshold, onValueChange = { threshold = it })

        Spacer(Modifier.height(32.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Язык названий:", style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("RU")
                Switch(checked = !isRussian, onCheckedChange = { onLanguageChange(!it) })
                Text("EN")
            }
        }
    }
}