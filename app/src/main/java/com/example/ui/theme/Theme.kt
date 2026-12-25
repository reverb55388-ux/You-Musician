package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemeMode

private val YouMusicianDarkColorScheme = darkColorScheme(
    primary = ElectricBlueDark,
    onPrimary = ElectricBlueOnPrimaryDark,
    primaryContainer = ElectricBlueContainerDark,
    onPrimaryContainer = ElectricBlueOnContainerDark,
    secondary = BrandGoldDark,
    onSecondary = BrandGoldOnSecondaryDark,
    secondaryContainer = BrandGoldContainerDark,
    onSecondaryContainer = BrandGoldOnContainerDark,
    tertiary = HeartRoseDark,
    onTertiary = HeartRoseOnTertiaryDark,
    background = MidnightBackground,
    onBackground = SnowOnDark,
    surface = MidnightSurface,
    onSurface = SnowOnDark,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = CoolSilverDark,
    surfaceContainerLowest = MidnightBackground,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = MidnightSurfaceVariant,
    surfaceContainerHigh = MidnightSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF26336B),
    outline = MidnightOutline,
    outlineVariant = MidnightOutlineVariant,
    error = ErrorRedDark,
)

private val YouMusicianLightColorScheme = lightColorScheme(
    primary = RoyalBlueLight,
    onPrimary = RoyalBlueOnPrimaryLight,
    primaryContainer = RoyalBlueContainerLight,
    onPrimaryContainer = RoyalBlueOnContainerLight,
    secondary = BrandGoldLight,
    onSecondary = BrandGoldOnSecondaryLight,
    secondaryContainer = BrandGoldContainerLight,
    onSecondaryContainer = BrandGoldOnContainerLight,
    tertiary = HeartRoseLight,
    onTertiary = HeartRoseOnTertiaryLight,
    background = AlabasterBackground,
    onBackground = NavyInkLight,
    surface = AlabasterSurface,
    onSurface = NavyInkLight,
    surfaceVariant = AlabasterSurfaceVariant,
    onSurfaceVariant = SlateMutedLight,
    surfaceContainerLowest = AlabasterSurface,
    surfaceContainerLow = AlabasterBackground,
    surfaceContainer = AlabasterSurfaceVariant,
    surfaceContainerHigh = AlabasterSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFCFDAEE),
    outline = AlabasterOutline,
    outlineVariant = AlabasterOutlineVariant,
    error = ErrorRedLight,
)

private val YouMusicianShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun YouMusicianTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colorScheme = if (isDark) YouMusicianDarkColorScheme else YouMusicianLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = YouMusicianTypography,
        shapes = YouMusicianShapes,
        content = content,
    )
}
