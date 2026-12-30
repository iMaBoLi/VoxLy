@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package ir.voxly.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.voxly.app.MainViewModel
import ir.voxly.app.Recording
import ir.voxly.app.asr.polish
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(vm: MainViewModel, padding: PaddingValues, snackbar: SnackbarHostState, open: (Screen) -> Unit) {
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
        if (vm.settings.vibrate) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            vm.toggleRecording()
        } else {
            microphone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // With the keyboard up only the text stays, so there is room to edit it.
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 16.dp)) {
        if (!keyboard) {
            val language = vm.model.languages.find { it.code == vm.settings.lang } ?: vm.model.languages.first()
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
                Tile(Icons.Rounded.Translate, language.title, if (vm.ready) "Ready offline" else "Download", VoiceCyan, !busy) { open(Screen.Models) }
                Tile(Icons.Rounded.History, "Recent", "${vm.history.size} saved", VoiceViolet, !busy) { open(Screen.History) }
                Tile(Icons.Rounded.Apps, "Other apps", if (vm.settings.typingOn) "Typing on" else "Typing off", RecordRed, !busy) { open(Screen.Apps) }
            }
        }
        val listening = vm.recording == Recording.Listening
        Stage(
            level = vm.level,
            listening = listening,
            working = busy && !listening,
            empty = vm.ready && !busy && vm.text.isEmpty() && !keyboard,
            moving = vm.settings.motion,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp),
        ) {
            if (vm.ready) MessageBox(vm) else FirstRun(vm) { open(Screen.Models) }
        }
        if (!keyboard) {
            VoiceWave(vm.level, busy, Modifier.fillMaxWidth().height(64.dp))
            if (vm.ready) StatusBanner(vm, seconds, Modifier.align(Alignment.CenterHorizontally))
            Dock(vm, snackbar, record)
        }
    }
}

@Composable
private fun RowScope.Tile(icon: ImageVector, title: String, note: String, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    GlassCard(Modifier.weight(1f).alpha(if (enabled) 1f else 0.4f).pressable(enabled, onClick = onClick)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(22.dp), tint = tint)
            Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun FirstRun(vm: MainViewModel, openModels: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text("Your voice becomes text on this phone", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            "Download the ${vm.model.languages.first().title} model once (${megabytes(vm.model.asset.size)}). After that, no internet is needed.",
            Modifier.padding(vertical = 12.dp), textAlign = TextAlign.Center,
        )
        val progress = vm.downloads[vm.model.id]
        if (progress == null) GradientButton("Download model", { vm.download(vm.model) }) else GradientProgress(progress)
        Text(
            "Other languages",
            Modifier.padding(top = 8.dp).clip(CircleShape).pressable(onClick = openModels).padding(10.dp),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun MessageBox(vm: MainViewModel) {
    val busy = vm.recording != Recording.Idle
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Message")
            val shown = if (busy) vm.live.fullText else vm.text
            val words = wordCount(shown)
            // The count rolls up each time it changes.
            AnimatedContent(
                if (busy) "$words words" else "$words words, ${shown.length} characters",
                Modifier.weight(1f).padding(start = 10.dp),
                transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
                label = "count",
            ) { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            RoundIcon(Icons.AutoMirrored.Rounded.Undo, "Undo last recording", vm::undo, enabled = vm.canUndo, size = 40.dp)
        }
        TranscriptView(vm)
    }
}

/** New words glide in coloured and settle into ink; words that may still change stay faint. Editable when idle. */
@Composable
private fun TranscriptView(vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge.copy(
        fontSize = vm.settings.fontSize.sp,
        lineHeight = (vm.settings.fontSize * vm.settings.lineSpacing).sp,
        color = colors.onSurface,
        textDirection = TextDirection.Content,
    )
    val scroll = rememberScrollState()
    LaunchedEffect(vm.live, scroll.maxValue) {
        if (vm.recording != Recording.Idle) scroll.animateScrollTo(scroll.maxValue)
    }
    Box(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 18.dp, vertical = 10.dp)) {
        if (vm.recording == Recording.Idle) {
            if (vm.text.isEmpty()) Text("Tap the microphone and speak. The words appear here.", style = style.copy(color = colors.outline))
            BasicTextField(
                value = vm.text,
                onValueChange = { vm.text = it },
                modifier = Modifier.fillMaxWidth(),
                textStyle = style,
                cursorBrush = SolidColor(colors.primary),
            )
        } else {
            val settled = polish(vm.live.committedText, vm.settings)
            val full = polish(vm.live.fullText, vm.settings)
            val solid = if (settled.isEmpty()) vm.text else vm.joined(vm.text, settled)
            val whole = if (full.isEmpty()) vm.text else vm.joined(vm.text, full)
            val seen = remember { arrayOf(vm.text) }
            val from = remember(whole) { seen[0].commonPrefixWith(whole).length.also { seen[0] = whole } }
            val appear = remember(whole) { Animatable(0f) }
            LaunchedEffect(appear) { appear.animateTo(1f, tween(600)) }
            val blink = rememberInfiniteTransition(label = "cursor")
            val cursor by blink.animateFloat(1f, 0.15f, infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse), label = "blink")
            Text(
                buildAnnotatedString {
                    append(whole)
                    val faint = colors.onSurface.copy(alpha = 0.5f)
                    if (solid.length < whole.length) addStyle(SpanStyle(color = faint), solid.length, whole.length)
                    if (from < whole.length) {
                        val target = if (from < solid.length) colors.onSurface else faint
                        addStyle(SpanStyle(color = lerp(VoiceCyan, target, appear.value)), from, whole.length)
                    }
                    withStyle(SpanStyle(color = VoiceViolet.copy(alpha = cursor))) { append(" ▍") }
                },
                style = style,
            )
        }
    }
}

private fun wordCount(text: String) = text.split(Regex("\\s+")).count { it.isNotEmpty() }

fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}

fun openAppSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
}

fun megabytes(bytes: Long) = "${bytes / 1_000_000} MB"
