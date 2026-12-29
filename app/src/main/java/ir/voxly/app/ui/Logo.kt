package ir.voxly.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.sin

private const val BUBBLE = "M46,30H62C72,30 80,38 80,48V54C80,64 72,72 62,72H50L35,80L38,69C32,66 28,60.5 28,54V48C28,38 36,30 46,30Z"
private val bubble = PathParser().parsePathString(BUBBLE).toPath()

/** The app logo, drawn like res/drawable/ic_launcher_foreground.xml. While [active] the voice bars move. */
@Composable
fun VoxLogo(modifier: Modifier, active: Boolean = false) {
    val phase = if (active) {
        val talk = rememberInfiniteTransition(label = "logo")
        val value by talk.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(900, easing = LinearEasing)), label = "bars")
        value
    } else {
        0f
    }
    Canvas(modifier.semantics { contentDescription = "VoxLy" }) {
        val unit = size.minDimension / 56f // the logo fills x 26..82, y 27..83 of the 108 grid
        scale(unit, unit, Offset.Zero) {
            translate(-26f, -27f) {
                drawPath(bubble, Brush.linearGradient(listOf(VoiceCyan, VoiceViolet, RecordRed), Offset(28f, 30f), Offset(80f, 78f)))
                fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float) =
                    drawLine(Color.White, Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round)
                listOf(Triple(39f, 42f, 52f), Triple(46f, 44f, 58f), Triple(53f, 48f, 64f), Triple(60f, 44f, 58f))
                    .forEachIndexed { i, (x, top, bottom) ->
                        val grow = if (active) 3f * sin(phase + i * 1.4f) else 0f
                        line(x, top - grow, x, bottom + grow, 4.5f)
                    }
                line(69f, 42f, 69f, 60f, 3f)
                line(66f, 42f, 72f, 42f, 3f)
                line(66f, 60f, 72f, 60f, 3f)
            }
        }
    }
}
