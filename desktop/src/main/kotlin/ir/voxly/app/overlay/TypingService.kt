package ir.voxly.app.overlay

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ir.voxly.app.MainViewModel
import ir.voxly.app.Recording
import ir.voxly.app.asr.Dictation
import ir.voxly.app.asr.Transcript
import ir.voxly.app.asr.engineConfig
import ir.voxly.app.asr.polish
import ir.voxly.app.asr.stripSendPhrase
import ir.voxly.app.platform.Keys
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Voice typing into any Windows app. With "Listen automatically" on, a text cursor is enough; the floating
 * microphone and Ctrl+Alt+Space start and stop it anywhere.
 */
object TypingService {
    var status by mutableStateOf("")
        private set
    var recording by mutableStateOf(false)
        private set
    var level by mutableStateOf(0f)
        private set
    /** The floating microphone is wanted on screen. */
    var visible by mutableStateOf(false)
        private set

    /** True while the practice box inside VoxLy has focus. */
    var practicing = false

    private var job: Job? = null
    private var writer: FieldWriter? = null
    private var paused = false // tapped off; lasts until the cursor or the window goes
    private var stopping = false
    private var byCursor = false
    private var lastWindow = 0L // where words were last typed, so the next ones get a space

    /** Watches the front window and the shortcut. Runs as long as the app. */
    suspend fun watch(scope: CoroutineScope, vm: MainViewModel) {
        var pressed = false
        var seen = 0L
        while (true) {
            delay(100)
            val settings = vm.settings
            val focus = Keys.focus()
            val hotkey = Keys.down(0x11) && Keys.down(0x12) && Keys.down(0x20)
            if (hotkey && !pressed) toggle(scope, vm)
            pressed = hotkey
            val running = job?.isActive == true
            visible = settings.typingOn && (running || settings.alwaysBubble || focus?.caret == true)
            if (focus == null) continue
            if (focus.window != seen || !focus.caret) paused = false
            seen = focus.window
            if (!settings.typingOn) {
                if (running) end()
                continue
            }
            val editable = focus.caret && !focus.password && (!focus.own || practicing)
            if (running) {
                val gone = focus.window != writer?.window || (byCursor && !editable)
                if (gone && !stopping) end()
            } else if (vm.recording == Recording.Idle &&
                autoAction(settings.autoListen, focus.caret, editable, focus.password, paused, false, false) == Auto.Start
            ) {
                start(scope, vm, byHand = false)
            }
        }
    }

    fun toggle(scope: CoroutineScope, vm: MainViewModel) {
        if (job?.isActive == true) {
            paused = true
            end()
        } else {
            paused = false
            start(scope, vm, byHand = true)
        }
    }

    private fun end() {
        stopping = true
        Dictation.stop()
    }

    private fun start(scope: CoroutineScope, vm: MainViewModel, byHand: Boolean) {
        val settings = vm.settings
        if (job?.isActive == true || !settings.typingOn || vm.recording != Recording.Idle) return
        fun refuse(message: String) {
            paused = true
            status = message
        }
        if (!vm.ready) return refuse("Open VoxLy and download a model first")
        val focus = Keys.focus()
        if (focus == null || focus.password || (focus.own && !practicing)) return refuse("Click in a text box first")

        val writer = FieldWriter(focus.window, settings.spaceAfter, if (focus.window == lastWindow && !settings.spaceAfter) " " else "")
        this.writer = writer
        byCursor = !byHand
        stopping = false
        recording = true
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
                if (result == Write.Done && said.isNotEmpty()) lastWindow = writer.window
                if (result != Write.Done) return end()
                if (message != null) {
                    sending = scope.launch {
                        delay((settings.sendDelay * 1000).toLong())
                        if (writer.changed()) return@launch // clicked away meanwhile
                        sent = true
                        send(writer)
                        end()
                    }
                }
            }
            try {
                val typing = launch { heard.collect(::type) }
                val last = try {
                    Dictation.run(
                        // Listening by itself would only start again after an automatic stop.
                        engineConfig(settings, vm.models, vm.model).let { if (settings.autoListen) it.copy(stopAfter = 0) else it },
                        onReady = {},
                        onLevel = {
                            level = it
                            if (it > peak) peak = it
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
                    send(writer)
                }
                if (!sent) when (result) {
                    Write.Done -> status = when {
                        last.fullText.isNotBlank() -> "Typed"
                        peak < 0.01f -> "The microphone gave only silence"
                        else -> "Heard sound but no words; check the language"
                    }
                    Write.Changed -> {
                        status = "You clicked or switched window"
                    }
                    Write.Unsupported -> {
                        paused = true
                        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(polish(last.fullText.trim(), settings)), null)
                        status = "That window doesn't allow typing. Copied, so you can paste it."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                paused = true
                status = "Transcription stopped: ${e.message}"
            } finally {
                recording = false
                level = 0f
            }
        }
    }

    /** Enter sends in chat apps. */
    private suspend fun send(writer: FieldWriter) {
        delay(300)
        val done = !writer.changed() && Keys.enter()
        status = if (done) "Sent" else "Couldn't send"
        lastWindow = 0L
    }
}
