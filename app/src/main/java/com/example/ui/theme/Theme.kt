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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemeMode

private val YouMusicianDarkColorScheme = darkColorScheme(
    primary = AmberPrimaryDark,
    onPrimary = AmberOnPrimaryDark,
    primaryContainer = AmberContainerDark,
    onPrimaryContainer = AmberOnContainerDark,
    secondary = TealSecondaryDark,
    onSecondary = TealOnSecondaryDark,
    secondaryContainer = TealContainerDark,
    onSecondaryContainer = TealOnContainerDark,
    tertiary = RoseTertiaryDark,
    onTertiary = RoseOnTertiaryDark,
    background = ObsidianBackground,
    onBackground = ChalkOnDark,
    surface = ObsidianSurface,
    onSurface = ChalkOnDark,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = SilverMutedDark,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF2D3342),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = ErrorRedDark,
)

private val YouMusicianLightColorScheme = lightColorScheme(
    primary = AmberPrimaryLight,
    onPrimary = AmberOnPrimaryLight,
    primaryContainer = AmberContainerLight,
    onPrimaryContainer = AmberOnContainerLight,
    secondary = TealSecondaryLight,
    onSecondary = TealOnSecondaryLight,
    secondaryContainer = TealContainerLight,
    onSecondaryContainer = TealOnContainerLight,
    tertiary = RoseTertiaryLight,
    onTertiary = RoseOnTertiaryLight,
    background = IvoryBackground,
    onBackground = InkOnLight,
    surface = IvorySurface,
    onSurface = InkOnLight,
    surfaceVariant = IvorySurfaceVariant,
    onSurfaceVariant = SlateMutedLight,
    surfaceContainerLowest = IvorySurface,
    surfaceContainerLow = IvoryBackground,
    surfaceContainer = IvorySurfaceVariant,
    surfaceContainerHigh = IvorySurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFDDD7C9),
    outline = IvoryOutline,
    outlineVariant = IvoryOutlineVariant,
    error = ErrorRedLight,
)

private val YouMusicianShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private fun Color(value: Long) = androidx.compose.ui.graphics.Color(value)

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
