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
import com.example.core.theme.AccentPreset
import com.example.core.theme.ThemeMode
import com.example.core.theme.ThemeSettings

private fun buildLightColorScheme(accent: AccentPreset) =
  lightColorScheme(
    primary = accent.lightPrimary,
    onPrimary = Color.White,
    primaryContainer = accent.lightPrimary.copy(alpha = 0.14f),
    onPrimaryContainer = Color(0xFF002D5C),
    secondary = accent.lightSecondary,
    onSecondary = Color.White,
    secondaryContainer = accent.lightSecondary.copy(alpha = 0.14f),
    onSecondaryContainer = Color(0xFF003B47),
    tertiary = NovaPalette.SuccessTeal,
    onTertiary = Color.White,
    background = NovaPalette.LightBackground,
    onBackground = NovaPalette.LightOnBackground,
    surface = NovaPalette.LightSurface,
    onSurface = NovaPalette.LightOnSurface,
    surfaceVariant = NovaPalette.LightSurfaceVariant,
    onSurfaceVariant = NovaPalette.LightOnSurfaceVariant,
    outline = NovaPalette.LightOutline,
    outlineVariant = NovaPalette.LightOutlineVariant,
    error = NovaPalette.ErrorCoral,
    onError = Color.White,
  )

private fun buildDarkColorScheme(accent: AccentPreset) =
  darkColorScheme(
    primary = accent.darkPrimary,
    onPrimary = Color(0xFF00243D),
    primaryContainer = accent.darkPrimary.copy(alpha = 0.18f),
    onPrimaryContainer = Color(0xFFD0F0FF),
    secondary = accent.darkSecondary,
    onSecondary = Color(0xFF002A33),
    secondaryContainer = accent.darkSecondary.copy(alpha = 0.18f),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = NovaPalette.SuccessTealBright,
    onTertiary = Color(0xFF002924),
    background = NovaPalette.DarkBackground,
    onBackground = NovaPalette.DarkOnBackground,
    surface = NovaPalette.DarkSurface,
    onSurface = NovaPalette.DarkOnSurface,
    surfaceVariant = NovaPalette.DarkSurfaceVariant,
    onSurfaceVariant = NovaPalette.DarkOnSurfaceVariant,
    outline = NovaPalette.DarkOutline,
    outlineVariant = NovaPalette.DarkOutlineVariant,
    error = NovaPalette.ErrorCoralBright,
    onError = Color(0xFF3F0606),
  )

object NovaTheme {
  val glass: NovaGlassTokens
    @Composable @ReadOnlyComposable get() = LocalNovaGlass.current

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

  val accent = themeSettings.accentPreset
  val colorScheme = if (isDark) buildDarkColorScheme(accent) else buildLightColorScheme(accent)
  val glassTokens =
    createNovaGlassTokens(
      isDark = isDark,
      accentPrimary = if (isDark) accent.darkPrimary else accent.lightPrimary,
      accentSecondary = if (isDark) accent.darkSecondary else accent.lightSecondary,
      reducedTransparency = themeSettings.reducedTransparency,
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
    LocalNovaGlass provides glassTokens,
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
