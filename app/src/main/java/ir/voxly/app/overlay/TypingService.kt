package ir.voxly.app.overlay

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.LinearLayout
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ir.voxly.app.asr.Dictation
import ir.voxly.app.asr.PhoneSound
import ir.voxly.app.asr.Transcript
import ir.voxly.app.asr.engineConfig
import ir.voxly.app.asr.polish
import ir.voxly.app.asr.stripSendPhrase
import ir.voxly.app.data.SettingsStore
import ir.voxly.app.models.Catalog
import ir.voxly.app.models.ModelStore
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Voice typing into any app. With "Listen automatically" on, tapping a message box is enough: listening starts
 * with the keyboard and stops with it. The floating microphone pauses and resumes.
 */
class TypingService : AccessibilityService() {
    /** What the "Other apps" screen shows; the service and the app share one process. */
    companion object {
        var connected by mutableStateOf(false)
            private set
        var status by mutableStateOf("")
            private set

        /** True while the practice box inside VoxLy has focus. */
        @Volatile var practicing = false
    }

    private val scope = MainScope()
    private var job: Job? = null
    private var bubble: MicBubble? = null
    private var soundBubble: SoundBubble? = null
    private var panel: LinearLayout? = null // both floating buttons, moved together
    private var writer: FieldWriter? = null
    private var paused = false // tapped off; lasts until the keyboard closes
    private var stopping = false
    private var watching: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private val windowManager get() = getSystemService(WindowManager::class.java)

