package ir.voxly.app.asr

import org.json.JSONArray

data class Word(val text: String, val join: Boolean)

/** [committed] words are final; [partial] ones may still change. */
data class Transcript(val committed: List<Word> = emptyList(), val partial: List<Word> = emptyList()) {
    val committedText: String get() = join(committed)
    val fullText: String get() = join(committed + partial)

    /** Applies the JSON events returned by [NativeAsr.push] / [NativeAsr.finish]. */
    fun apply(json: String): Transcript {
        val events = JSONArray(json)
        var next = this
        for (i in 0 until events.length()) {
            val event = events.getJSONObject(i)
            next = when {
                event.has("commit") -> next.copy(committed = next.committed + words(event.getJSONArray("commit")), partial = emptyList())
                event.has("replace") -> Transcript(words(event.getJSONArray("replace")))
                else -> next.copy(partial = words(event.getJSONArray("partial")))
            }
        }
        return next
    }

    private fun words(array: JSONArray) = List(array.length()) {
        val word = array.getJSONObject(it)
        Word(word.getString("t"), word.getBoolean("j"))
    }

    private fun join(words: List<Word>) = buildString {
        for (word in words) {
            if (!word.join && isNotEmpty() && !endsWith('\n')) append(' ')
            append(word.text)
        }
    }
}
