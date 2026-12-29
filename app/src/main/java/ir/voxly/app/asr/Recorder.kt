package ir.voxly.app.asr

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.NoiseSuppressor

const val SAMPLE_RATE = 16_000

/** How the microphone is opened and its sound cleaned before recognition. */
data class MicOptions(
    val source: String = "speech",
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

/** The open, started microphone. Without [phoneSound] it uses the call path, which cancels the speaker's sound. */
@SuppressLint("MissingPermission")
private class OpenMic(options: MicOptions, val phoneSound: Boolean) {
    val recorder: AudioRecord
    private val effects = mutableListOf<AudioEffect>()

    init {
        val format = AudioFormat.ENCODING_PCM_FLOAT
        val minBytes = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, format)
        val source = when {
            !phoneSound || options.source == "call" -> MediaRecorder.AudioSource.VOICE_COMMUNICATION
            options.source == "raw" -> MediaRecorder.AudioSource.UNPROCESSED
            else -> MediaRecorder.AudioSource.VOICE_RECOGNITION
        }
        recorder = AudioRecord(
            source, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, format,
            maxOf(minBytes, SAMPLE_RATE * Float.SIZE_BYTES), // one second, so a stall loses nothing
        )
        try {
            check(recorder.state == AudioRecord.STATE_INITIALIZED) { "microphone unavailable" }
            if (options.noiseSuppression && NoiseSuppressor.isAvailable()) {
                NoiseSuppressor.create(recorder.audioSessionId)?.let { it.enabled = true; effects += it }
            }
            if (!phoneSound && AcousticEchoCanceler.isAvailable()) {
                AcousticEchoCanceler.create(recorder.audioSessionId)?.let { it.enabled = true; effects += it }
            }
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "microphone busy" }
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    fun close() {
        effects.forEach { it.release() }
        recorder.release()
    }
}

/** Reads the microphone in 50 ms chunks until [keepGoing] is false. Blocking; the caller holds RECORD_AUDIO. */
fun record(options: MicOptions, keepGoing: () -> Boolean, onChunk: (FloatArray) -> Unit) {
    var mic = OpenMic(options, PhoneSound.on)
    try {
        val cleaner = MicCleaner(options)
        val buffer = FloatArray(SAMPLE_RATE / 20)
        fun next() {
            // The phone-sound switch takes effect in the middle of a recording.
            if (mic.phoneSound != PhoneSound.on) {
                mic.close()
                mic = OpenMic(options, PhoneSound.on)
            }
            val read = mic.recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
            check(read >= 0) { "microphone read failed ($read)" }
            if (read > 0) onChunk(buffer.copyOf(read).also(cleaner::clean))
        }
        while (keepGoing()) next()
        // 0.3 s more, so a word still being said when stop is tapped is not cut.
        if (options.tail) repeat(6) { next() }
    } finally {
        mic.close()
    }
}
