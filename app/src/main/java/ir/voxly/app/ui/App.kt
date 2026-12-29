package ir.voxly.app.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.core.view.WindowCompat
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import ir.voxly.app.MainViewModel
import ir.voxly.app.Recording

enum class Screen(val title: String) {
    Home("VoxLy"), Models("Languages"), History("Recent"), Apps("Other apps"), Settings("Settings")
}

@Composable
fun App(vm: MainViewModel) {
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    val snackbar = remember { SnackbarHostState() }
    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }
    // The header floats on the page, so the status bar icons follow the page colour.
    val view = LocalView.current
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    SideEffect {
        (view.context as? Activity)?.let { WindowCompat.getInsetsController(it.window, view).isAppearanceLightStatusBars = light }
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
                    Screen.Apps -> AppsScreen(vm, padding, openModels = { screen = Screen.Models })
                    Screen.Settings -> SettingsScreen(vm, padding)
                }
            }
        }
    }
}
