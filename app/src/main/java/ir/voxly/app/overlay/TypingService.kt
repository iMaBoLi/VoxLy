package ir.voxly.app.overlay

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import ir.voxly.app.asr.Dictation
import ir.voxly.app.asr.Transcript
import ir.voxly.app.asr.engineConfig
import ir.voxly.app.asr.spoken
import ir.voxly.app.data.SettingsStore
import ir.voxly.app.models.Catalog
import ir.voxly.app.models.ModelStore
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Voice typing into any app: a floating microphone, shown while the keyboard is open. */
class TypingService : AccessibilityService() {
    private val scope = MainScope()
    private var job: Job? = null
    private var bubble: MicBubble? = null
    private val windowManager get() = getSystemService(WindowManager::class.java)

    override fun onServiceConnected() {
        if (bubble != null) return
        val place = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = resources.displayMetrics.widthPixels
            y = resources.displayMetrics.heightPixels / 3
        }
        val view = MicBubble(this) { dx, dy ->
            val v = bubble ?: return@MicBubble
            place.x = (place.x.coerceAtMost(resources.displayMetrics.widthPixels - v.width) + dx).coerceAtLeast(0)
            place.y = (place.y + dy).coerceAtLeast(0)
            windowManager.updateViewLayout(v, place)
        }
        view.setOnClickListener { if (job?.isActive == true) Dictation.stop() else start() }
        view.visibility = View.GONE
        bubble = view
        windowManager.addView(view, place)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = showOrHide()

    override fun onInterrupt() = Dictation.stop()

    override fun onDestroy() {
        if (job?.isActive == true) Dictation.stop()
        scope.cancel()
        bubble?.let { windowManager.removeView(it) }
        bubble = null
        super.onDestroy()
    }

    private fun showOrHide() {
        val needed = job?.isActive == true || windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        bubble?.visibility = if (needed) View.VISIBLE else View.GONE
    }

    private fun start() {
        val view = bubble ?: return
        val settings = SettingsStore(this).load()
        val store = ModelStore(File(filesDir, "models"))
        val model = Catalog.models.find { it.id == settings.modelId } ?: Catalog.models.first()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return say("Open VoxLy and allow the microphone first")
        }
        if (!store.isInstalled(model)) return say("Open VoxLy and download a model first")
        val field = findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (field == null || !field.isEditable || field.isPassword) return say("Tap a text field first")

        val writer = FieldWriter(field)
        view.recording = true
        job = scope.launch {
            val heard = MutableStateFlow(Transcript())
            var result = Write.Done
            fun type(transcript: Transcript) {
                if (result != Write.Done) return
                result = writer.write(spoken(transcript.fullText.trim(), settings.voiceCommands))
                if (result != Write.Done) Dictation.stop()
            }
            try {
                val typing = launch { heard.collect(::type) }
                val last = try {
                    Dictation.run(
                        engineConfig(settings, store, model),
                        onReady = {},
                        onLevel = { view.post { view.level = it } },
                        onText = { heard.value = it },
                    )
                } finally {
                    typing.cancel()
                }
                type(last)
                when (result) {
                    Write.Done -> {}
                    Write.Changed -> say("Dictation stopped: the text field changed")
                    Write.Unsupported -> {
                        val clip = ClipData.newPlainText("VoxLy", last.fullText.trim())
                        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                        say("This app doesn't allow typing. Copied, so you can paste it.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say("Transcription stopped: ${e.message}")
            } finally {
                view.recording = false
                view.level = 0f
                view.post { showOrHide() } // after the job has completed
            }
        }
    }

    private fun say(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
