package ir.voxly.app.asr

private val commands = listOf(
    "new paragraph|پاراگراف جدید" to "\n\n", "new line|خط جدید" to "\n",
    "question mark" to "?", "exclamation mark" to "!", "علامت سوال" to "؟", "علامت تعجب" to "!",
).map { (words, mark) ->
    val after = if (mark.startsWith("\n")) "[ \\t]*" else ""
    Regex("[ \\t]*(?<![\\p{L}\\p{N}])(?:$words)(?![\\p{L}\\p{N}])[.,!?،؟]?$after", RegexOption.IGNORE_CASE) to mark
}

/** Turns spoken commands such as "new line" into the mark itself. Ported in web/public/logic.js. */
fun spoken(text: String, on: Boolean): String =
    if (!on) text else commands.fold(text) { out, (pattern, mark) -> pattern.replace(out) { mark } }
