package ir.voxly.app.asr

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine

const val SAMPLE_RATE = 16_000

/** How the microphone is opened and its sound cleaned before recognition. */
data class MicOptions(
    val source: String = "",
    val noiseSuppression: Boolean = false,
    val autoGain: Boolean = true,
    val gain: Float = 1f,
    val highPass: Boolean = true,
    val tail: Boolean = true,
)

/** Removes rumble and lifts a quiet voice, chunk by chunk, in place. */
class MicCleaner(private val options: MicOptions) {
    private var lastIn = 0f
    private var lastOut = 0f
    private var peak = 0.3f
    private var applied = 1f

    fun clean(chunk: FloatArray) {
        var top = 0f
        for (i in chunk.indices) {
            var x = chunk[i]
            if (options.highPass) { // one pole, about 75 Hz: hum, wind and handling noise
                lastOut = x - lastIn + 0.97f * lastOut
                lastIn = x
                x = lastOut
                chunk[i] = x
            }
            top = maxOf(top, if (x < 0) -x else x)
        }
        // The loudest recent sound, forgotten over a few seconds; only ever boosts, at most 5 times.
        peak = maxOf(top, peak * 0.98f)
        val auto = if (options.autoGain) (0.5f / maxOf(peak, 0.1f)).coerceIn(1f, 5f) else 1f
        val wanted = auto * options.gain
        if (wanted == 1f && applied == 1f) return
        val step = (wanted - applied) / chunk.size
        for (i in chunk.indices) {
            applied += step
            chunk[i] = (chunk[i] * applied).coerceIn(-1f, 1f)
        }
        applied = wanted
    }
}

private val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 1, true, false)
private val line = DataLine.Info(TargetDataLine::class.java, format)

/** Names of the microphones Windows offers. */
fun microphones(): List<String> = AudioSystem.getMixerInfo().filter { AudioSystem.getMixer(it).isLineSupported(line) }.map { it.name }

private fun open(name: String): TargetDataLine {
    val mixer = AudioSystem.getMixerInfo().find { it.name == name && AudioSystem.getMixer(it).isLineSupported(line) }
    val mic = if (mixer != null) AudioSystem.getMixer(mixer).getLine(line) as TargetDataLine else AudioSystem.getTargetDataLine(format)
    mic.open(format, SAMPLE_RATE * 2) // one second, so a stall loses nothing
    mic.start()
    return mic
}

/** Reads the microphone in 50 ms chunks until [keepGoing] is false. Blocking. */
fun record(options: MicOptions, keepGoing: () -> Boolean, onChunk: (FloatArray) -> Unit) {
    val mic = open(options.source)
    try {
        val cleaner = MicCleaner(options)
        val bytes = ByteArray(SAMPLE_RATE / 20 * 2)
        fun next() {
            val read = mic.read(bytes, 0, bytes.size)
            if (read < 2) return
            val chunk = FloatArray(read / 2) { ((bytes[2 * it + 1].toInt() shl 8) or (bytes[2 * it].toInt() and 0xFF)) / 32768f }
            onChunk(chunk.also(cleaner::clean))
        }
        while (keepGoing()) next()
        // 0.3 s more, so a word still being said when stop is pressed is not cut.
        if (options.tail) repeat(6) { next() }
    } finally {
        mic.close()
    }
}
