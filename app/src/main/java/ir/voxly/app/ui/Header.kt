package ir.voxly.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * A compact, theme-aware app bar. Typing switch stays on the left, the brand in the middle, settings on the right.
 */
@Composable
fun Header(
    screen: Screen, listening: Boolean, back: () -> Unit, settings: () -> Unit, typing: Boolean, toggleTyping: () -> Unit,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val colors = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(22.dp)
        Box(
            Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(64.dp)
                .clip(shape).background(colors.surfaceContainer)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.75f), shape),
        ) {
            Row(
                Modifier.matchParentSize().padding(horizontal = 10.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically,
            ) {
                if (screen == Screen.Home) {
                    TypingSwitch(typing, toggleTyping)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VoxLogo(Modifier.size(34.dp), active = listening)
                        Wordmark(Modifier.padding(start = 6.dp).size(width = 100.dp, height = 36.dp))
                    }
                    CircleButton("Settings", settings) { pressed -> Sliders(pressed) }
                } else {
                    CircleButton("Back", back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = colors.primary) }
                    Text(
                        screen.title, Modifier.weight(1f).padding(horizontal = 8.dp), color = colors.onSurface,
                        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    VoxLogo(Modifier.size(34.dp), active = listening)
                }
            }
        }
    }
}

/** A sliding switch whose knob carries a keyboard: typing into other apps. */
@Composable
private fun TypingSwitch(on: Boolean, toggle: () -> Unit) {
    val x by animateDpAsState(if (on) 27.dp else 3.dp, spring(dampingRatio = 0.55f, stiffness = 500f), label = "knob")
    val colors = MaterialTheme.colorScheme
    val track by animateColorAsState(if (on) colors.primary else colors.surfaceContainerHighest, label = "track")
    Box(
        Modifier.size(width = 64.dp, height = 48.dp)
            .toggleable(on, role = Role.Switch, onValueChange = { toggle() })
            .semantics { contentDescription = "Typing in other apps" },
        Alignment.CenterStart,
    ) {
        Box(Modifier.width(64.dp).height(40.dp).clip(CircleShape).background(track))
        Box(
            Modifier.offset(x = x).size(34.dp).clip(CircleShape).background(if (on) colors.onPrimary else colors.outline),
            Alignment.Center,
        ) { Icon(Icons.Rounded.Keyboard, null, Modifier.size(20.dp), tint = if (on) colors.primary else colors.surface) }
    }
}

@Composable
private fun CircleButton(label: String, onClick: () -> Unit, content: @Composable (pressed: Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = if (pressed) 1f else 0.7f))
            .clickable(source, null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) { content(pressed) }
}

/** Three little faders for Settings; their knobs slide while pressed. */
@Composable
private fun Sliders(pressed: Boolean) {
    val move by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.4f), label = "faders")
    val colors = MaterialTheme.colorScheme
    val knob = colors.primary
    Canvas(Modifier.size(24.dp)) {
        floatArrayOf(0.7f, 0.3f, 0.55f).forEachIndexed { i, at ->
            val y = size.height * (0.18f + 0.32f * i)
            drawLine(colors.onSurfaceVariant, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
            val x = size.width * (at + (1 - 2 * at) * move)
            drawCircle(colors.surfaceContainer, 4.5.dp.toPx(), Offset(x, y))
            drawCircle(knob, 3.dp.toPx(), Offset(x, y))
        }
    }
}
