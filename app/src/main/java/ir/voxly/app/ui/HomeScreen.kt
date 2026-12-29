package ir.voxly.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import java.util.Locale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.voxly.app.MainViewModel
import ir.voxly.app.Recording
import ir.voxly.app.asr.spoken
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(vm: MainViewModel, padding: PaddingValues, snackbar: SnackbarHostState, openModels: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val busy = vm.recording != Recording.Idle

    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(vm.recording == Recording.Listening) {
        seconds = 0
        while (vm.recording == Recording.Listening) {
            delay(1000)
            seconds++
        }
    }

    val view = LocalView.current
    DisposableEffect(busy, vm.settings.keepScreenOn) {
        view.keepScreenOn = busy && vm.settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            vm.toggleRecording()
        } else {
            scope.launch {
                val answer = snackbar.showSnackbar("Microphone permission is needed to transcribe", actionLabel = "Settings")
                if (answer == SnackbarResult.ActionPerformed) openAppSettings(context)
            }
        }
    }
    val record = {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            vm.toggleRecording()
        } else {
            microphone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 20.dp)) {
        val language = vm.model.languages.find { it.code == vm.settings.lang } ?: vm.model.languages.first()
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            AssistChip(
                onClick = openModels,
                enabled = !busy,
                label = { Text(language.title) },
                leadingIcon = { Icon(Icons.Rounded.Translate, "Choose language") },
            )
            ReadAloud(vm, enabled = !busy && vm.text.isNotBlank())
        }
        Surface(
            Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
            border = BorderStroke(
                if (busy) 2.dp else 1.dp,
                Brush.linearGradient(listOf(VoiceCyan, VoiceViolet, RecordRed).map { it.copy(alpha = if (busy) 1f else 0.35f) }),
            ),
        ) {
            Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                if (vm.ready) TranscriptView(vm) else FirstRun(vm, openModels)
            }
        }
        VoiceWave(vm.level, busy, Modifier.fillMaxWidth().height(56.dp))
        Text(
            when (vm.recording) {
                Recording.Idle -> when {
                    !vm.ready -> ""
                    vm.text.isBlank() -> "Tap to speak"
                    else -> "${wordCount(vm.text)} words · ${vm.text.length} characters"
                }
                Recording.Preparing -> "Loading model…"
                Recording.Listening -> "Listening  %d:%02d · %d words".format(seconds / 60, seconds % 60, wordCount(vm.live.fullText))
                Recording.Finishing -> "Finishing…"
            },
            Modifier.align(Alignment.CenterHorizontally),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Actions(vm, snackbar, record)
    }
}

@Composable
private fun FirstRun(vm: MainViewModel, openModels: () -> Unit) {
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Text("Your voice becomes text on this phone", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Download the ${vm.model.languages.first().title} model once (${megabytes(vm.model.asset.size)}). After that, no internet is needed.",
            Modifier.padding(vertical = 12.dp),
        )
        val progress = vm.downloads[vm.model.id]
        if (progress == null) {
            Button(onClick = { vm.download(vm.model) }) { Text("Download model") }
        } else {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        IconButton(onClick = openModels) { Icon(Icons.Rounded.Translate, "Other languages") }
    }
}

