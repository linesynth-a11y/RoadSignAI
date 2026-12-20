package com.example.roadsignai

import androidx.compose.runtime.*
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    var isRussian by remember { mutableStateOf(true) }
    var confThreshold by remember { mutableStateOf(0.35f) }
    var speakPhotoResults by remember { mutableStateOf(false) }

    NavHost(navController = navController, startDestination = "main") {
        composable("main") { MainScreen(navController, isRussian = isRussian) }
        composable("camera") { CameraScreen(navController, isRussian = isRussian, confThreshold = confThreshold) }
        composable("history") { HistoryScreen(navController, isRussian = isRussian) }
        composable("photo") {
            PhotoScreen(
                navController,
                isRussian = isRussian,
                confThreshold = confThreshold,
                speakResults = speakPhotoResults
            )
        }
        composable("settings") {
            SettingsScreen(
                navController = navController,
                isRussian = isRussian,
                confThreshold = confThreshold,
                speakPhotoResults = speakPhotoResults,
                onLanguageChange = { isRussian = it },
                onThresholdChange = { confThreshold = it },
                onSpeakPhotoResultsChange = { speakPhotoResults = it }
            )
        }
    }
}