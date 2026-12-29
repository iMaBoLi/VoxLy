package ir.voxly.app.asr

/** Rust bridge (native/src/lib.rs). Not thread-safe: call from one thread. */
object NativeAsr {
    init {
        System.loadLibrary("voxly_asr")
    }

    external fun load(asrPath: String, vadPath: String, paraPath: String, threads: Int): Long
    external fun newSession(models: Long, lang: String, beam: Int, lowCpu: Boolean, hotwords: Array<String>, hotwordScore: Float): Long
    external fun push(session: Long, pcm: FloatArray): String
    external fun finish(session: Long): String
    external fun freeSession(session: Long)
    external fun freeModels(models: Long)
    external fun pinBigCores(): Int
}
