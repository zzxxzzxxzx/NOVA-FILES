package com.example.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.storage.FileViewMode
import com.example.core.storage.SortOrder
import com.example.core.theme.AccentPreset
import com.example.core.theme.ThemeMode
import com.example.core.theme.ThemePreferencesRepository
import com.example.core.theme.ThemeSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
  private val themePreferencesRepository: ThemePreferencesRepository,
) : ViewModel() {

  val themeSettings: StateFlow<ThemeSettings> =
    themePreferencesRepository.themeSettings.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = ThemeSettings(),
    )

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { themePreferencesRepository.setThemeMode(mode) }
  }

  fun setAccentPreset(preset: AccentPreset) {
    viewModelScope.launch { themePreferencesRepository.setAccentPreset(preset) }
  }

  fun setCustomAccentHex(hex: String) {
    viewModelScope.launch { themePreferencesRepository.setCustomAccentHex(hex) }
  }

  fun resetAccentToDefault() {
    viewModelScope.launch { themePreferencesRepository.resetAccentToDefault() }
  }

  fun setDefaultViewMode(mode: FileViewMode) {
    viewModelScope.launch { themePreferencesRepository.setDefaultViewMode(mode) }
  }

  fun setDefaultSortOrder(order: SortOrder) {
    viewModelScope.launch { themePreferencesRepository.setDefaultSortOrder(order) }
  }

  fun setFoldersFirst(foldersFirst: Boolean) {
    viewModelScope.launch { themePreferencesRepository.setFoldersFirst(foldersFirst) }
  }

  fun setShowFileExtensions(show: Boolean) {
    viewModelScope.launch { themePreferencesRepository.setShowFileExtensions(show) }
  }

  fun setShowHiddenFiles(show: Boolean) {
    viewModelScope.launch { themePreferencesRepository.setShowHiddenFiles(show) }
  }
}
