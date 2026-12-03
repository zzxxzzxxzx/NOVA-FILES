package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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
  val itemGap: Dp = 6.dp,
  val compactPadding: Dp = 12.dp,
  val cardPadding: Dp = 16.dp,
)

@Immutable
data class NovaIconSizes(
  val button: Dp = 18.dp,
  val navigation: Dp = 24.dp,
  val fileType: Dp = 20.dp,
  val illustration: Dp = 32.dp,
)

@Immutable
data class NovaShapes(
  val extraSmall: RoundedCornerShape = RoundedCornerShape(8.dp),
  val chip: RoundedCornerShape = RoundedCornerShape(10.dp),
  val button: RoundedCornerShape = RoundedCornerShape(12.dp),
  val card: RoundedCornerShape = RoundedCornerShape(14.dp),
  val heroCard: RoundedCornerShape = RoundedCornerShape(18.dp),
  val searchField: RoundedCornerShape = RoundedCornerShape(14.dp),
  val dialog: RoundedCornerShape = RoundedCornerShape(24.dp),
  val sheet: RoundedCornerShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
  val fab: RoundedCornerShape = RoundedCornerShape(16.dp),
)

@Immutable
data class NovaIconSizes(
  val xs: Dp = 16.dp,
  val sm: Dp = 18.dp,
  val md: Dp = 20.dp,
  val lg: Dp = 22.dp,
  val xl: Dp = 24.dp,
  val badgeBox: Dp = 42.dp,
  val badgeLarge: Dp = 52.dp,
)

@Immutable
data class NovaElevationTokens(
  val none: Dp = 0.dp,
  val card: Dp = 0.dp,
  val tonal: Dp = 1.dp,
  val fab: Dp = 2.dp,
  val modal: Dp = 3.dp,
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
  colorScheme: ColorScheme,
): NovaSurfaceTokens =
  NovaSurfaceTokens(
    isDark = isDark,
    surfacePrimary = if (isDark) colorScheme.surfaceContainerLow else colorScheme.surfaceContainerLowest,
    surfaceMuted = colorScheme.surfaceContainer,
    surfaceSubtle = colorScheme.surfaceContainerHigh,
    border = colorScheme.outlineVariant,
    selectedFill = colorScheme.primaryContainer,
    selectedBorder = colorScheme.primary,
    folderTint = if (isDark) NovaColors.FolderAccentDark else NovaColors.FolderAccentLight,
    apkTint = if (isDark) NovaColors.ApkAccentDark else NovaColors.ApkAccentLight,
    warningTint = if (isDark) NovaColors.WarningDark else NovaColors.WarningLight,
    successTint = if (isDark) NovaColors.SuccessDark else NovaColors.SuccessLight,
  )

val LocalNovaSpacing = staticCompositionLocalOf { NovaSpacing() }
val LocalNovaIconSizes = staticCompositionLocalOf { NovaIconSizes() }
val LocalNovaShapes = staticCompositionLocalOf { NovaShapes() }
val LocalNovaIconSizes = staticCompositionLocalOf { NovaIconSizes() }
val LocalNovaElevation = staticCompositionLocalOf { NovaElevationTokens() }
val LocalNovaSurface = staticCompositionLocalOf {
  NovaSurfaceTokens(
    isDark = false,
    surfacePrimary = NovaColors.LightSurfaceContainerLowest,
    surfaceMuted = NovaColors.LightSurfaceContainer,
    surfaceSubtle = NovaColors.LightSurfaceContainerHigh,
    border = NovaColors.LightOutlineVariant,
    selectedFill = Color(0xFFECEBFF),
    selectedBorder = Color(0xFF3E3AA8),
    folderTint = NovaColors.FolderAccentLight,
    apkTint = NovaColors.ApkAccentLight,
    warningTint = NovaColors.WarningLight,
    successTint = NovaColors.SuccessLight,
  )
}
