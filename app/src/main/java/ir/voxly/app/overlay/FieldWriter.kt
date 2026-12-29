package ir.voxly.app.overlay

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

enum class Write { Done, Changed, Unsupported }

/** Writes a growing dictation at the cursor of another app's text field, keeping the text around it. */
class FieldWriter(val field: AccessibilityNodeInfo) {
    private val before: String
    private val after: String
    private var last: String
    private var previous: String

    init {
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
        if (said.isEmpty()) return Write.Done
        if (!field.refresh()) return Write.Changed
        // ponytail: an app that reformats text as it arrives also reads as Changed and stops the dictation
        val current = read()
        if (current != last && current != previous) return Write.Changed
        val next = before + said + after
        if (next == last) return Write.Done
        val text = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, next) }
        if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text)) return Write.Unsupported
        val cursor = before.length + said.length
        val selection = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
        }
        field.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection)
        previous = last
        last = next
        return Write.Done
    }

    /** True once the field holds something this writer did not put there: the message was sent or edited. */
    fun changed(): Boolean {
        if (!field.refresh()) return true
        val current = read()
        return current != last && current != previous
    }

    private fun read() = if (field.isShowingHintText) "" else field.text?.toString().orEmpty()
}
