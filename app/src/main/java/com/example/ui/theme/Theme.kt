package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.local.ThemeMode

@Immutable
data class ChimeraExtendedColors(
    val hairlineBorder: Color,
    val strongBorder: Color,
    val userBubble: Color,
    val statusOk: Color,
    val statusOkBg: Color,
    val statusWarn: Color,
    val statusWarnBg: Color,
    val statusErr: Color,
    val statusErrBg: Color,
    val accentSubtle: Color,
    val codeSurface: Color,
    val isDark: Boolean
)

val LocalChimeraColors = staticCompositionLocalOf {
    ChimeraExtendedColors(
        hairlineBorder = OledBorder,
        strongBorder = OledBorderStrong,
        userBubble = ChimeraUserBubbleBlue,
        statusOk = ChimeraOkGreen,
        statusOkBg = ChimeraOkGreenSubtle,
        statusWarn = ChimeraWarnAmber,
        statusWarnBg = ChimeraWarnAmberSubtle,
        statusErr = ChimeraErrRed,
        statusErrBg = ChimeraErrRedSubtle,
        accentSubtle = ChimeraAccentBlueSubtle,
        codeSurface = Color(0xFF0A0A0C),
        isDark = true
    )
}

private val OledColorScheme = darkColorScheme(
    primary = ChimeraAccentBlue,
    onPrimary = ChimeraWhite,
    primaryContainer = ChimeraUserBubbleBlue,
    onPrimaryContainer = ChimeraWhite,
    secondary = ChimeraPurple,
    onSecondary = ChimeraWhite,
    tertiary = ChimeraOkGreen,
    onTertiary = OledBackground,
    background = OledBackground,
    onBackground = ChimeraWhite,
    surface = OledCard,
    onSurface = ChimeraWhite,
    surfaceVariant = OledElevated,
    onSurfaceVariant = ChimeraMutedDark,
    surfaceContainerLowest = OledBackground,
    surfaceContainerLow = Color(0xFF0C0C0E),
    surfaceContainer = OledCard,
    surfaceContainerHigh = OledElevated,
    surfaceContainerHighest = OledGroupedCard,
    outline = OledBorderStrong,
    outlineVariant = OledBorder,
    error = ChimeraErrRed,
    onError = OledBackground,
    errorContainer = ChimeraErrRedSubtle,
    onErrorContainer = ChimeraErrRed
)

private val CharcoalColorScheme = darkColorScheme(
    primary = ChimeraAccentBlue,
    onPrimary = ChimeraWhite,
    primaryContainer = ChimeraUserBubbleBlue,
    onPrimaryContainer = ChimeraWhite,
    secondary = ChimeraPurple,
    onSecondary = ChimeraWhite,
    tertiary = ChimeraOkGreen,
    onTertiary = CharcoalBackground,
    background = CharcoalBackground,
    onBackground = ChimeraWhite,
    surface = CharcoalCard,
    onSurface = ChimeraWhite,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = ChimeraMutedDark,
    surfaceContainerLowest = CharcoalBackground,
    surfaceContainerLow = Color(0xFF19191B),
    surfaceContainer = CharcoalCard,
    surfaceContainerHigh = CharcoalElevated,
    surfaceContainerHighest = Color(0xFF323236),
    outline = OledBorderStrong,
    outlineVariant = OledBorder,
    error = ChimeraErrRed,
    onError = CharcoalBackground,
    errorContainer = ChimeraErrRedSubtle,
    onErrorContainer = ChimeraErrRed
)

private val ChimeraLightColorScheme = lightColorScheme(
    primary = ChimeraUserBubbleBlue,
    onPrimary = ChimeraWhite,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF002454),
    secondary = Color(0xFF6B5CE7),
    onSecondary = ChimeraWhite,
    tertiary = LightOkGreen,
    onTertiary = ChimeraWhite,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightCard,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevated,
    onSurfaceVariant = LightTextMuted,
    surfaceContainerLowest = LightCard,
    surfaceContainerLow = Color(0xFFF7F7F8),
    surfaceContainer = LightElevated,
    surfaceContainerHigh = Color(0xFFEAEAEF),
    surfaceContainerHighest = Color(0xFFE0E0E6),
    outline = LightBorderStrong,
    outlineVariant = LightBorder,
    error = LightErrRed,
    onError = ChimeraWhite,
    errorContainer = Color(0xFFFFE5E6),
    onErrorContainer = LightErrRed
)

@Composable
fun ChimeraTheme(
    themeMode: ThemeMode = ThemeMode.OLED,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        ThemeMode.OLED -> OledColorScheme
        ThemeMode.CHARCOAL -> CharcoalColorScheme
        ThemeMode.LIGHT -> ChimeraLightColorScheme
    }
    val extended = when (themeMode) {
        ThemeMode.OLED, ThemeMode.CHARCOAL -> ChimeraExtendedColors(
            hairlineBorder = OledBorder,
            strongBorder = OledBorderStrong,
            userBubble = ChimeraUserBubbleBlue,
            statusOk = ChimeraOkGreen,
            statusOkBg = ChimeraOkGreenSubtle,
            statusWarn = ChimeraWarnAmber,
            statusWarnBg = ChimeraWarnAmberSubtle,
            statusErr = ChimeraErrRed,
            statusErrBg = ChimeraErrRedSubtle,
            accentSubtle = ChimeraAccentBlueSubtle,
            codeSurface = if (themeMode == ThemeMode.OLED) Color(0xFF09090B) else Color(0xFF101013),
            isDark = true
        )
        ThemeMode.LIGHT -> ChimeraExtendedColors(
            hairlineBorder = LightBorder,
            strongBorder = LightBorderStrong,
            userBubble = ChimeraUserBubbleBlue,
            statusOk = LightOkGreen,
            statusOkBg = Color(0x1F2E8B57),
            statusWarn = Color(0xFFB77400),
            statusWarnBg = Color(0x22B77400),
            statusErr = LightErrRed,
            statusErrBg = Color(0x1FB81E24),
            accentSubtle = Color(0x1A006CEB),
            codeSurface = Color(0xFFF4F4F6),
            isDark = false
        )
    }

    CompositionLocalProvider(LocalChimeraColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ChimeraTypography,
            content = content
        )
    }
}
