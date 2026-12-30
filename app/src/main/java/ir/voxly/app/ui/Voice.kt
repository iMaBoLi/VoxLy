package ir.voxly.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private const val BARS = 26

/**
 * A live spectrum: loudness enters in the middle and travels to both edges as mirrored, glowing bars,
 * over two liquid ribbons. When quiet, a slow ripple.
 */
@Composable
fun VoiceWave(level: Float, active: Boolean, modifier: Modifier) {
    val heard = remember { mutableStateListOf<Float>().apply { repeat(BARS) { add(0f) } } }
    var time by remember { mutableFloatStateOf(0f) }
    val current by rememberUpdatedState(level)
    LaunchedEffect(active) {
        if (!active) for (i in heard.indices) heard[i] = 0f
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                time = (now % 1_000_000_000_000L) / 1e9f
                if (active && now - last > 45_000_000L) {
                    heard.removeAt(heard.lastIndex)
                    heard.add(0, current)
                    last = now
                }
            }
        }
    }
    Canvas(modifier) {
        val middle = size.height / 2
        val colors = listOf(RecordRed, VoiceViolet, VoiceCyan, VoiceViolet, RecordRed)
        for (layer in 0..1) {
            val ribbon = Path()
            val height = middle * (0.18f + heard[0] * 0.7f) * (1f - layer * 0.35f)
            for (i in 0..60) {
                val t = i / 60f
                val y = middle + height * sin(PI.toFloat() * t) * sin(t * (10f + 4 * layer) + time * (3f + layer * 2f))
                if (i == 0) ribbon.moveTo(0f, y) else ribbon.lineTo(t * size.width, y)
            }
            drawPath(ribbon, Brush.horizontalGradient(colors), alpha = 0.5f - layer * 0.2f, style = Stroke(2.dp.toPx()))
        }
        val step = size.width / (BARS * 2)
        val width = step * 0.55f
        val brush = Brush.horizontalGradient(colors)
        for (i in 0 until BARS) {
            val idle = 0.05f + 0.05f * abs(sin(time * 2f - i * 0.35f))
            val value = if (active) maxOf(idle, heard[i] * (0.65f + 0.35f * abs(sin(i * 1.7f + time * 9f)))) else idle
            val height = maxOf(width, size.height * value * (1f - i / (BARS * 1.4f)))
            for (x in floatArrayOf(size.width / 2 + i * step, size.width / 2 - (i + 1) * step)) {
                val left = x + (step - width) / 2
                drawRoundRect(brush, Offset(left - 2.dp.toPx(), middle - height / 2 - 2.dp.toPx()),
                    Size(width + 4.dp.toPx(), height + 4.dp.toPx()), CornerRadius(width), alpha = 0.18f)
                drawRoundRect(brush, Offset(left, middle - height / 2), Size(width, height), CornerRadius(width / 2))
            }
        }
    }
}
