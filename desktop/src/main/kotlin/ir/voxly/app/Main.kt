package ir.voxly.app

import androidx.compose.runtime.mutableStateOf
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
    Window(
        onCloseRequest = {
            vm.stop()
            exitApplication()
        },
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
