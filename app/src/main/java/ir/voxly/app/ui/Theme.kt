@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package ir.voxly.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import ir.voxly.app.R
import ir.voxly.app.data.Palette

val RecordRed = Color(0xFFFF5A5F)
var VoiceCyan by mutableStateOf(Color(0xFF35D0E5))
    private set
var VoiceViolet by mutableStateOf(Color(0xFF7C6CFF))
    private set

private val Light = lightColorScheme(
    primary = Color(0xFF2563EB), onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE), onPrimaryContainer = Color(0xFF12366F),
    secondary = Color(0xFF0284C7), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE), onSecondaryContainer = Color(0xFF0C4A6E),
    background = Color(0xFFF6F8FC), onBackground = Color(0xFF172033),
    surface = Color(0xFFF6F8FC), onSurface = Color(0xFF172033),
    surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFF0F4FA),
    surfaceContainerHighest = Color(0xFFE7EEF8),
    onSurfaceVariant = Color(0xFF53627A), outline = Color(0xFF8998AF), outlineVariant = Color(0xFFDCE4EF),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF60A5FA), onPrimary = Color(0xFF08234A),
    primaryContainer = Color(0xFF173B67), onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF38BDF8), onSecondary = Color(0xFF08283B),
    secondaryContainer = Color(0xFF12374F), onSecondaryContainer = Color(0xFFD7F0FF),
    background = Color(0xFF0B1220), onBackground = Color(0xFFE7EDF6),
    surface = Color(0xFF0B1220), onSurface = Color(0xFFE7EDF6),
    surfaceContainerLow = Color(0xFF111C2E), surfaceContainer = Color(0xFF13213A), surfaceContainerHigh = Color(0xFF1B2B47),
    surfaceContainerHighest = Color(0xFF243858),
    onSurfaceVariant = Color(0xFFB2C0D4), outline = Color(0xFF7D91AE), outlineVariant = Color(0xFF2B3D59),
)

private val Vazirmatn = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.Bold, FontWeight.ExtraBold).map {
        Font(R.font.vazirmatn, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private val AppType = Typography().run {
    Typography(
        headlineSmall = headlineSmall.copy(fontFamily = Vazirmatn, fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontFamily = Vazirmatn, fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.copy(fontFamily = Vazirmatn),
        bodyLarge = bodyLarge.copy(fontFamily = Vazirmatn),
        bodyMedium = bodyMedium.copy(fontFamily = Vazirmatn),
        bodySmall = bodySmall.copy(fontFamily = Vazirmatn),
        labelLarge = labelLarge.copy(fontFamily = Vazirmatn),
        labelMedium = labelMedium.copy(fontFamily = Vazirmatn),
        labelSmall = labelSmall.copy(fontFamily = Vazirmatn),
    )
}

/** [theme]: "system", "light", "dark" or "black"; [accent]: a [Palette] name. */
@Composable
fun VoxTheme(theme: String = "system", accent: String = "ocean", content: @Composable () -> Unit) {
    val palette = Palette.of(accent)
    SideEffect {
        VoiceViolet = Color(palette.main)
        VoiceCyan = Color(palette.second)
    }
    val dark = theme == "dark" || theme == "black" || (theme == "system" && isSystemInDarkTheme())
    var colors = if (dark) Dark else Light
    colors = colors.copy(
        primary = lerp(Color(palette.main), if (dark) Color.White else Color.Black, if (dark) 0.3f else 0.2f),
    )
    if (theme == "black") {
        colors = colors.copy(
            background = Color.Black, surface = Color.Black,
            surfaceContainerLow = Color(0xFF080D16), surfaceContainer = Color(0xFF0C1422),
            surfaceContainerHigh = Color(0xFF142137), surfaceContainerHighest = Color(0xFF1D2E49),
        )
    }
    MaterialTheme(colorScheme = colors, typography = AppType, content = content)
}
