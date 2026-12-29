@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ir.voxly.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.voxly.app.MainViewModel
import ir.voxly.app.asr.PhoneSound
import ir.voxly.app.data.Palette
import ir.voxly.app.data.Settings

@Composable
fun SettingsScreen(vm: MainViewModel, padding: PaddingValues) {
    val s = vm.settings
    Column(
        Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Section("Recognition") {
            Choices(
                "Accuracy", "Best listens most carefully. Fast is for slow phones.",
                listOf("fast" to "Fast", "balanced" to "Balanced", "best" to "Best"), s.accuracy,
            ) { vm.update(s.copy(accuracy = it)) }
            Choices(
                "Processor cores", "Auto suits most phones.",
                listOf(0 to "Auto", 1 to "1", 2 to "2", 3 to "3", 4 to "4"), s.threads,
            ) { vm.update(s.copy(threads = it)) }
            Field("Names and special words", "Spelled your way. One per line.", s.hotwords) { vm.update(s.copy(hotwords = it)) }
            Range("How strongly to prefer them", "%.1f".format(s.hotwordScore), s.hotwordScore, 0.5f..3f) {
                vm.update(s.copy(hotwordScore = it))
            }
        }
        Section("Microphone") {
            Choices(
                "Source", "Raw skips the phone's own processing. Call removes echo and noise.",
                listOf("speech" to "Speech", "raw" to "Raw", "call" to "Call"), s.micSource,
            ) { vm.update(s.copy(micSource = it)) }
            Toggle("Boost a quiet voice", "Raises the volume when you speak softly or from far away.", s.autoGain) {
                vm.update(s.copy(autoGain = it))
            }
            Range("Extra volume", "%.1f×".format(s.micGain), s.micGain, 0.5f..3f) { vm.update(s.copy(micGain = it)) }
            Toggle("Remove low rumble", "Cuts hum, wind and handling noise.", s.highPass) { vm.update(s.copy(highPass = it)) }
            Toggle("Noise suppression", "For loud places. Can hurt accuracy in quiet ones.", s.noiseSuppression) {
                vm.update(s.copy(noiseSuppression = it))
            }
            Toggle("Catch the last word", "Keeps listening for a moment after you tap stop.", s.catchLastWords) {
                vm.update(s.copy(catchLastWords = it))
            }
            Choices(
                "Stop by itself after silence", "Not used in other apps while they listen automatically.",
                listOf(0 to "Never", 3 to "3 s", 6 to "6 s", 15 to "15 s"), s.stopAfter,
            ) { vm.update(s.copy(stopAfter = it)) }
        }
        Section("Text") {
            Toggle("Voice commands", "Say \"new line\", \"new paragraph\" or \"question mark\" (Persian too).", s.voiceCommands) {
                vm.update(s.copy(voiceCommands = it))
            }
            Toggle("Punctuation", "Full stops, commas and question marks.", s.punctuation) { vm.update(s.copy(punctuation = it)) }
            Toggle("Persian letters", "Writes ی and ک, not the Arabic forms.", s.persianLetters) {
                vm.update(s.copy(persianLetters = it))
            }
            Choices("Digits", null, listOf("keep" to "As heard", "persian" to "۱۲۳", "latin" to "123"), s.digits) {
                vm.update(s.copy(digits = it))
            }
            Field("Replacements", "One per line: heard = written", s.replacements) { vm.update(s.copy(replacements = it)) }
            Toggle("Each recording on a new line", null, s.newLine) { vm.update(s.copy(newLine = it)) }
        }
        Section("Recording") {
            val context = androidx.compose.ui.platform.LocalContext.current
            Toggle("Write the phone's sound too", "Videos and music from the speaker. Off filters them out.", PhoneSound.on) {
                PhoneSound.set(context, it)
            }
            Toggle("Keep screen on", null, s.keepScreenOn) { vm.update(s.copy(keepScreenOn = it)) }
            Toggle("Vibrate on tap", null, s.vibrate) { vm.update(s.copy(vibrate = it)) }
            Toggle("Copy automatically", "Copies the text when a recording ends.", s.autoCopy) { vm.update(s.copy(autoCopy = it)) }
            Toggle("Save recent texts", null, s.saveHistory) { vm.update(s.copy(saveHistory = it)) }
        }
        Section("Other apps") {
            Toggle("Voice typing in other apps", null, s.typingOn) { vm.update(s.copy(typingOn = it)) }
            Toggle("Listen automatically", "Starts when the keyboard opens.", s.autoListen) { vm.update(s.copy(autoListen = it)) }
            Toggle("Always show the microphone", null, s.alwaysBubble) { vm.update(s.copy(alwaysBubble = it)) }
            Toggle("Space after the words", null, s.spaceAfter) { vm.update(s.copy(spaceAfter = it)) }
            Range("Floating microphone size", "${(s.bubbleScale * 100).toInt()}%", s.bubbleScale, 0.7f..1.4f) {
                vm.update(s.copy(bubbleScale = it))
            }
            Range("Floating microphone opacity", "${(s.bubbleAlpha * 100).toInt()}%", s.bubbleAlpha, 0.4f..1f) {
                vm.update(s.copy(bubbleAlpha = it))
            }
        }
        Section("Look") {
            Choices(
                "Theme", null,
                listOf("system" to "System", "light" to "Light", "dark" to "Dark", "black" to "Black"), s.theme,
            ) { vm.update(s.copy(theme = it)) }
            Choices("Colour", null, Palette.entries.map { it.name.lowercase() to it.title }, s.accent) {
                vm.update(s.copy(accent = it))
            }
            Toggle("Moving background", null, s.motion) { vm.update(s.copy(motion = it)) }
            Text("This is how your text looks", fontSize = s.fontSize.sp, lineHeight = (s.fontSize * s.lineSpacing).sp)
            Range("Text size", "${s.fontSize.toInt()}", s.fontSize, 16f..36f) { vm.update(s.copy(fontSize = it)) }
            Range("Line spacing", "%.1f".format(s.lineSpacing), s.lineSpacing, 1.3f..2.4f) { vm.update(s.copy(lineSpacing = it)) }
        }
        Section("Data") {
            Confirmed("Delete recent texts", "Tap again to delete") { vm.saveHistory(emptyList()) }
            Confirmed("Reset all settings", "Tap again to reset") {
                vm.update(Settings(modelId = s.modelId, lang = s.lang))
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
            if (note != null) Note(note)
        }
        Switch(
            checked = on,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary, checkedThumbColor = Color.White),
        )
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun <T> Choices(title: String, note: String?, options: List<Pair<T, String>>, value: T, change: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((option, name) in options) Choice(name, value == option, { change(option) })
        }
        if (note != null) Note(note)
    }
}

@Composable
private fun Range(title: String, shown: String, value: Float, range: ClosedFloatingPointRange<Float>, change: (Float) -> Unit) {
    Column {
        Row {
            Text(title, Modifier.weight(1f))
            Text(shown, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value, onValueChange = change, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun Field(title: String, note: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = change,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(title) },
        supportingText = { Text(note) },
        shape = RoundedCornerShape(18.dp),
        minLines = 3,
    )
}

/** A button that acts on the second tap. */
@Composable
private fun Confirmed(title: String, again: String, act: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    GradientButton(if (armed) again else title, {
        if (armed) act()
        armed = !armed
    })
}
