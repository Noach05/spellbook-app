package app.spellbook.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// The app's own ornament: corners scooped out like an old bookplate, a double line, and small diamond studs. All of
// it is drawn in code (no images), in the colours of the active theme.

/** Rectangle whose corners are quarter circles cut inwards, [inset] from the edges. */
private fun scoopPath(s: Size, r: Float, inset: Float = 0f): Path = Path().apply {
    val l = inset; val t = inset; val w = s.width - inset; val h = s.height - inset
    val c = r.coerceAtMost(minOf(s.width, s.height) / 3)
    fun corner(x: Float, y: Float, start: Float) = arcTo(Rect(Offset(x, y), c), start, -90f, false)
    moveTo(l + c, t)
    lineTo(w - c, t); corner(w, t, 180f)
    lineTo(w, h - c); corner(w, h, 270f)
    lineTo(l + c, h); corner(l, h, 0f)
    lineTo(l, t + c); corner(l, t, 90f)
    close()
}

class ScoopShape(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(scoopPath(size, with(density) { radius.toPx() }))
}

private fun DrawScope.diamond(at: Offset, r: Float, fill: Color, line: Color? = null) {
    val p = Path().apply { moveTo(at.x, at.y - r); lineTo(at.x + r, at.y); lineTo(at.x, at.y + r); lineTo(at.x - r, at.y); close() }
    drawPath(p, fill)
    if (line != null) drawPath(p, line, style = Stroke(1.dp.toPx()))
}

/** Double line with scooped corners. [studs]: diamonds in the corners and the middle of the top and bottom line. */
fun Modifier.ornateFrame(line: Color, radius: Dp = 10.dp, studs: Boolean = false): Modifier = drawWithContent {
    drawContent()
    val r = radius.toPx()
    val metal = Brush.linearGradient(listOf(line, line.copy(alpha = 0.45f), line, line.copy(alpha = 0.55f), line))
    drawPath(scoopPath(size, r, 0.75.dp.toPx()), metal, style = Stroke(1.5.dp.toPx()))
    drawPath(scoopPath(size, r, 4.dp.toPx()), line.copy(alpha = 0.35f), style = Stroke(0.75.dp.toPx()))
    if (studs) {
        val d = 2.5.dp.toPx()
        val c = r * 0.32f
        for (o in listOf(Offset(c, c), Offset(size.width - c, c), Offset(c, size.height - c), Offset(size.width - c, size.height - c))) diamond(o, d, line)
        for (y in listOf(0.75.dp.toPx(), size.height - 0.75.dp.toPx())) diamond(Offset(size.width / 2, y), d * 1.3f, Paper, line)
    }
}

/** Card with the ornate frame. [strong] uses gold and studs, for the main boxes. */
@Composable
fun FramedBox(
    modifier: Modifier = Modifier, strong: Boolean = false, onClick: (() -> Unit)? = null,
    padding: Dp = 12.dp, horizontalAlignment: Alignment.Horizontal = Alignment.Start, content: @Composable ColumnScope.() -> Unit,
) {
    val shape = remember { ScoopShape(10.dp) }
    Surface(
        modifier.ornateFrame(if (strong) Gold else Divider, studs = strong).clip(shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = shape, color = Paper,
    ) { Column(Modifier.padding(padding), horizontalAlignment = horizontalAlignment, content = content) }
}

// ---- Buttons ----
// Same names and parameters as Material's, so screens just call Button/OutlinedButton and get this look.

val PlateShape: Shape = CutCornerShape(7.dp)

/** Button plate: cut corners, an inner hairline, a stud at both ends on wide ones. Dips a little while pressed. */
@Composable
private fun Plate(
    onClick: () -> Unit, modifier: Modifier, enabled: Boolean, container: Color, content: Color, line: Color,
    padding: PaddingValues, minHeight: Dp, filled: Boolean, body: @Composable RowScope.() -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    val down by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) 0.96f else 1f, label = "press")
    CompositionLocalProvider(LocalContentColor provides content, LocalTextStyle provides MaterialTheme.typography.labelLarge) {
        Row(
            modifier.defaultMinSize(minHeight = minHeight).graphicsLayer { scaleX = scale; scaleY = scale }.clip(PlateShape)
                .background(Brush.verticalGradient(listOf(container, if (filled) container.copy(alpha = 0.82f) else container)))
                .drawWithContent {
                    drawContent()
                    val i = 2.5.dp.toPx(); val cut = 6.dp.toPx(); val w = size.width; val h = size.height
                    fun plate(d: Float) = Path().apply {
                        moveTo(d + cut, d); lineTo(w - d - cut, d); lineTo(w - d, d + cut); lineTo(w - d, h - d - cut)
                        lineTo(w - d - cut, h - d); lineTo(d + cut, h - d); lineTo(d, h - d - cut); lineTo(d, d + cut); close()
                    }
                    drawPath(plate(0.6.dp.toPx()), line, style = Stroke(1.2.dp.toPx()))
                    drawPath(plate(i + 0.6.dp.toPx()), line.copy(alpha = line.alpha * 0.35f), style = Stroke(0.6.dp.toPx()))
                    if (w > 110.dp.toPx()) for (x in listOf(0f, w)) diamond(Offset(x, h / 2), 3.dp.toPx(), line)
                }
                .clickable(press, ripple(), enabled, role = Role.Button, onClick = onClick).padding(padding),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = body,
        )
    }
}

