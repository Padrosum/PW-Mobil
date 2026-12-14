package com.padros.miragelens.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Optical Field Instrument palette (Braun / Leica inspired — zero gradients, zero neon glow)
val VoidBlack = Color(0xFF060607)
val ChassisDark = Color(0xFF0E0F11)
val RecessedSurface = Color(0xFF15171A)
val Hairline = Color(0xFF26292E)
val HairlineStrong = Color(0xFF3E434C)

val InkPrimary = Color(0xFFF2F0EB)
val InkSecondary = Color(0xFF8C9199)
val InkMuted = Color(0xFF555A62)

val SignalOrange = Color(0xFFFF4D00)
val TelemetryGreen = Color(0xFF2FA858)
val AlertRed = Color(0xFFE53935)
val WarmAmber = Color(0xFFD99B26)

// Legacy aliases kept for minimal churn where needed
val AmoledBlack = VoidBlack
val SurfaceDark = ChassisDark
val SurfaceElevated = RecessedSurface
val AccentEmerald = TelemetryGreen
val AccentCyan = InkPrimary
val AccentAmber = SignalOrange
val TextPrimary = InkPrimary
val TextSecondary = InkSecondary

private val InstrumentColorScheme = darkColorScheme(
    primary = SignalOrange,
    onPrimary = VoidBlack,
    secondary = InkPrimary,
    onSecondary = VoidBlack,
    tertiary = WarmAmber,
    background = VoidBlack,
    onBackground = InkPrimary,
    surface = ChassisDark,
    onSurface = InkPrimary,
    surfaceVariant = RecessedSurface,
    onSurfaceVariant = InkSecondary,
    outline = Hairline
)

@Composable
fun MirageLensTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = InstrumentColorScheme,
        content = content
    )
}
