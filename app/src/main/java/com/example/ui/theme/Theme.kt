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
data class BizExtendedColors(
    val glassSurface: Color,
    val glassBorder: Color,
    val ambientTop: Color,
    val ambientMid: Color,
    val ambientBottom: Color,
    val navyBrand: Color,
    val skyAccent: Color,
    val iceTint: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val isDark: Boolean
)

val LocalBizColors = staticCompositionLocalOf {
    BizExtendedColors(
        glassSurface = PureWhite.copy(alpha = 0.88f),
        glassBorder = SoftBlue.copy(alpha = 0.75f),
        ambientTop = IceBlue,
        ambientMid = BackgroundIce,
        ambientBottom = PureWhite,
        navyBrand = DeepNavy,
        skyAccent = SkyBlue,
        iceTint = IceBlue,
        success = StatusSuccess,
        successContainer = StatusSuccessBg,
        warning = StatusWarning,
        warningContainer = StatusWarningBg,
        danger = StatusDanger,
        dangerContainer = StatusDangerBg,
        isDark = false
    )
}

val LocalReducedMotion = staticCompositionLocalOf { false }

private val LightColorScheme = lightColorScheme(
    primary = PrimaryBlue,
    onPrimary = PureWhite,
    primaryContainer = IceBlue,
    onPrimaryContainer = DeepNavy,
    secondary = DeepNavy,
    onSecondary = PureWhite,
    secondaryContainer = SoftBlue,
    onSecondaryContainer = DeepNavy,
    tertiary = SkyBlue,
    onTertiary = DeepNavy,
    background = BackgroundIce,
    onBackground = TextPrimaryLight,
    surface = PureWhite,
    onSurface = TextPrimaryLight,
    surfaceVariant = IceBlue,
    onSurfaceVariant = TextSecondaryLight,
    outline = SoftBlue,
    outlineVariant = IceBlue,
    error = StatusDanger,
    onError = PureWhite,
    errorContainer = StatusDangerBg,
    onErrorContainer = StatusDangerDarkBg
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimaryBlue,
    onPrimary = DarkBackground,
    primaryContainer = DarkSurfaceVariant,
    onPrimaryContainer = IceBlue,
    secondary = SkyBlue,
    onSecondary = DarkBackground,
    secondaryContainer = DarkBorder,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = PrimaryBlue,
    onTertiary = PureWhite,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = DarkSurfaceVariant,
    error = StatusDanger,
    onError = PureWhite,
    errorContainer = StatusDangerDarkBg,
    onErrorContainer = StatusDangerBg
)

val BizShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BizConsultTheme(
    darkTheme: Boolean = false,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extended = if (darkTheme) {
        BizExtendedColors(
            glassSurface = DarkSurface.copy(alpha = 0.90f),
            glassBorder = DarkBorder.copy(alpha = 0.85f),
            ambientTop = DarkSurfaceVariant,
            ambientMid = DarkBackground,
            ambientBottom = DarkBackground,
            navyBrand = SkyBlue,
            skyAccent = SkyBlue,
            iceTint = DarkSurfaceVariant,
            success = StatusSuccess,
            successContainer = StatusSuccessDarkBg,
            warning = StatusWarning,
            warningContainer = StatusWarningDarkBg,
            danger = StatusDanger,
            dangerContainer = StatusDangerDarkBg,
            isDark = true
        )
    } else {
        BizExtendedColors(
            glassSurface = PureWhite.copy(alpha = 0.90f),
            glassBorder = SoftBlue.copy(alpha = 0.78f),
            ambientTop = IceBlue,
            ambientMid = BackgroundIce,
            ambientBottom = PureWhite,
            navyBrand = DeepNavy,
            skyAccent = SkyBlue,
            iceTint = IceBlue,
            success = StatusSuccess,
            successContainer = StatusSuccessBg,
            warning = StatusWarning,
            warningContainer = StatusWarningBg,
            danger = StatusDanger,
            dangerContainer = StatusDangerBg,
            isDark = false
        )
    }

    CompositionLocalProvider(
        LocalBizColors provides extended,
        LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BizConsultTypography,
            shapes = BizShapes,
            content = content
        )
    }
}