@Composable
fun Button(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 8.dp), content: @Composable RowScope.() -> Unit,
) = Plate(onClick, modifier, enabled, if (enabled) colors.containerColor else TagBg, if (enabled) colors.contentColor else Muted,
    if (enabled) Gold else Line, contentPadding, 42.dp, enabled, content)

@Composable
fun OutlinedButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp), content: @Composable RowScope.() -> Unit,
) = Plate(onClick, modifier, enabled, Paper, if (enabled) colors.contentColor else Muted.copy(alpha = 0.6f),
    if (enabled) Divider else Line, contentPadding, 40.dp, false, content)

@Composable
fun SmallButton(text: String, onClick: () -> Unit, enabled: Boolean = true, color: Color = Red) =
    Plate(onClick, Modifier, enabled, Paper, if (enabled) color else Muted.copy(alpha = 0.6f), if (enabled) color.copy(alpha = 0.7f) else Line,
        PaddingValues(horizontal = 10.dp, vertical = 4.dp), 34.dp, false) { Text(text, style = MaterialTheme.typography.labelMedium) }

/** Button that is filled when selected, as wide as it can be. */
@Composable
fun ChoiceButton(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, side: Dp = 14.dp, content: @Composable () -> Unit) =
    Plate(onClick, modifier.fillMaxWidth(), enabled, if (selected) Red else Paper, if (selected) Color(0xFFFFF8EC) else Ink,
        if (selected) Gold else Divider, PaddingValues(horizontal = side, vertical = 9.dp), 40.dp, selected) { content() }

// ---- Marks ----

/** Spell slots and limited uses: a cut gem, filled when available. */
@Composable
fun Dot(filled: Boolean) = Box(Modifier.size(15.dp).drawWithContent {
    val c = Offset(size.width / 2, size.height / 2)
    diamond(c, size.width / 2 - 1.dp.toPx(), if (filled) Red else Color.Transparent, if (filled) Gold else Divider)
    if (filled) diamond(c - Offset(0f, 1.dp.toPx()), size.width / 6, Color.White.copy(alpha = 0.35f))
})

/** Proficiency: 0 an empty diamond, 1 filled, 2 (expertise) filled with a ring. */
@Composable
fun ProfMark(rank: Int) = Box(Modifier.size(16.dp).drawWithContent {
    val c = Offset(size.width / 2, size.height / 2)
    if (rank == 2) diamond(c, size.width / 2, Color.Transparent, Gold)
    diamond(c, size.width / 3.2f, if (rank > 0) Red else Color.Transparent, if (rank > 0) Gold else Divider)
})

/** Ability score tile: name, big modifier, and the score on a six-sided plate set into the bottom of the frame. */
@Composable
fun AbilityTile(name: String, bonus: String, score: Int, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        FramedBox(Modifier.fillMaxWidth().padding(bottom = 12.dp), strong = true, onClick = onClick, padding = 8.dp, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(name.uppercase(), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelSmall, fontFamily = Heading, color = Red, maxLines = 1)
            Text(bonus, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.headlineLarge)
        }
        Surface(shape = CutCornerShape(50), color = Bar, border = BorderStroke(1.2.dp, Gold)) {
            Text("$score", Modifier.padding(horizontal = 16.dp, vertical = 3.dp), style = MaterialTheme.typography.labelLarge, color = OnBar)
        }
    }

/** Rule under headings: a diamond, then a double line that fades out. */
fun Modifier.headingRule(color: Color): Modifier = drawWithContent {
    drawContent()
    val y = size.height / 2
    val r = 3.dp.toPx()
    diamond(Offset(r, y), r, color)
    drawRect(Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.5f), Color.Transparent)), Offset(r * 3, y - 0.75.dp.toPx()), Size(size.width - r * 3, 1.5.dp.toPx()))
    drawRect(Brush.horizontalGradient(listOf(color.copy(alpha = 0.5f), Color.Transparent)), Offset(r * 3, y + 2.dp.toPx()), Size(size.width * 0.5f, 0.75.dp.toPx()))
}
