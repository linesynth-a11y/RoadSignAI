package com.example.roadsignai

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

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

        Button(
            onClick = { navController.navigate("camera") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Начать распознавание") }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { }, modifier = Modifier.fillMaxWidth()) {
            Text("Фото")
        }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = { navController.navigate("history") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("История") }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = { navController.navigate("settings") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Настройки") }

        Spacer(Modifier.height(24.dp))
        Box {
            TextButton(onClick = { menuOpen = true }) {
                Text("Страна знаков: $country")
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

@Composable
fun ScreenFrame(
    title: String,
    navController: NavController,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        TextButton(onClick = { navController.popBackStack() }) { Text("← Назад") }
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        content()
    }
}

// Заглушка камеры. На шаге 3 её удалим и заменим настоящей камерой.
@Composable
fun CameraScreen(navController: NavController) {
    ScreenFrame("Камера", navController) {
        Text("Здесь будет видеопоток (шаг 3)")
        Spacer(Modifier.weight(1f))
        Button(
            onClick = { navController.popBackStack() },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Стоп") }
    }
}

@Composable
fun HistoryScreen(navController: NavController) {
    ScreenFrame("История", navController) {
        Text("Список распознанных знаков появится позже (шаг 10)")
    }
}

@Composable
fun SettingsScreen(navController: NavController) {
    var threshold by remember { mutableStateOf(0.5f) }
    ScreenFrame("Настройки", navController) {
        Text("Порог уверенности: ${(threshold * 100).toInt()}%")
        Slider(value = threshold, onValueChange = { threshold = it })
    }
}