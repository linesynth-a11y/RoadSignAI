package com.example.roadsignai

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "main") {
        composable("main")     { MainScreen(navController) }
        composable("camera")   { CameraScreen(navController) }
        composable("history")  { HistoryScreen(navController) }
        composable("settings") { SettingsScreen(navController) }
    }
}