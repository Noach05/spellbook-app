package app.spellbook.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A point in a 1 x 1 box, y downwards. */
typealias DiePoint = Pair<Float, Float>

/** How a die looks from the front: its [outline], the [edges] between its faces, and where the number goes ([textY]) and how big ([textSize]). */
data class DieShape(
    val outline: List<DiePoint>,
    val edges: List<Pair<DiePoint, DiePoint>> = emptyList(),
    val textY: Float = 0.5f,
    val textSize: Float = 0.36f,
)

private fun p(x: Double, y: Double): DiePoint = x.toFloat() to y.toFloat()

/** [n] points around the middle at radius [r], the first one straight up (or turned by [turn] degrees). */
private fun ring(n: Int, r: Double, turn: Double = 0.0): List<DiePoint> = List(n) { i ->
    val a = (i * 360.0 / n + turn) * PI / 180
    p(0.5 + r * sin(a), 0.5 - r * cos(a))
}

private val D4 = DieShape(listOf(p(0.5, 0.05), p(0.98, 0.88), p(0.02, 0.88)), textY = 0.62f)
private val D6 = DieShape(listOf(p(0.1, 0.1), p(0.9, 0.1), p(0.9, 0.9), p(0.1, 0.9)), textSize = 0.44f)
private val D8 = listOf(p(0.5, 0.01), p(0.95, 0.64), p(0.5, 0.99), p(0.05, 0.64)).let { (top, right, bottom, left) ->
    DieShape(listOf(top, right, bottom, left), listOf(left to right), textY = 0.43f, textSize = 0.34f)
}
private val D10 = run {
    val top = p(0.5, 0.02); val right = p(0.97, 0.45); val lowRight = p(0.97, 0.58); val bottom = p(0.5, 0.98); val lowLeft = p(0.03, 0.58); val left = p(0.03, 0.45)
    val r = p(0.79, 0.6); val l = p(0.21, 0.6); val b = p(0.5, 0.74)
    DieShape(listOf(top, right, lowRight, bottom, lowLeft, left), listOf(top to r, top to l, l to b, b to r, r to lowRight, l to lowLeft, b to bottom), textY = 0.47f, textSize = 0.32f)
}
private val D12 = run {
    val out = ring(10, 0.49); val inner = ring(5, 0.32)
    DieShape(out, inner.indices.flatMap { i -> listOf(inner[i] to inner[(i + 1) % 5], inner[i] to out[i * 2]) }, textY = 0.51f, textSize = 0.32f)
}
private val D20 = run {
    val out = ring(6, 0.49); val (t, r, l) = ring(3, 0.31).let { Triple(it[0], it[1], it[2]) }
    DieShape(out, listOf(t to r, r to l, l to t, t to out[0], t to out[1], t to out[5], r to out[1], r to out[2], r to out[3], l to out[3], l to out[4], l to out[5]),
        textY = 0.52f, textSize = 0.26f)
}

/** The shape of a die with [sides] sides; a percentile die looks like a d10. */
fun dieShape(sides: Int): DieShape = when (sides) {
    4 -> D4
    6 -> D6
    8 -> D8
    10, 100 -> D10
    12 -> D12
    20 -> D20
    else -> D6
}
