package ir.voxly.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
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

/** A dark banner of its own, the same in both themes. */
@Composable
private fun Header(
    screen: Screen, listening: Boolean, back: () -> Unit, settings: () -> Unit, typing: Boolean, toggleTyping: () -> Unit,
) {
    val shape = RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF12153A), Color(0xFF332A80), Color(0xFF161944))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.Transparent, VoiceViolet)), shape),
    ) {
        // Same sides in every language: typing switch on the left, settings on the right.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                if (screen == Screen.Home) {
                    HeaderButton(toggleTyping) {
                        if (typing) Box(Modifier.matchParentSize().background(ButtonBrush))
                        Icon(
                            if (typing) Icons.Rounded.Keyboard else Icons.Rounded.KeyboardHide,
                            if (typing) "Turn off typing in other apps" else "Turn on typing in other apps",
                            Modifier.size(26.dp), tint = Color.White.copy(alpha = if (typing) 1f else 0.5f),
                        )
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        VoxLogo(Modifier.size(58.dp), active = listening)
                        Wordmark()
                    }
                    SettingsButton(settings)
                } else {
                    HeaderButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
                    Text(screen.title, Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.headlineSmall)
                    VoxLogo(Modifier.size(40.dp), active = listening)
                }
            }
        }
    }
}

@Composable
private fun HeaderButton(onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.size(50.dp).pressable(onClick = onClick).clip(shape).background(Color(0x1FFFFFFF))
            .border(1.dp, Brush.linearGradient(listOf(VoiceCyan, Color.Transparent, RecordRed)), shape),
        Alignment.Center,
        content = content,
    )
}

/** The gear turns once before Settings opens. */
@Composable
private fun SettingsButton(open: () -> Unit) {
    var turns by remember { mutableStateOf(0f) }
    val angle by animateFloatAsState(
        turns, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "gear", finishedListener = { open() },
    )
    HeaderButton(onClick = { turns += 120f }) {
        Icon(Icons.Rounded.Settings, "Settings", Modifier.size(26.dp).graphicsLayer { rotationZ = angle }, tint = Color.White)
    }
}
