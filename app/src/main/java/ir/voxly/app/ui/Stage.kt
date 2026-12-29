package ir.voxly.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The stage the words appear on. A light travels round its edge, two soft glows drift behind the text,
 * listening sends sparks upward with the voice, and [working] sweeps a scan line across.
 * [empty] shows breathing rings that invite a tap.
 */
@Composable
fun Stage(
    level: Float, listening: Boolean, working: Boolean, empty: Boolean, moving: Boolean,
    modifier: Modifier, content: @Composable () -> Unit,
) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(moving) {
        while (moving) withFrameNanos { time = (it % 1_000_000_000_000L) / 1e9f }
    }
    val voice by animateFloatAsState(if (listening) level else 0f, spring(stiffness = 300f), label = "stage")
    val shape = RoundedCornerShape(30.dp)
    val cyan = VoiceCyan
    val violet = VoiceViolet
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f))) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            fun glow(color: Color, center: Offset, radius: Float, alpha: Float) =
                drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center, radius), radius, center)
            glow(violet, Offset(w * (0.5f + 0.4f * cos(time * 0.4f)), h * 0.15f), w * 0.6f, 0.16f + 0.2f * voice)
            glow(cyan, Offset(w * (0.5f - 0.4f * cos(time * 0.3f)), h * 0.9f), w * 0.55f, 0.12f + 0.2f * voice)
            if (listening) {
                for (i in 0 until 22) {
                    val p = (time * (0.12f + (i % 5) * 0.03f) + i * 0.137f) % 1f
                    val x = w * ((i * 0.618f) % 1f) + 10.dp.toPx() * sin(time * 2 + i)
                    drawCircle(
                        if (i % 2 == 0) cyan else RecordRed,
                        (1.5f + (i % 3) + 4f * voice).dp.toPx(), Offset(x, h * (1 - p)), alpha = 0.55f * (1 - p),
                    )
                }
            }
            if (working) {
                val y = h * (0.5f - 0.5f * cos(time * 3))
                drawRect(
                    Brush.verticalGradient(listOf(Color.Transparent, cyan.copy(alpha = 0.35f), Color.Transparent), y - 40.dp.toPx(), y + 40.dp.toPx()),
                    Offset(0f, y - 40.dp.toPx()), Size(w, 80.dp.toPx()),
                )
            }
            if (empty) {
                val center = Offset(w / 2, h * 0.62f)
                for (i in 0..3) {
                    val p = (time * 0.35f + i / 4f) % 1f
                    drawCircle(violet, (18 + 80 * p).dp.toPx(), center, alpha = 0.5f * (1 - p), style = Stroke(1.5.dp.toPx()))
                }
                for (i in -3..3) {
                    val tall = (6 + 14 * (0.5f + 0.5f * sin(time * 3 + i * 0.8f))).dp.toPx()
                    val x = center.x + i * 8.dp.toPx()
                    drawRoundRect(
                        if (i % 2 == 0) violet else cyan,
                        Offset(x - 2.dp.toPx(), center.y - tall / 2), Size(4.dp.toPx(), tall), CornerRadius(4.dp.toPx()),
                    )
                }
            }
        }
        content()
        // The edge, drawn last: a turning sweep of colour clipped to a thin frame.
        Canvas(Modifier.fillMaxSize()) {
            val line = (if (listening) 2.5f + 2.5f * voice else 1.8f).dp.toPx()
            val corner = 30.dp.toPx()
            val outer = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner))) }
            val inner = Path().apply {
                addRoundRect(RoundRect(line, line, size.width - line, size.height - line, CornerRadius(corner - line)))
            }
            val colors = if (listening) listOf(RecordRed, violet, cyan, Color.White, RecordRed)
            else listOf(violet.copy(alpha = 0.25f), cyan, violet.copy(alpha = 0.25f), RecordRed.copy(alpha = 0.8f), violet.copy(alpha = 0.25f))
            clipPath(Path.combine(PathOperation.Difference, outer, inner)) {
                rotate((time * if (listening || working) 140f else 35f) % 360) {
                    drawCircle(Brush.sweepGradient(colors, center), hypot(size.width, size.height) / 2)
                }
            }
        }
    }
}
