package com.example.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.categories.CategoryIndexSnapshot
import com.example.core.categories.CategoryMediaRepository
import com.example.core.favorites.FavoriteItem
import com.example.core.favorites.FavoritesRepository
import com.example.core.favorites.RecentFileItem
import com.example.core.favorites.RecentFilesRepository
import com.example.core.result.NovaResult
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.FilePropertiesInfo
import com.example.core.storage.MediaCategory
import com.example.core.storage.StorageCapabilitySnapshot
import com.example.core.storage.StorageFoundationRepository
import com.example.core.storage.StoragePermissionSnapshot
import com.example.core.storage.StorageVolumeSummary
import com.example.core.theme.ThemePreferencesRepository
import com.example.core.theme.ThemeSettings
import com.example.core.trash.TrashRepository
import com.example.core.viewer.ViewerManager
import java.util.Calendar
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
  val greeting: String = "Welcome",
  val primaryVolume: StorageVolumeSummary? = null,
  val totalVolumes: Int = 0,
  val quickLocations: List<BrowseLocation> = emptyList(),
  val capabilitySnapshot: StorageCapabilitySnapshot? = null,
  val permissionSnapshot: StoragePermissionSnapshot? = null,
  val themeSettings: ThemeSettings = ThemeSettings(),
  val recentFiles: List<RecentFileItem> = emptyList(),
  val favorites: List<FavoriteItem> = emptyList(),
  val favoriteKeys: Set<String> = emptySet(),
  val categoryCounts: Map<MediaCategory, Int> = emptyMap(),
  val favoriteCount: Int = 0,
  val trashCount: Int = 0,
  val trashBytes: Long = 0L,
  val isLoadingStorage: Boolean = true,
  val isLoadingRecent: Boolean = false,
  val isLoadingFavorites: Boolean = false,
  val recentError: String? = null,
  val favoritesError: String? = null,
  val propertiesDialog: FilePropertiesInfo? = null,
  val errorMessage: String? = null,
)

