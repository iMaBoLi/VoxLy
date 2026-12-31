package ir.voxly.app.overlay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import ir.voxly.app.MainViewModel
import ir.voxly.app.data.Palette
import ir.voxly.app.data.appDir
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Toolkit
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val spot = File(appDir, "bubble.txt")

/** The floating microphone: always on top and never takes the focus from the box being typed in. */
@Composable
fun MicBubbleWindow(vm: MainViewModel) {
    val s = vm.settings
    val side = (80 * s.bubbleScale).dp
    val screen = remember { Toolkit.getDefaultToolkit().screenSize }
    val start = remember {
        val saved = runCatching { spot.readText().split(',').map { it.toInt() } }.getOrNull()
        Point(saved?.get(0) ?: (screen.width - 120), saved?.get(1) ?: (screen.height / 3))
    }
    Window(
        onCloseRequest = {},
        visible = TypingService.visible,
        state = rememberWindowState(position = WindowPosition(start.x.dp, start.y.dp), size = DpSize(side, side)),
        title = "VoxLy microphone",
        undecorated = true, transparent = true, resizable = false, alwaysOnTop = true, focusable = false,
    ) {
        LaunchedEffect(side) { window.setSize(side.value.toInt(), side.value.toInt()) }
        val scope = rememberCoroutineScope()
        var grab by remember { androidx.compose.runtime.mutableStateOf(Point()) }
        Orb(
            s.accent, TypingService.recording, TypingService.level, s.motion,
            Modifier.fillMaxSize().alpha(s.bubbleAlpha)
                .pointerInput(vm) { detectTapGestures { TypingService.toggle(scope, vm) } }
                .pointerInput(vm) {
                    detectDragGestures(
                        onDragStart = {
                            val mouse = MouseInfo.getPointerInfo().location
                            grab = Point(mouse.x - window.x, mouse.y - window.y)
                        },
                        onDragEnd = {
                            if (vm.settings.snapToEdge) {
                                window.setLocation(if (window.x < (screen.width - window.width) / 2) 0 else screen.width - window.width, window.y)
                            }
                            spot.writeText("${window.x},${window.y}")
                        },
                    ) { change, _ ->
                        change.consume()
                        val mouse = MouseInfo.getPointerInfo().location
                        window.setLocation(mouse.x - grab.x, mouse.y - grab.y)
                    }
                },
        )
    }
}

/** A living orb: it breathes when idle, turns liquid and follows the voice while listening. */
@Composable
private fun Orb(accent: String, recording: Boolean, level: Float, moving: Boolean, modifier: Modifier) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(moving) {
        while (moving) withFrameNanos { time = (it % 1_000_000_000_000L) / 1e9f }
    }
    val mic = rememberVectorPainter(Icons.Rounded.Mic)
    val palette = Palette.of(accent)
    val mix = androidx.compose.animation.core.animateFloatAsState(if (recording) 1f else 0f).value
    val voice = androidx.compose.animation.core.animateFloatAsState(if (recording) level else 0f).value
    val first = lerp(Color(palette.main), Color(0xFFFF4D6D), mix)
    val second = lerp(Color(palette.second), Color(0xFFFFB454), mix)
    val end = lerp(Color(palette.buttonEnd), Color(0xFFB5179E), mix)
    Canvas(modifier) {
        val dp = size.width / 80f
        val breath = sin(time * 2.2f)
        val ring = Brush.sweepGradient(listOf(first, second, Color.White, end, first), center)
        drawCircle(Brush.radialGradient(listOf(first.copy(0.6f), Color.Transparent), center, 40 * dp), 40 * dp)
        if (mix > 0.01f) {
            for (i in 0..2) {
                val p = (time * 0.7f + i / 3f) % 1f
                drawCircle(ring, (26 + 13 * p) * dp, alpha = 0.75f * (1f - p) * mix, style = Stroke(1.5f * dp))
            }
            fun blob(radius: Float, wobble: Float, phase: Float, alpha: Float) {
                val path = Path()
                for (i in 0 until 60) {
                    val a = i * (2f * PI.toFloat() / 60)
                    val r = radius + wobble * (sin(3 * a + phase) + 0.6f * sin(5 * a - phase * 1.4f)) / 1.6f
                    val x = center.x + r * cos(a)
                    val y = center.y + r * sin(a)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, ring, alpha = alpha)
            }
            blob((28 + 7 * voice) * dp, (1.5f + 3.5f * voice) * dp, time * 3f, 0.3f * mix)
            blob((26.5f + 5 * voice) * dp, (1f + 3f * voice) * dp, -time * 4f, 0.5f * mix)
        }
        val core = (24 + 0.6f * breath + 2f * voice * mix) * dp
        drawCircle(Brush.radialGradient(listOf(first, end), center - Offset(10 * dp, 12 * dp), 44 * dp), core)
        drawOval(Color.White.copy(0.18f), center - Offset(core * 0.62f, core * 0.86f), Size(core * 1.24f, core * 0.68f))
        rotate(time * (70 + 130 * mix) % 360) { drawCircle(ring, core + 1.5f * dp, style = Stroke(2.5f * dp)) }
        for (i in 0..1) {
            val a = time * (1.1f + 0.5f * i) + i * PI.toFloat()
            val far = core + (6 + 2 * i) * dp
            val shine = ((0.6f + 0.4f * sin(time * 3f + i * 2f)) * (1f - mix)).coerceIn(0f, 1f)
            drawCircle(Color.White.copy(shine), (2f - 0.5f * i) * dp, center + Offset(cos(a), sin(a)) * far)
        }
        if (mix < 0.99f) {
            val icon = 26 * dp * (1f - 0.5f * mix)
            translate(center.x - icon / 2, center.y - icon / 2) {
                with(mic) { draw(Size(icon, icon), 1f - mix, ColorFilter.tint(Color.White)) }
            }
        }
        if (mix > 0.01f) {
            for (i in -2..2) {
                val wave = 0.5f + 0.5f * sin(time * 9f + i * 1.3f)
                val tall = (2.5f + (2f + 9f * voice) * wave * (1f - 0.18f * abs(i))) * dp * mix
                drawRoundRect(
                    Color.White.copy(mix.coerceIn(0f, 1f)), Offset(center.x + i * 6 * dp - 1.8f * dp, center.y - tall),
                    Size(3.6f * dp, tall * 2), CornerRadius(2 * dp),
                )
            }
        }
    }
}
