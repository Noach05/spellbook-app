package app.spellbook.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** What the animation shows: a spell of a school, or a new level. */
private sealed interface Fx {
    data class Cast(val name: String, val school: String) : Fx
    data class Level(val level: Int) : Fx
}

/**
 * Short animations over the whole app: a magic circle when casting, golden rays when levelling up. They never block
 * touches. Turning animations off in Android's accessibility settings skips them.
 */
class MagicFx {
    private var now by mutableStateOf<Fx?>(null)
    private var serial by mutableIntStateOf(0)
    fun cast(name: String, school: String) { now = Fx.Cast(name, school); serial++ }
    fun levelUp(level: Int) { now = Fx.Level(level); serial++ }

    @Composable
    internal fun Overlay() {
        val fx = now ?: return
        key(serial) {
            val t = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                t.animateTo(1f, tween(if (fx is Fx.Cast) 1100 else 2200, easing = LinearEasing))
                now = null
            }
            when (fx) {
                is Fx.Cast -> CastCircle(fx, t.value)
                is Fx.Level -> LevelBurst(fx.level, t.value)
            }
        }
    }
}

val LocalFx = staticCompositionLocalOf { MagicFx() }

@Composable
fun WithMagic(content: @Composable () -> Unit) {
    val fx = remember { MagicFx() }
    CompositionLocalProvider(LocalFx provides fx) { Box(Modifier.fillMaxSize()) { content(); fx.Overlay() } }
}

private fun easeOut(t: Float) = 1 - (1 - t) * (1 - t) * (1 - t)
/** 0 to 1 in the first [a] of the animation, back to 0 in the last [b]. */
private fun fade(t: Float, a: Float, b: Float) = minOf(1f, t / a, (1 - t) / b).coerceIn(0f, 1f)

/** Colour and number of points of the star in the circle, per school. */
private fun schoolLook(school: String): Pair<Color, Int> = when (school) {
    "Abjuration" -> Color(0xFF5AA9E6) to 6
    "Conjuration" -> Color(0xFFE6B450) to 5
    "Divination" -> Color(0xFFC9D6E8) to 8
    "Enchantment" -> Color(0xFFE77FB3) to 7
    "Evocation" -> Color(0xFFF0642E) to 3
    "Illusion" -> Color(0xFF9B7BE8) to 4
    "Necromancy" -> Color(0xFF6FCB7F) to 5
    "Transmutation" -> Color(0xFF4FC7B0) to 4
    else -> Color(0xFFE6B450) to 6
}

private fun at(c: Offset, r: Float, deg: Float) = Offset(c.x + r * cos(deg * PI.toFloat() / 180), c.y + r * sin(deg * PI.toFloat() / 180))

private fun DrawScope.polygon(c: Offset, r: Float, n: Int, turn: Float, color: Color, width: Float) {
    val p = Path()
    for (j in 0..n) at(c, r, turn + 360f * j / n).let { if (j == 0) p.moveTo(it.x, it.y) else p.lineTo(it.x, it.y) }
    drawPath(p, color, style = Stroke(width))
}

private class Spark(val angle: Float, val speed: Float, val size: Float, val delay: Float)
private fun sparks(n: Int) = List(n) { Spark(Random.nextFloat() * 360, 0.5f + Random.nextFloat(), 1.5f + Random.nextFloat() * 2.5f, Random.nextFloat() * 0.3f) }

@Composable
private fun CastCircle(fx: Fx.Cast, t: Float) {
    val (color, points) = schoolLook(fx.school)
    val sparks = remember { sparks(28) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val a = fade(t, 0.15f, 0.35f)
            val r = size.minDimension * 0.34f * (0.55f + 0.45f * easeOut(minOf(1f, t * 1.8f)))
            val line = 2.dp.toPx()
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.35f * a), Color.Transparent), c, r * 1.5f), r * 1.5f, c)
            drawCircle(color.copy(alpha = a), r, c, style = Stroke(line))
            drawCircle(color.copy(alpha = a * 0.6f), r * 0.86f, c, style = Stroke(line / 2))
            rotate(t * 120, c) {
                for (j in 0 until 24) drawLine(color.copy(alpha = a * 0.8f), at(c, r * 0.88f, j * 15f), at(c, r * (if (j % 3 == 0) 0.98f else 0.93f), j * 15f), line / 1.5f)
                polygon(c, r * 0.84f, points, -90f, color.copy(alpha = a), line)
            }
            rotate(-t * 160, c) { polygon(c, r * 0.84f, points, -90f + 180f / points, color.copy(alpha = a * 0.7f), line) }
            for (s in sparks) {
                val u = ((t - 0.25f - s.delay) / 0.6f).coerceIn(0f, 1f)
                if (u > 0f && u < 1f) drawCircle(color.copy(alpha = 1 - u), s.size.dp.toPx() * (1 - u * 0.5f), at(c, r * (0.9f + s.speed * easeOut(u)), s.angle))
            }
        }
        Text(fx.name, Modifier.graphicsLayer { alpha = fade(t, 0.2f, 0.3f) }, fontFamily = Heading, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge.copy(shadow = Shadow(Color.Black, blurRadius = 16f)), color = Color.White)
    }
}

@Composable
private fun LevelBurst(level: Int, t: Float) {
    val gold = Color(0xFFE9C46A)
    val dark = Color(0xFF2A1D0E)
    val sparks = remember { sparks(46) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val a = fade(t, 0.12f, 0.3f)
            drawRect(Color.Black.copy(alpha = 0.55f * a))
            val far = maxOf(1f, size.maxDimension * 0.75f * easeOut(minOf(1f, t * 2)))
            rotate(t * 35, c) {
                for (j in 0 until 14) {
                    val turn = j * 360f / 14
                    val p = Path().apply { moveTo(c.x, c.y); at(c, far, turn - 4).let { lineTo(it.x, it.y) }; at(c, far, turn + 4).let { lineTo(it.x, it.y) }; close() }
                    drawPath(p, Brush.radialGradient(listOf(gold.copy(alpha = 0.55f * a), Color.Transparent), c, far))
                }
            }
            val r = size.minDimension * 0.27f
            drawCircle(dark.copy(alpha = 0.9f * a), r, c)
            drawCircle(gold.copy(alpha = a), r, c, style = Stroke(3.dp.toPx()))
            drawCircle(gold.copy(alpha = a * 0.5f), r * 0.92f, c, style = Stroke(1.dp.toPx()))
            // One mark per level around the rim, lit one after the other
            for (j in 0 until 20) {
                val lit = j < level && t > 0.15f + j * 0.015f
                drawCircle(gold.copy(alpha = a * (if (lit) 1f else 0.25f)), (if (lit) 3.5f else 2f).dp.toPx(), at(c, r * 1.1f, -90f + j * 18f))
            }
            for (s in sparks) {
                val u = ((t - s.delay) / 0.7f).coerceIn(0f, 1f)
                if (u > 0f && u < 1f) drawCircle(gold.copy(alpha = (1 - u) * 0.9f), s.size.dp.toPx(),
                    Offset(c.x + (s.angle / 360 - 0.5f) * size.width, size.height * (1f - 0.9f * u * s.speed)))
            }
        }
        val pop = 0.5f + 0.5f * easeOut(minOf(1f, t * 3.5f))
        Column(Modifier.graphicsLayer { alpha = fade(t, 0.12f, 0.25f); scaleX = pop; scaleY = pop }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("LEVEL", style = MaterialTheme.typography.titleLarge, fontFamily = Heading, color = gold)
            Text("$level", style = MaterialTheme.typography.displayLarge, fontFamily = Heading, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}
