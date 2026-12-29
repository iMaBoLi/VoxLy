package ir.voxly.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** Three flowing lines that swell with the voice; a calm thread when quiet. */
@Composable
fun VoiceWave(level: Float, active: Boolean, modifier: Modifier) {
    val loudness by animateFloatAsState(level, spring(stiffness = 300f), label = "level")
    val phase = if (active) {
        val flow = rememberInfiniteTransition(label = "wave")
        val value by flow.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "phase")
        value
    } else {
        0f
    }
    val brush = Brush.horizontalGradient(listOf(VoiceCyan, VoiceViolet, VoiceCyan))
    Canvas(modifier) {
        for (layer in 0..2) {
            val height = (0.06f + loudness * 0.9f) * size.height / 2 * (1f - layer * 0.28f)
            val path = Path()
            val steps = 80
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val envelope = sin(PI * t).toFloat() // still at both ends
                val y = size.height / 2 + height * envelope * sin(t * (9f + layer * 3f) + phase * (layer + 1))
                if (i == 0) path.moveTo(0f, y) else path.lineTo(t * size.width, y)
            }
            drawPath(path, brush, alpha = 1f - layer * 0.35f, style = Stroke((3 - layer).dp.toPx()))
        }
    }
}

/** The record button. While recording, rings breathe outward and grow with the voice. */
@Composable
fun VoiceOrb(level: Float, recording: Boolean, enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val loudness by animateFloatAsState(level, spring(stiffness = 300f), label = "orb")
    val pulse = if (recording) {
        val beat = rememberInfiniteTransition(label = "pulse")
        val value by beat.animateFloat(0f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "ring")
        value
    } else {
        0f
    }
    Box(Modifier.size(128.dp), Alignment.Center) {
        if (recording) {
            Canvas(Modifier.size(128.dp)) {
                val core = 40.dp.toPx()
                drawCircle(RecordRed, radius = core + loudness * 20.dp.toPx(), alpha = 0.22f)
                drawCircle(RecordRed, radius = core + pulse * 24.dp.toPx(), alpha = (1f - pulse) * 0.6f, style = Stroke(2.dp.toPx()))
            }
        }
        val fill = when {
            !enabled -> SolidColor(MaterialTheme.colorScheme.surfaceContainerHighest)
            recording -> SolidColor(RecordRed)
            else -> Brush.linearGradient(listOf(VoiceViolet, RecordRed))
        }
        Box(
            Modifier.size(80.dp).clip(CircleShape).background(fill).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            Alignment.Center,
        ) { content() }
    }
}