    override fun onServiceConnected() {
        connected = true
        status = "Service started"
        PhoneSound.load(this)
        // The switch inside VoxLy takes effect at once, not on the next screen event.
        watching = SettingsStore(this).watch { if (bubble != null) sync() }
        if (bubble != null) return
        val place = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = spot.getInt("x", resources.displayMetrics.widthPixels)
            y = spot.getInt("y", resources.displayMetrics.heightPixels / 3)
        }
        val view = MicBubble(this) { dx, dy ->
            val v = panel ?: return@MicBubble
            place.x = (place.x.coerceAtMost(resources.displayMetrics.widthPixels - v.width) + dx).coerceAtLeast(0)
            place.y = (place.y + dy).coerceAtLeast(0)
            windowManager.updateViewLayout(v, place)
        }
        view.onDrop = { drop(place) }
        view.setOnClickListener {
            if (SettingsStore(this).load().vibrate) it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            if (job?.isActive == true) {
                paused = true
                end()
            } else {
                paused = false
                start(byHand = true)
            }
        }
        bubble = view
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
        }
        box.addView(SoundBubble(this).also { soundBubble = it })
        box.addView(view)
        panel = box
        windowManager.addView(box, place)
        preload()
    }

    private val spot get() = getSharedPreferences("bubble", MODE_PRIVATE)

    /** Glides to the nearer side of the screen if wanted, and remembers the place. */
    private fun drop(place: WindowManager.LayoutParams) {
        val box = panel ?: return
        val right = resources.displayMetrics.widthPixels - box.width
        val from = place.x.coerceIn(0, maxOf(right, 0))
        val to = if (!SettingsStore(this).load().snapToEdge) from else if (from < right / 2) 0 else right
        spot.edit().putInt("x", to).putInt("y", place.y).apply()
        ValueAnimator.ofInt(from, to).apply {
            duration = 350
            interpolator = OvershootInterpolator()
            addUpdateListener {
                if (panel !== box) return@addUpdateListener
                place.x = it.animatedValue as Int
                windowManager.updateViewLayout(box, place)
            }
        }.start()
    }

    private fun preload() {
        val settings = SettingsStore(this).load()
        val store = ModelStore(File(filesDir, "models"))
        val model = Catalog.models.find { it.id == settings.modelId } ?: Catalog.models.first()
        if (store.isInstalled(model)) scope.launch { Dictation.preload(engineConfig(settings, store, model)) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // Sending clears the box: close this dictation at once so the next words start a fresh message.
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            if (job?.isActive == true && !stopping && writer?.changed() == true) end()
            return
        }
        sync()
    }

    private fun end() {
        stopping = true
        Dictation.stop()
    }

    private fun keyboardOpen() = windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }

    private fun sync() {
        showOrHide()
        if (!SettingsStore(this).load().typingOn) {
            if (job?.isActive == true) end()
            return
        }
        val keyboard = keyboardOpen()
        if (!keyboard) paused = false
        val running = job?.isActive == true
        if (running && stopping) return // sync runs again when it has finished
        val field = focusedField()
        val action = autoAction(
            auto = SettingsStore(this).load().autoListen,
            keyboard = keyboard,
            editable = field != null && (field.packageName != packageName || practicing),
            password = field?.isPassword == true,
            paused = paused,
            running = running,
            sameField = field != null && field == writer?.field,
        )
        when (action) {
            Auto.Start -> start(byHand = false)
            Auto.Stop -> end()
            Auto.Keep -> {}
        }
    }

    /** Some apps only report the focused box through the active window. */
    private fun focusedField(): AccessibilityNodeInfo? =
        findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }

    /** The text in [field] as the input connection gives it, without the hint; null before Android 13. */
    private fun realText(field: AccessibilityNodeInfo): String? {
        if (Build.VERSION.SDK_INT < 33) return null
        val input = inputMethod ?: return null
        if (input.currentInputEditorInfo?.packageName != field.packageName?.toString()) return null
        return input.currentInputConnection?.getSurroundingText(10_000, 10_000, 0)?.text?.toString()
    }

    override fun onInterrupt() = Dictation.stop()

    override fun onDestroy() {
        connected = false
        if (job?.isActive == true) Dictation.stop()
        scope.cancel()
        panel?.let { windowManager.removeView(it) }
        panel = null
        bubble = null
        soundBubble = null
        super.onDestroy()
    }

    private fun showOrHide() {
        val settings = SettingsStore(this).load()
        val needed = settings.typingOn && (job?.isActive == true || keyboardOpen() || settings.alwaysBubble)
        bubble?.apply {
            scale = settings.bubbleScale
            accent = settings.accent
        }
        soundBubble?.apply {
            scale = settings.bubbleScale
            accent = settings.accent
        }
        panel?.apply {
            alpha = settings.bubbleAlpha
            visibility = if (needed) View.VISIBLE else View.GONE
        }
    }

    /** Started by itself, it stays silent when something is missing instead of repeating a message. */
    private fun start(byHand: Boolean) {
        if (job?.isActive == true || !SettingsStore(this).load().typingOn) return
        fun refuse(message: String) {
            paused = true
            status = message
            if (byHand) say(message)
        }
        val view = bubble ?: return
        val settings = SettingsStore(this).load()
        val store = ModelStore(File(filesDir, "models"))
        val model = Catalog.models.find { it.id == settings.modelId } ?: Catalog.models.first()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return refuse("Open VoxLy and allow the microphone first")
        }
        if (!store.isInstalled(model)) return refuse("Open VoxLy and download a model first")
        val field = focusedField()
        if (field == null || field.isPassword) return refuse("Tap a text field first")

        val writer = FieldWriter(field, settings.spaceAfter, realText(field))
        this.writer = writer
        stopping = false
        view.recording = true
        status = "Listening"
        var peak = 0f
        job = scope.launch {
            val heard = MutableStateFlow(Transcript())
            var result = Write.Done
            var sending: Job? = null // waits for the quiet after the send phrase
            var sent = false
            fun type(transcript: Transcript) {
                if (result != Write.Done || sent) return
                val said = polish(transcript.fullText.trim(), settings)
                val message = if (settings.voiceSend) stripSendPhrase(said, settings.sendPhrase) else null
                sending?.cancel() // more words came: the phrase was part of the sentence
                sending = null
                result = writer.write(message ?: said)
                if (result != Write.Done) return end()
                if (message != null) {
                    sending = scope.launch {
                        delay((settings.sendDelay * 1000).toLong())
                        if (writer.changed()) return@launch // edited or sent by hand meanwhile
                        sent = true
                        send(field, settings.vibrate)
                        end()
                    }
                }
            }
            try {
                val typing = launch { heard.collect(::type) }
                val last = try {
                    Dictation.run(
                        // Listening by itself would only start again after an automatic stop.
                        engineConfig(settings, store, model).let { if (settings.autoListen) it.copy(stopAfter = 0) else it },
                        onReady = {},
                        onLevel = {
                            view.post {
                                view.level = it
                                if (it > peak) peak = it
                            }
                        },
                        onText = { heard.value = it },
                    )
                } finally {
                    typing.cancel()
                }
                type(last)
                // Stopped while still waiting: the phrase was said, so it is sent without the rest of the wait.
                if (!sent && result == Write.Done && sending?.isActive == true) {
                    sending?.cancel()
                    sent = true
                    send(field, settings.vibrate)
                }
                if (!sent) when (result) {
                    Write.Done -> status = when {
                        last.fullText.isNotBlank() -> "Typed into ${field.packageName} (${writer.report})"
                        peak < 0.01f -> "Android gave the microphone only silence"
                        else -> "Heard sound but no words; check the language"
                    }
                    Write.Changed -> {
                        status = "The text field changed"
                        if (!settings.autoListen) say("Dictation stopped: the text field changed")
                    }
                    Write.Unsupported -> {
                        paused = true
                        val clip = ClipData.newPlainText("VoxLy", polish(last.fullText.trim(), settings))
                        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                        if (field.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
                            status = "Pasted into ${field.packageName}"
                        } else {
                            status = "${field.packageName} doesn't allow typing"
                            say("This app doesn't allow typing. Copied, so you can paste it.")
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                paused = true
                status = "Transcription stopped: ${e.message}"
                say("Transcription stopped: ${e.message}")
            } finally {
                view.recording = false
                view.level = 0f
                view.postDelayed({ if (bubble != null) sync() }, 300) // after the job has completed
            }
        }
    }

    /** The app's send button, or else the keyboard's own send action. */
    private suspend fun send(field: AccessibilityNodeInfo, vibrate: Boolean) {
        delay(300) // some apps only swap the microphone for a send button once there is text
        val root = rootInActiveWindow
        var done = root != null && tapSend(root, field)
        if (!done && Build.VERSION.SDK_INT >= 30) {
            done = field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        status = if (done) "Sent in ${field.packageName}" else "No send button found in ${field.packageName}"
        if (done && vibrate) bubble?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (!done) say("Couldn't find the send button")
    }

    private fun say(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
