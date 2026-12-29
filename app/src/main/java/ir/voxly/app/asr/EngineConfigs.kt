package ir.voxly.app.asr

import ir.voxly.app.data.Settings
import ir.voxly.app.models.Catalog
import ir.voxly.app.models.Model
import ir.voxly.app.models.ModelStore

/** What [Dictation] needs to run the chosen [model] with the user's settings. */
fun engineConfig(settings: Settings, store: ModelStore, model: Model) = EngineConfig(
    asrPath = store.file(model.asset).path,
    vadPath = store.file(Catalog.vad).path,
    paraPath = store.file(Catalog.paragraphs).path,
    lang = settings.lang,
    beam = when (settings.accuracy) {
        "fast" -> 1
        "balanced" -> 4
        else -> 8
    },
    lowCpu = settings.accuracy == "fast",
    hotwords = settings.hotwords.split('\n', ',', '\u060C').map { it.trim() }.filter { it.isNotEmpty() },
    hotwordScore = settings.hotwordScore,
    threads = settings.threads,
    mic = MicOptions(
        settings.micSource, settings.noiseSuppression, settings.autoGain, settings.micGain,
        settings.highPass, settings.catchLastWords,
    ),
    stopAfter = settings.stopAfter,
)