class HomeViewModel(
  private val storageRepository: StorageFoundationRepository,
  private val themePreferencesRepository: ThemePreferencesRepository,
  private val categoryMediaRepository: CategoryMediaRepository? = null,
  private val viewerManager: ViewerManager? = null,
  private val favoritesRepository: FavoritesRepository? = null,
  private val recentFilesRepository: RecentFilesRepository? = null,
  private val trashRepository: TrashRepository? = null,
) : ViewModel() {

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val propertiesDialog = MutableStateFlow<FilePropertiesInfo?>(null)

  private val categorySnapshotFlow =
    categoryMediaRepository?.snapshot ?: flowOf(CategoryIndexSnapshot())
  private val favoritesFlow =
    favoritesRepository?.favorites ?: flowOf(emptyList())
  private val favoriteKeysFlow =
    favoritesRepository?.favoriteKeys ?: flowOf(emptySet())
  private val favoritesLoadingFlow =
    favoritesRepository?.isLoading ?: flowOf(false)
  private val favoritesErrorFlow =
    favoritesRepository?.errorMessage ?: flowOf(null)
  private val recentFilesFlow =
    recentFilesRepository?.recentFiles ?: flowOf(emptyList())
  private val recentLoadingFlow =
    recentFilesRepository?.isLoading ?: flowOf(false)
  private val recentErrorFlow =
    recentFilesRepository?.errorMessage ?: flowOf(null)

  private val favoritesSummaryFlow = combine(
    favoritesFlow,
    favoriteKeysFlow,
    favoritesLoadingFlow,
    favoritesErrorFlow,
  ) { favs, keys, loading, err ->
    FavoritesStateSlice(
      favorites = favs.take(4),
      favoriteCount = favs.size,
      favoriteKeys = keys,
      isLoading = loading,
      error = err,
    )
  }

  private val recentSummaryFlow = combine(
    recentFilesFlow,
    recentLoadingFlow,
    recentErrorFlow,
  ) { recents, loading, err ->
    Triple(recents.take(4), loading, err)
  }

  private val trashItemsFlow =
    trashRepository?.trashItems ?: flowOf(emptyList())

  private val sideDataFlow = combine(
    themePreferencesRepository.themeSettings,
    categorySnapshotFlow,
    favoritesSummaryFlow,
    recentSummaryFlow,
    combine(propertiesDialog, trashItemsFlow) { props, trash -> props to trash },
  ) { theme, catSnap, favSlice, (recents, recLoading, recErr), (props, trash) ->
    HomeSideData(
      theme = theme,
      recent = recents,
      favorites = favSlice.favorites,
      favoriteCount = favSlice.favoriteCount,
      favoriteKeys = favSlice.favoriteKeys,
      categoryCounts = catSnap.countsByCategory,
      trashCount = trash.size,
      trashBytes = trash.sumOf { it.totalSizeBytes.coerceAtLeast(0L) },
      isLoadingRecent = recLoading,
      isLoadingFavorites = favSlice.isLoading,
      recentError = recErr,
      favoritesError = favSlice.error,
      propertiesDialog = props,
    )
  }

  val uiState: StateFlow<HomeUiState> =
    combine(
      combine(
        storageRepository.volumes,
        storageRepository.capabilitySnapshot,
        storageRepository.permissionSnapshot,
        storageRepository.sharedStorageRoots,
        storageRepository.persistedTrees,
      ) { vol, cap, perm, _, _ -> Triple(vol, cap, perm) },
      sideDataFlow,
    ) { (volumeResult, capabilities, permSnapshot), side ->
      val greeting = computeGreeting()
      val quickLocations = currentQuickLocations()
      when (volumeResult) {
        is NovaResult.Loading ->
          HomeUiState(
            greeting = greeting,
            quickLocations = quickLocations,
            capabilitySnapshot = capabilities,
            permissionSnapshot = permSnapshot,
            themeSettings = side.theme,
            recentFiles = side.recent,
            favorites = side.favorites,
            favoriteKeys = side.favoriteKeys,
            categoryCounts = side.categoryCounts,
            favoriteCount = side.favoriteCount,
            trashCount = side.trashCount,
            trashBytes = side.trashBytes,
            isLoadingStorage = true,
            isLoadingRecent = side.isLoadingRecent,
            isLoadingFavorites = side.isLoadingFavorites,
            recentError = side.recentError,
            favoritesError = side.favoritesError,
            propertiesDialog = side.propertiesDialog,
          )
        is NovaResult.Success ->
          HomeUiState(
            greeting = greeting,
            primaryVolume = volumeResult.data.firstOrNull(),
            totalVolumes = volumeResult.data.size,
            quickLocations = quickLocations,
            capabilitySnapshot = capabilities,
            permissionSnapshot = permSnapshot,
            themeSettings = side.theme,
            recentFiles = side.recent,
            favorites = side.favorites,
            favoriteKeys = side.favoriteKeys,
            categoryCounts = side.categoryCounts,
            favoriteCount = side.favoriteCount,
            trashCount = side.trashCount,
            trashBytes = side.trashBytes,
            isLoadingStorage = false,
            isLoadingRecent = side.isLoadingRecent,
            isLoadingFavorites = side.isLoadingFavorites,
            recentError = side.recentError,
            favoritesError = side.favoritesError,
            propertiesDialog = side.propertiesDialog,
          )
        is NovaResult.Error ->
          HomeUiState(
            greeting = greeting,
            quickLocations = quickLocations,
            capabilitySnapshot = capabilities,
            permissionSnapshot = permSnapshot,
            themeSettings = side.theme,
            recentFiles = side.recent,
            favorites = side.favorites,
            favoriteKeys = side.favoriteKeys,
            categoryCounts = side.categoryCounts,
            favoriteCount = side.favoriteCount,
            trashCount = side.trashCount,
            trashBytes = side.trashBytes,
            isLoadingStorage = false,
            isLoadingRecent = side.isLoadingRecent,
            isLoadingFavorites = side.isLoadingFavorites,
            recentError = side.recentError,
            favoritesError = side.favoritesError,
            propertiesDialog = side.propertiesDialog,
            errorMessage = volumeResult.error.message,
          )
      }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = HomeUiState(greeting = computeGreeting()),
    )

  private fun currentQuickLocations(): List<BrowseLocation> {
    val locations = buildList<BrowseLocation> {
      val primary = storageRepository.getPrimarySharedStorageLocation()
      val sharedFolders = if (primary == null) {
        emptyList()
      } else {
        storageRepository.getQuickSharedFolders()
      }
      if (primary == null) {
        add(storageRepository.getLocalWorkspaceLocation())
      } else {
        add(primary)
        addAll(sharedFolders.filter { it.title == "Downloads" })
      }
      addAll(storageRepository.sharedStorageRoots.value)
      storageRepository.persistedTrees.value.forEach { tree ->
        add(
          BrowseLocation.SafFolder(
            treeUri = tree.uri,
            folderUri = tree.uri,
            title = tree.displayName,
          ),
        )
      }
      if (primary != null) {
        addAll(sharedFolders.filterNot { it.title == "Downloads" })
      }
    }

    return locations.distinctBy { location ->
      when (location) {
        BrowseLocation.Root -> "root"
        is BrowseLocation.LocalFolder -> "local:${location.path}"
        is BrowseLocation.SafFolder -> "saf:${location.treeUri}:${location.folderUri}"
      }
    }
  }

  init {
    refreshStorage()
    viewModelScope.launch {
      storageRepository.permissionSnapshot.collect {
        favoritesRepository?.refreshAvailability()
        recentFilesRepository?.refreshAvailability()
      }
    }
    viewerManager?.let { vm ->
      viewModelScope.launch {
        vm.modifications.collect {
          refreshStorage()
        }
      }
    }
  }

  fun refreshStorage() {
    viewModelScope.launch {
      storageRepository.refresh()
      categoryMediaRepository?.ensureLoaded(force = false)
      favoritesRepository?.refreshAvailability()
      recentFilesRepository?.refreshAvailability()
      trashRepository?.refresh()
    }
  }

  fun openRecentFile(
    item: RecentFileItem,
    onOpenFile: (BrowseEntry, List<BrowseEntry>) -> Unit,
  ) {
    viewModelScope.launch {
      val repo = recentFilesRepository
      val resolved = repo?.checkEntryAvailability(item.entry)
      if (resolved != null && !resolved.isAvailable) {
        repo.refreshAvailability()
        _messages.tryEmit("\"${item.entry.name}\" is unavailable. It may have been moved or deleted.")
        return@launch
      }
      val entry = resolved?.entry ?: item.entry
      val peers = uiState.value.recentFiles.filter { it.isAvailable }.map { it.entry }
      onOpenFile(entry, peers)
    }
  }

  fun openFavorite(
    item: FavoriteItem,
    onOpenFile: (BrowseEntry, List<BrowseEntry>) -> Unit,
    onOpenFolder: (List<BrowseLocation>) -> Unit,
  ) {
    viewModelScope.launch {
      val repo = favoritesRepository ?: return@launch
      val resolved = repo.checkEntryAvailability(item.entry)
      if (!resolved.isAvailable) {
        repo.refreshAvailability()
        _messages.tryEmit("\"${item.entry.name}\" is unavailable. It may have been moved or deleted.")
        return@launch
      }
      val entry = resolved.entry
      if (entry.isDirectory) {
        val crumbs = repo.resolveExplorerBreadcrumbs(entry, openDirectoryTarget = true)
        if (crumbs != null) {
          onOpenFolder(crumbs)
        } else {
          _messages.tryEmit("Cannot open folder location for \"${entry.name}\".")
        }
      } else {
        val peers = uiState.value.favorites.filter { it.isAvailable && !it.entry.isDirectory }.map { it.entry }
        onOpenFile(entry, peers)
      }
    }
  }

  fun toggleFavorite(entry: BrowseEntry) {
    viewModelScope.launch {
      val repo = favoritesRepository ?: return@launch
      val added = repo.toggleFavorite(entry)
      _messages.tryEmit(
        if (added) "Added \"${entry.name}\" to Favorites" else "Removed \"${entry.name}\" from Favorites",
      )
    }
  }

  fun removeRecent(item: RecentFileItem) {
    viewModelScope.launch {
      recentFilesRepository?.removeRecentByKeyOrUri(item.canonicalKey)
      _messages.tryEmit("Removed \"${item.entry.name}\" from Recent Files")
    }
  }

  fun openLocation(
    entry: BrowseEntry,
    onNavigateToLocation: (List<BrowseLocation>) -> Unit,
  ) {
    val crumbs = favoritesRepository?.resolveExplorerBreadcrumbs(entry, openDirectoryTarget = false)
      ?: recentFilesRepository?.resolveExplorerBreadcrumbs(entry)
    if (crumbs != null) {
      onNavigateToLocation(crumbs)
    } else {
      _messages.tryEmit("Location unavailable (${entry.locationLabel.ifBlank { "Scoped MediaStore" }})")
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

  private fun computeGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
      hour < 12 -> "Good Morning"
      hour < 17 -> "Good Afternoon"
      else -> "Good Evening"
    }
  }

  private data class FavoritesStateSlice(
    val favorites: List<FavoriteItem>,
    val favoriteCount: Int,
    val favoriteKeys: Set<String>,
    val isLoading: Boolean,
    val error: String?,
  )

  private data class HomeSideData(
    val theme: ThemeSettings,
    val recent: List<RecentFileItem>,
    val favorites: List<FavoriteItem>,
    val favoriteCount: Int,
    val favoriteKeys: Set<String>,
    val categoryCounts: Map<MediaCategory, Int>,
    val trashCount: Int,
    val trashBytes: Long,
    val isLoadingRecent: Boolean,
    val isLoadingFavorites: Boolean,
    val recentError: String?,
    val favoritesError: String?,
    val propertiesDialog: FilePropertiesInfo?,
  )
}
