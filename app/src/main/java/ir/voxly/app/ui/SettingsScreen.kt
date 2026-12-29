package ir.voxly.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.voxly.app.MainViewModel

@Composable
fun SettingsScreen(vm: MainViewModel, padding: PaddingValues) {
    val s = vm.settings
    Column(
        Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Section("Speech") {
            Toggle("High accuracy", "More accurate, uses more battery. Turn off on a slow phone.", s.highAccuracy) {
                vm.update(s.copy(highAccuracy = it))
            }
            Toggle("Voice commands", "Say \"new line\", \"new paragraph\" or \"question mark\" (Persian too).", s.voiceCommands) {
                vm.update(s.copy(voiceCommands = it))
            }
            Toggle("Keep screen on while recording", null, s.keepScreenOn) { vm.update(s.copy(keepScreenOn = it)) }
        }
        Section("Keywords") {
            OutlinedTextField(
                value = s.hotwords,
                onValueChange = { vm.update(s.copy(hotwords = it)) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                supportingText = { Text("Names and terms to spell correctly, one per line.") },
                minLines = 3,
            )
        }
        Section("Text size") {
            Text("This is how your text looks", fontSize = s.fontSize.sp, lineHeight = (s.fontSize * 1.6f).sp)
            Slider(
                value = s.fontSize, onValueChange = { vm.update(s.copy(fontSize = it)) }, valueRange = 16f..36f,
                colors = SliderDefaults.colors(thumbColor = VoiceViolet, activeTrackColor = VoiceViolet),
            )
        }
        Section("Theme") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((value, title) in listOf("system" to "System", "light" to "Light", "dark" to "Dark")) {
                    Choice(title, s.theme == value, { vm.update(s.copy(theme = value)) })
                }
            }
        }
        Text(
            "Audio never leaves your phone; internet is only used to download models. VoxLy is GPL-3.0, built on tinyasr.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionTitle(title)
            content()
        }
    }
}

@Composable
fun Toggle(title: String, note: String?, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = VoiceViolet, checkedThumbColor = Color.White))
    }
}
