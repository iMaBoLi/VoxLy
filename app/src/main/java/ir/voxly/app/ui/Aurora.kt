package ir.voxly.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Coloured light behind the screens: still when quiet, drifting and swelling while you speak. */
@Composable
fun Aurora(level: Float, active: Boolean, modifier: Modifier) {
    val loudness by animateFloatAsState(level, spring(stiffness = 120f), label = "aurora")
    val phase = if (active) {
        val drift = rememberInfiniteTransition(label = "drift")
        val value by drift.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "angle")
        value
    } else {
        0f
    }
    Canvas(modifier) {
        fun glow(color: Color, x: Float, y: Float, turn: Float) {
            val radius = size.width * (0.7f + loudness * 0.35f)
            val center = Offset(size.width * (x + 0.08f * cos(phase + turn)), size.height * (y + 0.05f * sin(phase + turn)))
            val colors = listOf(color.copy(alpha = 0.16f + loudness * 0.14f), Color.Transparent)
            drawCircle(Brush.radialGradient(colors, center, radius), radius, center)
        }
        glow(VoiceViolet, 0.05f, 0.12f, 0f)
        glow(VoiceCyan, 1f, 0.45f, 2f)
        glow(RecordRed, 0.3f, 1f, 4f)
    }
}
