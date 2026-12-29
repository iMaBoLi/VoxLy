package ir.voxly.app

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.voxly.app.asr.Dictation
import ir.voxly.app.asr.PhoneSound
import ir.voxly.app.asr.engineConfig
import ir.voxly.app.asr.polish
import ir.voxly.app.asr.Transcript
import ir.voxly.app.data.Entry
import ir.voxly.app.data.History
import ir.voxly.app.data.Settings
import ir.voxly.app.data.SettingsStore
import ir.voxly.app.models.Catalog
import ir.voxly.app.models.Model
import ir.voxly.app.models.ModelStore
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class Recording { Idle, Preparing, Listening, Finishing }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val settingsStore = SettingsStore(app)
    private val historyStore = History(File(app.filesDir, "history.json"))
    val models = ModelStore(File(app.filesDir, "models"))

    var settings by mutableStateOf(settingsStore.load())
        private set
    var history by mutableStateOf(historyStore.load())
        private set
    var installed by mutableStateOf(scanInstalled())
        private set

    /** The editable text; during a recording, what was there before it. */
    var text by mutableStateOf("")
    var live by mutableStateOf(Transcript())
        private set
    var recording by mutableStateOf(Recording.Idle)
        private set
    var level by mutableStateOf(0f)
        private set
    var message by mutableStateOf<String?>(null)
    /** The loudest moment of the current recording, to tell a voice that is too far away. */
    var peak by mutableStateOf(0f)
        private set
    /** The text before and after the last recording, for undo. */
    private var lastAdded by mutableStateOf<Pair<String, String>?>(null)
    val canUndo: Boolean get() = recording == Recording.Idle && lastAdded?.second == text

    val downloads = mutableStateMapOf<String, Float>()
    private val jobs = mutableMapOf<String, Job>()

    val model: Model get() = Catalog.models.find { it.id == settings.modelId } ?: Catalog.models.first()
    val ready: Boolean get() = model.id in installed

    init {
        PhoneSound.load(app)
        preload()
    }

    private fun preload() {
        if (!ready) return
        val config = engineConfig(settings, models, model)
        viewModelScope.launch { Dictation.preload(config) }
    }

    fun update(new: Settings) {
        settings = new
        settingsStore.save(new)
    }

    fun toggleRecording() {
        when (recording) {
            Recording.Idle -> start()
            Recording.Preparing, Recording.Listening -> stop()
            Recording.Finishing -> {}
        }
    }

    fun stop() {
        if (recording == Recording.Idle) return
        recording = Recording.Finishing
        Dictation.stop()
    }

    private fun start() {
        if (!ready) return
        val config = engineConfig(settings, models, model)
        recording = Recording.Preparing
        live = Transcript()
        peak = 0f
        viewModelScope.launch {
            try {
                Dictation.run(
                    config,
                    onReady = { viewModelScope.launch { if (recording == Recording.Preparing) recording = Recording.Listening } },
                    onLevel = {
                        level = it
                        if (it > peak) peak = it
                    },
                    onText = { live = it },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Transcription stopped: ${e.message}"
            } finally {
                val said = polish(live.fullText.trim(), settings)
                if (said.isNotEmpty()) {
                    val before = text
                    text = joined(text, said)
                    lastAdded = before to text
                    if (settings.saveHistory) saveHistory(listOf(Entry(System.currentTimeMillis(), said)) + history)
                    if (settings.autoCopy) copy(text)
                }
                live = Transcript()
                level = 0f
                recording = Recording.Idle
            }
        }
    }

    fun joined(before: String, added: String) =
        if (before.isBlank()) added else "${before.trimEnd()}${if (settings.newLine) "\n" else " "}$added"

    fun undo() {
        if (!canUndo) return
        text = lastAdded?.first ?: return
        lastAdded = null
    }

    private fun copy(value: String) = getApplication<Application>().getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("VoxLy", value))

    fun saveHistory(entries: List<Entry>) {
        history = entries
        historyStore.save(entries)
    }

    fun select(model: Model, lang: String) {
        if (recording != Recording.Idle) return
        update(settings.copy(modelId = model.id, lang = lang))
        preload()
    }

    fun download(model: Model) {
        if (model.id in downloads) return
        downloads[model.id] = 0f
        jobs[model.id] = viewModelScope.launch {
            try {
                models.download(model) { downloads[model.id] = it }
                installed = scanInstalled()
                if (!ready) select(model, model.languages.first().code)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Download didn't finish. Check your connection and tap again to resume. (${e.message})"
            } finally {
                downloads.remove(model.id)
            }
        }
    }

    fun cancelDownload(model: Model) {
        jobs.remove(model.id)?.cancel()
    }

    fun delete(model: Model) {
        if (recording != Recording.Idle) return
        viewModelScope.launch {
            Dictation.unload()
            models.delete(model)
            installed = scanInstalled()
        }
    }

    private fun scanInstalled() = Catalog.models.filter(models::isInstalled).map { it.id }.toSet()

    override fun onCleared() = stop()
}
