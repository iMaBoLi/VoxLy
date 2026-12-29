package ir.voxly.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private val Ink = Color(0xFF0B0D1C)

/**
 * A dark island floating above the page, the same in both themes. Typing switch on the left, the mark in
 * the middle, settings on the right. A sound line runs along its foot and swells while listening.
 */
@Composable
fun Header(
    screen: Screen, listening: Boolean, back: () -> Unit, settings: () -> Unit, typing: Boolean, toggleTyping: () -> Unit,
) {
    val motion = rememberInfiniteTransition(label = "header")
    val phase by motion.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "line")
    val swell by animateFloatAsState(if (listening) 1f else 0.2f, label = "swell")
    val cyan = VoiceCyan
    val violet = VoiceViolet
    // Same sides in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(76.dp)
                .clip(CircleShape).background(Ink)
                .border(1.dp, Brush.horizontalGradient(listOf(cyan.copy(0.7f), violet.copy(0.15f), RecordRed.copy(0.7f))), CircleShape),
        ) {
            Canvas(Modifier.matchParentSize()) {
                val line = Path()
                val base = size.height - 7.dp.toPx()
                for (i in 0..80) {
                    val t = i / 80f
                    val x = size.width * (0.2f + 0.6f * t)
                    val y = base + 4.dp.toPx() * swell * sin(PI.toFloat() * t) * sin(t * 30f - phase)
                    if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
                }
                drawPath(
                    line, Brush.horizontalGradient(listOf(Color.Transparent, cyan, violet, RecordRed, Color.Transparent)),
                    style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            Row(
                Modifier.matchParentSize().padding(horizontal = 12.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically,
            ) {
                if (screen == Screen.Home) {
                    TypingSwitch(typing, toggleTyping)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VoxLogo(Modifier.size(38.dp), active = listening)
                        Wordmark(Modifier.padding(start = 6.dp).size(width = 114.dp, height = 42.dp))
                    }
                    CircleButton("Settings", settings) { pressed -> Sliders(pressed) }
                } else {
                    CircleButton("Back", back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
                    Text(
                        screen.title, Modifier.weight(1f).padding(horizontal = 8.dp), color = Color.White,
                        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    VoxLogo(Modifier.size(46.dp), active = listening)
                }
            }
        }
    }
}

/** A sliding switch whose knob carries a keyboard: typing into other apps. */
@Composable
private fun TypingSwitch(on: Boolean, toggle: () -> Unit) {
    val x by animateDpAsState(if (on) 27.dp else 3.dp, spring(dampingRatio = 0.55f, stiffness = 500f), label = "knob")
    val track by animateColorAsState(if (on) ButtonStart else Color(0xFF262A40), label = "track")
    Box(
        Modifier.size(width = 64.dp, height = 48.dp)
            .toggleable(on, role = Role.Switch, onValueChange = { toggle() })
            .semantics { contentDescription = "Typing in other apps" },
        Alignment.CenterStart,
    ) {
        Box(Modifier.width(64.dp).height(40.dp).clip(CircleShape).background(track))
        Box(
            Modifier.offset(x = x).size(34.dp).clip(CircleShape).background(if (on) Color.White else Color(0xFF787E9C)),
            Alignment.Center,
        ) { Icon(Icons.Rounded.Keyboard, null, Modifier.size(20.dp), tint = Ink) }
    }
}

@Composable
private fun CircleButton(label: String, onClick: () -> Unit, content: @Composable (pressed: Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = if (pressed) 0.24f else 0.1f))
            .clickable(source, null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) { content(pressed) }
}

/** Three little faders for Settings; their knobs slide while pressed. */
@Composable
private fun Sliders(pressed: Boolean) {
    val move by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.4f), label = "faders")
    val knob = VoiceCyan
    Canvas(Modifier.size(24.dp)) {
        floatArrayOf(0.7f, 0.3f, 0.55f).forEachIndexed { i, at ->
            val y = size.height * (0.18f + 0.32f * i)
            drawLine(Color.White, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
            val x = size.width * (at + (1 - 2 * at) * move)
            drawCircle(Ink, 4.5.dp.toPx(), Offset(x, y))
            drawCircle(knob, 3.dp.toPx(), Offset(x, y))
        }
    }
}
