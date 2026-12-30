package ir.voxly.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.voxly.app.MainViewModel
import ir.voxly.app.Recording
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/** How a satellite's icon moves when tapped. */
private enum class Move { Bounce, Fly, Drop, Shake }

/**
 * No box: the microphone is a living shape in the middle and four buttons sit on an arc around it.
 * They spring out of the microphone, and tuck back into it while recording.
 */
@Composable
fun Dock(vm: MainViewModel, snackbar: SnackbarHostState, record: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val busy = vm.recording != Recording.Idle
    val enabled = !busy && vm.text.isNotBlank()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) {
            val saved = runCatching {
                context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(vm.text.toByteArray()) }
            }.isSuccess
            vm.message = if (saved) "File saved" else "Couldn't save the file"
        }
    }
    val spread = remember { Animatable(0f) }
    LaunchedEffect(busy) { spread.animateTo(if (busy) 0f else 1f, spring(dampingRatio = 0.55f, stiffness = 250f)) }

    BoxWithConstraints(Modifier.fillMaxWidth().height(176.dp).padding(bottom = 4.dp)) {
        val outer = maxWidth / 2 - 30.dp
        val inner = maxOf(84.dp, outer * 0.62f)

        @Composable
        fun satellite(x: androidx.compose.ui.unit.Dp, y: androidx.compose.ui.unit.Dp, icon: ImageVector, label: String, tint: Color, move: Move, act: () -> Unit) {
            val out = spread.value
            if (out > 0.02f) {
                Satellite(
                    icon, label, tint, move, enabled,
                    Modifier.align(Alignment.TopCenter).offset(x = x * out, y = 46.dp + (y - 46.dp) * out)
                        .alpha(out.coerceIn(0f, 1f) * if (enabled) 1f else 0.4f),
                    act,
                )
            }
        }
        satellite(-outer, 92.dp, Icons.Rounded.ContentCopy, "Copy", VoiceCyan, Move.Bounce) {
            clipboard.setText(AnnotatedString(vm.text))
            vm.message = "Copied"
        }
        satellite(-inner, 48.dp, Icons.Rounded.Share, "Share", VoiceViolet, Move.Fly) { share(context, vm.text) }
        satellite(inner, 48.dp, Icons.Rounded.SaveAlt, "Save", VoiceViolet, Move.Drop) {
            save.launch("voxly-${System.currentTimeMillis()}.txt")
        }
        satellite(outer, 92.dp, Icons.Rounded.DeleteSweep, "Clear", RecordRed, Move.Shake) {
            val removed = vm.text
            vm.text = ""
            scope.launch {
                if (snackbar.showSnackbar("Text cleared", actionLabel = "Undo") == SnackbarResult.ActionPerformed) {
                    vm.text = vm.joined(removed, vm.text).trimEnd()
                }
            }
        }
        val finishing = vm.recording == Recording.Finishing
        MicCore(
            vm.level, busy && !finishing, finishing, vm.ready && !finishing, record,
            Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun Satellite(
    icon: ImageVector, label: String, tint: Color, move: Move, enabled: Boolean, modifier: Modifier, onClick: () -> Unit,
) {
    var taps by remember { mutableIntStateOf(0) }
    val t = remember { Animatable(1f) }
    LaunchedEffect(taps) {
        if (taps > 0) {
            t.snapTo(0f)
            t.animateTo(1f, tween(650))
        }
    }
    Column(
        modifier.width(56.dp).pressable(enabled, Role.Button) {
            taps++
            onClick()
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).drawBehind {
                val p = t.value
                if (p < 1f) { // a ring and eight sparks burst out
                    drawCircle(tint, size.minDimension / 2 * (1f + p), alpha = 1f - p, style = Stroke(3.dp.toPx() * (1f - p)))
                    for (i in 0 until 8) {
                        val a = i * PI.toFloat() / 4
                        val far = size.minDimension * (0.45f + 0.6f * p)
                        drawCircle(tint, 3.dp.toPx() * (1f - p), center + Offset(cos(a), sin(a)) * far)
                    }
                }
            }.clip(CircleShape)
                .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.45f), tint.copy(alpha = 0.1f))))
                .border(1.5.dp, Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0.15f))), CircleShape),
            Alignment.Center,
        ) {
            Icon(
                icon, null,
                Modifier.size(24.dp).graphicsLayer {
                    val p = t.value
                    val arc = sin(PI.toFloat() * p)
                    when (move) {
                        Move.Bounce -> { scaleX = 1f + 0.4f * arc; scaleY = 1f - 0.25f * sin(2 * PI.toFloat() * p) }
                        Move.Fly -> { translationX = 14.dp.toPx() * arc; translationY = -14.dp.toPx() * arc; rotationZ = -20f * arc }
                        Move.Drop -> { translationY = 12.dp.toPx() * sin(3 * PI.toFloat() * p) * (1f - p) }
                        Move.Shake -> { rotationZ = 30f * sin(6 * PI.toFloat() * p) * (1f - p) }
                    }
                },
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(label, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** A liquid shape that turns slowly, wobbles with the voice and carries three orbiting sparks. */
@Composable
private fun MicCore(
    level: Float, recording: Boolean, finishing: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier,
) {
    val loud by animateFloatAsState(if (recording) level else 0f, spring(stiffness = 300f), label = "core")
    val motion = rememberInfiniteTransition(label = "core")
    val phase by motion.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(if (finishing) 700 else if (recording) 1800 else 5000, easing = LinearEasing)), label = "phase",
    )
    val colors = when {
        !enabled && !finishing -> listOf(Color(0xFF6B7089), Color(0xFF4A4E66))
        recording -> listOf(RecordRed, Color(0xFFC2307A))
        else -> listOf(ButtonStart, ButtonEnd)
    }
    val cyan = VoiceCyan
    Box(modifier.size(120.dp), Alignment.Center) {
        Canvas(Modifier.size(120.dp)) {
            fun blob(radius: Float, wobble: Float, turn: Float) = Path().apply {
                for (i in 0..72) {
                    val a = i * (PI.toFloat() * 2 / 72)
                    val r = radius + wobble * sin(a * 4 + turn) + wobble * 0.5f * sin(a * 3 - turn * 2)
                    val x = center.x + r * cos(a)
                    val y = center.y + r * sin(a)
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            val base = 40.dp.toPx()
            val wave = (2 + 7 * loud).dp.toPx()
            drawPath(blob(base + 9.dp.toPx() + 8.dp.toPx() * loud, wave, -phase), colors[1], alpha = 0.22f)
            drawPath(blob(base + 4.dp.toPx() + 5.dp.toPx() * loud, wave, phase), colors[0], alpha = 0.35f)
            drawPath(blob(base, wave * 0.45f, phase * 2), Brush.linearGradient(colors))
            for (i in 0..2) {
                val a = phase + i * PI.toFloat() * 2 / 3
                val at = center + Offset(cos(a), sin(a)) * (base + 15.dp.toPx())
                drawCircle(if (i == 0) Color.White else cyan, (2.5f + 2 * loud).dp.toPx(), at, alpha = if (enabled) 0.9f else 0.2f)
            }
            if (finishing) {
                rotate(phase * 180 / PI.toFloat()) {
                    drawCircle(Brush.sweepGradient(listOf(Color.Transparent, Color.White), center), base + 6.dp.toPx(), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
        Box(Modifier.size(80.dp).pressable(enabled, onClick = onClick).clip(CircleShape), Alignment.Center) {
            Icon(
                if (recording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                if (recording) "Stop recording" else "Start recording",
                Modifier.size(40.dp).graphicsLayer {
                    val s = 1f + 0.18f * loud
                    scaleX = s
                    scaleY = s
                },
                tint = Color.White,
            )
        }
    }
}

/** What the app is doing now: a lit banner with its own small equaliser; the words type themselves in. */
@Composable
fun StatusBanner(vm: MainViewModel, seconds: Int, modifier: Modifier) {
    val (label, color) = when (vm.recording) {
        Recording.Idle -> (if (vm.text.isBlank()) "Tap to speak" else "${vm.text.length} characters, tap to add more") to VoiceCyan
        Recording.Preparing -> "Loading model…" to VoiceViolet
        // A voice that stays this weak is recognized badly: say so while it can still be fixed.
        Recording.Listening -> (if (seconds >= 4 && vm.peak < 0.12f) "Very quiet, move closer" else "Listening") to RecordRed
        Recording.Finishing -> "Finishing…" to VoiceViolet
    }
    val typed = remember(label) { Animatable(0f) }
    LaunchedEffect(typed) { typed.animateTo(1f, tween(label.length * 28, easing = LinearEasing)) }
    val motion = rememberInfiniteTransition(label = "banner")
    val phase by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "phase")
    val shape = RoundedCornerShape(topStart = 22.dp, bottomEnd = 22.dp, topEnd = 8.dp, bottomStart = 8.dp)
    val sweep = phase * 900f
    val violet = VoiceViolet
    Row(
        modifier.padding(vertical = 6.dp).animateContentSize(spring(dampingRatio = 0.6f))
            .clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent, color.copy(alpha = 0.28f))))
            .border(
                2.dp,
                Brush.linearGradient(listOf(color, violet.copy(alpha = 0.15f), color), Offset(sweep, 0f), Offset(sweep + 450f, 90f), TileMode.Mirror),
                shape,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(width = 26.dp, height = 18.dp)) {
            val bar = 3.dp.toPx()
            for (i in 0..4) {
                val wave = abs(sin(phase * 2 * PI.toFloat() + i * 0.9f))
                val live = if (vm.recording == Recording.Listening) 0.25f + vm.level * 0.75f else 0.55f
                val tall = maxOf(bar, size.height * live * (0.4f + 0.6f * wave))
                drawRoundRect(color, Offset(i * bar * 2, (size.height - tall) / 2), Size(bar, tall), CornerRadius(bar))
            }
        }
        Text(
            label.take((typed.value * label.length).toInt()),
            style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (vm.recording == Recording.Listening) {
            Text(
                "%d:%02d".format(seconds / 60, seconds % 60),
                Modifier.clip(CircleShape).background(color).padding(horizontal = 8.dp, vertical = 2.dp),
                color = Color.White, style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
