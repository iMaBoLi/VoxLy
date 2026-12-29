package ir.voxly.app.data

import android.content.Context

data class Settings(
    val modelId: String = "fa",
    val lang: String = "fa",
    val highAccuracy: Boolean = true,
    val hotwords: String = "",
    val fontSize: Float = 22f,
    val keepScreenOn: Boolean = true,
    val theme: String = "system",
    val voiceCommands: Boolean = true,
    val autoListen: Boolean = true,
    val alwaysBubble: Boolean = false,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): Settings {
        val d = Settings()
        return Settings(
            modelId = prefs.getString("modelId", d.modelId)!!,
            lang = prefs.getString("lang", d.lang)!!,
            highAccuracy = prefs.getBoolean("highAccuracy", d.highAccuracy),
            hotwords = prefs.getString("hotwords", d.hotwords)!!,
            fontSize = prefs.getFloat("fontSize", d.fontSize),
            keepScreenOn = prefs.getBoolean("keepScreenOn", d.keepScreenOn),
            theme = prefs.getString("theme", d.theme)!!,
            voiceCommands = prefs.getBoolean("voiceCommands", d.voiceCommands),
            autoListen = prefs.getBoolean("autoListen", d.autoListen),
            alwaysBubble = prefs.getBoolean("alwaysBubble", d.alwaysBubble),
        )
    }

    fun save(s: Settings) = prefs.edit()
        .putString("modelId", s.modelId).putString("lang", s.lang)
        .putBoolean("highAccuracy", s.highAccuracy).putString("hotwords", s.hotwords)
        .putFloat("fontSize", s.fontSize).putBoolean("keepScreenOn", s.keepScreenOn)
        .putString("theme", s.theme).putBoolean("voiceCommands", s.voiceCommands).putBoolean("autoListen", s.autoListen)
        .putBoolean("alwaysBubble", s.alwaysBubble)
        .apply()
}
