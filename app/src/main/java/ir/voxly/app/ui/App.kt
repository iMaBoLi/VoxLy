@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.voxly.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.voxly.app.Recording
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import ir.voxly.app.MainViewModel

enum class Screen(val title: String) { Home("VoxLy"), Models("Models"), History("History"), Settings("Settings") }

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
    Aurora(vm.level, vm.recording == Recording.Listening, Modifier.matchParentSize())
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (screen == Screen.Home) VoxLogo(Modifier.size(34.dp), active = vm.recording == Recording.Listening)
                        Text(screen.title)
                    }
                },
                navigationIcon = {
                    if (screen != Screen.Home) {
                        IconButton(onClick = { screen = Screen.Home }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    }
                },
                actions = {
                    if (screen == Screen.Home) {
                        IconButton(onClick = { screen = Screen.History }) { Icon(Icons.Rounded.History, "History") }
                        IconButton(onClick = { screen = Screen.Settings }) { Icon(Icons.Rounded.Settings, "Settings") }
                    }
                },
            )
        },
    ) { padding: PaddingValues ->
        when (screen) {
            Screen.Home -> HomeScreen(vm, padding, snackbar, openModels = { screen = Screen.Models })
            Screen.Models -> ModelsScreen(vm, padding)
            Screen.History -> HistoryScreen(vm, padding, openHome = { screen = Screen.Home })
            Screen.Settings -> SettingsScreen(vm, padding)
        }
    }
    }
}
