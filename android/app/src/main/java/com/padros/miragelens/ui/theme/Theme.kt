package com.padros.miragelens.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AmoledBlack = Color(0xFF000000)
val SurfaceDark = Color(0xFF0E1013)
val SurfaceElevated = Color(0xFF171B20)
val AccentCyan = Color(0xFF38BDF8)
val AccentEmerald = Color(0xFF34D399)
val AccentAmber = Color(0xFFFBBF24)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

private val MirageDarkColorScheme = darkColorScheme(
    primary = AccentEmerald,
    onPrimary = AmoledBlack,
    secondary = AccentCyan,
    onSecondary = AmoledBlack,
    tertiary = AccentAmber,
    background = AmoledBlack,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary
)

@Composable
fun MirageLensTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MirageDarkColorScheme,
        content = content
    )
}
