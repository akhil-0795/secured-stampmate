package com.example.ui.theme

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
    val warning: Color,
    val warningContainer: Color,
    val border: Color,
    val muted: Color,
    val subtleSurface: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroContent: Color,
    val rewardStart: Color,
    val rewardEnd: Color,
    val honey: Color,
    val burntOrange: Color,
    val cardTint: Color,
    val info: Color,
    val accentViolet: Color,
    val heroCardStart: Color,
    val heroCardMid: Color,
    val heroCardEnd: Color,
    val rewardCardStart: Color,
    val rewardCardEnd: Color,
    val stampTrack: Color,
    val stampEmptyBg: Color,
    val stampEmptyDash: Color,
    val stampEmptyIcon: Color,
    val goldHighlight: Color,
    val goldBorder: Color,
    val rewardBorder: Color,
    val festivalSoftText: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
    val isDark: Boolean,
)

private val LightExtraColors = StampMateExtraColors(
    success = LightSuccess,
    warning = LightWarning,
    warningContainer = LightWarningContainer,
    border = LightBorder,
    muted = LightMuted,
    subtleSurface = LightSubtleSurface,
    heroStart = LightHeroStart,
    heroEnd = LightHeroEnd,
    heroContent = LightOnPrimaryContainer,
    rewardStart = LightRewardStart,
    rewardEnd = LightRewardEnd,
    honey = LightWarning,
    burntOrange = LightTertiary,
    cardTint = LightSubtleSurface,
    info = LightInfo,
    accentViolet = LightAccentViolet,
    heroCardStart = LightHeroCardStart,
    heroCardMid = LightHeroCardMid,
    heroCardEnd = LightHeroCardEnd,
    rewardCardStart = LightRewardCardStart,
    rewardCardEnd = LightRewardCardEnd,
    stampTrack = LightStampTrack,
    stampEmptyBg = LightStampEmptyBg,
    stampEmptyDash = LightStampEmptyDash,
    stampEmptyIcon = LightStampEmptyIcon,
    goldHighlight = LightStampGoldHighlight,
    goldBorder = LightStampGoldBorder,
    rewardBorder = LightRewardBorder,
    festivalSoftText = LightFestivalSoftText,
    shimmerBase = LightShimmerBase,
    shimmerHighlight = LightShimmerHighlight,
    isDark = false,
)

private val DarkExtraColors = StampMateExtraColors(
    success = DarkSuccess,
    warning = DarkWarning,
    warningContainer = DarkWarningContainer,
    border = DarkBorder,
    muted = DarkMuted,
    subtleSurface = DarkSubtleSurface,
    heroStart = DarkHeroStart,
    heroEnd = DarkHeroEnd,
    heroContent = DarkText,
    rewardStart = DarkRewardStart,
    rewardEnd = DarkRewardEnd,
    honey = DarkWarning,
    burntOrange = DarkTertiary,
    cardTint = DarkSubtleSurface,
    info = DarkInfo,
    accentViolet = DarkAccentViolet,
    heroCardStart = DarkHeroCardStart,
    heroCardMid = DarkHeroCardStart,
    heroCardEnd = DarkHeroCardEnd,
    rewardCardStart = DarkRewardCardStart,
    rewardCardEnd = DarkRewardCardEnd,
    stampTrack = DarkStampTrack,
    stampEmptyBg = DarkStampEmptyBg,
    stampEmptyDash = DarkStampEmptyDash,
    stampEmptyIcon = DarkStampEmptyIcon,
    goldHighlight = DarkWarning,
    goldBorder = DarkPrimary.copy(alpha = 0.55f),
    rewardBorder = DarkSuccess.copy(alpha = 0.55f),
    festivalSoftText = LightFestivalSoftText,
    shimmerBase = DarkShimmerBase,
    shimmerHighlight = DarkShimmerHighlight,
    isDark = true,
)

val LocalStampMateExtraColors = staticCompositionLocalOf { LightExtraColors }

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightPrimaryContainer,
    onSecondaryContainer = LightOnPrimaryContainer,
    tertiary = LightTertiary,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightText,
    surface = LightCard,
    onSurface = LightText,
    surfaceVariant = LightSubtleSurface,
    onSurfaceVariant = LightMuted,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = LightDanger,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = Color(0xFF062112),
    secondaryContainer = DarkPrimaryContainer,
    onSecondaryContainer = DarkOnPrimaryContainer,
    tertiary = DarkTertiary,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkCard,
    onSurface = DarkText,
    surfaceVariant = DarkSubtleSurface,
    onSurfaceVariant = DarkMuted,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = DarkDanger,
)

val StampMateShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun StampMateTheme(
    darkTheme: Boolean = false,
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
