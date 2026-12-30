package ir.voxly.app.overlay

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

enum class Write { Done, Changed, Unsupported }

/**
 * Writes a growing dictation at the cursor of another app's text field, keeping the text around it.
 * [real] is what the box truly holds as a keyboard sees it (Android 13+), or null when that is unknown.
 */
class FieldWriter(val field: AccessibilityNodeInfo, private val spaceAfter: Boolean = false, real: String? = null) {
    private val before: String
    private val after: String
    private var last: String
    private var previous: String
    private var placeholder: String? = null
    private var wrote = false

    /** What the box reported when dictation began, for the "Other apps" screen. */
    val report: String

    init {
        val shown = field.text?.toString().orEmpty()
        report = "box said \"${shown.take(30)}\", hint ${field.isShowingHintText}, " +
            "cursor ${field.textSelectionStart}, real ${real?.length ?: "unknown"}"
        // A keyboard never sees the grey words, so its answer beats any guess from the screen.
        val grey = if (real != null) real.isEmpty() && shown.isNotEmpty() else isPlaceholder(shown)
        if (grey) placeholder = shown
        val text = read()
        val start = field.textSelectionStart.takeIf { it in 0..text.length } ?: text.length
        val end = field.textSelectionEnd.takeIf { it in 0..text.length } ?: start
        val head = text.substring(0, minOf(start, end))
        before = if (head.isEmpty() || head.last().isWhitespace()) head else "$head "
        after = text.substring(maxOf(start, end))
        last = text
        previous = text
    }

    /** [Write.Changed]: the user edited or sent the message, so writing again would undo that. */
    fun write(said: String): Write {
        // Empty only matters once something was written: it takes a half-heard send phrase back out.
        if (said.isEmpty() && !wrote) return Write.Done
        if (!field.refresh()) return Write.Changed
        // ponytail: an app that reformats text as it arrives also reads as Changed and stops the dictation
        val current = read()
        if (current != last && current != previous) return Write.Changed
        val typed = if (spaceAfter && said.isNotEmpty() && !said.endsWith('\n')) "$said " else said
        val next = before + typed + after
        if (next == last) return Write.Done
        val text = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, next) }
        if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text)) return Write.Unsupported
        val cursor = before.length + typed.length
        select(cursor, cursor)
        previous = last
        last = next
        wrote = true
        return Write.Done
    }

    /** True once the field holds something this writer did not put there: the message was sent or edited. */
    fun changed(): Boolean {
        if (!field.refresh()) return true
        val current = read()
        return current != last && current != previous
    }

    private fun read(): String {
        val shown = field.text?.toString().orEmpty()
        return if (field.isShowingHintText || shown == placeholder) "" else shown
    }

    /**
     * Before Android 13: grey words such as "Message" that some apps report as if they were typed. They are not
     * really in the box, so the cursor cannot move behind them; typed text lets it.
     */
    private fun isPlaceholder(shown: String): Boolean {
        if (shown.isEmpty()) return false
        if (field.isShowingHintText || shown == field.hintText?.toString()) return true
        val start = field.textSelectionStart
        val end = field.textSelectionEnd
        // Only short text with no cursor inside it is probed, so a real draft is never taken for a placeholder.
        if (start > 0 || end == shown.length || shown.length > 60) return false
        if (!select(shown.length, shown.length)) return true
        if (start >= 0 && end >= 0) select(start, end)
        return false
    }

    private fun select(start: Int, end: Int) = field.performAction(
        AccessibilityNodeInfo.ACTION_SET_SELECTION,
        Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end)
        },
    )
}
