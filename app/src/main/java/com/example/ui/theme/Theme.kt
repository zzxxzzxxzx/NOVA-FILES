package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.core.theme.AccentColorUtils
import com.example.core.theme.AccessibleAccentVariants
import com.example.core.theme.ThemeMode
import com.example.core.theme.ThemeSettings

private fun buildLightColorScheme(variants: AccessibleAccentVariants) =
  lightColorScheme(
    primary = variants.primary,
    onPrimary = variants.onPrimary,
    primaryContainer = variants.primaryContainer,
    onPrimaryContainer = variants.onPrimaryContainer,
    secondary = variants.secondary,
    onSecondary = variants.onSecondary,
    secondaryContainer = variants.secondaryContainer,
    onSecondaryContainer = variants.onSecondaryContainer,
    tertiary = NovaColors.SuccessLight,
    onTertiary = Color.White,
    background = NovaColors.LightBackground,
    onBackground = NovaColors.LightOnBackground,
    surface = NovaColors.LightSurface,
    onSurface = NovaColors.LightOnSurface,
    surfaceVariant = NovaColors.LightSurfaceVariant,
    onSurfaceVariant = NovaColors.LightOnSurfaceVariant,
    surfaceContainerLowest = NovaColors.LightSurface,
    surfaceContainerLow = NovaColors.LightSurfaceMuted,
    surfaceContainer = NovaColors.LightSurfaceMuted,
    surfaceContainerHigh = NovaColors.LightSurfaceVariant,
    surfaceContainerHighest = NovaColors.LightSurfaceVariant,
    outline = NovaColors.LightOutline,
    outlineVariant = NovaColors.LightOutlineVariant,
    error = NovaColors.ErrorLight,
    onError = Color.White,
  )

private fun buildDarkColorScheme(variants: AccessibleAccentVariants) =
  darkColorScheme(
    primary = variants.primary,
    onPrimary = variants.onPrimary,
    primaryContainer = variants.primaryContainer,
    onPrimaryContainer = variants.onPrimaryContainer,
    secondary = variants.secondary,
    onSecondary = variants.onSecondary,
    secondaryContainer = variants.secondaryContainer,
    onSecondaryContainer = variants.onSecondaryContainer,
    tertiary = NovaColors.SuccessDark,
    onTertiary = Color(0xFF002924),
    background = NovaColors.DarkBackground,
    onBackground = NovaColors.DarkOnBackground,
    surface = NovaColors.DarkSurface,
    onSurface = NovaColors.DarkOnSurface,
    surfaceVariant = NovaColors.DarkSurfaceVariant,
    onSurfaceVariant = NovaColors.DarkOnSurfaceVariant,
    surfaceContainerLowest = NovaColors.DarkBackground,
    surfaceContainerLow = NovaColors.DarkSurfaceMuted,
    surfaceContainer = NovaColors.DarkSurface,
    surfaceContainerHigh = NovaColors.DarkSurfaceVariant,
    surfaceContainerHighest = NovaColors.DarkSurfaceVariant,
    outline = NovaColors.DarkOutline,
    outlineVariant = NovaColors.DarkOutlineVariant,
    error = NovaColors.ErrorDark,
    onError = Color(0xFF3F0606),
  )

object NovaTheme {
  val surface: NovaSurfaceTokens
    @Composable @ReadOnlyComposable get() = LocalNovaSurface.current

  val spacing: NovaSpacing
    @Composable @ReadOnlyComposable get() = LocalNovaSpacing.current

  val shapes: NovaShapes
    @Composable @ReadOnlyComposable get() = LocalNovaShapes.current
}

@Composable
fun NovaFilesTheme(
  themeSettings: ThemeSettings = ThemeSettings(),
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val isDark =
    when (themeSettings.themeMode) {
      ThemeMode.SYSTEM -> systemDark
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
    }

  val seedColor = themeSettings.effectiveSeedColor
  val accentVariants = AccentColorUtils.generateAccessibleVariants(
    seedColor = seedColor,
    isDark = isDark,
  )
  val colorScheme = if (isDark) buildDarkColorScheme(accentVariants) else buildLightColorScheme(accentVariants)
  val surfaceTokens =
    createNovaSurfaceTokens(
      isDark = isDark,
      accentPrimary = accentVariants.primary,
      primaryContainer = accentVariants.primaryContainer,
    )
  val novaShapes = NovaShapes()
  val novaSpacing = NovaSpacing()

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = !isDark
      controller.isAppearanceLightNavigationBars = !isDark
    }
  }

  val materialShapes =
    Shapes(
      small = novaShapes.chip,
      medium = novaShapes.card,
      large = novaShapes.heroCard,
    )

  CompositionLocalProvider(
    LocalNovaSurface provides surfaceTokens,
    LocalNovaSpacing provides novaSpacing,
    LocalNovaShapes provides novaShapes,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = NovaTypography,
      shapes = materialShapes,
      content = content,
    )
  }
}
