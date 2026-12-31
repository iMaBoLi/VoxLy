package ir.voxly.app.platform

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.BaseTSD
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary

private interface Gui : StdCallLibrary {
    fun GetForegroundWindow(): Pointer?
    fun GetWindowThreadProcessId(window: Pointer, process: IntByReference): Int
    fun GetGUIThreadInfo(thread: Int, info: Pointer): Int
    fun GetWindowLongW(window: Pointer, index: Int): Int
    fun GetClassNameW(window: Pointer, name: CharArray, max: Int): Int
    fun GetAsyncKeyState(key: Int): Short
}

/** The window in front: whether it shows a text cursor, a password box, or is VoxLy itself. */
data class Focus(val window: Long, val caret: Boolean, val password: Boolean, val own: Boolean)

/** Looks at the other apps and types into them. */
object Keys {
    private val gui by lazy { Native.load("user32", Gui::class.java) }
    private const val UNICODE = 4
    private const val UP = 2

    fun focus(): Focus? {
        val window = gui.GetForegroundWindow() ?: return null
        val process = IntByReference()
        val thread = gui.GetWindowThreadProcessId(window, process)
        val info = Memory(72).apply { clear(); setInt(0, 72) } // GUITHREADINFO on x64
        var caret = false
        var password = false
        if (gui.GetGUIThreadInfo(thread, info) != 0) {
            caret = info.getPointer(48) != null
            val box = info.getPointer(16)
            if (box != null) {
                val name = CharArray(64)
                gui.GetClassNameW(box, name, name.size)
                // ponytail: only classic Windows boxes say they hold a password; browsers do not
                password = Native.toString(name).equals("Edit", true) && gui.GetWindowLongW(box, -16) and 0x20 != 0
            }
        }
        return Focus(Pointer.nativeValue(window), caret, password, process.value.toLong() == ProcessHandle.current().pid())
    }

    fun down(key: Int) = gui.GetAsyncKeyState(key).toInt() and 0x8000 != 0

    /** Deletes [back] characters, then types [text]. False when Windows refuses, as for administrator apps. */
    fun type(back: Int, text: String): Boolean {
        val strokes = mutableListOf<Triple<Int, Int, Int>>() // key, character, flags
        repeat(back) { tap(strokes, 0x08) }
        for (c in text) {
            if (c == '\n') { // Shift+Enter: a new line without sending the message
                strokes += Triple(0x10, 0, 0)
                tap(strokes, 0x0D)
                strokes += Triple(0x10, 0, UP)
            } else {
                strokes += Triple(0, c.code, UNICODE)
                strokes += Triple(0, c.code, UNICODE or UP)
            }
        }
        return send(strokes)
    }

    fun enter() = send(mutableListOf<Triple<Int, Int, Int>>().also { tap(it, 0x0D) })

    private fun tap(to: MutableList<Triple<Int, Int, Int>>, key: Int) {
        to += Triple(key, 0, 0)
        to += Triple(key, 0, UP)
    }

    @Suppress("UNCHECKED_CAST")
    private fun send(strokes: List<Triple<Int, Int, Int>>): Boolean {
        if (strokes.isEmpty()) return true
        val inputs = WinUser.INPUT().toArray(strokes.size) as Array<WinUser.INPUT>
        strokes.forEachIndexed { i, (key, char, flags) ->
            inputs[i].type = WinDef.DWORD(1)
            inputs[i].input.setType("ki")
            inputs[i].input.ki.wVk = WinDef.WORD(key.toLong())
            inputs[i].input.ki.wScan = WinDef.WORD(char.toLong())
            inputs[i].input.ki.dwFlags = WinDef.DWORD(flags.toLong())
            inputs[i].input.ki.time = WinDef.DWORD(0)
            inputs[i].input.ki.dwExtraInfo = BaseTSD.ULONG_PTR(0)
        }
        return User32.INSTANCE.SendInput(WinDef.DWORD(strokes.size.toLong()), inputs, inputs[0].size()).toInt() == strokes.size
    }
}
