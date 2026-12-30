@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.voxly.app.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette as PaletteIcon
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.voxly.app.MainViewModel
import ir.voxly.app.asr.PhoneSound
import ir.voxly.app.data.Palette
import ir.voxly.app.data.Settings

/** Some phones lack a settings page; opening it must not crash. */
private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent) }
}

@Composable
fun SettingsScreen(vm: MainViewModel, padding: PaddingValues) {
    val s = vm.settings
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // The things that matter most are at the top and already open.
        Section("Send by voice", Icons.AutoMirrored.Rounded.Send, RecordRed, folds = true, open = true) {
            Toggle("Send when I say the phrase", "In other apps the send button is tapped for you.", s.voiceSend) {
                vm.update(s.copy(voiceSend = it))
            }
            OutlinedTextField(
                value = s.sendPhrase,
                onValueChange = { vm.update(s.copy(sendPhrase = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Send phrase") },
                supportingText = { Text("Say it at the end, then pause. Pick words you rarely use in a message.") },
                singleLine = true,
                enabled = s.voiceSend,
                shape = RoundedCornerShape(18.dp),
            )
            Range("Wait before sending", "%.1f s".format(s.sendDelay), s.sendDelay, 0.5f..3f) { vm.update(s.copy(sendDelay = it)) }
        }
        Section("Keep it working", Icons.Rounded.Bolt, VoiceCyan, folds = true, order = 1) {
            Note("Some phones stop VoxLy in the background. If the floating microphone disappears, set VoxLy to unrestricted.")
            GradientButton("Battery settings", { context.open(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) })
            GradientButton("Accessibility settings", { context.open(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS)) })
            GradientButton("Permissions", { openAppSettings(context) })
        }
        Section("Recognition", Icons.Rounded.GraphicEq, VoiceViolet, folds = true, order = 1) {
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
        Section("Microphone", Icons.Rounded.Mic, RecordRed, folds = true, order = 2) {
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
        Section("Text", Icons.Rounded.TextFields, VoiceCyan, folds = true, order = 3) {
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
        Section("Recording", Icons.Rounded.FiberManualRecord, RecordRed, folds = true, order = 4) {
            Toggle("Write the phone's sound too", "Videos and music from the speaker. Off filters them out.", PhoneSound.on) {
                PhoneSound.set(context, it)
            }
            Toggle("Keep screen on", null, s.keepScreenOn) { vm.update(s.copy(keepScreenOn = it)) }
            Toggle("Vibrate on tap", null, s.vibrate) { vm.update(s.copy(vibrate = it)) }
            Toggle("Copy automatically", "Copies the text when a recording ends.", s.autoCopy) { vm.update(s.copy(autoCopy = it)) }
            Toggle("Save recent texts", null, s.saveHistory) { vm.update(s.copy(saveHistory = it)) }
        }
        Section("Other apps", Icons.Rounded.Apps, VoiceViolet, folds = true, order = 5) {
            Toggle("Voice typing in other apps", null, s.typingOn) { vm.update(s.copy(typingOn = it)) }
            Toggle("Listen automatically", "Starts when the keyboard opens.", s.autoListen) { vm.update(s.copy(autoListen = it)) }
            Toggle("Always show the microphone", null, s.alwaysBubble) { vm.update(s.copy(alwaysBubble = it)) }
            Toggle("Space after the words", null, s.spaceAfter) { vm.update(s.copy(spaceAfter = it)) }
            Toggle("Rest the microphone on the edge", "After dragging, it glides to the nearer side.", s.snapToEdge) {
                vm.update(s.copy(snapToEdge = it))
            }
            Range("Floating microphone size", "${(s.bubbleScale * 100).toInt()}%", s.bubbleScale, 0.7f..1.4f) {
                vm.update(s.copy(bubbleScale = it))
            }
            Range("Floating microphone opacity", "${(s.bubbleAlpha * 100).toInt()}%", s.bubbleAlpha, 0.4f..1f) {
                vm.update(s.copy(bubbleAlpha = it))
            }
        }
        Section("Look", Icons.Rounded.PaletteIcon, VoiceCyan, folds = true, order = 6) {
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
        Section("Data", Icons.Rounded.Storage, VoiceViolet, folds = true, order = 7) {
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

/** A card with a badge; with [folds] its content opens and closes. Cards slide in one after another. */
@Composable
fun Section(
    title: String, icon: ImageVector? = null, tint: Color = VoiceViolet, folds: Boolean = false, open: Boolean = false,
    order: Int = 0, content: @Composable () -> Unit,
) {
    var shown by rememberSaveable(title) { mutableStateOf(open || !folds) }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(order * 55L)
        appear.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 300f))
    }
    val turn by animateFloatAsState(if (shown) 180f else 0f, spring(dampingRatio = 0.5f), label = "fold")
    GlassCard(
        Modifier.fillMaxWidth().graphicsLayer {
            alpha = appear.value.coerceIn(0f, 1f)
            translationY = (1f - appear.value) * 80.dp.toPx()
        },
        highlight = folds && shown,
    ) {
        Column(Modifier.padding(16.dp)) {
            if (icon == null) SectionTitle(title) else {
                Row(
                    Modifier.fillMaxWidth().then(if (folds) Modifier.clickable { shown = !shown } else Modifier),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(42.dp).graphicsLayer { rotationZ = turn * 2 }
                            .clip(RoundedCornerShape(topStart = 18.dp, bottomEnd = 18.dp, topEnd = 8.dp, bottomStart = 8.dp))
                            .background(Brush.linearGradient(listOf(tint, ButtonEnd))),
                        Alignment.Center,
                    ) { Icon(icon, null, Modifier.graphicsLayer { rotationZ = -turn * 2 }, tint = Color.White) }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (folds) Icon(Icons.Rounded.ExpandMore, if (shown) "Close" else "Open", Modifier.graphicsLayer { rotationZ = turn })
                }
            }
            AnimatedVisibility(shown, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
            }
        }
    }
}

@Composable
fun Toggle(title: String, note: String?, on: Boolean, change: (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        Modifier.fillMaxWidth().toggleable(on, source, null, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            if (note != null) Note(note)
        }
        VoxSwitch(on, pressed)
    }
}

/** The knob stretches under the finger, springs across and swaps a cross for a tick. */
@Composable
private fun VoxSwitch(on: Boolean, pressed: Boolean) {
    val width by animateDpAsState(if (pressed) 32.dp else 26.dp, label = "knob width")
    val x by animateDpAsState(if (on) 58.dp - 4.dp - width else 4.dp, spring(dampingRatio = 0.5f, stiffness = 450f), label = "knob")
    val from by animateColorAsState(if (on) ButtonStart else MaterialTheme.colorScheme.surfaceContainerHighest, label = "from")
    val to by animateColorAsState(if (on) VoiceCyan else MaterialTheme.colorScheme.surfaceContainerHighest, label = "to")
    Box(
        Modifier.size(width = 58.dp, height = 34.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(from, to)))
            .border(1.5.dp, if (on) Color.Transparent else MaterialTheme.colorScheme.outline, CircleShape),
        Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = x).size(width = width, height = 26.dp).clip(CircleShape)
                .background(if (on) Color.White else MaterialTheme.colorScheme.outline),
            Alignment.Center,
        ) {
            AnimatedContent(on, label = "mark") {
                Icon(if (it) Icons.Rounded.Check else Icons.Rounded.Close, null, Modifier.size(16.dp), tint = if (it) ButtonStart else Color.White)
            }
        }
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
            for ((option, name) in options) Chip(name, value == option) { change(option) }
        }
        if (note != null) Note(note)
    }
}

