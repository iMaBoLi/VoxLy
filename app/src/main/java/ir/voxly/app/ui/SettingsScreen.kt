package ir.voxly.app.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ir.voxly.app.MainViewModel
import ir.voxly.app.overlay.TypingService

@Composable
fun SettingsScreen(vm: MainViewModel, padding: PaddingValues) {
    val s = vm.settings
    Column(
        Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        OtherApps()
        Toggle("Listen automatically", "In other apps, tap a message box and just speak. Tap the floating microphone to pause.", s.autoListen) {
            vm.update(s.copy(autoListen = it))
        }
        Toggle("High accuracy", "More accurate, uses more battery. Turn off on a slow phone.", s.highAccuracy) {
            vm.update(s.copy(highAccuracy = it))
        }
        Toggle("Voice commands", "Say \"new line\", \"new paragraph\" or \"question mark\" (Persian too).", s.voiceCommands) {
            vm.update(s.copy(voiceCommands = it))
        }
        Toggle("Keep screen on while recording", null, s.keepScreenOn) { vm.update(s.copy(keepScreenOn = it)) }
        OutlinedTextField(
            value = s.hotwords,
            onValueChange = { vm.update(s.copy(hotwords = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Keywords") },
            supportingText = { Text("Names and terms to spell correctly, one per line.") },
            enabled = true,
            minLines = 3,
        )
        Column {
            Text("Text size")
            Slider(value = s.fontSize, onValueChange = { vm.update(s.copy(fontSize = it)) }, valueRange = 16f..36f)
        }
        Column {
            Text("Theme")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((value, title) in listOf("system" to "System", "light" to "Light", "dark" to "Dark")) {
                    FilterChip(selected = s.theme == value, onClick = { vm.update(s.copy(theme = value)) }, label = { Text(title) })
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
private fun OtherApps() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        on = isTypingServiceOn(context)
        onPauseOrDispose {}
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Type into other apps", style = MaterialTheme.typography.titleMedium)
            Text(
                "Tap a message box in Telegram or any app and speak; the words are typed live. A floating microphone pauses it. " +
                    "It uses Android's accessibility permission only to write into the field you are typing in. Nothing leaves your phone.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Greyed out? Open App info for VoxLy, tap the menu, then \"Allow restricted settings\".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                if (it) context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            // Returns at once when the permission is already granted; the service cannot ask for it itself.
            Button(onClick = { microphone.launch(Manifest.permission.RECORD_AUDIO) }) {
                Text(if (on) "On. Manage" else "Turn on")
            }
        }
    }
}

private fun isTypingServiceOn(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val service = ComponentName(context, TypingService::class.java)
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == service }
}

@Composable
private fun Toggle(title: String, note: String?, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = null)
    }
}
