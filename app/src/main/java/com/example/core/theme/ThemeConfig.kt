package com.example.core.theme

import androidx.compose.ui.graphics.Color
import com.example.core.storage.FileViewMode
import com.example.core.storage.SortOrder

enum class ThemeMode(val key: String, val label: String) {
  SYSTEM("system", "System Default"),
  LIGHT("light", "Light Mode"),
  DARK("dark", "Dark Mode");

  companion object {
    fun fromKey(key: String?): ThemeMode =
      entries.firstOrNull { it.key == key } ?: SYSTEM
  }
}

/**
 * Prepared accent palette architecture for future user customization.
 * Default is Oceanic Cyan matching NOVA Files' primary visual identity.
 */
enum class AccentPreset(
  val key: String,
  val displayName: String,
  val lightPrimary: Color,
  val lightSecondary: Color,
  val darkPrimary: Color,
  val darkSecondary: Color,
) {
  OCEANIC_CYAN(
    key = "oceanic_cyan",
    displayName = "Oceanic Cyan",
    lightPrimary = Color(0xFF0066CC),
    lightSecondary = Color(0xFF0097B2),
    darkPrimary = Color(0xFF38BDF8),
    darkSecondary = Color(0xFF22D3EE),
  ),
  DEEP_AZURE(
    key = "deep_azure",
    displayName = "Deep Azure",
    lightPrimary = Color(0xFF0A4DA2),
    lightSecondary = Color(0xFF0284C7),
    darkPrimary = Color(0xFF60A5FA),
    darkSecondary = Color(0xFF38BDF8),
  ),
  ARCTIC_TEAL(
    key = "arctic_teal",
    displayName = "Arctic Teal",
    lightPrimary = Color(0xFF00798C),
    lightSecondary = Color(0xFF00A8B5),
    darkPrimary = Color(0xFF2DD4BF),
    darkSecondary = Color(0xFF67E8F9),
  );

  companion object {
    fun fromKey(key: String?): AccentPreset =
      entries.firstOrNull { it.key == key } ?: OCEANIC_CYAN
  }
}

data class ThemeSettings(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val accentPreset: AccentPreset = AccentPreset.OCEANIC_CYAN,
  val reducedTransparency: Boolean = false,
  val defaultViewMode: FileViewMode = FileViewMode.LIST,
  val defaultSortOrder: SortOrder = SortOrder.NAME_ASC,
  val foldersFirst: Boolean = true,
  val showFileExtensions: Boolean = true,
  val showHiddenFiles: Boolean = false,
)
