package ir.voxly.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos

/**
 * The transcript surface with a subtle voice-reactive blue tint and a restrained listening indicator.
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
    val shape = RoundedCornerShape(24.dp)
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    Box(
        modifier.clip(shape).background(colors.surfaceContainer)
            .border(1.dp, if (listening) accent.copy(alpha = 0.6f) else colors.outlineVariant.copy(alpha = 0.7f), shape),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w * (0.8f + 0.04f * cos(time * 0.3f)), h * 0.08f)
            val radius = w * 0.7f
            drawCircle(
                Brush.radialGradient(listOf(accent.copy(alpha = 0.035f + 0.07f * voice), Color.Transparent), center, radius),
                radius,
                center,
            )
            if (listening) {
                val baseline = h * 0.86f
                for (i in -4..4) {
                    val amplitude = (3f + 10f * voice) * (1f - kotlin.math.abs(i) / 5f)
                    val x = w / 2 + i * 12.dp.toPx()
                    drawRoundRect(
                        accent.copy(alpha = 0.14f),
                        Offset(x - 2.dp.toPx(), baseline - amplitude),
                        Size(4.dp.toPx(), amplitude * 2),
                        CornerRadius(4.dp.toPx()),
                    )
                }
            }
            if (working) {
                val y = h * (0.5f - 0.5f * cos(time * 3))
                drawRect(
                    Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.12f), Color.Transparent), y - 40.dp.toPx(), y + 40.dp.toPx()),
                    Offset(0f, y - 40.dp.toPx()), Size(w, 80.dp.toPx()),
                )
            }
            if (empty) {
                val center = Offset(w / 2, h * 0.62f)
                for (i in 0..3) {
                    val p = (time * 0.35f + i / 4f) % 1f
                    drawCircle(accent, (18 + 65 * p).dp.toPx(), center, alpha = 0.14f * (1 - p), style = Stroke(1.5.dp.toPx()))
                }
            }
        }
        content()
    }
}
