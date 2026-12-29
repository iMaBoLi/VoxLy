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

val VoiceBrush: Brush get() = Brush.linearGradient(listOf(VoiceViolet, VoiceCyan))

/** Clickable that shrinks a little under the finger and springs back. */
@Composable
fun Modifier.pressable(enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, spring(dampingRatio = 0.7f, stiffness = 700f), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.clickable(source, LocalIndication.current, enabled = enabled, role = role, onClick = onClick)
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, highlight: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier,
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        border = BorderStroke(if (highlight) 1.5.dp else 1.dp, if (highlight) colors.primary.copy(alpha = 0.55f) else colors.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(content = content)
    }
}

@Composable
fun GradientButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.pressable(onClick = onClick).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primary).padding(horizontal = 20.dp, vertical = 12.dp),
        Alignment.Center,
    ) {
        Text(text, color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun RoundIcon(
    icon: ImageVector, label: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, tint: Color = VoiceViolet, enabled: Boolean = true, size: Dp = 44.dp,
) {
    Box(
        modifier.size(size).alpha(if (enabled) 1f else 0.38f).pressable(enabled, onClick = onClick)
            .clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.1f)),
        Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(size / 2), tint = tint)
    }
}

/** A pill that is filled when [selected]. */
@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val fill = if (selected) colors.primaryContainer else colors.surfaceContainerHighest
    Box(modifier.pressable(role = Role.RadioButton, onClick = onClick).clip(RoundedCornerShape(14.dp)).background(fill).padding(horizontal = 14.dp, vertical = 9.dp)) {
        Text(text, color = if (selected) colors.onPrimaryContainer else colors.onSurface, style = MaterialTheme.typography.labelLarge)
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
        shape = RoundedCornerShape(16.dp),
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
        @Composable { TextButton(onClick = { data.performAction() }) { Text(label, color = MaterialTheme.colorScheme.primary) } }
    }
    Snackbar(
        modifier = Modifier.padding(12.dp),
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        action = action,
    ) {
        Row(Modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(VoiceBrush))
            Text(data.visuals.message)
        }
    }
}
