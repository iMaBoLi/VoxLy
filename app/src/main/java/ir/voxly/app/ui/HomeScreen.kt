package ir.voxly.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(vm: MainViewModel, padding: PaddingValues, snackbar: SnackbarHostState, openModels: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val busy = vm.recording != Recording.Idle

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
        AssistChip(
            onClick = openModels,
            enabled = !busy,
            label = { Text(language.title) },
            leadingIcon = { Icon(Icons.Rounded.Translate, "Choose language") },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (vm.ready) TranscriptView(vm) else FirstRun(vm, openModels)
        }
        Waveform(vm.levels, Modifier.fillMaxWidth().height(48.dp))
        Text(
            when (vm.recording) {
                Recording.Idle -> if (vm.ready) "Tap to speak" else ""
                Recording.Preparing -> "Loading model…"
                Recording.Listening -> "Listening…"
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
            val settled = vm.live.committedText
            val solid = vm.joined(vm.text, settled)
            val whole = vm.joined(vm.text, vm.live.fullText)
            Text(
                buildAnnotatedString {
                    append(if (settled.isEmpty()) vm.text else solid)
                    val from = if (settled.isEmpty()) vm.text.trimEnd().length else solid.length
                    if (vm.live.fullText.isNotEmpty() && from <= whole.length) {
                        withStyle(SpanStyle(color = colors.onSurface.copy(alpha = 0.5f))) { append(whole.substring(from)) }
                    }
                },
                style = style,
            )
        }
    }
}

@Composable
private fun Waveform(levels: List<Float>, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val count = 48
        val step = size.width / count
        for (i in 0 until count) {
            val level = levels.getOrElse(levels.size - count + i) { 0f }
            val h = 4.dp.toPx() + level * (size.height - 4.dp.toPx())
            drawRoundRect(
                color = color.copy(alpha = 0.25f + 0.75f * i / count),
                topLeft = Offset(i * step, (size.height - h) / 2),
                size = Size(step * 0.5f, h),
                cornerRadius = CornerRadius(step),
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
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        IconButton(enabled = enabled, onClick = {
            clipboard.setText(AnnotatedString(vm.text))
            vm.message = "Copied"
        }) { Icon(Icons.Rounded.ContentCopy, "Copy") }
        IconButton(enabled = enabled, onClick = { share(context, vm.text) }) { Icon(Icons.Rounded.Share, "Share") }
        FloatingActionButton(
            onClick = { if (vm.ready) record() },
            modifier = Modifier.size(80.dp),
            shape = androidx.compose.foundation.shape.CircleShape,
            containerColor = if (vm.ready) RecordRed else MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = Color.White,
        ) {
            when (vm.recording) {
                Recording.Finishing -> CircularProgressIndicator(color = Color.White)
                Recording.Idle -> Icon(Icons.Rounded.Mic, "Start recording", Modifier.size(36.dp))
                else -> Icon(Icons.Rounded.Stop, "Stop recording", Modifier.size(36.dp))
            }
        }
        IconButton(enabled = enabled, onClick = { save.launch("voxly-${System.currentTimeMillis()}.txt") }) {
            Icon(Icons.Rounded.SaveAlt, "Save file")
        }
        IconButton(enabled = enabled, onClick = {
            val removed = vm.text
            vm.text = ""
            scope.launch {
                if (snackbar.showSnackbar("Text cleared", actionLabel = "Undo") == SnackbarResult.ActionPerformed) {
                    vm.text = vm.joined(removed, vm.text).trimEnd()
                }
            }
        }) { Icon(Icons.Rounded.DeleteSweep, "Clear") }
    }
}

fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}

private fun openAppSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
}

fun megabytes(bytes: Long) = "${bytes / 1_000_000} MB"
