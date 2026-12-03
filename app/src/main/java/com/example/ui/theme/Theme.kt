package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class RoyalChessExtendedColors(
    val gold: Color,
    val goldRich: Color,
    val goldContainer: Color,
    val onGoldContainer: Color,
    val skyBlue: Color,
    val skyBlueContainer: Color,
    val onSkyBlueContainer: Color,
    val royalDeep: Color,
    val royalMidnight: Color,
    val cardBorder: Color
)

val LocalRoyalChessColors = staticCompositionLocalOf {
    RoyalChessExtendedColors(
        gold = RoyalGold,
        goldRich = RoyalGoldRich,
        goldContainer = RoyalGoldContainer,
        onGoldContainer = RoyalGoldDeep,
        skyBlue = SkyBlue,
        skyBlueContainer = SkyBlueContainer,
        onSkyBlueContainer = SkyBlueDeep,
        royalDeep = RoyalBlueDeep,
        royalMidnight = RoyalBlueMidnight,
        cardBorder = RoyalBlueBorder
    )
}

private val RoyalLightColorScheme = lightColorScheme(
    primary = RoyalBlue,
    onPrimary = PureWhite,
    primaryContainer = RoyalBlueContainer,
    onPrimaryContainer = RoyalBlueDeep,
    secondary = SkyBlue,
    onSecondary = RoyalInk,
    secondaryContainer = SkyBlueContainer,
    onSecondaryContainer = SkyBlueDeep,
    tertiary = RoyalGold,
    onTertiary = RoyalInk,
    tertiaryContainer = RoyalGoldContainer,
    onTertiaryContainer = RoyalGoldDeep,
    background = PorcelainSurface,
    onBackground = RoyalInk,
    surface = PureWhite,
    onSurface = RoyalInk,
    surfaceVariant = AlabasterContainer,
    onSurfaceVariant = RoyalSlate,
    outline = RoyalBlueBorder,
    outlineVariant = Color(0xFFE4ECF8),
    error = RoyalError,
    onError = PureWhite,
    errorContainer = RoyalErrorContainer,
    onErrorContainer = RoyalError
)

private val RoyalDarkColorScheme = darkColorScheme(
    primary = SkyBlue,
    onPrimary = DarkNavyBackground,
    primaryContainer = RoyalBlueDeep,
    onPrimaryContainer = PureWhite,
    secondary = RoyalBlue,
    onSecondary = PureWhite,
    secondaryContainer = DarkNavySurfaceElevated,
    onSecondaryContainer = SkyBlue,
    tertiary = RoyalGold,
    onTertiary = RoyalInk,
    tertiaryContainer = Color(0xFF3E300B),
    onTertiaryContainer = RoyalGold,
    background = DarkNavyBackground,
    onBackground = DarkOnSurface,
    surface = DarkNavySurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkNavySurfaceElevated,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkNavyBorder,
    outlineVariant = Color(0xFF1A315B),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF4E0002)
)

private val LightExtendedColors = RoyalChessExtendedColors(
    gold = RoyalGold,
    goldRich = RoyalGoldRich,
    goldContainer = RoyalGoldContainer,
    onGoldContainer = RoyalGoldDeep,
    skyBlue = SkyBlue,
    skyBlueContainer = SkyBlueContainer,
    onSkyBlueContainer = SkyBlueDeep,
    royalDeep = RoyalBlueDeep,
    royalMidnight = RoyalBlueMidnight,
    cardBorder = RoyalBlueBorder
)

private val DarkExtendedColors = RoyalChessExtendedColors(
    gold = RoyalGold,
    goldRich = RoyalGold,
    goldContainer = Color(0xFF3A2D0C),
    onGoldContainer = RoyalGold,
    skyBlue = SkyBlue,
    skyBlueContainer = Color(0xFF0E3454),
    onSkyBlueContainer = SkyBlue,
    royalDeep = RoyalBlue,
    royalMidnight = DarkNavyBackground,
    cardBorder = DarkNavyBorder
)

object RoyalChessThemeTokens {
    val extendedColors: RoyalChessExtendedColors
        @Composable
        get() = LocalRoyalChessColors.current
}

@Composable
fun RoyalChessTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) RoyalDarkColorScheme else RoyalLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalRoyalChessColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RoyalChessTypography,
            shapes = RoyalChessShapes,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    RoyalChessTheme(darkTheme = darkTheme, content = content)
}
