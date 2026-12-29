package ir.voxly.app.asr

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder

const val SAMPLE_RATE = 16_000

/** Reads the microphone in 100 ms chunks until [keepGoing] is false. Blocking; the caller holds RECORD_AUDIO. */
@SuppressLint("MissingPermission")
fun record(keepGoing: () -> Boolean, onChunk: (FloatArray) -> Unit) {
    val format = AudioFormat.ENCODING_PCM_FLOAT
    val minBytes = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, format)
    val recorder = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, format,
        maxOf(minBytes, SAMPLE_RATE * Float.SIZE_BYTES), // one second, so a stall loses nothing
    )
    try {
        check(recorder.state == AudioRecord.STATE_INITIALIZED) { "microphone unavailable" }
        recorder.startRecording()
        check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "microphone busy" }
        val buffer = FloatArray(SAMPLE_RATE / 10)
        while (keepGoing()) {
            val read = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
            check(read >= 0) { "microphone read failed ($read)" }
            if (read > 0) onChunk(buffer.copyOf(read))
        }
    } finally {
        recorder.release()
    }
}
