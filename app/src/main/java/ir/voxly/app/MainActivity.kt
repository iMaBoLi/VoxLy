package ir.voxly.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import ir.voxly.app.ui.App
import ir.voxly.app.ui.VoxTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The header is dark in both themes, so the status bar icons stay light.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        setContent { VoxTheme(viewModel.settings.theme, viewModel.settings.accent) { App(viewModel) } }
    }

    override fun onStop() {
        super.onStop()
        // Android mutes the microphone in the background: stop and keep the text. A rotation is not leaving.
        if (!isChangingConfigurations) viewModel.stop()
    }
}
