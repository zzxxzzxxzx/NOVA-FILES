package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class NovaSpacing(
  val xxs: Dp = 4.dp,
  val xs: Dp = 8.dp,
  val sm: Dp = 12.dp,
  val md: Dp = 16.dp,
  val lg: Dp = 20.dp,
  val xl: Dp = 24.dp,
  val xxl: Dp = 32.dp,
  val screenHorizontal: Dp = 16.dp,
  val sectionGap: Dp = 20.dp,
)

@Immutable
data class NovaShapes(
  val chip: RoundedCornerShape = RoundedCornerShape(10.dp),
  val button: RoundedCornerShape = RoundedCornerShape(12.dp),
  val card: RoundedCornerShape = RoundedCornerShape(14.dp),
  val heroCard: RoundedCornerShape = RoundedCornerShape(16.dp),
  val searchField: RoundedCornerShape = RoundedCornerShape(14.dp),
)

@Immutable
data class NovaSurfaceTokens(
  val isDark: Boolean,
  val surfacePrimary: Color,
  val surfaceMuted: Color,
  val surfaceSubtle: Color,
  val border: Color,
  val selectedFill: Color,
  val selectedBorder: Color,
  val folderTint: Color,
  val apkTint: Color,
  val warningTint: Color,
  val successTint: Color,
)

fun createNovaSurfaceTokens(
  isDark: Boolean,
  accentPrimary: Color,
  primaryContainer: Color,
): NovaSurfaceTokens {
  return if (isDark) {
    NovaSurfaceTokens(
      isDark = true,
      surfacePrimary = NovaColors.DarkSurface,
      surfaceMuted = NovaColors.DarkSurfaceMuted,
      surfaceSubtle = NovaColors.DarkSurfaceVariant,
      border = NovaColors.DarkOutlineVariant,
      selectedFill = primaryContainer,
      selectedBorder = accentPrimary,
      folderTint = NovaColors.FolderAccentDark,
      apkTint = NovaColors.ApkAccentDark,
      warningTint = NovaColors.WarningDark,
      successTint = NovaColors.SuccessDark,
    )
  } else {
    NovaSurfaceTokens(
      isDark = false,
      surfacePrimary = NovaColors.LightSurface,
      surfaceMuted = NovaColors.LightSurfaceMuted,
      surfaceSubtle = NovaColors.LightSurfaceVariant,
      border = NovaColors.LightOutlineVariant,
      selectedFill = primaryContainer,
      selectedBorder = accentPrimary,
      folderTint = NovaColors.FolderAccentLight,
      apkTint = NovaColors.ApkAccentLight,
      warningTint = NovaColors.WarningLight,
      successTint = NovaColors.SuccessLight,
    )
  }
}

val LocalNovaSpacing = staticCompositionLocalOf { NovaSpacing() }
val LocalNovaShapes = staticCompositionLocalOf { NovaShapes() }
val LocalNovaSurface = staticCompositionLocalOf {
  createNovaSurfaceTokens(
    isDark = false,
    accentPrimary = Color(0xFF0066CC),
    primaryContainer = Color(0xFFE6F0FA),
  )
}
