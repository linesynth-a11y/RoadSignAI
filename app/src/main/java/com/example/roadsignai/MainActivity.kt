package com.example.roadsignai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

val DromRed = Color(0xFFD0021B)
val DromDarkBg = Color(0xFF121212)
val DromSurface = Color(0xFF1E1E1E)

val DromColorScheme = darkColorScheme(
    primary = DromRed,
    onPrimary = Color.White,
    background = DromDarkBg,
    onBackground = Color.White,
    surface = DromSurface,
    onSurface = Color.White
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = DromColorScheme,
                typography = AppTypography
            ) {
                AppNavigation()
            }
        }
    }
}