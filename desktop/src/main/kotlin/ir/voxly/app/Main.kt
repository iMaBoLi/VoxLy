package ir.voxly.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.window.Tray
import ir.voxly.app.overlay.MicBubbleWindow
import ir.voxly.app.overlay.TypingService
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import ir.voxly.app.ui.App
import ir.voxly.app.ui.Screen
import ir.voxly.app.ui.VoxTheme

fun main() = application {
    val vm = androidx.compose.runtime.remember { MainViewModel() }
    val screen = androidx.compose.runtime.remember { mutableStateOf(Screen.Home) }
    var shown by androidx.compose.runtime.remember { mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(Unit) { TypingService.watch(this, vm) }
    MicBubbleWindow(vm)
    fun quit() {
        vm.stop()
        exitApplication()
    }
    // Closing keeps voice typing running from the tray, as the Android service does.
    Tray(TrayMark, tooltip = "VoxLy", onAction = { shown = true }) {
        Item("Open VoxLy") { shown = true }
        Item("Quit", onClick = ::quit)
    }
    Window(
        onCloseRequest = { if (vm.settings.typingOn) shown = false else quit() },
        visible = shown,
        icon = TrayMark,
        title = "VoxLy",
        state = rememberWindowState(size = DpSize(440.dp, 860.dp)), // the phone's shape
        onKeyEvent = {
            val back = it.type == KeyEventType.KeyDown && it.key == Key.Escape && screen.value != Screen.Home
            if (back) screen.value = Screen.Home
            back
        },
    ) {
        VoxTheme(vm.settings.theme, vm.settings.accent) { App(vm, screen) }
    }
}

private object TrayMark : Painter() {
    override val intrinsicSize = Size(64f, 64f)
    override fun DrawScope.onDraw() {
        drawCircle(Color(0xFF7C6CFF))
        drawCircle(Color.White, size.minDimension / 5)
    }
}
