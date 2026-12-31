package ir.voxly.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.focus.onFocusChanged
import ir.voxly.app.MainViewModel
import ir.voxly.app.overlay.TypingService

/** Everything for typing into other apps: setup, options, a practice box. */
@Composable
fun AppsScreen(vm: MainViewModel, padding: PaddingValues, openModels: () -> Unit) {
    val s = vm.settings
    DisposableEffect(Unit) { onDispose { TypingService.practicing = false } }
    val working = s.typingOn && vm.ready

    Column(
        Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        GlassCard(Modifier.fillMaxWidth(), highlight = working) {
            Column(Modifier.fillMaxWidth().padding(18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                VoxLogo(Modifier.size(76.dp), active = working)
                Text(
                    when {
                        !s.typingOn -> "Voice typing is off"
                        working -> "Voice typing is ready"
                        else -> "Finish the steps below"
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
                Text("Click a text box in any app and speak. The words are typed live.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Section("Other apps") {
            Toggle("Voice typing in other apps", "Off hides the floating microphone and stops listening.", s.typingOn) {
                vm.update(s.copy(typingOn = it))
            }
        }
        Step(1, "Download a language", null, vm.ready, "Choose", openModels)
        Section("How it behaves") {
            Toggle("Listen automatically", "Starts when a text cursor appears. Click the floating microphone to pause.", s.autoListen) {
                vm.update(s.copy(autoListen = it))
            }
            Toggle("Always show the microphone", "Some apps hide their cursor from Windows; the button stays for them.", s.alwaysBubble) {
                vm.update(s.copy(alwaysBubble = it))
            }
            Text("Ctrl+Alt+Space starts and stops it in any window.", style = MaterialTheme.typography.bodySmall)
        }
        Section("Try it here") {
            var practice by remember { mutableStateOf("") }
            OutlinedTextField(
                practice, { practice = it },
                Modifier.fillMaxWidth().onFocusChanged { TypingService.practicing = it.isFocused },
                placeholder = { Text("Click here, then press Ctrl+Alt+Space") },
                shape = RoundedCornerShape(18.dp), minLines = 3,
            )
            Text(
                "Last event: ${TypingService.status.ifEmpty { "nothing yet" }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Step(number: Int, title: String, note: String?, done: Boolean, action: String, onClick: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(if (done) VoiceBrush else ButtonBrush), Alignment.Center) {
                if (done) Icon(Icons.Rounded.Check, "Done", tint = Color.White) else Text("$number", color = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!done) GradientButton(action, onClick)
        }
    }
}

