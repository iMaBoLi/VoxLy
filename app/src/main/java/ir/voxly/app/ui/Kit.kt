package ir.voxly.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/* The shared pieces every screen is built from. */

val VoiceBrush: Brush get() = Brush.linearGradient(listOf(VoiceCyan, VoiceViolet, RecordRed))
val ButtonBrush: Brush get() = Brush.linearGradient(listOf(ButtonStart, ButtonEnd))

/** Clickable that shrinks a little under the finger and springs back. */
@Composable
fun Modifier.pressable(enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.4f, stiffness = 600f), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.clickable(source, LocalIndication.current, enabled = enabled, role = role, onClick = onClick)
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, highlight: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val line = if (highlight) VoiceBrush else Brush.linearGradient(
        listOf(VoiceViolet.copy(alpha = 0.35f), MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    )
    Surface(
        modifier,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(if (highlight) 2.dp else 1.dp, line),
    ) {
        Column(content = content)
    }
}

@Composable
fun GradientButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.pressable(onClick = onClick).clip(CircleShape).background(ButtonBrush).padding(horizontal = 22.dp, vertical = 12.dp),
        Alignment.Center,
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun RoundIcon(
    icon: ImageVector, label: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, tint: Color = VoiceViolet, enabled: Boolean = true, size: Dp = 44.dp,
) {
    Box(
        modifier.size(size).alpha(if (enabled) 1f else 0.38f).pressable(enabled, onClick = onClick)
            .clip(RoundedCornerShape(16.dp)).background(tint.copy(alpha = 0.18f)),
        Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(size / 2), tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** A pill that is filled when [selected]. */
@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val fill = if (selected) ButtonBrush else Brush.linearGradient(
        listOf(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.surfaceContainerHighest),
    )
    Box(modifier.pressable(role = Role.RadioButton, onClick = onClick).clip(CircleShape).background(fill).padding(horizontal = 16.dp, vertical = 9.dp)) {
        Text(text, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun GradientProgress(progress: Float, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), label = "progress")
    Box(modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Box(Modifier.fillMaxWidth(shown).fillMaxHeight().clip(CircleShape).background(VoiceBrush))
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(),
        placeholder = { Text(hint) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        singleLine = true,
        shape = CircleShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.size(width = 5.dp, height = 18.dp).clip(CircleShape).background(VoiceBrush))
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** Every message the app shows. */
@Composable
fun VoxSnackbar(data: SnackbarData) {
    val label = data.visuals.actionLabel
    val action: (@Composable () -> Unit)? = if (label == null) null else {
        @Composable { TextButton(onClick = { data.performAction() }) { Text(label, color = VoiceCyan) } }
    }
    Snackbar(
        modifier = Modifier.padding(12.dp),
        shape = RoundedCornerShape(22.dp),
        containerColor = Color(0xF21B1F4B),
        contentColor = Color.White,
        action = action,
    ) {
        Row(Modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(VoiceBrush))
            Text(data.visuals.message)
        }
    }
}
