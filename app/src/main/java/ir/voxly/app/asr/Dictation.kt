package ir.voxly.app.asr

import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class EngineConfig(
    val asrPath: String,
    val vadPath: String,
    val paraPath: String,
    val lang: String,
    val highAccuracy: Boolean,
    val hotwords: List<String>,
)

/**
 * Runs one recording at a time: the microphone on an IO thread, recognition on its own thread.
 * One per process, so the loaded model is reused and never freed under a running session.
 */
object Dictation {
    private val lock = Mutex()
    private val engine = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private var models = 0L
    private var loaded: List<String> = emptyList()
    private var threads = 0

    // One flag per run, so a run that is still finishing cannot switch off the next one.
    @Volatile private var current: AtomicBoolean? = null

    fun stop() {
        current?.set(false)
    }

    /**
     * Records until [stop], reporting the text and the input level (0..1) as they change.
     * Returns the final transcript. Audio waits in an unbounded queue, so a slow phone drops no words.
     */
    suspend fun run(
        config: EngineConfig,
        onReady: () -> Unit,
        onLevel: (Float) -> Unit,
        onText: (Transcript) -> Unit,
    ): Transcript {
        val recording = AtomicBoolean(true).also { current = it }
        return lock.withLock { withContext(engine) {
            load(config)
            val session = NativeAsr.newSession(
                models, config.lang, if (config.highAccuracy) 4 else 1, !config.highAccuracy,
                config.hotwords.toTypedArray(),
            )
            try {
                var transcript = Transcript()
                val audio = Channel<FloatArray>(Channel.UNLIMITED)
                coroutineScope {
                    launch(Dispatchers.IO) {
                        try {
                            record({ recording.get() }) {
                                onLevel(level(it))
                                audio.trySend(it)
                            }
                        } finally {
                            audio.close()
                        }
                    }
                    onReady()
                    for (chunk in audio) {
                        transcript = transcript.apply(NativeAsr.push(session, chunk))
                        onText(transcript)
                    }
                }
                transcript.apply(NativeAsr.finish(session)).also(onText)
            } finally {
                recording.set(false)
                NativeAsr.freeSession(session)
            }
        } }
    }

    /** Frees the loaded model, e.g. before its files are deleted. */
    suspend fun unload() = lock.withLock { withContext(engine) { free() } }

    private fun load(config: EngineConfig) {
        val wanted = listOf(config.asrPath, config.vadPath, config.paraPath)
        if (wanted == loaded) return
        free()
        // Pin first: tinyasr's worker threads inherit this thread's cores.
        if (threads == 0) threads = NativeAsr.pinBigCores().coerceIn(1, 4)
        models = NativeAsr.load(config.asrPath, config.vadPath, config.paraPath, threads)
        loaded = wanted
    }

    private fun free() {
        NativeAsr.freeModels(models)
        models = 0L
        loaded = emptyList()
    }

    private fun level(chunk: FloatArray): Float {
        var sum = 0f
        for (x in chunk) sum += x * x
        return (sqrt(sum / chunk.size) * 8f).coerceIn(0f, 1f)
    }
}
