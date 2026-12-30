package ir.voxly.app.data

import android.content.Context
import android.content.SharedPreferences

data class Settings(
    val modelId: String = "fa",
    val lang: String = "fa",
    // Recognition
    val accuracy: String = "best", // "fast", "balanced" or "best"
    val hotwords: String = "",
    val hotwordScore: Float = 1.3f,
    val threads: Int = 0, // 0: decided by the phone's fast cores
    // Microphone
    val micSource: String = "speech", // "speech", "raw" or "call"
    val autoGain: Boolean = true,
    val micGain: Float = 1f,
    val highPass: Boolean = true,
    val noiseSuppression: Boolean = false,
    val catchLastWords: Boolean = true,
    val stopAfter: Int = 0, // seconds without new words; 0: never
    // Text
    val voiceCommands: Boolean = true,
    val punctuation: Boolean = true,
    val persianLetters: Boolean = true,
    val digits: String = "keep", // "keep", "persian" or "latin"
    val replacements: String = "", // one "heard = written" per line
    val newLine: Boolean = true,
    // While recording and after
    val keepScreenOn: Boolean = true,
    val vibrate: Boolean = true,
    val autoCopy: Boolean = false,
    val saveHistory: Boolean = true,
    // Other apps
    val typingOn: Boolean = true,
    val autoListen: Boolean = true,
    val alwaysBubble: Boolean = false,
    val spaceAfter: Boolean = false,
    val bubbleScale: Float = 1f,
    val bubbleAlpha: Float = 1f,
    val voiceSend: Boolean = true,
    val sendPhrase: String = "ارسال شود", // rare in everyday chat, so it is not said by accident
    val sendDelay: Float = 1f, // seconds of quiet after the phrase before sending
    val snapToEdge: Boolean = true,
    // Look
    val theme: String = "system", // "system", "light", "dark" or "black"
    val accent: String = "violet",
    val fontSize: Float = 22f,
    val lineSpacing: Float = 1.8f,
    val motion: Boolean = true,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): Settings {
        val d = Settings()
        fun text(key: String, fallback: String) = prefs.getString(key, fallback)!!
        fun flag(key: String, fallback: Boolean) = prefs.getBoolean(key, fallback)
        fun number(key: String, fallback: Float) = prefs.getFloat(key, fallback)
        return Settings(
            modelId = text("modelId", d.modelId),
            lang = text("lang", d.lang),
            accuracy = text("accuracy", d.accuracy),
            hotwords = text("hotwords", d.hotwords),
            hotwordScore = number("hotwordScore", d.hotwordScore),
            threads = prefs.getInt("threads", d.threads),
            micSource = text("micSource", d.micSource),
            autoGain = flag("autoGain", d.autoGain),
            micGain = number("micGain", d.micGain),
            highPass = flag("highPass", d.highPass),
            noiseSuppression = flag("noiseSuppression", d.noiseSuppression),
            catchLastWords = flag("catchLastWords", d.catchLastWords),
            stopAfter = prefs.getInt("stopAfter", d.stopAfter),
            voiceCommands = flag("voiceCommands", d.voiceCommands),
            punctuation = flag("punctuation", d.punctuation),
            persianLetters = flag("persianLetters", d.persianLetters),
            digits = text("digits", d.digits),
            replacements = text("replacements", d.replacements),
            newLine = flag("newLine", d.newLine),
            keepScreenOn = flag("keepScreenOn", d.keepScreenOn),
            vibrate = flag("vibrate", d.vibrate),
            autoCopy = flag("autoCopy", d.autoCopy),
            saveHistory = flag("saveHistory", d.saveHistory),
            typingOn = flag("typingOn", d.typingOn),
            autoListen = flag("autoListen", d.autoListen),
            alwaysBubble = flag("alwaysBubble", d.alwaysBubble),
            spaceAfter = flag("spaceAfter", d.spaceAfter),
            bubbleScale = number("bubbleScale", d.bubbleScale),
            bubbleAlpha = number("bubbleAlpha", d.bubbleAlpha),
            voiceSend = flag("voiceSend", d.voiceSend),
            sendPhrase = text("sendPhrase", d.sendPhrase),
            sendDelay = number("sendDelay", d.sendDelay),
            snapToEdge = flag("snapToEdge", d.snapToEdge),
            theme = text("theme", d.theme),
            accent = text("accent", d.accent),
            fontSize = number("fontSize", d.fontSize),
            lineSpacing = number("lineSpacing", d.lineSpacing),
            motion = flag("motion", d.motion),
        )
    }

    /** Calls [changed] after every save; keep the returned listener, Android only holds it weakly. */
    fun watch(changed: () -> Unit) =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> changed() }
            .also(prefs::registerOnSharedPreferenceChangeListener)

    fun save(s: Settings) = prefs.edit()
        .putString("modelId", s.modelId).putString("lang", s.lang)
        .putString("accuracy", s.accuracy).putString("hotwords", s.hotwords)
        .putFloat("hotwordScore", s.hotwordScore).putInt("threads", s.threads)
        .putString("micSource", s.micSource).putBoolean("autoGain", s.autoGain)
        .putFloat("micGain", s.micGain).putBoolean("highPass", s.highPass)
        .putBoolean("noiseSuppression", s.noiseSuppression).putBoolean("catchLastWords", s.catchLastWords)
        .putInt("stopAfter", s.stopAfter).putBoolean("voiceCommands", s.voiceCommands)
        .putBoolean("punctuation", s.punctuation).putBoolean("persianLetters", s.persianLetters)
        .putString("digits", s.digits).putString("replacements", s.replacements)
        .putBoolean("newLine", s.newLine).putBoolean("keepScreenOn", s.keepScreenOn)
        .putBoolean("vibrate", s.vibrate).putBoolean("autoCopy", s.autoCopy)
        .putBoolean("saveHistory", s.saveHistory).putBoolean("typingOn", s.typingOn)
        .putBoolean("autoListen", s.autoListen).putBoolean("alwaysBubble", s.alwaysBubble)
        .putBoolean("spaceAfter", s.spaceAfter).putFloat("bubbleScale", s.bubbleScale)
        .putFloat("bubbleAlpha", s.bubbleAlpha).putString("theme", s.theme)
        .putString("accent", s.accent).putFloat("fontSize", s.fontSize)
        .putFloat("lineSpacing", s.lineSpacing).putBoolean("motion", s.motion)
        .putBoolean("voiceSend", s.voiceSend).putString("sendPhrase", s.sendPhrase)
        .putFloat("sendDelay", s.sendDelay).putBoolean("snapToEdge", s.snapToEdge)
        .apply()
}
