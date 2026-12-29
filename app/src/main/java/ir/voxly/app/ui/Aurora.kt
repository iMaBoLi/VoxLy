package ir.voxly.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos

/** Coloured light behind the screens: still when quiet, drifting and swelling while you speak. */
@Composable
fun Aurora(level: Float, active: Boolean, modifier: Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val loudness by animateFloatAsState(level, spring(stiffness = 120f), label = "aurora")
    val phase = if (active) {
        val drift = rememberInfiniteTransition(label = "drift")
        val value by drift.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "angle")
        value
    } else {
        0f
    }
    Canvas(modifier) {
        val radius = size.width * (0.8f + loudness * 0.2f)
        val center = Offset(size.width * (0.92f + 0.025f * cos(phase)), size.height * 0.16f)
        val colors = listOf(accent.copy(alpha = 0.035f + loudness * 0.04f), Color.Transparent)
        drawCircle(Brush.radialGradient(colors, center, radius), radius, center)
    }
}
