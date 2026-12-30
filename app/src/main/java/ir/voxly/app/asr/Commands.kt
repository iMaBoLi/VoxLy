package ir.voxly.app.asr

import ir.voxly.app.data.Settings

private val commands = listOf(
    "new paragraph|پاراگراف جدید" to "\n\n", "new line|خط جدید" to "\n",
    "question mark" to "?", "exclamation mark" to "!", "علامت سوال" to "؟", "علامت تعجب" to "!",
).map { (words, mark) ->
    val after = if (mark.startsWith("\n")) "[ \\t]*" else ""
    Regex("[ \\t]*(?<![\\p{L}\\p{N}])(?:$words)(?![\\p{L}\\p{N}])[.,!?،؟]?$after", RegexOption.IGNORE_CASE) to mark
}

/** Turns spoken commands such as "new line" into the mark itself. */
fun spoken(text: String, on: Boolean): String =
    if (!on) text else commands.fold(text) { out, (pattern, mark) -> pattern.replace(out) { mark } }

private const val LATIN = "0123456789"
private const val PERSIAN = "۰۱۲۳۴۵۶۷۸۹"
private const val ARABIC = "٠١٢٣٤٥٦٧٨٩"

// A dot or comma between two digits is part of the number and stays.
private val marks = Regex("(?<!\\p{Nd})[.,٫٬]|[.,٫٬](?!\\p{Nd})|[!?;:،؛؟…]")

/** The recognized words as the user wants them written: commands, own replacements, letters, digits, punctuation. */
fun polish(text: String, s: Settings): String {
    var out = text
    if (s.persianLetters && s.lang == "fa") out = out.replace('ي', 'ی').replace('ك', 'ک')
    if (!s.punctuation) out = marks.replace(out, "")
    out = spoken(out, s.voiceCommands) // after punctuation, so a spoken "question mark" survives
    for (line in s.replacements.lineSequence()) {
        val heard = line.substringBefore('=', "").trim()
        if (heard.isEmpty()) continue
        val whole = Regex("(?<![\\p{L}\\p{N}])${Regex.escape(heard)}(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
        out = whole.replace(out, Regex.escapeReplacement(line.substringAfter('=').trim()))
    }
    return when (s.digits) {
        "persian" -> out.map { c -> digit(c)?.let { PERSIAN[it] } ?: c }.joinToString("")
        "latin" -> out.map { c -> digit(c)?.let { LATIN[it] } ?: c }.joinToString("")
        else -> out
    }
}

private fun digit(c: Char) = listOf(LATIN, PERSIAN, ARABIC).map { it.indexOf(c) }.find { it >= 0 }

private fun plain(c: Char) = when (c) {
    'ي' -> 'ی'
    'ك' -> 'ک'
    '\u200c' -> ' '
    else -> c.lowercaseChar()
}

/** [text] without a closing [phrase] (punctuation after it ignored), or null when it does not end with it. */
fun stripSendPhrase(text: String, phrase: String): String? {
    val wanted = phrase.trim().map(::plain).joinToString("")
    if (wanted.isEmpty()) return null
    val said = text.trimEnd { !it.isLetterOrDigit() }
    if (!said.map(::plain).joinToString("").endsWith(wanted)) return null
    val rest = said.dropLast(wanted.length)
    if (rest.isNotEmpty() && rest.last().isLetterOrDigit()) return null // only whole words
    return rest.trimEnd { it.isWhitespace() || it in ",،؛;:-" }
}
