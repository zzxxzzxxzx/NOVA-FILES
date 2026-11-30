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
  val screenHorizontal: Dp = 20.dp,
  val sectionGap: Dp = 20.dp,
)

@Immutable
data class NovaShapes(
  val chip: RoundedCornerShape = RoundedCornerShape(12.dp),
  val button: RoundedCornerShape = RoundedCornerShape(16.dp),
  val card: RoundedCornerShape = RoundedCornerShape(22.dp),
  val heroCard: RoundedCornerShape = RoundedCornerShape(28.dp),
  val navigationPill: RoundedCornerShape = RoundedCornerShape(24.dp),
)

@Immutable
data class NovaGlassTokens(
  val isDark: Boolean,
  val reducedTransparency: Boolean,
  val surfaceFill: Color,
  val surfaceElevatedFill: Color,
  val surfaceMutedFill: Color,
  val borderStroke: Color,
  val specularHighlight: Color,
  val ambientGlow: Color,
  val backdropTint: Color,
  val shadowColor: Color,
  val cardElevation: Dp,
  val panelElevation: Dp,
  val restrainedBlurRadius: Dp,
)

fun createNovaGlassTokens(
  isDark: Boolean,
  accentPrimary: Color,
  accentSecondary: Color,
  reducedTransparency: Boolean,
): NovaGlassTokens {
  return if (isDark) {
    NovaGlassTokens(
      isDark = true,
      reducedTransparency = reducedTransparency,
      surfaceFill =
        if (reducedTransparency) Color(0xFF0D1F38)
        else Color(0xFF0E233F).copy(alpha = 0.72f),
      surfaceElevatedFill =
        if (reducedTransparency) Color(0xFF132A4A)
        else Color(0xFF153156).copy(alpha = 0.78f),
      surfaceMutedFill =
        if (reducedTransparency) Color(0xFF0A182D)
        else Color(0xFF091A30).copy(alpha = 0.56f),
      borderStroke = accentPrimary.copy(alpha = 0.24f),
      specularHighlight = Color.White.copy(alpha = 0.14f),
      ambientGlow = accentSecondary.copy(alpha = 0.16f),
      backdropTint = Color(0xFF040D1A),
      shadowColor = Color.Black.copy(alpha = 0.36f),
      cardElevation = 2.dp,
      panelElevation = 6.dp,
      restrainedBlurRadius = if (reducedTransparency) 0.dp else 12.dp,
    )
  } else {
    NovaGlassTokens(
      isDark = false,
      reducedTransparency = reducedTransparency,
      surfaceFill =
        if (reducedTransparency) Color(0xFFF7FBFF)
        else Color.White.copy(alpha = 0.74f),
      surfaceElevatedFill =
        if (reducedTransparency) Color(0xFFFFFFFF)
        else Color.White.copy(alpha = 0.86f),
      surfaceMutedFill =
        if (reducedTransparency) Color(0xFFEAF3FC)
        else Color(0xFFE6F2FD).copy(alpha = 0.64f),
      borderStroke = Color.White.copy(alpha = 0.82f),
      specularHighlight = accentSecondary.copy(alpha = 0.20f),
      ambientGlow = accentPrimary.copy(alpha = 0.10f),
      backdropTint = Color(0xFFEAF3FB),
      shadowColor = Color(0xFF0B3B69).copy(alpha = 0.10f),
      cardElevation = 1.dp,
      panelElevation = 4.dp,
      restrainedBlurRadius = if (reducedTransparency) 0.dp else 10.dp,
    )
  }
}

val LocalNovaSpacing = staticCompositionLocalOf { NovaSpacing() }
val LocalNovaShapes = staticCompositionLocalOf { NovaShapes() }
val LocalNovaGlass =
  staticCompositionLocalOf {
    createNovaGlassTokens(
      isDark = false,
      accentPrimary = NovaPalette.OceanicBlue,
      accentSecondary = NovaPalette.DeepCyan,
      reducedTransparency = false,
    )
  }
