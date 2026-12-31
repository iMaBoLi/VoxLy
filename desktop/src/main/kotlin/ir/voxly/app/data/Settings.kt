package ir.voxly.app.data

import java.io.File
import java.util.Properties

/** %APPDATA%\VoxLy, where settings, history and models live. */
val appDir = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "VoxLy").apply { mkdirs() }

data class Settings(
    val modelId: String = "fa",
    val lang: String = "fa",
    // Recognition
    val accuracy: String = "best", // "fast", "balanced" or "best"
    val hotwords: String = "",
    val hotwordScore: Float = 1.3f,
    val threads: Int = 0, // 0: decided by the phone's fast cores
    // Microphone
    val micSource: String = "", // microphone name; empty: the Windows default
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

class SettingsStore(private val file: File = File(appDir, "settings.properties")) {
    fun load(): Settings {
        val p = Properties()
        if (file.exists()) file.reader().use(p::load)
        val d = Settings()
        fun text(key: String, fallback: String) = p.getProperty(key) ?: fallback
        fun flag(key: String, fallback: Boolean) = p.getProperty(key)?.toBoolean() ?: fallback
        fun number(key: String, fallback: Float) = p.getProperty(key)?.toFloatOrNull() ?: fallback
        fun whole(key: String, fallback: Int) = p.getProperty(key)?.toIntOrNull() ?: fallback
        return Settings(
            modelId = text("modelId", d.modelId),
            lang = text("lang", d.lang),
            accuracy = text("accuracy", d.accuracy),
            hotwords = text("hotwords", d.hotwords),
            hotwordScore = number("hotwordScore", d.hotwordScore),
            threads = whole("threads", d.threads),
            micSource = text("micSource", d.micSource),
            autoGain = flag("autoGain", d.autoGain),
            micGain = number("micGain", d.micGain),
            highPass = flag("highPass", d.highPass),
            noiseSuppression = flag("noiseSuppression", d.noiseSuppression),
            catchLastWords = flag("catchLastWords", d.catchLastWords),
            stopAfter = whole("stopAfter", d.stopAfter),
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

    fun save(s: Settings) {
        val p = Properties()
        p.setProperty("modelId", s.modelId.toString())
        p.setProperty("lang", s.lang.toString())
        p.setProperty("accuracy", s.accuracy.toString())
        p.setProperty("hotwords", s.hotwords.toString())
        p.setProperty("hotwordScore", s.hotwordScore.toString())
        p.setProperty("threads", s.threads.toString())
        p.setProperty("micSource", s.micSource.toString())
        p.setProperty("autoGain", s.autoGain.toString())
        p.setProperty("micGain", s.micGain.toString())
        p.setProperty("highPass", s.highPass.toString())
        p.setProperty("noiseSuppression", s.noiseSuppression.toString())
        p.setProperty("catchLastWords", s.catchLastWords.toString())
        p.setProperty("stopAfter", s.stopAfter.toString())
        p.setProperty("voiceCommands", s.voiceCommands.toString())
        p.setProperty("punctuation", s.punctuation.toString())
        p.setProperty("persianLetters", s.persianLetters.toString())
        p.setProperty("digits", s.digits.toString())
        p.setProperty("replacements", s.replacements.toString())
        p.setProperty("newLine", s.newLine.toString())
        p.setProperty("keepScreenOn", s.keepScreenOn.toString())
        p.setProperty("vibrate", s.vibrate.toString())
        p.setProperty("autoCopy", s.autoCopy.toString())
        p.setProperty("saveHistory", s.saveHistory.toString())
        p.setProperty("typingOn", s.typingOn.toString())
        p.setProperty("autoListen", s.autoListen.toString())
        p.setProperty("alwaysBubble", s.alwaysBubble.toString())
        p.setProperty("spaceAfter", s.spaceAfter.toString())
        p.setProperty("bubbleScale", s.bubbleScale.toString())
        p.setProperty("bubbleAlpha", s.bubbleAlpha.toString())
        p.setProperty("voiceSend", s.voiceSend.toString())
        p.setProperty("sendPhrase", s.sendPhrase.toString())
        p.setProperty("sendDelay", s.sendDelay.toString())
        p.setProperty("snapToEdge", s.snapToEdge.toString())
        p.setProperty("theme", s.theme.toString())
        p.setProperty("accent", s.accent.toString())
        p.setProperty("fontSize", s.fontSize.toString())
        p.setProperty("lineSpacing", s.lineSpacing.toString())
        p.setProperty("motion", s.motion.toString())
        file.writer().use { p.store(it, null) }
    }
}
