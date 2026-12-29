package ir.voxly.app.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ir.voxly.app.MainViewModel
import ir.voxly.app.asr.PhoneSound
import ir.voxly.app.overlay.TypingService

/** Everything for typing into other apps: setup steps with live ticks, options, a practice box. */
@Composable
fun AppsScreen(vm: MainViewModel, padding: PaddingValues, openModels: () -> Unit) {
    val context = LocalContext.current
    val s = vm.settings
    var enabled by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    fun refresh() {
        enabled = isTypingServiceOn(context)
        allowed = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    LifecycleResumeEffect(Unit) {
        refresh()
        onPauseOrDispose {}
    }
    DisposableEffect(Unit) { onDispose { TypingService.practicing = false } }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refresh()
        if (!it) openAppSettings(context)
    }
    val working = s.typingOn && enabled && allowed && vm.ready && TypingService.connected

    Column(
        Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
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
                Text("Tap a message box in any app and speak. The words are typed live.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Section("Other apps") {
            Toggle("Voice typing in other apps", "Off hides the floating microphone and stops listening.", s.typingOn) {
                vm.update(s.copy(typingOn = it))
            }
        }
        Step(1, "Allow the microphone", null, allowed, "Allow") { microphone.launch(Manifest.permission.RECORD_AUDIO) }
        Step(2, "Download a language", null, vm.ready, "Choose", openModels)
        if (Build.VERSION.SDK_INT >= 33 && !enabled) {
            Step(
                3, "Unlock the permission", "Only if the switch is greyed out: tap ⋮, then \"Allow restricted settings\".",
                false, "App info",
            ) { openAppSettings(context) }
        }
        Step(
            if (Build.VERSION.SDK_INT >= 33 && !enabled) 4 else 3,
            "Turn on VoxLy voice typing",
            if (enabled && !TypingService.connected) "On, but Android has not started it. Turn it off and on again." else
                "Used only to write into the box you are typing in.",
            enabled && TypingService.connected, "Open",
        ) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        Section("How it behaves") {
            Toggle("Write the phone's sound too", "Videos and music from the speaker. Off filters them out.", PhoneSound.on) {
                PhoneSound.set(context, it)
            }
            Toggle("Listen automatically", "Starts when the keyboard opens. Tap the floating microphone to pause.", s.autoListen) {
                vm.update(s.copy(autoListen = it))
            }
            Toggle("Always show the microphone", "Turn on if the floating button does not appear with your keyboard.", s.alwaysBubble) {
                vm.update(s.copy(alwaysBubble = it))
            }
        }
        Section("Try it here") {
            // A real Android box: the typing service can't find input focus on a Compose field.
            AndroidView(
                factory = { ctx ->
                    EditText(ctx).apply {
                        hint = "Tap here, then speak"
                        minLines = 3
                        gravity = Gravity.TOP or Gravity.START
                        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        background = null
                        val pad = (16 * resources.displayMetrics.density).toInt()
                        setPadding(pad, pad, pad, pad)
                        setOnFocusChangeListener { _, focused -> TypingService.practicing = focused }
                    }
                },
                update = {
                    it.setTextColor(colors.onSurface.toArgb())
                    it.setHintTextColor(colors.outline.toArgb())
                },
                modifier = Modifier.fillMaxWidth().border(1.5.dp, VoiceBrush, RoundedCornerShape(18.dp)),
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
            Box(
                Modifier.size(34.dp).clip(CircleShape)
                    .background(if (done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest),
                Alignment.Center,
            ) {
                if (done) Icon(Icons.Rounded.Check, "Done", tint = MaterialTheme.colorScheme.primary)
                else Text("$number", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!done) GradientButton(action, onClick)
        }
    }
}

private fun isTypingServiceOn(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val service = ComponentName(context, TypingService::class.java)
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == service }
}
