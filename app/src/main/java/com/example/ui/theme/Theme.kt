package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class StampMateExtraColors(
    val success: Color,
    val border: Color,
    val muted: Color,
)

private val LightExtraColors = StampMateExtraColors(
    success = LightSuccess,
    border = LightBorder,
    muted = LightMuted,
)

private val DarkExtraColors = StampMateExtraColors(
    success = DarkSuccess,
    border = DarkBorder,
    muted = DarkMuted,
)

val LocalStampMateExtraColors = staticCompositionLocalOf { LightExtraColors }

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    background = LightBackground,
    onBackground = LightText,
    surface = LightCard,
    onSurface = LightText,
    surfaceVariant = LightCard,
    onSurfaceVariant = LightMuted,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = LightDanger,
    primaryContainer = LightPrimary.copy(alpha = 0.14f),
    onPrimaryContainer = LightPrimary,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkCard,
    onSurface = DarkText,
    surfaceVariant = DarkCard,
    onSurfaceVariant = DarkMuted,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = DarkDanger,
    primaryContainer = DarkPrimary.copy(alpha = 0.18f),
    onPrimaryContainer = DarkPrimary,
)

val StampMateShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun StampMateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extraColors = if (darkTheme) DarkExtraColors else LightExtraColors

    CompositionLocalProvider(LocalStampMateExtraColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StampMateTypography,
            shapes = StampMateShapes,
            content = content,
        )
    }
}

val MaterialTheme.extraColors: StampMateExtraColors
    @Composable
    get() = LocalStampMateExtraColors.current
