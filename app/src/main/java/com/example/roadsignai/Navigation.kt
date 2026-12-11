package com.example.roadsignai

import androidx.compose.runtime.*
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    var isRussian by remember { mutableStateOf(true) }

    NavHost(navController = navController, startDestination = "main") {
        composable("main") { MainScreen(navController, isRussian = isRussian) }
        composable("camera") { CameraScreen(navController, isRussian = isRussian) }
        composable("history") { HistoryScreen(navController, isRussian = isRussian) }
        composable("photo") { PhotoScreen(navController, isRussian = isRussian) }
        composable("settings") {
            SettingsScreen(
                navController = navController,
                isRussian = isRussian,
                onLanguageChange = { newValue -> isRussian = newValue }
            )
        }
    }
}