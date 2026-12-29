@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package ir.voxly.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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

/** "VoxLy" with light sweeping through the letters. */
@Composable
fun Wordmark() {
    val motion = rememberInfiniteTransition(label = "word")
    val x by motion.animateFloat(0f, 600f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "sweep")
    val brush = Brush.linearGradient(
        listOf(Color.White, Neon[0], Neon[1], Neon[2], Color.White),
        start = Offset(x, 0f), end = Offset(x + 300f, 60f), tileMode = TileMode.Repeated,
    )
    Text(
        "VoxLy",
        style = MaterialTheme.typography.headlineSmall.copy(
            brush = brush, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
        ),
    )
}
