package app.spellbook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Design tokens from docs/ANDROID_PREREQUISITES.md: primary #d9482b, background #181818, paper #242424.
// Headings: Roboto Condensed (the system "sans-serif-condensed"). Body: system sans for now; Poppins is a later polish card.
val Red = Color(0xFFD9482B)
val Bg = Color(0xFF181818)
val Paper = Color(0xFF242424)
val Bar = Color(0xFF111111)
val Line = Color(0xFF3D3D3D)
val Divider = Color(0xFF4A4A4A)
val Muted = Color(0xFFB0B0B0)
val Warn = Color(0xFFFFA726)
val Danger = Color(0xFFF44336)

val Condensed = FontFamily(
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Normal),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold),
)

private val head = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)

private val colors = darkColorScheme(
    primary = Red,
    onPrimary = Color.White,
    background = Bg,
    onBackground = Color.White,
    surface = Paper,
    onSurface = Color.White,
    surfaceVariant = Paper,
    onSurfaceVariant = Muted,
    surfaceContainerHigh = Paper,
    outline = Line,
    error = Danger,
)

private val typography = Typography().let { t ->
    t.copy(
        headlineMedium = t.headlineMedium.merge(head),
        headlineSmall = t.headlineSmall.merge(head),
        titleLarge = t.titleLarge.merge(head),
        titleMedium = t.titleMedium.merge(head),
        titleSmall = t.titleSmall.merge(head),
        labelLarge = t.labelLarge,
    )
}

/** Always dark, whatever the phone setting. The root Surface sets white as the default text colour (without it Text falls back to black). */
@Composable
fun SpellbookTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = colors, typography = typography) {
        Surface(Modifier.fillMaxSize(), color = Bg, contentColor = Color.White, content = content)
    }
