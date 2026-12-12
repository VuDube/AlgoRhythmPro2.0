package com.algorhythm.pro.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val RhythmRed = Color(0xFFE01A4F)
val RhythmRedDark = Color(0xFFB2123C)
val RhythmRedSoft = Color(0xFFFFB2BD)
val RhythmTeal = Color(0xFF03B5AA)
val RhythmTealSoft = Color(0xFF6FDBD3)
val MidnightInk = Color(0xFF0D0D11)
val SlateSurface = Color(0xFF16161D)
val SlateSurfaceHigh = Color(0xFF23232E)
val CloudWhite = Color(0xFFFDFDFF)
val MistSurface = Color(0xFFF6F4F8)
val MistSurfaceHigh = Color(0xFFEBE8F0)

val DarkColorScheme = darkColorScheme(
    primary = RhythmRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF5C0F26),
    onPrimaryContainer = RhythmRedSoft,
    secondary = RhythmTeal,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF00403C),
    onSecondaryContainer = RhythmTealSoft,
    tertiary = Color(0xFFF15BB5),
    background = MidnightInk,
    onBackground = Color(0xFFECEAF0),
    surface = SlateSurface,
    onSurface = Color(0xFFECEAF0),
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = Color(0xFFB9B6C4),
    outline = Color(0xFF55525F)
)

val LightColorScheme = lightColorScheme(
    primary = RhythmRedDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9DE),
    onPrimaryContainer = Color(0xFF400014),
    secondary = Color(0xFF006962),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF9CF1E9),
    onSecondaryContainer = Color(0xFF00201D),
    tertiary = Color(0xFF9C3078),
    background = CloudWhite,
    onBackground = Color(0xFF1B1B21),
    surface = MistSurface,
    onSurface = Color(0xFF1B1B21),
    surfaceVariant = MistSurfaceHigh,
    onSurfaceVariant = Color(0xFF48454F),
    outline = Color(0xFF787481)
)
