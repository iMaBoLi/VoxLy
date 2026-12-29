@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package ir.voxly.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import ir.voxly.app.R

val RecordRed = Color(0xFFDC2626)

private val Light = lightColorScheme(
    primary = Color(0xFF2563EB), onPrimary = Color.White,
    primaryContainer = Color(0xFFDBE7FF), onPrimaryContainer = Color(0xFF10275C),
    secondaryContainer = Color(0xFFDBE7FF), onSecondaryContainer = Color(0xFF10275C),
    background = Color(0xFFF5F7FA), onBackground = Color(0xFF101828),
    surface = Color(0xFFF5F7FA), onSurface = Color(0xFF101828),
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE9EDF3),
    onSurfaceVariant = Color(0xFF475467), outline = Color(0xFF98A2B3), outlineVariant = Color(0xFFD6DCE5),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF7BA7FF), onPrimary = Color(0xFF07163A),
    primaryContainer = Color(0xFF1D3A72), onPrimaryContainer = Color(0xFFDBE7FF),
    secondaryContainer = Color(0xFF1D3A72), onSecondaryContainer = Color(0xFFDBE7FF),
    background = Color(0xFF0E1422), onBackground = Color(0xFFE6EAF2),
    surface = Color(0xFF0E1422), onSurface = Color(0xFFE6EAF2),
    surfaceContainer = Color(0xFF171F31), surfaceContainerHigh = Color(0xFF1D263A), surfaceContainerHighest = Color(0xFF26314A),
    onSurfaceVariant = Color(0xFFAEB8CB), outline = Color(0xFF6B7791), outlineVariant = Color(0xFF2E3951),
)

private val Vazirmatn = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.Bold).map {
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

/** [theme]: "system", "light" or "dark". The interface is Persian, so always right-to-left. */
@Composable
fun VoxTheme(theme: String = "system", content: @Composable () -> Unit) {
    val dark = theme == "dark" || (theme == "system" && isSystemInDarkTheme())
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppType) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }
}
