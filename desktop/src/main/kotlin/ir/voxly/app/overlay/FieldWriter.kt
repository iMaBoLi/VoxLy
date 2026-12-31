package ir.voxly.app.overlay

import ir.voxly.app.platform.Keys

enum class Write { Done, Changed, Unsupported }

/**
 * Writes a growing dictation into [window]. Windows does not tell what a box holds, so only what this writer
 * typed is ever rewritten; a click or another window ends it.
 */
class FieldWriter(val window: Long, private val spaceAfter: Boolean, private val lead: String) {
    private var typed = ""

    fun changed() = Keys.down(0x01) || Keys.focus()?.window != window

    fun write(said: String): Write {
        if (changed()) return Write.Changed
        // A held Ctrl or Alt would turn the keys into shortcuts; the next update catches up.
        if (Keys.down(0x11) || Keys.down(0x12)) return Write.Done
        val next = if (said.isEmpty()) "" else lead + said + if (spaceAfter && !said.endsWith('\n')) " " else ""
        var same = typed.commonPrefixWith(next).length
        if (same > 0 && typed[same - 1].isHighSurrogate()) same--
        val back = typed.codePointCount(same, typed.length)
        if (!Keys.type(back, next.substring(same))) return Write.Unsupported
        typed = next
        return Write.Done
    }
}
