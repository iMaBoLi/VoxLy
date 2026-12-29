package ir.voxly.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** A simple waveform mark in the current blue accent. */
@Composable
fun VoxLogo(modifier: Modifier, active: Boolean = false) {
    val accent = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.primaryContainer
    Canvas(modifier.semantics { contentDescription = "VoxLy" }) {
        val side = size.minDimension
        drawCircle(background, side / 2)
        drawCircle(accent.copy(alpha = 0.25f), side / 2, style = Stroke(side * 0.035f))
        val bars = floatArrayOf(0.27f, 0.46f, 0.7f, 0.46f, 0.27f)
        bars.forEachIndexed { i, height ->
            val x = side * (0.26f + 0.12f * i)
            val scale = if (active && i == 2) 1.2f else 1f
            drawLine(accent, Offset(x, side * (0.5f - height * scale / 2)), Offset(x, side * (0.5f + height * scale / 2)), side * 0.08f, StrokeCap.Round)
        }
    }
}

/** The app name drawn as a quiet, single-color wordmark. */
@Composable
fun Wordmark(modifier: Modifier = Modifier.size(width = 141.dp, height = 52.dp)) {
    val accent = MaterialTheme.colorScheme.primary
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
                lineTo((150 - 144 * t) * u, (61 + 3 * kotlin.math.sin(kotlin.math.PI.toFloat() * t)) * u)
            }
        }
        val pen = Stroke(7 * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(letters, accent, style = pen)
        drawPath(tail, accent.copy(alpha = 0.65f), style = Stroke(3 * u, cap = StrokeCap.Round))
    }
}