/** Settled words are solid ink; words that may still change are faint. Editable when not recording. */
@Composable
private fun TranscriptView(vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge.copy(
        fontSize = vm.settings.fontSize.sp,
        lineHeight = (vm.settings.fontSize * 1.8f).sp,
        color = colors.onSurface,
        textDirection = TextDirection.Content,
    )
    val scroll = rememberScrollState()
    LaunchedEffect(vm.live, scroll.maxValue) {
        if (vm.recording != Recording.Idle) scroll.animateScrollTo(scroll.maxValue)
    }
    Box(Modifier.fillMaxSize().verticalScroll(scroll).padding(vertical = 12.dp)) {
        if (vm.recording == Recording.Idle) {
            if (vm.text.isEmpty()) Text("Tap the button and speak. The text appears here.", style = style.copy(color = colors.outline))
            BasicTextField(
                value = vm.text,
                onValueChange = { vm.text = it },
                modifier = Modifier.fillMaxWidth(),
                textStyle = style,
                cursorBrush = SolidColor(colors.primary),
            )
        } else {
            val settled = spoken(vm.live.committedText, vm.settings.voiceCommands)
            val full = spoken(vm.live.fullText, vm.settings.voiceCommands)
            val solid = vm.joined(vm.text, settled)
            val whole = vm.joined(vm.text, full)
            Text(
                buildAnnotatedString {
                    append(if (settled.isEmpty()) vm.text else solid)
                    val from = if (settled.isEmpty()) vm.text.trimEnd().length else solid.length
                    if (full.isNotEmpty() && from <= whole.length) {
                        withStyle(SpanStyle(color = colors.onSurface.copy(alpha = 0.5f))) { append(whole.substring(from)) }
                    }
                },
                style = style,
            )
        }
    }
}

@Composable
private fun Actions(vm: MainViewModel, snackbar: SnackbarHostState, record: () -> Unit) {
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
    Surface(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        shape = RoundedCornerShape(40.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
    ) {
    Row(Modifier.padding(horizontal = 6.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        DockButton(Icons.Rounded.ContentCopy, "Copy", VoiceCyan, enabled) {
            clipboard.setText(AnnotatedString(vm.text))
            vm.message = "Copied"
        }
        DockButton(Icons.Rounded.Share, "Share", VoiceViolet, enabled) { share(context, vm.text) }
        VoiceOrb(vm.level, recording = busy && vm.recording != Recording.Finishing, enabled = vm.ready && vm.recording != Recording.Finishing, onClick = record) {
            when (vm.recording) {
                Recording.Finishing -> CircularProgressIndicator()
                Recording.Idle -> Icon(Icons.Rounded.Mic, "Start recording", Modifier.size(36.dp), tint = Color.White)
                else -> Icon(Icons.Rounded.Stop, "Stop recording", Modifier.size(36.dp), tint = Color.White)
            }
        }
        DockButton(Icons.Rounded.SaveAlt, "Save", VoiceViolet, enabled) { save.launch("voxly-${System.currentTimeMillis()}.txt") }
        DockButton(Icons.Rounded.DeleteSweep, "Clear", RecordRed, enabled) {
            val removed = vm.text
            vm.text = ""
            scope.launch {
                if (snackbar.showSnackbar("Text cleared", actionLabel = "Undo") == SnackbarResult.ActionPerformed) {
                    vm.text = vm.joined(removed, vm.text).trimEnd()
                }
            }
        }
    }
    }
}

@Composable
private fun RowScope.DockButton(icon: ImageVector, label: String, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.18f)), Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

/** Reads the text with the phone's own speech voice; tap again to stop. */
@Composable
private fun ReadAloud(vm: MainViewModel, enabled: Boolean) {
    val context = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    val tts = remember { TextToSpeech(context.applicationContext) { ready = it == TextToSpeech.SUCCESS } }
    DisposableEffect(Unit) { onDispose { tts.shutdown() } }
    LaunchedEffect(enabled) { if (!enabled) tts.stop() }
    AssistChip(
        onClick = {
            if (tts.isSpeaking) {
                tts.stop()
            } else if (tts.setLanguage(Locale.forLanguageTag(vm.settings.lang)) < TextToSpeech.LANG_AVAILABLE) {
                vm.message = "This phone has no voice for the chosen language"
            } else {
                tts.speak(vm.text.take(TextToSpeech.getMaxSpeechInputLength()), TextToSpeech.QUEUE_FLUSH, null, "voxly")
            }
        },
        enabled = enabled && ready,
        label = { Text("Read aloud") },
        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.VolumeUp, null) },
    )
}

private fun wordCount(text: String) = text.split(Regex("\\s+")).count { it.isNotEmpty() }



fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}

private fun openAppSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
}

fun megabytes(bytes: Long) = "${bytes / 1_000_000} MB"
