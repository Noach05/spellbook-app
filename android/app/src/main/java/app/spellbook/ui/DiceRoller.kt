package app.spellbook.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.spellbook.core.D20Mod
import app.spellbook.core.Dice
import app.spellbook.core.DiceExpr
import app.spellbook.core.Die
import app.spellbook.core.DiePoint
import app.spellbook.core.RollResult
import app.spellbook.core.dieShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Shows dice rolls. Screens call [roll]; the dialog animates the dice, then shows the total. */
class DiceRoller {
    var current by mutableStateOf<RollResult?>(null)
        private set
    /** Bumps on every roll so the same result object animates again. */
    var serial by mutableIntStateOf(0)
        private set

    fun show(r: RollResult) { current = r; serial++ }
    fun dismiss() { current = null }

    /** A D20 Test with its modifiers (Bless dice, advantage, Exhaustion are in [m]; [bonus] already includes m.flat). */
    fun d20(label: String, bonus: Int, m: D20Mod = D20Mod()) {
        if (m.autoFail) { show(RollResult("$label: automatic failure", emptyList(), 0, "auto-fail")); return }
        show(Dice.d20(label, bonus, m.dice, m.adv, m.dis, m.min))
    }

    fun damage(label: String, e: DiceExpr, crit: Boolean = false) =
        show(Dice.roll(if (crit) "$label (critical)" else label, if (crit) e.doubled() else e))
}

val LocalRoller = staticCompositionLocalOf { DiceRoller() }

/** Provides a [DiceRoller] to [content] and shows its dialog. [after] adds what can follow the roll below the total. */
@Composable
fun WithDice(after: @Composable (RollResult) -> Unit = {}, content: @Composable () -> Unit) {
    val roller = remember { DiceRoller() }
    CompositionLocalProvider(LocalRoller provides roller) {
        content()
        roller.current?.let { RollDialog(it, roller.serial, roller::dismiss, after) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RollDialog(r: RollResult, serial: Int, onDismiss: () -> Unit, after: @Composable (RollResult) -> Unit) {
    // Tumble: faces show random numbers while they spin, then settle on the real values.
    var settled by remember(serial) { mutableStateOf(false) }
    var tick by remember(serial) { mutableIntStateOf(0) }
    val spin = remember(serial) { Animatable(0f) }
    LaunchedEffect(serial) {
        launch { spin.animateTo(720f, tween(750, easing = FastOutSlowInEasing)) }
        repeat(12) { delay(55); tick++ }
        settled = true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(r.label) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (r.dice.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((j, d) in r.dice.withIndex()) {
                        val shown = if (settled) d.value else Random(tick * 31 + j).nextInt(1, d.sides + 1)
                        DieFace(d, shown, if (settled) 0f else spin.value + j * 37f, settled)
                    }
                }
                Text(r.expr, style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center)
                if (settled) {
                    Text("${r.total}", style = MaterialTheme.typography.displayMedium, fontFamily = Heading, fontWeight = FontWeight.Bold, color = Red)
                    when {
                        r.crit -> Text("Natural 20!", color = Gold, fontWeight = FontWeight.Bold)
                        r.fumble -> Text("Natural 1", color = Danger, fontWeight = FontWeight.Bold)
                    }
                    key(serial) { after(r) }
                } else Text("…", style = MaterialTheme.typography.displayMedium, color = Muted)
            }
        },
        confirmButton = { Button(onDismiss) { Text("OK") } },
        dismissButton = { TextButton(onDismiss) { Text("Close") } },
    )
}

private val DIE_SIZE = 64.dp

/** One die in its own shape (d4 triangle, d6 square, d8 diamond...), showing [value]. */
@Composable
private fun DieFace(d: Die, value: Int, angle: Float, settled: Boolean) {
    val shape = dieShape(d.sides)
    val line = if (d.sides == 20) Gold else Red
    val fill = if (d.negative) Danger.copy(alpha = 0.15f) else Paper
    val text = (if (d.negative) "-" else "") + value
    Column(Modifier.alpha(if (d.dropped && settled) 0.4f else 1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(DIE_SIZE).rotate(angle).scale(if (settled) 1f else 0.9f)) {
            Canvas(Modifier.fillMaxSize()) {
                fun at(p: DiePoint) = Offset(p.first * size.width, p.second * size.height)
                val outline = Path().apply {
                    shape.outline.forEachIndexed { i, p -> at(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
                    close()
                }
                drawPath(outline, fill)
                for ((a, b) in shape.edges) drawLine(line.copy(alpha = 0.4f), at(a), at(b), 1.dp.toPx())
                drawPath(outline, line, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
            }
            // Centred on the face that shows the number; long numbers are drawn smaller. Sized in dp: it has to fit the die
            val size = with(LocalDensity.current) { (DIE_SIZE * shape.textSize * (if (text.length > 2) 0.75f else 1f)).toSp() }
            Text(text, Modifier.align(BiasAlignment(0f, shape.textY * 2 - 1)), fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold,
                textDecoration = if (d.dropped && settled) TextDecoration.LineThrough else null)
        }
        Text("d${d.sides}", style = MaterialTheme.typography.labelSmall, color = Muted)
    }
}
