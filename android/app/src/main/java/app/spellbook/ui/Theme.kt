package app.spellbook.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Two palettes in a tabletop style. Dark: a worn leather tome (default). Light: parchment with the red-brown
// headings and gold rules of a printed rulebook. Every colour below is read through ThemeState, so switching the
// setting recomposes the whole app.

/** Which palette is active. Set by SpellbookTheme from the user's setting. */
object ThemeState { var dark by mutableStateOf(true) }

private fun pick(dark: Long, light: Long) = Color(if (ThemeState.dark) dark else light)

/** Accent: headings, primary buttons, filled slot dots. */
val Red: Color get() = pick(0xFFD9482B, 0xFF922610)
val Bg: Color get() = pick(0xFF17130F, 0xFFF3E7CE)
/** Cards and dialogs. */
val Paper: Color get() = pick(0xFF241E18, 0xFFFBF4E2)
/** Top bar and the hero panel on the Stats tab. */
val Bar: Color get() = pick(0xFF0F0C09, 0xFF58180D)
/** Text on [Bar]. */
val OnBar: Color get() = pick(0xFFF3E7CE, 0xFFF8EED8)
val Line: Color get() = pick(0xFF4A3B2A, 0xFFD6BE8A)
val Divider: Color get() = pick(0xFF6B5636, 0xFFB8955A)
/** Gold trim: borders of ability tiles, rules under headings. */
val Gold: Color get() = pick(0xFFC9A44C, 0xFF9C7A2B)
/** Main text. */
val Ink: Color get() = pick(0xFFF1E6D2, 0xFF2B1D12)
val Muted: Color get() = pick(0xFFB3A48C, 0xFF6A5641)
val TagBg: Color get() = pick(0xFF3A3026, 0xFFEADBB8)
val Warn: Color get() = pick(0xFFFFA726, 0xFFB26A00)
val Danger: Color get() = pick(0xFFF44336, 0xFFB3261E)
val ErrorBg: Color get() = pick(0xFF3B1E1A, 0xFFF6D5CC)

/** Headings: a serif like a printed rulebook (the system serif, Noto Serif on most phones). */
val Heading = FontFamily.Serif

private val head = TextStyle(fontFamily = Heading, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)

private val typography = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.merge(head),
        headlineMedium = t.headlineMedium.merge(head),
        headlineSmall = t.headlineSmall.merge(head),
        titleLarge = t.titleLarge.merge(head),
        titleMedium = t.titleMedium.merge(head),
        titleSmall = t.titleSmall.merge(head).copy(letterSpacing = 1.5.sp),
    )
}

/** [dark] picks the palette. The root Surface makes [Ink] the default text colour. */
@Composable
fun SpellbookTheme(dark: Boolean, content: @Composable () -> Unit) {
    ThemeState.dark = dark
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = Red, onPrimary = Color(0xFFFFF8EC),
        secondary = Gold, onSecondary = Ink,
        background = Bg, onBackground = Ink,
        surface = Paper, onSurface = Ink,
        surfaceVariant = Paper, onSurfaceVariant = Muted,
        surfaceContainer = Paper, surfaceContainerHigh = Paper, surfaceContainerHighest = Paper,
        surfaceContainerLow = Paper, surfaceContainerLowest = Bg,
        outline = Divider, outlineVariant = Line,
        error = Danger,
    )
    MaterialTheme(colorScheme = colors, typography = typography) {
        Surface(Modifier.fillMaxSize(), color = Bg, contentColor = Ink, content = content)
    }
}
