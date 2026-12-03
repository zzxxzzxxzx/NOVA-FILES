package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.core.theme.AccentColorUtils
import com.example.core.theme.AccessibleAccentVariants
import com.example.core.theme.ThemeMode
import com.example.core.theme.ThemeSettings

private fun buildLightColorScheme(variants: AccessibleAccentVariants): ColorScheme =
  lightColorScheme(
    primary = variants.primary,
    onPrimary = variants.onPrimary,
    primaryContainer = variants.primaryContainer,
    onPrimaryContainer = variants.onPrimaryContainer,
    inversePrimary = variants.primaryContainer,
    secondary = variants.secondary,
    onSecondary = variants.onSecondary,
    secondaryContainer = variants.secondaryContainer,
    onSecondaryContainer = variants.onSecondaryContainer,
    tertiary = variants.tertiary,
    onTertiary = variants.onTertiary,
    tertiaryContainer = variants.tertiaryContainer,
    onTertiaryContainer = variants.onTertiaryContainer,
    background = NovaColors.LightBackground,
    onBackground = NovaColors.LightOnBackground,
    surface = NovaColors.LightSurface,
    onSurface = NovaColors.LightOnSurface,
    surfaceVariant = NovaColors.LightSurfaceVariant,
    onSurfaceVariant = NovaColors.LightOnSurfaceVariant,
    surfaceTint = variants.primary,
    surfaceDim = NovaColors.LightSurfaceDim,
    surfaceBright = NovaColors.LightSurfaceBright,
    surfaceContainerLowest = NovaColors.LightSurfaceContainerLowest,
    surfaceContainerLow = NovaColors.LightSurfaceContainerLow,
    surfaceContainer = NovaColors.LightSurfaceContainer,
    surfaceContainerHigh = NovaColors.LightSurfaceContainerHigh,
    surfaceContainerHighest = NovaColors.LightSurfaceContainerHighest,
    inverseSurface = NovaColors.LightInverseSurface,
    inverseOnSurface = NovaColors.LightInverseOnSurface,
    outline = NovaColors.LightOutline,
    outlineVariant = NovaColors.LightOutlineVariant,
    error = NovaColors.ErrorLight,
    onError = NovaColors.OnErrorLight,
    errorContainer = NovaColors.ErrorContainerLight,
    onErrorContainer = NovaColors.OnErrorContainerLight,
    scrim = NovaColors.Scrim,
  )

private fun buildDarkColorScheme(variants: AccessibleAccentVariants): ColorScheme =
  darkColorScheme(
    primary = variants.primary,
    onPrimary = variants.onPrimary,
    primaryContainer = variants.primaryContainer,
    onPrimaryContainer = variants.onPrimaryContainer,
    inversePrimary = variants.primary,
    secondary = variants.secondary,
    onSecondary = variants.onSecondary,
    secondaryContainer = variants.secondaryContainer,
    onSecondaryContainer = variants.onSecondaryContainer,
    tertiary = variants.tertiary,
    onTertiary = variants.onTertiary,
    tertiaryContainer = variants.tertiaryContainer,
    onTertiaryContainer = variants.onTertiaryContainer,
    background = NovaColors.DarkBackground,
    onBackground = NovaColors.DarkOnBackground,
    surface = NovaColors.DarkSurface,
    onSurface = NovaColors.DarkOnSurface,
    surfaceVariant = NovaColors.DarkSurfaceVariant,
    onSurfaceVariant = NovaColors.DarkOnSurfaceVariant,
    surfaceTint = variants.primary,
    surfaceDim = NovaColors.DarkSurfaceDim,
    surfaceBright = NovaColors.DarkSurfaceBright,
    surfaceContainerLowest = NovaColors.DarkSurfaceContainerLowest,
    surfaceContainerLow = NovaColors.DarkSurfaceContainerLow,
    surfaceContainer = NovaColors.DarkSurfaceContainer,
    surfaceContainerHigh = NovaColors.DarkSurfaceContainerHigh,
    surfaceContainerHighest = NovaColors.DarkSurfaceContainerHighest,
    inverseSurface = NovaColors.DarkInverseSurface,
    inverseOnSurface = NovaColors.DarkInverseOnSurface,
    outline = NovaColors.DarkOutline,
    outlineVariant = NovaColors.DarkOutlineVariant,
    error = NovaColors.ErrorDark,
    onError = NovaColors.OnErrorDark,
    errorContainer = NovaColors.ErrorContainerDark,
    onErrorContainer = NovaColors.OnErrorContainerDark,
    scrim = NovaColors.Scrim,
  )

object NovaTheme {
  val icons: NovaIconSizes
    @Composable @ReadOnlyComposable get() = LocalNovaIconSizes.current

  val surface: NovaSurfaceTokens
    @Composable @ReadOnlyComposable get() = LocalNovaSurface.current

  val spacing: NovaSpacing
    @Composable @ReadOnlyComposable get() = LocalNovaSpacing.current

  val shapes: NovaShapes
    @Composable @ReadOnlyComposable get() = LocalNovaShapes.current

  val iconSizes: NovaIconSizes
    @Composable @ReadOnlyComposable get() = LocalNovaIconSizes.current

  val elevation: NovaElevationTokens
    @Composable @ReadOnlyComposable get() = LocalNovaElevation.current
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
  val surfaceTokens = createNovaSurfaceTokens(isDark = isDark, colorScheme = colorScheme)
  val novaIconSizes = NovaIconSizes()
  val novaShapes = NovaShapes()
  val novaSpacing = NovaSpacing()
  val novaIconSizes = NovaIconSizes()
  val novaElevation = NovaElevationTokens()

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
      extraSmall = novaShapes.extraSmall,
      small = novaShapes.chip,
      medium = novaShapes.card,
      large = novaShapes.heroCard,
      extraLarge = novaShapes.dialog,
    )

  CompositionLocalProvider(
    LocalNovaSurface provides surfaceTokens,
    LocalNovaSpacing provides novaSpacing,
    LocalNovaIconSizes provides novaIconSizes,
    LocalNovaShapes provides novaShapes,
    LocalNovaIconSizes provides novaIconSizes,
    LocalNovaElevation provides novaElevation,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = NovaTypography,
      shapes = materialShapes,
      content = content,
    )
  }
}
