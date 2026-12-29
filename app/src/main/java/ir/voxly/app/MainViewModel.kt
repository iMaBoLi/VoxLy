package ir.voxly.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.voxly.app.asr.Dictation
import ir.voxly.app.asr.EngineConfig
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
    var levels by mutableStateOf(emptyList<Float>())
        private set
    var message by mutableStateOf<String?>(null)

    val downloads = mutableStateMapOf<String, Float>()
    private val jobs = mutableMapOf<String, Job>()

    val model: Model get() = Catalog.models.find { it.id == settings.modelId } ?: Catalog.models.first()
    val ready: Boolean get() = model.id in installed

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
        val config = EngineConfig(
            asrPath = models.file(model.asset).path,
            vadPath = models.file(Catalog.vad).path,
            paraPath = models.file(Catalog.paragraphs).path,
            lang = settings.lang,
            highAccuracy = settings.highAccuracy,
            hotwords = settings.hotwords.split('\n', ',', '،').map { it.trim() }.filter { it.isNotEmpty() },
        )
        recording = Recording.Preparing
        live = Transcript()
        viewModelScope.launch {
            try {
                Dictation.run(
                    config,
                    onReady = { viewModelScope.launch { if (recording == Recording.Preparing) recording = Recording.Listening } },
                    onLevel = { levels = (levels + it).takeLast(48) },
                    onText = { live = it },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "تبدیل گفتار متوقف شد: ${e.message}"
            } finally {
                val said = live.fullText.trim()
                if (said.isNotEmpty()) {
                    text = joined(text, said)
                    saveHistory(listOf(Entry(System.currentTimeMillis(), said)) + history)
                }
                live = Transcript()
                levels = emptyList()
                recording = Recording.Idle
            }
        }
    }

    fun joined(before: String, added: String) = if (before.isBlank()) added else "${before.trimEnd()}\n$added"

    fun saveHistory(entries: List<Entry>) {
        history = entries
        historyStore.save(entries)
    }

    fun select(model: Model, lang: String) {
        if (recording == Recording.Idle) update(settings.copy(modelId = model.id, lang = lang))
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
                message = "دانلود ناتمام ماند. اینترنت را بررسی کن و دوباره بزن تا ادامه پیدا کند. (${e.message})"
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

    override fun onCleared() = Dictation.stop()
}