/** A leaf-shaped chip; the chosen one rounds out, lights up and grows a tick. */
@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val corner by animateDpAsState(if (selected) 20.dp else 6.dp, spring(dampingRatio = 0.4f), label = "corner")
    val from by animateColorAsState(if (selected) ButtonStart else MaterialTheme.colorScheme.surfaceContainerHighest, label = "from")
    val to by animateColorAsState(if (selected) ButtonEnd else MaterialTheme.colorScheme.surfaceContainerHighest, label = "to")
    val shape = RoundedCornerShape(topStart = 20.dp, bottomEnd = 20.dp, topEnd = corner.coerceAtLeast(0.dp), bottomStart = corner.coerceAtLeast(0.dp))
    Row(
        Modifier.pressable(role = Role.RadioButton, onClick = onClick).clip(shape)
            .background(Brush.linearGradient(listOf(from, to))).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(selected) { Icon(Icons.Rounded.Check, null, Modifier.padding(end = 6.dp).size(16.dp), tint = Color.White) }
        Text(text, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Range(title: String, shown: String, value: Float, range: ClosedFloatingPointRange<Float>, change: (Float) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val dragged by source.collectIsDraggedAsState()
    val pressed by source.collectIsPressedAsState()
    val thumb by animateDpAsState(if (dragged || pressed) 32.dp else 24.dp, spring(dampingRatio = 0.4f), label = "thumb")
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f))
            AnimatedContent(
                shown,
                transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
                label = "value",
            ) {
                Text(
                    it, Modifier.clip(CircleShape).background(ButtonBrush).padding(horizontal = 10.dp, vertical = 3.dp),
                    color = Color.White, style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        Slider(
            value = value, onValueChange = change, valueRange = range, interactionSource = source,
            thumb = {
                Box(Modifier.size(32.dp), Alignment.Center) {
                    Box(Modifier.size(thumb.coerceAtLeast(0.dp)).clip(CircleShape).background(Color.White).border(6.dp, ButtonBrush, CircleShape))
                }
            },
            track = { state ->
                val part = ((state.value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                    Box(Modifier.fillMaxWidth(part).height(12.dp).background(VoiceBrush))
                }
            },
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
