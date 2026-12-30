@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.voxly.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
var ButtonStart by mutableStateOf(Color(0xFF6A5AF0))
    private set
var ButtonEnd by mutableStateOf(Color(0xFFC24BB4))
    private set

private val Light = lightColorScheme(
    primary = Color(0xFF5B4BE0), onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E0FF), onPrimaryContainer = Color(0xFF1D1466),
    secondaryContainer = Color(0xFFE4E0FF), onSecondaryContainer = Color(0xFF1D1466),
    background = Color(0xFFF4F6FB), onBackground = Color(0xFF111A33),
    surface = Color(0xFFF4F6FB), onSurface = Color(0xFF111A33),
    surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE8EBF5),
    onSurfaceVariant = Color(0xFF4A5472), outline = Color(0xFF8E97B3), outlineVariant = Color(0xFFD5DAEA),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF9D91FF), onPrimary = Color(0xFF150E52),
    primaryContainer = Color(0xFF342A8C), onPrimaryContainer = Color(0xFFE4E0FF),
    secondaryContainer = Color(0xFF342A8C), onSecondaryContainer = Color(0xFFE4E0FF),
    background = Color(0xFF0D1230), onBackground = Color(0xFFEAEDF8),
    surface = Color(0xFF0D1230), onSurface = Color(0xFFEAEDF8),
    surfaceContainerLow = Color(0xFF192444), surfaceContainer = Color(0xFF192444), surfaceContainerHigh = Color(0xFF202C51),
    surfaceContainerHighest = Color(0xFF29365F),
    onSurfaceVariant = Color(0xFFB0B9D6), outline = Color(0xFF6F7AA0), outlineVariant = Color(0xFF313D66),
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
fun VoxTheme(theme: String = "system", accent: String = "violet", content: @Composable () -> Unit) {
    val palette = Palette.of(accent)
    SideEffect {
        VoiceViolet = Color(palette.main)
        VoiceCyan = Color(palette.second)
        ButtonStart = Color(palette.buttonStart)
        ButtonEnd = Color(palette.buttonEnd)
    }
    val dark = theme == "dark" || theme == "black" || (theme == "system" && isSystemInDarkTheme())
    var colors = if (dark) Dark else Light
    colors = colors.copy(
        primary = lerp(Color(palette.main), if (dark) Color.White else Color.Black, if (dark) 0.3f else 0.2f),
    )
    if (theme == "black") {
        colors = colors.copy(
            background = Color.Black, surface = Color.Black,
            surfaceContainerLow = Color(0xFF0C0C10), surfaceContainer = Color(0xFF0C0C10),
            surfaceContainerHigh = Color(0xFF15151C), surfaceContainerHighest = Color(0xFF22222C),
        )
    }
    MaterialTheme(colorScheme = colors, typography = AppType) {
        // No ripple: it was drawn as a faint square around round buttons. Buttons answer with their own motion.
        CompositionLocalProvider(LocalRippleConfiguration provides null, content = content)
    }
}
