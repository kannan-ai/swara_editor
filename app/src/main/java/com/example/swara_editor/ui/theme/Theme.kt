package com.example.swara_editor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.swara_editor.videoeditor.data.AppSettings

val SwaraLavenderPrimary = Color(0xFFD0BCFF)
val SwaraPurplePrimary = Color(0xFF6750A4)

val SwaraOledColorScheme = darkColorScheme(
    primary = SwaraLavenderPrimary,
    secondary = PurpleGrey80,
    tertiary = Pink80,
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF101010),
    secondaryContainer = Color(0xFF121212),
    onBackground = Color.White,
    onSurface = Color.White
)

val SwaraDarkColorScheme = darkColorScheme(
    primary = SwaraLavenderPrimary,
    secondary = PurpleGrey80,
    tertiary = Pink80,
    background = Color(0xFF121212),
    surface = Color(0xFF1E1E1E),
    surfaceVariant = Color(0xFF2A2A2A),
    secondaryContainer = Color(0xFF1E1E1E),
    onBackground = Color.White,
    onSurface = Color.White
)

val SwaraLightColorScheme = lightColorScheme(
    primary = SwaraPurplePrimary,
    secondary = PurpleGrey40,
    tertiary = Pink40,
    background = Color(0xFFF8F9FA),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE9ECEF),
    secondaryContainer = Color(0xFFE8E0F5),
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F)
)

@Composable
fun Swara_editorTheme(
    settings: AppSettings = AppSettings(),
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        !darkTheme -> SwaraLightColorScheme
        settings.isOledEnabled -> SwaraOledColorScheme
        else -> SwaraDarkColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
