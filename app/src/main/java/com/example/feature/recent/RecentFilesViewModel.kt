package com.example.feature.recent

import android.text.format.DateUtils
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.favorites.FavoritesRepository
import com.example.core.favorites.RecentFileItem
import com.example.core.favorites.RecentFilesRepository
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

data class RecentFilesUiState(
  val items: List<RecentFileItem> = emptyList(),
  val unavailableCount: Int = 0,
  val favoriteKeys: Set<String> = emptySet(),
  val showFileExtensions: Boolean = true,
  val isLoading: Boolean = true,
  val isRefreshing: Boolean = false,
  val errorMessage: String? = null,
  val showClearConfirmDialog: Boolean = false,
  val propertiesDialog: FilePropertiesInfo? = null,
)

class RecentFilesViewModel(
  private val recentFilesRepository: RecentFilesRepository,
  private val favoritesRepository: FavoritesRepository,
  private val storageRepository: StorageFoundationRepository,
  private val themePreferencesRepository: ThemePreferencesRepository,
) : ViewModel() {

  private val isRefreshing = MutableStateFlow(false)
  private val actionError = MutableStateFlow<String?>(null)
  private val showClearConfirmDialog = MutableStateFlow(false)
  private val propertiesDialog = MutableStateFlow<FilePropertiesInfo?>(null)

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val repoStateFlow = combine(
    recentFilesRepository.recentFiles,
    recentFilesRepository.isLoading,
    recentFilesRepository.errorMessage,
  ) { recents, loading, repoErr ->
    Triple(recents, loading, repoErr)
  }

  private val controlFlow = combine(
    isRefreshing,
    actionError,
    showClearConfirmDialog,
    propertiesDialog,
  ) { refreshing, actErr, clearDlg, props ->
    RecentUiControls(refreshing, actErr, clearDlg, props)
  }

  val uiState: StateFlow<RecentFilesUiState> =
    combine(
      repoStateFlow,
      favoritesRepository.favoriteKeys,
      themePreferencesRepository.themeSettings,
      controlFlow,
    ) { (recents, loading, repoErr), favKeys, settings, controls ->
      RecentFilesUiState(
        items = recents,
        unavailableCount = recents.count { !it.isAvailable },
        favoriteKeys = favKeys,
        showFileExtensions = settings.showFileExtensions,
        isLoading = loading,
        isRefreshing = controls.isRefreshing,
        errorMessage = controls.actionError ?: repoErr,
        showClearConfirmDialog = controls.showClearConfirmDialog,
        propertiesDialog = controls.propertiesDialog,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = RecentFilesUiState(),
    )

  init {
    refresh()
  }

  fun refresh() {
    viewModelScope.launch {
      isRefreshing.value = true
      actionError.value = null
      runCatching {
        recentFilesRepository.awaitLoaded()
        recentFilesRepository.refreshAvailability()
      }.onFailure { err ->
        actionError.value = err.message ?: "Unable to load recent files."
      }
      isRefreshing.value = false
    }
  }

  private data class RecentUiControls(
    val isRefreshing: Boolean,
    val actionError: String?,
    val showClearConfirmDialog: Boolean,
    val propertiesDialog: FilePropertiesInfo?,
  )

  fun openRecent(
    item: RecentFileItem,
    onOpenFile: (BrowseEntry, List<BrowseEntry>) -> Unit,
  ) {
    viewModelScope.launch {
      val resolved = recentFilesRepository.checkEntryAvailability(item.entry)
      if (!resolved.isAvailable) {
        recentFilesRepository.refreshAvailability()
        _messages.tryEmit("\"${item.entry.name}\" is no longer available. It may have been moved, deleted, or permission revoked.")
        return@launch
      }
      val peers = uiState.value.items.filter { it.isAvailable }.map { it.entry }
      onOpenFile(resolved.entry, peers)
    }
  }

  fun openLocation(
    item: RecentFileItem,
    onNavigateToLocation: (List<BrowseLocation>) -> Unit,
  ) {
    val crumbs = recentFilesRepository.resolveExplorerBreadcrumbs(item.entry)
    if (crumbs != null) {
      onNavigateToLocation(crumbs)
    } else {
      _messages.tryEmit(
        "Location unavailable (${item.entry.locationLabel.ifBlank { "Scoped MediaStore" }})",
      )
    }
  }

  fun toggleFavorite(entry: BrowseEntry) {
    viewModelScope.launch {
      val added = favoritesRepository.toggleFavorite(entry)
      val msg = if (added) {
        "Added \"${entry.name}\" to Favorites"
      } else {
        "Removed \"${entry.name}\" from Favorites"
      }
      _messages.tryEmit(msg)
    }
  }

  fun removeRecent(item: RecentFileItem) {
    viewModelScope.launch {
      recentFilesRepository.removeRecentByKeyOrUri(item.canonicalKey)
      _messages.tryEmit("Removed \"${item.entry.name}\" from Recent Files")
    }
  }

  fun removeUnavailable() {
    viewModelScope.launch {
      val removed = recentFilesRepository.removeUnavailableEntries()
      if (removed > 0) {
        _messages.tryEmit("Removed $removed unavailable item(s)")
      }
    }
  }

  fun requestClearHistory() {
    if (uiState.value.items.isNotEmpty()) {
      showClearConfirmDialog.value = true
    }
  }

  fun dismissClearHistory() {
    showClearConfirmDialog.value = false
  }

  fun confirmClearHistory() {
    showClearConfirmDialog.value = false
    viewModelScope.launch {
      recentFilesRepository.clearHistory()
      _messages.tryEmit("Cleared recent files history")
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

fun formatRelativeOpenedTime(millis: Long): String {
  if (millis <= 0L) return "Opened recently"
  val now = System.currentTimeMillis()
  val relative = DateUtils.getRelativeTimeSpanString(
    millis,
    now,
    DateUtils.MINUTE_IN_MILLIS,
    DateUtils.FORMAT_ABBREV_RELATIVE,
  ).toString()
  return "Opened $relative"
}
