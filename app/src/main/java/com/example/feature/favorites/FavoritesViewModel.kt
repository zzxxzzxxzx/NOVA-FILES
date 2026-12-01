package com.example.feature.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.favorites.FavoriteItem
import com.example.core.favorites.FavoritesRepository
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.FilePropertiesInfo
import com.example.core.storage.StorageFoundationRepository
import com.example.core.theme.ThemePreferencesRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class FavoritesFilter(val label: String) {
  ALL("All"),
  FOLDERS("Folders"),
  FILES("Files"),
}

data class FavoritesUiState(
  val items: List<FavoriteItem> = emptyList(),
  val totalCount: Int = 0,
  val unavailableCount: Int = 0,
  val filter: FavoritesFilter = FavoritesFilter.ALL,
  val showFileExtensions: Boolean = true,
  val isLoading: Boolean = true,
  val isRefreshing: Boolean = false,
  val errorMessage: String? = null,
  val propertiesDialog: FilePropertiesInfo? = null,
) {
  val availableFiles: List<BrowseEntry>
    get() = items.filter { it.isAvailable && !it.entry.isDirectory }.map { it.entry }
}

class FavoritesViewModel(
  private val favoritesRepository: FavoritesRepository,
  private val storageRepository: StorageFoundationRepository,
  private val themePreferencesRepository: ThemePreferencesRepository,
) : ViewModel() {

  private val filter = MutableStateFlow(FavoritesFilter.ALL)
  private val isRefreshing = MutableStateFlow(false)
  private val actionError = MutableStateFlow<String?>(null)
  private val propertiesDialog = MutableStateFlow<FilePropertiesInfo?>(null)

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val repoStateFlow = combine(
    favoritesRepository.favorites,
    favoritesRepository.isLoading,
    favoritesRepository.errorMessage,
  ) { items, loading, repoErr ->
    Triple(items, loading, repoErr)
  }

  private val uiControlFlow = combine(
    filter,
    isRefreshing,
    actionError,
    propertiesDialog,
  ) { activeFilter, refreshing, actErr, props ->
    FavoritesUiControls(activeFilter, refreshing, actErr, props)
  }

  val uiState: StateFlow<FavoritesUiState> =
    combine(
      repoStateFlow,
      themePreferencesRepository.themeSettings,
      uiControlFlow,
    ) { (allItems, loading, repoErr), settings, controls ->
      val filtered = when (controls.filter) {
        FavoritesFilter.ALL -> allItems
        FavoritesFilter.FOLDERS -> allItems.filter { it.entry.isDirectory }
        FavoritesFilter.FILES -> allItems.filter { !it.entry.isDirectory }
      }
      FavoritesUiState(
        items = filtered,
        totalCount = allItems.size,
        unavailableCount = allItems.count { !it.isAvailable },
        filter = controls.filter,
        showFileExtensions = settings.showFileExtensions,
        isLoading = loading,
        isRefreshing = controls.isRefreshing,
        errorMessage = controls.actionError ?: repoErr,
        propertiesDialog = controls.propertiesDialog,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = FavoritesUiState(),
    )

  init {
    refresh()
  }

  fun refresh() {
    viewModelScope.launch {
      isRefreshing.value = true
      actionError.value = null
      runCatching {
        favoritesRepository.awaitLoaded()
        favoritesRepository.refreshAvailability()
      }.onFailure { err ->
        actionError.value = err.message ?: "Unable to load favorites."
      }
      isRefreshing.value = false
    }
  }

  private data class FavoritesUiControls(
    val filter: FavoritesFilter,
    val isRefreshing: Boolean,
    val actionError: String?,
    val propertiesDialog: FilePropertiesInfo?,
  )

  fun setFilter(newFilter: FavoritesFilter) {
    filter.value = newFilter
  }

  fun removeFavorite(item: FavoriteItem) {
    viewModelScope.launch {
      favoritesRepository.removeFavoriteByKeyOrUri(item.canonicalKey)
      _messages.tryEmit("Removed \"${item.entry.name}\" from Favorites")
    }
  }

  fun removeUnavailableFavorites() {
    viewModelScope.launch {
      val removed = favoritesRepository.removeUnavailableFavorites()
      if (removed > 0) {
        _messages.tryEmit("Removed $removed unavailable favorite(s)")
      }
    }
  }

  fun openFavorite(
    item: FavoriteItem,
    onOpenFile: (BrowseEntry, List<BrowseEntry>) -> Unit,
    onOpenFolder: (List<BrowseLocation>) -> Unit,
  ) {
    viewModelScope.launch {
      val resolved = favoritesRepository.checkEntryAvailability(item.entry)
      if (!resolved.isAvailable) {
        favoritesRepository.refreshAvailability()
        _messages.tryEmit("\"${item.entry.name}\" is unavailable. It may have been moved, deleted, or permission revoked.")
        return@launch
      }
      val entry = resolved.entry
      if (entry.isDirectory) {
        val crumbs = favoritesRepository.resolveExplorerBreadcrumbs(entry, openDirectoryTarget = true)
        if (crumbs != null) {
          onOpenFolder(crumbs)
        } else {
          _messages.tryEmit("Cannot open folder location for \"${entry.name}\".")
        }
      } else {
        onOpenFile(entry, uiState.value.availableFiles)
      }
    }
  }

  fun openLocation(
    item: FavoriteItem,
    onNavigateToLocation: (List<BrowseLocation>) -> Unit,
  ) {
    val crumbs = favoritesRepository.resolveExplorerBreadcrumbs(item.entry, openDirectoryTarget = false)
    if (crumbs != null) {
      onNavigateToLocation(crumbs)
    } else {
      _messages.tryEmit(
        "Location unavailable (${item.entry.locationLabel.ifBlank { "Scoped MediaStore" }})",
      )
    }
  }

  fun inspectProperties(entry: BrowseEntry) {
    viewModelScope.launch {
      propertiesDialog.value = storageRepository.fileOperationEngine.inspectProperties(entry)
    }
  }

  fun dismissProperties() {
    propertiesDialog.value = null
  }
}
