package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val TallerDarkColorScheme = darkColorScheme(
    primary = CmykCyan,
    onPrimary = OnCmykCyan,
    primaryContainer = CmykCyanContainer,
    onPrimaryContainer = TextPrimaryDark,
    secondary = CmykMagenta,
    onSecondary = OnCmykMagenta,
    secondaryContainer = CmykMagentaContainer,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = CmykYellow,
    onTertiary = OnCmykYellow,
    tertiaryContainer = CmykYellowContainer,
    onTertiaryContainer = TextPrimaryDark,
    background = Graphite900,
    onBackground = TextPrimaryDark,
    surface = Graphite850,
    onSurface = TextPrimaryDark,
    surfaceVariant = Graphite800,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLow = Graphite850,
    surfaceContainer = Graphite800,
    surfaceContainerHigh = Graphite700,
    outline = OutlineDark,
    outlineVariant = Graphite700,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainerDark,
    onErrorContainer = TextPrimaryDark
)

private val TallerLightColorScheme = lightColorScheme(
    primary = CyanLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2F3FC),
    onPrimaryContainer = Color(0xFF002733),
    secondary = MagentaLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD8E6),
    onSecondaryContainer = Color(0xFF3E001C),
    tertiary = Color(0xFFCC8E00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEFBF),
    onTertiaryContainer = Color(0xFF2B1D00),
    background = StudioBgLight,
    onBackground = TextPrimaryLight,
    surface = StudioSurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = StudioSurfaceVariantLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = OutlineLight,
    error = Color(0xFFD32F2F),
    onError = Color.White
)

val TallerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TallerCmykTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) TallerDarkColorScheme else TallerLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = TallerShapes,
        content = content
    )
}
