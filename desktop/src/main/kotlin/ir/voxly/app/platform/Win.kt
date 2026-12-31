package ir.voxly.app.platform

import com.sun.jna.Native
import com.sun.jna.win32.StdCallLibrary
import java.awt.Desktop
import java.net.URI
import java.net.URLEncoder

private interface Power : StdCallLibrary {
    fun SetThreadExecutionState(flags: Int): Int
}

object Win {
    private val power by lazy { Native.load("kernel32", Power::class.java) }

    /** Keeps the screen on while recording. */
    fun keepAwake(on: Boolean) {
        runCatching { power.SetThreadExecutionState(if (on) 0x80000003.toInt() else 0x80000000.toInt()) }
    }
}

/** Windows has no share sheet for desktop apps: the text goes into a new e-mail. */
fun share(text: String) {
    runCatching {
        Desktop.getDesktop().mail(URI("mailto:?body=" + URLEncoder.encode(text, "UTF-8").replace("+", "%20")))
    }
}
