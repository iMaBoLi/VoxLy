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
    highAccuracy = settings.highAccuracy,
    hotwords = settings.hotwords.split('\n', ',', '\u060C').map { it.trim() }.filter { it.isNotEmpty() },
)
