package com.example.filemanageragent.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = AgentBlue,
    onPrimary = Color.White,
    primaryContainer = FileManagerColors.BlueSoft,
    onPrimaryContainer = Color(0xFF173F88),
    secondary = AgentPurple,
    onSecondary = Color.White,
    secondaryContainer = FileManagerColors.PurpleSoft,
    onSecondaryContainer = Color(0xFF3F2A8A),
    tertiary = AgentMint,
    onTertiary = Color.White,
    tertiaryContainer = FileManagerColors.MintSoft,
    onTertiaryContainer = Color(0xFF075E51),
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = Color(0xFFF3F5F8),
    onSurfaceVariant = LightTextMuted,
    outline = LightOutline,
    outlineVariant = FileManagerColors.CardBorder,
    error = FileManagerColors.Red,
    errorContainer = FileManagerColors.RedSoft,
)

private val DarkColors = darkColorScheme(
    primary = AgentBlueDark,
    onPrimary = Color(0xFF092C67),
    primaryContainer = Color(0xFF18396F),
    secondary = Color(0xFFCBBEFF),
    secondaryContainer = Color(0xFF3D3370),
    tertiary = Color(0xFF79DEC9),
    background = DarkBackground,
    surface = DarkSurface,
    surfaceVariant = Color(0xFF232836),
    onSurfaceVariant = Color(0xFFB9C1D0),
    outline = Color(0xFF3A4252),
)

@Composable
fun FileManagerAgentTheme(
    darkTheme: Boolean = false,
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
