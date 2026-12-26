package com.noorzzz.nhspectrum.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.remember
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

// NHSpectrum dark field-console palette. Accent is runtime-selectable in Settings.
var Accent by mutableStateOf(Color(0xFF20D6B2))
    private set

fun setAccentColor(color: Color) {
    Accent = color
}

val accents = linkedMapOf(
    "Teal" to Color(0xFF20D6B2),
    "Ice" to Color(0xFF6FCFFF),
    "Ruby" to Color(0xFFFF6073),
    "Mint" to Color(0xFF70EC97)
)

val typefaces = linkedMapOf(
    "System" to FontFamily.SansSerif,
    "Hack Mono" to FontFamily.Monospace,
    "Serif" to FontFamily.Serif
)
var typefaceName by mutableStateOf("System")
    private set

fun selectFont(name: String?) {
    typefaceName = name?.takeIf { it in typefaces } ?: "System"
}

val AccentGlow = Color(0x5520D6B2)
val Bg = Color(0xFF070D10)
val Panel = Color(0xFF0D171B)
val Panel2 = Color(0xFF122127)
val Border = Color(0xFF20363A)
val TextPrimary = Color(0xFFE7F3F1)
val TextDim = Color(0xFF9AB0AD)
val TextMuted = Color(0xFF93AAA7)

val WifiColor = Color(0xFF36C9E8)
val BleColor = Color(0xFFFFB86B)
val CellColor = Color(0xFFB69CFF)
val DroneColor = Color(0xFFE7D36C)
val SatColor = Color(0xFF75D99B)
val ThreatColor = Color(0xFFFF667A)
val SuccessColor = Color(0xFF55D69E)
val WarningColor = Color(0xFFFFC46B)

@Composable
fun NHSpectrumTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colors = darkColorScheme(
        primary = Accent,
        onPrimary = Color(0xFF00231D),
        secondary = WifiColor,
        onSecondary = Color(0xFF00212A),
        background = Bg,
        onBackground = TextPrimary,
        surface = Panel,
        onSurface = TextPrimary,
        surfaceVariant = Panel2,
        onSurfaceVariant = TextDim,
        outline = Border,
        error = ThreatColor
    )
    val typography = remember(typefaceName) {
        val family = typefaces.getValue(typefaceName)
        with(Typography()) {
            copy(
                bodySmall = bodySmall.copy(fontFamily = family),
                bodyMedium = bodyMedium.copy(fontFamily = family),
                bodyLarge = bodyLarge.copy(fontFamily = family),
                labelSmall = labelSmall.copy(fontFamily = family),
                labelMedium = labelMedium.copy(fontFamily = family),
                labelLarge = labelLarge.copy(fontFamily = family),
                titleSmall = titleSmall.copy(fontFamily = family),
                titleMedium = titleMedium.copy(fontFamily = family),
                titleLarge = titleLarge.copy(fontFamily = family),
                headlineSmall = headlineSmall.copy(fontFamily = family),
                headlineMedium = headlineMedium.copy(fontFamily = family),
                headlineLarge = headlineLarge.copy(fontFamily = family),
                displaySmall = displaySmall.copy(fontFamily = family),
                displayMedium = displayMedium.copy(fontFamily = family),
                displayLarge = displayLarge.copy(fontFamily = family)
            )
        }
    }
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
