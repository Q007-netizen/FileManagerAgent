package com.example.filemanageragent.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = AgentBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEAF2FF),
    onPrimaryContainer = Color(0xFF194185),
    secondary = AgentPurple,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF2F4F7),
    onSecondaryContainer = Color(0xFF344054),
    tertiary = AgentMint,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFECFDF3),
    onTertiaryContainer = Color(0xFF05603A),
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = Color(0xFFF2F4F7),
    onSurfaceVariant = LightTextMuted,
    outline = LightOutline,
    outlineVariant = Color(0xFFE4E7EC),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val DarkColors = darkColorScheme(
    primary = AgentBlueDark,
    onPrimary = Color(0xFF092C67),
    primaryContainer = Color(0xFF18396F),
    secondary = Color(0xFFB8C0CC),
    onSecondary = Color(0xFF23262D),
    secondaryContainer = Color(0xFF30343B),
    onSecondaryContainer = Color(0xFFE4E7EC),
    tertiary = Color(0xFF79DEC9),
    onTertiary = Color(0xFF00382F),
    tertiaryContainer = Color(0xFF005144),
    onTertiaryContainer = Color(0xFF98FBE5),
    background = DarkBackground,
    onBackground = Color(0xFFE1E5EF),
    surface = DarkSurface,
    onSurface = Color(0xFFE1E5EF),
    surfaceVariant = Color(0xFF24272D),
    onSurfaceVariant = Color(0xFFB8C0CC),
    outline = Color(0xFF454A53),
    outlineVariant = Color(0xFF30343B),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun FileManagerAgentTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FileManagerTypography,
        shapes = FileManagerShapes,
        content = content,
    )
}
