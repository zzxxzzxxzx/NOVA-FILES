package com.example.core.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.error.ErrorHandler
import com.example.core.error.NovaError
import com.example.core.storage.FileViewMode
import com.example.core.storage.SortOrder
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

private val Context.novaThemeDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "nova_theme_preferences",
  corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

sealed interface ThemeInitState {
  data object Loading : ThemeInitState
  data class Ready(val settings: ThemeSettings) : ThemeInitState
}

interface ThemePreferencesRepository {
  val themeSettings: Flow<ThemeSettings>
  val themeInitState: StateFlow<ThemeInitState>
  suspend fun setThemeMode(mode: ThemeMode)
  suspend fun setAccentPreset(preset: AccentPreset)
  suspend fun setReducedTransparency(enabled: Boolean)
  suspend fun setDefaultViewMode(mode: FileViewMode)
  suspend fun setDefaultSortOrder(order: SortOrder)
  suspend fun setFoldersFirst(foldersFirst: Boolean)
  suspend fun setShowFileExtensions(show: Boolean)
  suspend fun setShowHiddenFiles(show: Boolean)
}

class DataStoreThemePreferencesRepository(
  private val context: Context,
  private val dispatchers: DispatcherProvider,
  private val errorHandler: ErrorHandler,
) : ThemePreferencesRepository {

  private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)

  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val ACCENT_PRESET = stringPreferencesKey("accent_preset")
    val REDUCED_TRANSPARENCY = booleanPreferencesKey("reduced_transparency")
    val DEFAULT_VIEW_MODE = stringPreferencesKey("default_view_mode")
    val DEFAULT_SORT_ORDER = stringPreferencesKey("default_sort_order")
    val FOLDERS_FIRST = booleanPreferencesKey("folders_first")
    val SHOW_FILE_EXTENSIONS = booleanPreferencesKey("show_file_extensions")
    val SHOW_HIDDEN_FILES = booleanPreferencesKey("show_hidden_files")
  }

  override val themeSettings: Flow<ThemeSettings> =
    context.novaThemeDataStore.data
      .catch { exception ->
        if (exception is CancellationException) throw exception
        if (exception is IOException) {
          errorHandler.report(NovaError.ThemePersistenceFailed())
        }
        emit(emptyPreferences())
      }
      .map { prefs ->
        ThemeSettings(
          themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
          accentPreset = AccentPreset.fromKey(prefs[Keys.ACCENT_PRESET]),
          reducedTransparency = prefs[Keys.REDUCED_TRANSPARENCY] ?: false,
          defaultViewMode = FileViewMode.fromKey(prefs[Keys.DEFAULT_VIEW_MODE]),
          defaultSortOrder = SortOrder.fromKey(prefs[Keys.DEFAULT_SORT_ORDER]),
          foldersFirst = prefs[Keys.FOLDERS_FIRST] ?: true,
          showFileExtensions = prefs[Keys.SHOW_FILE_EXTENSIONS] ?: true,
          showHiddenFiles = prefs[Keys.SHOW_HIDDEN_FILES] ?: false,
        )
      }
      .flowOn(dispatchers.io)

  override val themeInitState: StateFlow<ThemeInitState> =
    themeSettings
      .map<ThemeSettings, ThemeInitState> { settings -> ThemeInitState.Ready(settings) }
      .stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = ThemeInitState.Loading,
      )

  override suspend fun setThemeMode(mode: ThemeMode) {
    updatePreference { prefs -> prefs[Keys.THEME_MODE] = mode.key }
  }

  override suspend fun setAccentPreset(preset: AccentPreset) {
    updatePreference { prefs -> prefs[Keys.ACCENT_PRESET] = preset.key }
  }

  override suspend fun setReducedTransparency(enabled: Boolean) {
    updatePreference { prefs -> prefs[Keys.REDUCED_TRANSPARENCY] = enabled }
  }

  override suspend fun setDefaultViewMode(mode: FileViewMode) {
    updatePreference { prefs -> prefs[Keys.DEFAULT_VIEW_MODE] = mode.key }
  }

  override suspend fun setDefaultSortOrder(order: SortOrder) {
    updatePreference { prefs -> prefs[Keys.DEFAULT_SORT_ORDER] = order.key }
  }

  override suspend fun setFoldersFirst(foldersFirst: Boolean) {
    updatePreference { prefs -> prefs[Keys.FOLDERS_FIRST] = foldersFirst }
  }

  override suspend fun setShowFileExtensions(show: Boolean) {
    updatePreference { prefs -> prefs[Keys.SHOW_FILE_EXTENSIONS] = show }
  }

  override suspend fun setShowHiddenFiles(show: Boolean) {
    updatePreference { prefs -> prefs[Keys.SHOW_HIDDEN_FILES] = show }
  }

  private suspend fun updatePreference(transform: (MutablePreferences) -> Unit) {
    withContext(dispatchers.io) {
      runCatching {
        context.novaThemeDataStore.edit { prefs -> transform(prefs) }
      }.onFailure {
        errorHandler.report(NovaError.ThemePersistenceFailed())
      }
    }
  }
}
