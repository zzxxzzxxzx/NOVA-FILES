package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * NOVA Files — Modern Minimal palette.
 * Neutral cool-slate canvas with crisp pure-white elevated surfaces in Light mode,
 * and deep obsidian-slate layered surfaces in Dark mode.
 */
object NovaColors {
  // Light Mode Material 3 Surface & Container Hierarchy
  val LightBackground = Color(0xFFF5F6FA)
  val LightSurface = Color(0xFFFFFFFF)
  val LightSurfaceDim = Color(0xFFE1E4EE)
  val LightSurfaceBright = Color(0xFFFFFFFF)
  val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
  val LightSurfaceContainerLow = Color(0xFFF0F2F8)
  val LightSurfaceContainer = Color(0xFFE9ECF5)
  val LightSurfaceContainerHigh = Color(0xFFE1E5F0)
  val LightSurfaceContainerHighest = Color(0xFFD7DCE9)
  val LightSurfaceMuted = LightSurfaceContainerLow
  val LightSurfaceVariant = Color(0xFFE7EAF3)
  val LightOnBackground = Color(0xFF151722)
  val LightOnSurface = Color(0xFF151722)
  val LightOnSurfaceVariant = Color(0xFF5D6277)
  val LightOutline = Color(0xFF83889E)
  val LightOutlineVariant = Color(0xFFE4E7F0)
  val LightInverseSurface = Color(0xFF1E202E)
  val LightInverseOnSurface = Color(0xFFF3F4FA)

  // Dark Mode Material 3 Surface & Container Hierarchy
  val DarkBackground = Color(0xFF12131A)
  val DarkSurface = Color(0xFF171822)
  val DarkSurfaceDim = Color(0xFF0E0F15)
  val DarkSurfaceBright = Color(0xFF2B2E3E)
  val DarkSurfaceContainerLowest = Color(0xFF171923)
  val DarkSurfaceContainerLow = Color(0xFF1B1D29)
  val DarkSurfaceContainer = Color(0xFF212433)
  val DarkSurfaceContainerHigh = Color(0xFF282B3D)
  val DarkSurfaceContainerHighest = Color(0xFF32364B)
  val DarkSurfaceMuted = DarkSurfaceContainerLow
  val DarkSurfaceVariant = Color(0xFF232636)
  val DarkOnBackground = Color(0xFFF2F3F8)
  val DarkOnSurface = Color(0xFFF2F3F8)
  val DarkOnSurfaceVariant = Color(0xFF9B9FB5)
  val DarkOutline = Color(0xFF525670)
  val DarkOutlineVariant = Color(0xFF2A2D3F)
  val DarkInverseSurface = Color(0xFFE8EAF3)
  val DarkInverseOnSurface = Color(0xFF171822)

  // Material 3 Error & Scrim Tokens
  val ErrorLight = Color(0xFFCF2A2A)
  val OnErrorLight = Color(0xFFFFFFFF)
  val ErrorContainerLight = Color(0xFFFFE5E5)
  val OnErrorContainerLight = Color(0xFF5B0B0B)

  val ErrorDark = Color(0xFFFF8A85)
  val OnErrorDark = Color(0xFF4D0606)
  val ErrorContainerDark = Color(0xFF6B1517)
  val OnErrorContainerDark = Color(0xFFFFDADA)

  val Scrim = Color(0xFF08090E)

  // Semantic Status Tokens
  val SuccessLight = Color(0xFF0E8A5D)
  val SuccessDark = Color(0xFF3FD69B)
  val WarningLight = Color(0xFFC26A0A)
  val WarningDark = Color(0xFFFBBF24)

  // Semantic File-Type Accents (Modern Minimal, balanced saturation)
  val FolderAccentLight = Color(0xFFE5A100)
  val FolderAccentDark = Color(0xFFF4B83A)
  val VideoAccent = Color(0xFF6D5DF6)
  val AudioAccent = Color(0xFFDF3B7A)
  val ArchiveAccent = Color(0xFFE57A19)
  val ApkAccentLight = Color(0xFF109362)
  val ApkAccentDark = Color(0xFF3CD49A)
  val PdfAccent = Color(0xFFDC3545)
  val SheetAccent = Color(0xFF0D9468)
  val RecentAccent = Color(0xFF0E87CC)
  val LargeAccent = Color(0xFFEA580C)
}
