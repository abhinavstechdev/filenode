package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class AppThemeMode(val label: String) {
    SYSTEM("Follow System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED"),
}

@Immutable
data class FileNodePalette(
    val isDark: Boolean,
    val isAmoled: Boolean,
    val primaryBg: Color,
    val secondaryBg: Color,
    val cardBg: Color,
    val elevatedCardBg: Color,
    val darkSurface: Color,
    val onDarkSurface: Color,
    val onDarkSurfaceSecondary: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val divider: Color,
    val accent: Color,
    val activeChipBg: Color,
    val activeChipText: Color,
    val inactiveDot: Color,
    val navContainerBg: Color,
    val navSelectedPillBg: Color,
    val navSelectedContent: Color,
    val navUnselectedContent: Color,
    val chartChartDarkDot: Color,
    val chartChartMidDot: Color,
    val chartChartLightDot: Color,
    val chartChartFaintDot: Color,
)

val LocalFileNodePalette = staticCompositionLocalOf {
    buildLightPalette(FileNodeRed)
}

private fun buildLightPalette(accent: Color) = FileNodePalette(
    isDark = false,
    isAmoled = false,
    primaryBg = LightPrimaryBackground,
    secondaryBg = LightSecondaryBackground,
    cardBg = LightCardBackground,
    elevatedCardBg = PureWhite,
    darkSurface = LightPrimaryDarkSurface,
    onDarkSurface = PureWhite,
    onDarkSurfaceSecondary = Color(0xFFB3B3B0),
    primaryText = LightPrimaryText,
    secondaryText = LightSecondaryText,
    divider = LightDivider,
    accent = accent,
    activeChipBg = LightPrimaryDarkSurface,
    activeChipText = PureWhite,
    inactiveDot = NeutralGrayDot,
    navContainerBg = LightSecondaryBackground,
    navSelectedPillBg = LightPrimaryDarkSurface,
    navSelectedContent = PureWhite,
    navUnselectedContent = LightPrimaryText,
    chartChartDarkDot = LightPrimaryDarkSurface,
    chartChartMidDot = Color(0xFF757573),
    chartChartLightDot = Color(0xFFB5B5B2),
    chartChartFaintDot = Color(0xFFDADAD7),
)

private fun buildDarkPalette(accent: Color) = FileNodePalette(
    isDark = true,
    isAmoled = false,
    primaryBg = DarkPrimaryBackground,
    secondaryBg = DarkSecondaryBackground,
    cardBg = DarkCardBackground,
    elevatedCardBg = Color(0xFF2B2B2B),
    darkSurface = Color(0xFF1A1A1A),
    onDarkSurface = DarkPrimaryText,
    onDarkSurfaceSecondary = DarkSecondaryText,
    primaryText = DarkPrimaryText,
    secondaryText = DarkSecondaryText,
    divider = DarkDivider,
    accent = accent,
    activeChipBg = DarkPrimaryText,
    activeChipText = DarkPrimaryBackground,
    inactiveDot = Color(0xFF424242),
    navContainerBg = DarkSecondaryBackground,
    navSelectedPillBg = PureWhite,
    navSelectedContent = PureBlack,
    navUnselectedContent = DarkSecondaryText,
    chartChartDarkDot = PureWhite,
    chartChartMidDot = Color(0xFF999999),
    chartChartLightDot = Color(0xFF5A5A5A),
    chartChartFaintDot = Color(0xFF333333),
)

private fun buildAmoledPalette(accent: Color) = FileNodePalette(
    isDark = true,
    isAmoled = true,
    primaryBg = AmoledPrimaryBackground,
    secondaryBg = AmoledSecondaryBackground,
    cardBg = AmoledCardBackground,
    elevatedCardBg = AmoledElevatedSurface,
    darkSurface = AmoledCardBackground,
    onDarkSurface = AmoledPrimaryText,
    onDarkSurfaceSecondary = AmoledSecondaryText,
    primaryText = AmoledPrimaryText,
    secondaryText = AmoledSecondaryText,
    divider = AmoledDivider,
    accent = accent,
    activeChipBg = PureWhite,
    activeChipText = PureBlack,
    inactiveDot = Color(0xFF2D2D2D),
    navContainerBg = AmoledSecondaryBackground,
    navSelectedPillBg = PureWhite,
    navSelectedContent = PureBlack,
    navUnselectedContent = AmoledSecondaryText,
    chartChartDarkDot = PureWhite,
    chartChartMidDot = Color(0xFF8E8E8E),
    chartChartLightDot = Color(0xFF4E4E4E),
    chartChartFaintDot = Color(0xFF242424),
)

val FileNodeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FileNodeTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    accentColor: Color = FileNodeRed,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val resolvedMode = when (themeMode) {
        AppThemeMode.SYSTEM -> if (systemDark) AppThemeMode.DARK else AppThemeMode.LIGHT
        else -> themeMode
    }

    val palette = when (resolvedMode) {
        AppThemeMode.LIGHT -> buildLightPalette(accentColor)
        AppThemeMode.DARK -> buildDarkPalette(accentColor)
        AppThemeMode.AMOLED -> buildAmoledPalette(accentColor)
        AppThemeMode.SYSTEM -> buildLightPalette(accentColor)
    }

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = PureWhite,
            secondary = palette.elevatedCardBg,
            onSecondary = palette.primaryText,
            background = palette.primaryBg,
            onBackground = palette.primaryText,
            surface = palette.secondaryBg,
            onSurface = palette.primaryText,
            surfaceVariant = palette.cardBg,
            onSurfaceVariant = palette.secondaryText,
            outline = palette.divider,
            error = FileNodeRed,
            onError = PureWhite,
        )
    } else {
        lightColorScheme(
            primary = palette.darkSurface,
            onPrimary = PureWhite,
            secondary = palette.cardBg,
            onSecondary = palette.primaryText,
            background = palette.primaryBg,
            onBackground = palette.primaryText,
            surface = palette.secondaryBg,
            onSurface = palette.primaryText,
            surfaceVariant = palette.cardBg,
            onSurfaceVariant = palette.secondaryText,
            outline = palette.divider,
            error = FileNodeRed,
            onError = PureWhite,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = Color.Transparent.toArgb()
                window.navigationBarColor = Color.Transparent.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !palette.isDark
                controller.isAppearanceLightNavigationBars = !palette.isDark
            }
        }
    }

    CompositionLocalProvider(LocalFileNodePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FileNodeTypography,
            shapes = FileNodeShapes,
            content = content,
        )
    }
}
