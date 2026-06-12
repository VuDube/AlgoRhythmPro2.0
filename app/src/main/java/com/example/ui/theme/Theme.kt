package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color

private val LiquidAuraDarkColorScheme = darkColorScheme(
    primary = Color(0xFF00F2FE),
    secondary = Color(0xFF4FACFE),
    tertiary = Color(0xFF00F2FE),
    background = Color(0xFF0D0D11),
    surface = Color(0xFF161622),
    onPrimary = Color.Black,
    onSecondary = Color.Black,
    onTertiary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White,
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Force dark theme for Liquid Aura
    dynamicColor: Boolean = false, // Force custom colors
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = LiquidAuraDarkColorScheme,
        typography = Typography,
        content = content
    )
}
