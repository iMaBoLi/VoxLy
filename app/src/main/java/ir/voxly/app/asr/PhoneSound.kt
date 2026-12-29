package ir.voxly.app.asr

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether the phone's own sound (from its speaker) is written too. No permission beyond the microphone:
 * on, the microphone hears the speaker as it is; off, the phone's echo canceller takes it out.
 */
object PhoneSound {
    var on by mutableStateOf(true)
        private set

    fun load(context: Context) {
        on = prefs(context).getBoolean("phoneSound", true)
    }

    fun set(context: Context, value: Boolean) {
        on = value
        prefs(context).edit().putBoolean("phoneSound", value).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
}
