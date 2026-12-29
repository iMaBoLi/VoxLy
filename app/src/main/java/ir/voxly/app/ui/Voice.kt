package ir.voxly.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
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
    val colors = MaterialTheme.colorScheme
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
        val spectrum = listOf(colors.primary.copy(alpha = 0.3f), colors.primary, colors.secondary, colors.primary, colors.primary.copy(alpha = 0.3f))
        for (layer in 0..1) {
            val ribbon = Path()
            val height = middle * (0.18f + heard[0] * 0.7f) * (1f - layer * 0.35f)
            for (i in 0..60) {
                val t = i / 60f
                val y = middle + height * sin(PI.toFloat() * t) * sin(t * (10f + 4 * layer) + time * (3f + layer * 2f))
                if (i == 0) ribbon.moveTo(0f, y) else ribbon.lineTo(t * size.width, y)
            }
            drawPath(ribbon, Brush.horizontalGradient(spectrum), alpha = 0.32f - layer * 0.12f, style = Stroke(2.dp.toPx()))
        }
        val step = size.width / (BARS * 2)
        val width = step * 0.55f
        val brush = Brush.horizontalGradient(spectrum)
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

/**
 * The record button. Ready: a quiet blue ring breathes. Listening: subdued coral ripples show recording.
 * [finishing] keeps the pulse visible until the transcript is finalized.
 */
@Composable
fun VoiceOrb(
    level: Float, recording: Boolean, finishing: Boolean, enabled: Boolean,
    onClick: () -> Unit, content: @Composable () -> Unit,
) {
    val loudness by animateFloatAsState(level, spring(stiffness = 300f), label = "orb")
    val colors = MaterialTheme.colorScheme
    val motion = rememberInfiniteTransition(label = "orb")
    val pulse by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(if (finishing) 700 else 1800, easing = LinearEasing)), label = "pulse")
    Box(Modifier.size(120.dp), Alignment.Center) {
        Canvas(Modifier.size(120.dp)) {
            val core = 44.dp.toPx()
            val room = size.minDimension / 2 - core
            if (recording) {
                drawCircle(RecordRed, core + loudness * room, alpha = 0.28f)
                for (k in 0..2) {
                    val p = (pulse + k / 3f) % 1f
                    drawCircle(RecordRed, core + p * room, alpha = (1f - p) * 0.35f, style = Stroke(2.dp.toPx()))
                }
            } else if (enabled || finishing) {
                val radius = core + 5.dp.toPx() + 1.5.dp.toPx() * sin(pulse * 2 * PI.toFloat())
                drawCircle(colors.primary.copy(alpha = 0.38f), radius, style = Stroke(2.dp.toPx()))
            }
        }
        val fill = when {
            !enabled -> SolidColor(colors.surfaceContainerHighest)
            recording -> SolidColor(RecordRed)
            else -> SolidColor(colors.primary)
        }
        Box(
            Modifier.size(88.dp).pressable(enabled, onClick = onClick).clip(CircleShape).background(fill),
            Alignment.Center,
        ) { content() }
    }
}
