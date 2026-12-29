package ir.voxly.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private val Neon = listOf(Color(0xFF4FE3F5), Color(0xFF9D91FF), Color(0xFFFF6B7A))

/** The app mark inside a turning light ring, like the launcher icon. The bars move faster while [active]. */
@Composable
fun VoxLogo(modifier: Modifier, active: Boolean = false) {
    val motion = rememberInfiniteTransition(label = "logo")
    val turn by motion.animateFloat(0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "ring")
    val phase by motion.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(if (active) 700 else 2400, easing = LinearEasing)), label = "bars")
    Canvas(modifier.semantics { contentDescription = "VoxLy" }) {
        val side = size.minDimension
        drawCircle(Color(0xFF0B0E26), side / 2)
        rotate(turn) {
            drawCircle(Brush.sweepGradient(Neon + Neon.first(), center), side / 2 - side * 0.03f, style = Stroke(side * 0.05f))
        }
        val bars = floatArrayOf(-.02f, .08f, .2f, .08f, -.02f) // bottom edge of each bar: a V
        val brush = Brush.linearGradient(Neon, Offset(side * .2f, side * .25f), Offset(side * .8f, side * .75f))
        bars.forEachIndexed { i, low ->
            val x = side * (0.26f + 0.12f * i)
            val grow = side * (if (active) 0.07f else 0.025f) * sin(phase + i * 1.3f)
            drawLine(brush, Offset(x, side * 0.36f - grow), Offset(x, side * (0.55f + low) + grow), side * 0.08f, StrokeCap.Round)
        }
    }
}

/**
 * The name in lettering drawn for this app, not a font: thick rounded strokes with a cyan and red echo,
 * and the tail of the y carries on as a sound wave under the whole word.
 */
@Composable
fun Wordmark(modifier: Modifier = Modifier.size(width = 141.dp, height = 52.dp)) {
    val motion = rememberInfiniteTransition(label = "word")
    val phase by motion.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "wave")
    Canvas(modifier.semantics { contentDescription = "VoxLy" }) {
        val u = size.height / 70f // drawn on a 190 x 70 grid
        val letters = Path().apply {
            moveTo(6 * u, 10 * u); lineTo(22 * u, 46 * u); lineTo(38 * u, 10 * u) // V
            addOval(Rect(Offset(61 * u, 34 * u), 12 * u)) // o
            moveTo(83 * u, 22 * u); cubicTo(95 * u, 27 * u, 97 * u, 41 * u, 109 * u, 46 * u) // x
            moveTo(109 * u, 22 * u); cubicTo(97 * u, 27 * u, 95 * u, 41 * u, 83 * u, 46 * u)
            moveTo(123 * u, 10 * u); lineTo(123 * u, 46 * u); lineTo(142 * u, 46 * u) // L
            moveTo(154 * u, 22 * u); lineTo(167 * u, 45 * u) // y
            moveTo(184 * u, 22 * u); lineTo(169 * u, 52 * u); quadraticTo(164 * u, 63 * u, 150 * u, 61 * u)
        }
        val tail = Path().apply {
            moveTo(150 * u, 61 * u)
            for (i in 1..72) {
                val t = i / 72f
                lineTo((150 - 144 * t) * u, (61 + 5 * sin(PI.toFloat() * t) * sin(t * 26f + phase)) * u)
            }
        }
        val pen = Stroke(7 * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        translate(-2.6f * u, 1.8f * u) { drawPath(letters, Neon[0], style = pen) }
        translate(2.6f * u, -1.8f * u) { drawPath(letters, Neon[2], style = pen) }
        drawPath(letters, Color.White, style = pen)
        drawPath(tail, Brush.horizontalGradient(Neon), style = Stroke(3 * u, cap = StrokeCap.Round))
    }
}
