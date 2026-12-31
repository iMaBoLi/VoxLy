package ir.voxly.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import ir.voxly.app.MainViewModel
import ir.voxly.app.Recording

@Composable
fun App(vm: MainViewModel, nav: MutableState<Screen>) {
    var screen by nav
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val moving = vm.settings.motion
        Aurora(if (moving) vm.level else 0f, moving && vm.recording == Recording.Listening, Modifier.matchParentSize())
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(snackbar) { VoxSnackbar(it) } },
            topBar = {
                Header(
                    screen, vm.recording == Recording.Listening, back = { screen = Screen.Home }, settings = { screen = Screen.Settings },
                    typing = vm.settings.typingOn,
                    toggleTyping = {
                        val on = !vm.settings.typingOn
                        vm.update(vm.settings.copy(typingOn = on))
                        vm.message = if (on) "Typing in other apps is on" else "Typing in other apps is off"
                    },
                )
            },
        ) { padding: PaddingValues ->
            AnimatedContent(
                screen,
                transitionSpec = { (fadeIn() + slideInVertically { it / 12 }) togetherWith fadeOut() },
                label = "screen",
            ) { shown ->
                when (shown) {
                    Screen.Home -> HomeScreen(vm, padding, snackbar, open = { screen = it })
                    Screen.Models -> ModelsScreen(vm, padding)
                    Screen.History -> HistoryScreen(vm, padding, openHome = { screen = Screen.Home })
                    Screen.Settings -> SettingsScreen(vm, padding)
                    Screen.Apps -> AppsScreen(vm, padding, openModels = { screen = Screen.Models })
                }
            }
        }
    }
}
