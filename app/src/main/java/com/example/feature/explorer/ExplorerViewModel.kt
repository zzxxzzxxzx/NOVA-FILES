package com.example.feature.explorer

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.analyzer.StorageAnalyzerRepository
import com.example.core.archive.ArchiveCompressionLevel
import com.example.core.archive.ArchiveEngine
import com.example.core.archive.ArchiveException
import com.example.core.archive.ArchiveSessionCoordinator
import com.example.core.categories.CategoryMediaRepository
import com.example.core.error.ErrorHandler
import com.example.core.error.NovaError
import com.example.core.favorites.FavoritesRepository
import com.example.core.favorites.RecentFilesRepository
import com.example.core.favorites.entryKeySet
import com.example.core.result.NovaResult
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.ClipboardMode
import com.example.core.storage.FileClipboard
import com.example.core.storage.FileOperationProgress
import com.example.core.storage.FilePropertiesInfo
import com.example.core.storage.FileViewMode
import com.example.core.storage.PersistedSafTree
import com.example.core.storage.SortOrder
import com.example.core.storage.StorageFoundationRepository
import com.example.core.storage.StoragePermissionSnapshot
import com.example.core.storage.StorageVolumeSummary
import android.content.IntentSender
import com.example.core.theme.ThemePreferencesRepository
import com.example.core.trash.TrashRepository
import com.example.core.trash.UnsupportedTrashCandidate
import com.example.core.viewer.ViewerManager
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ExplorerDialog {
  data class CreateFolder(val errorMessage: String? = null) : ExplorerDialog
  data class Rename(val entry: BrowseEntry, val errorMessage: String? = null) : ExplorerDialog
  data class ConfirmDelete(val entries: List<BrowseEntry>) : ExplorerDialog
  data class ConfirmPermanentDeleteFallback(val candidates: List<UnsupportedTrashCandidate>) : ExplorerDialog
  data class Properties(val info: FilePropertiesInfo) : ExplorerDialog
  data class CreateArchive(val sources: List<BrowseEntry>, val errorMessage: String? = null) : ExplorerDialog
}

data class ExplorerUiState(
  val breadcrumbs: List<BrowseLocation> = listOf(BrowseLocation.Root),
  val currentLocation: BrowseLocation = BrowseLocation.Root,
  val persistedTrees: List<PersistedSafTree> = emptyList(),
  val sharedStorageRoots: List<BrowseLocation.LocalFolder> = emptyList(),
  val quickSharedFolders: List<BrowseLocation.LocalFolder> = emptyList(),
  val permissionSnapshot: StoragePermissionSnapshot? = null,
  val volumes: List<StorageVolumeSummary> = emptyList(),
  val localWorkspaceLocation: BrowseLocation.LocalFolder? = null,
  val entries: List<BrowseEntry> = emptyList(),
  val viewMode: FileViewMode = FileViewMode.LIST,
  val sortOrder: SortOrder = SortOrder.NAME_ASC,
  val foldersFirst: Boolean = true,
  val showFileExtensions: Boolean = true,
  val showHiddenFiles: Boolean = false,
  val isLoading: Boolean = false,
  val isRefreshing: Boolean = false,
  val directoryError: NovaError? = null,
  val selectedUris: Set<Uri> = emptySet(),
  val clipboard: FileClipboard? = null,
  val operationProgress: FileOperationProgress? = null,
  val activeDialog: ExplorerDialog? = null,
  val folderSearchActive: Boolean = false,
  val folderSearchQuery: String = "",
  val isSearchingFolder: Boolean = false,
  val favoriteKeys: Set<String> = emptySet(),
) {
  val isAtRoot: Boolean get() = currentLocation is BrowseLocation.Root
  val isSelectionMode: Boolean get() = selectedUris.isNotEmpty()
  val selectedEntries: List<BrowseEntry>
    get() = entries.filter { it.uri in selectedUris }
  val areAllSelectedFavorited: Boolean
    get() = selectedEntries.isNotEmpty() && selectedEntries.all { e -> entryKeySet(e).any { it in favoriteKeys } }
  val canPasteHere: Boolean get() = clipboard != null && currentLocation !is BrowseLocation.Root
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class ExplorerViewModel(
  private val storageRepository: StorageFoundationRepository,
  private val themePreferencesRepository: ThemePreferencesRepository,
  private val errorHandler: ErrorHandler,
  private val viewerManager: ViewerManager? = null,
  private val archiveEngine: ArchiveEngine? = null,
  private val archiveSessionCoordinator: ArchiveSessionCoordinator? = null,
  private val categoryMediaRepository: CategoryMediaRepository? = null,
  private val favoritesRepository: FavoritesRepository? = null,
  private val recentFilesRepository: RecentFilesRepository? = null,
  private val trashRepository: TrashRepository? = null,
  private val storageAnalyzerRepository: StorageAnalyzerRepository? = null,
) : ViewModel() {

  private val breadcrumbs = MutableStateFlow<List<BrowseLocation>>(listOf(BrowseLocation.Root))
  private val rawEntries = MutableStateFlow<List<BrowseEntry>>(emptyList())
  private val isLoading = MutableStateFlow(false)
  private val isRefreshing = MutableStateFlow(false)
  private val directoryError = MutableStateFlow<NovaError?>(null)
  private val selectedUris = MutableStateFlow<Set<Uri>>(emptySet())
  private val clipboard = MutableStateFlow<FileClipboard?>(null)
  private val operationProgress = MutableStateFlow<FileOperationProgress?>(null)
  private val activeDialog = MutableStateFlow<ExplorerDialog?>(null)
  private val folderSearchActive = MutableStateFlow(false)
  private val folderSearchQuery = MutableStateFlow("")

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val _mediaStoreTrashRequests = MutableSharedFlow<IntentSender>(extraBufferCapacity = 4)
  val mediaStoreTrashRequests: SharedFlow<IntentSender> = _mediaStoreTrashRequests.asSharedFlow()

  private var pendingMediaStoreTrashEntries: List<BrowseEntry> = emptyList()
  private var activeOperationJob: Job? = null
  private var loadLocationJob: Job? = null

  private val debouncedFolderSearchFlow =
    combine(
      folderSearchQuery.debounce(250),
      breadcrumbs,
      themePreferencesRepository.themeSettings,
    ) { q, crumbs, settings ->
      Triple(q, crumbs.lastOrNull() ?: BrowseLocation.Root, settings.showHiddenFiles)
    }.flatMapLatest { (q, loc, showHidden) ->
      flow {
        if (q.isBlank() || loc is BrowseLocation.Root) {
          emit(false to null)
        } else {
          emit(true to null)
          when (
            val res = storageRepository.fileOperationEngine.searchInLocation(
              location = loc,
              query = q,
              showHidden = showHidden,
            )
          ) {
            is NovaResult.Success -> emit(false to res.data)
            is NovaResult.Error -> emit(false to emptyList())
            is NovaResult.Loading -> Unit
          }
        }
      }
    }

  private val listingFlow =
    combine(
      breadcrumbs,
      rawEntries,
      debouncedFolderSearchFlow,
      themePreferencesRepository.themeSettings,
      directoryError,
    ) { crumbs, entries, (searching, searchResults), settings, error ->
      val currentLoc = crumbs.lastOrNull() ?: BrowseLocation.Root
      val effectiveEntries = searchResults ?: entries
      val sorted = sortEntries(effectiveEntries, settings.defaultSortOrder, settings.foldersFirst)
      ListingSnapshot(
        breadcrumbs = crumbs,
        currentLocation = currentLoc,
        entries = sorted,
        viewMode = settings.defaultViewMode,
        sortOrder = settings.defaultSortOrder,
        foldersFirst = settings.foldersFirst,
        showFileExtensions = settings.showFileExtensions,
        showHiddenFiles = settings.showHiddenFiles,
        directoryError = error,
        isSearchingFolder = searching,
      )
    }

  private val interactionFlow =
    combine(
      selectedUris,
      clipboard,
      operationProgress,
      activeDialog,
      folderSearchActive,
    ) { selected, clip, progress, dialog, searchOpen ->
      InteractionSnapshot(selected, clip, progress, dialog, searchOpen)
    }

  private val favoriteKeysFlow = favoritesRepository?.favoriteKeys ?: flow { emit(emptySet<String>()) }

  val uiState: StateFlow<ExplorerUiState> =
    combine(
      listingFlow,
      interactionFlow,
      combine(
        storageRepository.persistedTrees,
        storageRepository.sharedStorageRoots,
        storageRepository.permissionSnapshot,
      ) { trees, sharedRoots, permSnap -> Triple(trees, sharedRoots, permSnap) },
      storageRepository.volumes,
      combine(isLoading, isRefreshing, folderSearchQuery, favoriteKeysFlow) { l, r, q, favKeys ->
        MetaSnapshot(l, r, q, favKeys)
      },
    ) { listing, interaction, (trees, sharedRoots, permSnap), volumeResult, meta ->
      val volumes = (volumeResult as? NovaResult.Success)?.data.orEmpty()
      val quickFolders = if (permSnap.isGranted) storageRepository.getQuickSharedFolders() else emptyList()
      ExplorerUiState(
        breadcrumbs = listing.breadcrumbs,
        currentLocation = listing.currentLocation,
        persistedTrees = trees,
        sharedStorageRoots = sharedRoots,
        quickSharedFolders = quickFolders,
        permissionSnapshot = permSnap,
        volumes = volumes,
        localWorkspaceLocation = storageRepository.getLocalWorkspaceLocation(),
        entries = listing.entries,
        viewMode = listing.viewMode,
        sortOrder = listing.sortOrder,
        foldersFirst = listing.foldersFirst,
        showFileExtensions = listing.showFileExtensions,
        showHiddenFiles = listing.showHiddenFiles,
        isLoading = meta.isLoading,
        isRefreshing = meta.isRefreshing,
        directoryError = listing.directoryError,
        selectedUris = interaction.selected,
        clipboard = interaction.clipboard,
        operationProgress = interaction.progress,
        activeDialog = interaction.dialog,
        folderSearchActive = interaction.searchOpen,
        folderSearchQuery = meta.folderSearchQuery,
        isSearchingFolder = listing.isSearchingFolder,
        favoriteKeys = meta.favoriteKeys,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = ExplorerUiState(
        localWorkspaceLocation = storageRepository.getLocalWorkspaceLocation(),
      ),
    )

  init {
    viewModelScope.launch {
      storageRepository.refresh()
    }
    viewModelScope.launch {
      storageRepository.permissionSnapshot.collect {
        val current = breadcrumbs.value.lastOrNull() ?: BrowseLocation.Root
        if (current is BrowseLocation.LocalFolder && current.rootPath != storageRepository.getLocalWorkspaceLocation().rootPath) {
          triggerLoadLocation(current, asRefresh = false)
        }
      }
    }
    viewerManager?.let { vm ->
      viewModelScope.launch {
        vm.modifications.collect {
          val current = breadcrumbs.value.lastOrNull() ?: BrowseLocation.Root
          if (current !is BrowseLocation.Root) {
            triggerLoadLocation(current, asRefresh = false)
          }
        }
      }
    }
    archiveSessionCoordinator?.let { coordinator ->
      viewModelScope.launch {
        coordinator.archiveCreatedEvents.collect {
          val current = breadcrumbs.value.lastOrNull() ?: BrowseLocation.Root
          if (current !is BrowseLocation.Root) {
            triggerLoadLocation(current, asRefresh = false)
          }
        }
      }
    }
  }

  fun setViewMode(mode: FileViewMode) {
    viewModelScope.launch { themePreferencesRepository.setDefaultViewMode(mode) }
  }

  fun setSortOrder(order: SortOrder) {
    viewModelScope.launch { themePreferencesRepository.setDefaultSortOrder(order) }
  }

  fun setFoldersFirst(foldersFirst: Boolean) {
    viewModelScope.launch { themePreferencesRepository.setFoldersFirst(foldersFirst) }
  }

  fun setShowHiddenFiles(show: Boolean) {
    viewModelScope.launch {
      themePreferencesRepository.setShowHiddenFiles(show)
      val current = breadcrumbs.value.lastOrNull() ?: BrowseLocation.Root
      if (current !is BrowseLocation.Root) {
        triggerLoadLocation(current, showHiddenOverride = show, asRefresh = false)
      }
    }
  }

  fun openSafTree(tree: PersistedSafTree) {
    val next = BrowseLocation.SafFolder(tree.uri, tree.uri, tree.displayName)
    navigateTo(listOf(BrowseLocation.Root, next))
  }

  fun openLocalWorkspace() {
    val workspace = storageRepository.getLocalWorkspaceLocation()
    navigateTo(listOf(BrowseLocation.Root, workspace))
  }

  fun openLocalLocation(folder: BrowseLocation.LocalFolder) {
    if (folder.path == folder.rootPath) {
      navigateTo(listOf(BrowseLocation.Root, folder))
    } else {
      val rootFolder = BrowseLocation.LocalFolder(
        path = folder.rootPath,
        rootPath = folder.rootPath,
        title = "Internal Shared Storage",
      )
      navigateTo(listOf(BrowseLocation.Root, rootFolder, folder))
    }
  }

  fun openBreadcrumbs(targetBreadcrumbs: List<BrowseLocation>) {
    if (targetBreadcrumbs.isEmpty()) return
    navigateTo(targetBreadcrumbs)
  }

  fun openFolder(entry: BrowseEntry) {
    if (!entry.isDirectory) return
    val current = breadcrumbs.value.lastOrNull() ?: return
    val next: BrowseLocation? = when {
      entry.isSafDocument -> {
        val tree = entry.treeUri ?: (current as? BrowseLocation.SafFolder)?.treeUri ?: return
        BrowseLocation.SafFolder(treeUri = tree, folderUri = entry.uri, title = entry.name)
      }
      entry.localPath != null -> {
        val rootPath = (current as? BrowseLocation.LocalFolder)?.rootPath ?: entry.localPath
        BrowseLocation.LocalFolder(path = entry.localPath, rootPath = rootPath, title = entry.name)
      }
      else -> null
    }
    if (next != null) {
      navigateTo(breadcrumbs.value + next)
    }
  }

  fun navigateToBreadcrumb(index: Int) {
    val current = breadcrumbs.value
    if (index !in current.indices) return
    navigateTo(current.take(index + 1))
  }

  fun handleBack(): Boolean {
    if (selectedUris.value.isNotEmpty()) {
      clearSelection()
      return true
    }
    if (folderSearchActive.value) {
      closeFolderSearch()
      return true
    }
    val current = breadcrumbs.value
    if (current.size <= 1) return false
    navigateTo(current.dropLast(1))
    return true
  }

  fun refreshCurrentLocation() {
    val current = breadcrumbs.value.lastOrNull() ?: BrowseLocation.Root
    if (current is BrowseLocation.Root) {
      loadLocationJob?.cancel()
      loadLocationJob = viewModelScope.launch {
        isRefreshing.value = true
        try {
          storageRepository.refresh()
        } finally {
          isRefreshing.value = false
        }
      }
    } else {
      triggerLoadLocation(current, asRefresh = true)
    }
  }

  fun onSafTreeSelected(uri: Uri) {
    viewModelScope.launch {
      when (val result = storageRepository.registerSafTree(uri)) {
        is NovaResult.Success -> _messages.tryEmit("Authorized \"${result.data.displayName}\"")
        is NovaResult.Error -> errorHandler.report(result.error)
        is NovaResult.Loading -> Unit
      }
    }
  }

  fun onReleaseTree(uri: Uri) {
    viewModelScope.launch {
      storageRepository.releaseSafTree(uri)
      val current = breadcrumbs.value.lastOrNull()
      if (current is BrowseLocation.SafFolder && current.treeUri == uri) {
        navigateTo(listOf(BrowseLocation.Root))
      }
      _messages.tryEmit("Folder access released")
    }
  }

  // Selection & Search
  fun enterSelectionWith(entry: BrowseEntry) {
    selectedUris.value = selectedUris.value + entry.uri
  }

  fun toggleSelection(entry: BrowseEntry) {
    val current = selectedUris.value
    selectedUris.value = if (entry.uri in current) current - entry.uri else current + entry.uri
  }

  fun selectAll() {
    selectedUris.value = uiState.value.entries.map { it.uri }.toSet()
  }

  fun clearSelection() {
    selectedUris.value = emptySet()
  }

  fun openFolderSearch() {
    folderSearchActive.value = true
  }

  fun closeFolderSearch() {
    folderSearchActive.value = false
    folderSearchQuery.value = ""
  }

  fun onFolderSearchQueryChange(q: String) {
    folderSearchQuery.value = q
  }

  // Dialogs
  fun showCreateFolderDialog() {
    activeDialog.value = ExplorerDialog.CreateFolder()
  }

  fun showRenameDialog(entry: BrowseEntry) {
    activeDialog.value = ExplorerDialog.Rename(entry)
  }

  fun showDeleteDialog(entries: List<BrowseEntry>) {
    if (entries.isNotEmpty()) {
      activeDialog.value = ExplorerDialog.ConfirmDelete(entries)
    }
  }

  fun showProperties(entry: BrowseEntry) {
    viewModelScope.launch {
      val info = storageRepository.fileOperationEngine.inspectProperties(entry)
      activeDialog.value = ExplorerDialog.Properties(info)
    }
  }

  fun showCreateArchiveDialog(entries: List<BrowseEntry>) {
    if (entries.isNotEmpty()) {
      activeDialog.value = ExplorerDialog.CreateArchive(sources = entries)
    }
  }

  fun dismissDialog() {
    activeDialog.value = null
  }

  fun toggleFavorite(entry: BrowseEntry) {
    val repo = favoritesRepository ?: return
    viewModelScope.launch {
      val added = repo.toggleFavorite(entry)
      _messages.tryEmit(
        if (added) "Added \"${entry.name}\" to Favorites" else "Removed \"${entry.name}\" from Favorites",
      )
    }
  }

  fun toggleFavorites(entries: List<BrowseEntry>) {
    val repo = favoritesRepository ?: return
    if (entries.isEmpty()) return
    viewModelScope.launch {
      val added = repo.toggleFavorites(entries)
      clearSelection()
      _messages.tryEmit(
        if (added) "Added ${entries.size} item(s) to Favorites" else "Removed ${entries.size} item(s) from Favorites",
      )
    }
  }

  // File Operations
  fun createFolder(name: String) {
    val location = uiState.value.currentLocation
    viewModelScope.launch {
      when (val result = storageRepository.fileOperationEngine.createFolder(location, name)) {
        is NovaResult.Success -> {
          activeDialog.value = null
          storageAnalyzerRepository?.invalidateAnalysis()
          _messages.tryEmit("Created folder \"${result.data}\"")
          triggerLoadLocation(location, asRefresh = false)
        }
        is NovaResult.Error -> {
          activeDialog.value = ExplorerDialog.CreateFolder(errorMessage = result.error.message)
        }
        is NovaResult.Loading -> Unit
      }
    }
  }

  fun renameEntry(entry: BrowseEntry, newName: String) {
    val location = uiState.value.currentLocation
    viewModelScope.launch {
      when (val result = storageRepository.fileOperationEngine.rename(entry, newName)) {
        is NovaResult.Success -> {
          activeDialog.value = null
          clearSelection()
          favoritesRepository?.onEntryRenamed(entry, result.data)
          recentFilesRepository?.onEntryRenamed(entry, result.data)
          categoryMediaRepository?.markDirtyAndScheduleRefresh()
          storageAnalyzerRepository?.invalidateAnalysis()
          _messages.tryEmit("Renamed to \"${result.data}\"")
          triggerLoadLocation(location, asRefresh = false)
        }
        is NovaResult.Error -> {
          activeDialog.value = ExplorerDialog.Rename(entry = entry, errorMessage = result.error.message)
        }
        is NovaResult.Loading -> Unit
      }
    }
  }

  fun confirmDelete(entries: List<BrowseEntry>) {
    val location = uiState.value.currentLocation
    activeDialog.value = null
    if (entries.isEmpty()) return

    val trash = trashRepository
    if (trash == null) {
      confirmPermanentDeleteFallback(entries)
      return
    }

    activeOperationJob?.cancel()
    activeOperationJob = viewModelScope.launch {
      isLoading.value = true
      try {
        val outcome = trash.moveToTrash(entries)
        if (outcome.trashedEntries.isNotEmpty()) {
          clearSelection()
          favoritesRepository?.onEntriesDeleted(outcome.trashedEntries)
          recentFilesRepository?.onEntriesDeleted(outcome.trashedEntries)
          storageAnalyzerRepository?.invalidateAnalysis()
          categoryMediaRepository?.refreshIfNeeded(force = true)
          _messages.tryEmit("Moved ${outcome.trashedCount} item(s) to Trash")
          triggerLoadLocation(location, asRefresh = false)
        }
        outcome.mediaStoreConsentIntent?.let { sender ->
          pendingMediaStoreTrashEntries = outcome.mediaStorePendingEntries
          _mediaStoreTrashRequests.tryEmit(sender)
        }
        if (outcome.unsupportedCandidates.isNotEmpty()) {
          activeDialog.value = ExplorerDialog.ConfirmPermanentDeleteFallback(outcome.unsupportedCandidates)
        } else if (outcome.failedMessages.isNotEmpty()) {
          errorHandler.report(
            NovaError.OperationFailed("Move to Trash Failed", outcome.failedMessages.first()),
          )
        }
      } catch (_: CancellationException) {
        _messages.tryEmit("Operation cancelled")
      } finally {
        isLoading.value = false
      }
    }
  }

  fun onMediaStoreTrashCompleted(confirmed: Boolean) {
    val pending = pendingMediaStoreTrashEntries
    pendingMediaStoreTrashEntries = emptyList()
    if (confirmed && pending.isNotEmpty()) {
      val location = uiState.value.currentLocation
      viewModelScope.launch {
        val count = trashRepository?.completeMediaStoreTrashConsent(pending, true) ?: 0
        clearSelection()
        favoritesRepository?.onEntriesDeleted(pending)
        recentFilesRepository?.onEntriesDeleted(pending)
        storageAnalyzerRepository?.invalidateAnalysis()
        categoryMediaRepository?.refreshIfNeeded(force = true)
        _messages.tryEmit("Moved $count item(s) to Trash")
        if (location !is BrowseLocation.Root) {
          triggerLoadLocation(location, asRefresh = false)
        }
      }
    } else if (!confirmed && pending.isNotEmpty()) {
      _messages.tryEmit("Move to Trash cancelled")
    }
  }

  fun confirmPermanentDeleteFallback(entries: List<BrowseEntry>) {
    val location = uiState.value.currentLocation
    activeDialog.value = null
    activeOperationJob?.cancel()
    activeOperationJob = viewModelScope.launch {
      try {
        when (
          val result = storageRepository.fileOperationEngine.delete(entries) { progress ->
            operationProgress.value = progress
          }
        ) {
          is NovaResult.Success -> {
            clearSelection()
            favoritesRepository?.onEntriesDeleted(entries)
            recentFilesRepository?.onEntriesDeleted(entries)
            storageAnalyzerRepository?.invalidateAnalysis()
            categoryMediaRepository?.refreshIfNeeded(force = true)
            _messages.tryEmit("Permanently deleted ${result.data} item(s)")
            triggerLoadLocation(location, asRefresh = false)
          }
          is NovaResult.Error -> {
            errorHandler.report(result.error)
            triggerLoadLocation(location, asRefresh = false)
          }
          is NovaResult.Loading -> Unit
        }
      } catch (_: CancellationException) {
        _messages.tryEmit("Delete cancelled")
        triggerLoadLocation(location, asRefresh = false)
      } finally {
        operationProgress.value = null
      }
    }
  }

  fun stageClipboard(mode: ClipboardMode, entries: List<BrowseEntry>) {
    if (entries.isEmpty()) return
    clipboard.value = FileClipboard(mode = mode, items = entries)
    clearSelection()
    _messages.tryEmit("${entries.size} item(s) ready to ${mode.label.lowercase()}")
  }

  fun clearClipboard() {
    if (clipboard.value != null) {
      clipboard.value = null
      _messages.tryEmit("Clipboard cleared")
    }
  }

  fun executePaste() {
    val pending = clipboard.value ?: return
    val destination = uiState.value.currentLocation
    if (destination is BrowseLocation.Root) return

    activeOperationJob?.cancel()
    activeOperationJob = viewModelScope.launch {
      try {
        val result = when (pending.mode) {
          ClipboardMode.COPY -> storageRepository.fileOperationEngine.copy(
            entries = pending.items,
            destination = destination,
            onProgress = { progress -> operationProgress.value = progress },
          )
          ClipboardMode.MOVE -> storageRepository.fileOperationEngine.move(
            entries = pending.items,
            destination = destination,
            onProgress = { progress -> operationProgress.value = progress },
          )
        }
        when (result) {
          is NovaResult.Success -> {
            clipboard.value = null
            if (pending.mode == ClipboardMode.MOVE) {
              favoritesRepository?.onEntriesMoved(pending.items, destination)
              recentFilesRepository?.onEntriesMoved(pending.items, destination)
            }
            categoryMediaRepository?.markDirtyAndScheduleRefresh()
            storageAnalyzerRepository?.invalidateAnalysis()
            val verb = if (pending.mode == ClipboardMode.COPY) "Copied" else "Moved"
            _messages.tryEmit("$verb ${result.data} item(s)")
            triggerLoadLocation(destination, asRefresh = false)
          }
          is NovaResult.Error -> {
            errorHandler.report(result.error)
            triggerLoadLocation(destination, asRefresh = false)
          }
          is NovaResult.Loading -> Unit
        }
      } catch (_: CancellationException) {
        _messages.tryEmit("${pending.mode.label} cancelled")
        triggerLoadLocation(destination, asRefresh = false)
      } finally {
        operationProgress.value = null
      }
    }
  }

  fun createZipArchive(
    sources: List<BrowseEntry>,
    destination: BrowseLocation,
    archiveName: String,
    compressionLevel: ArchiveCompressionLevel,
    password: CharArray?,
  ) {
    val engine = archiveEngine ?: return
    activeDialog.value = null
    activeOperationJob?.cancel()
    activeOperationJob = viewModelScope.launch {
      try {
        val createdName = engine.createZipArchive(
          sources = sources,
          destination = destination,
          rawArchiveName = archiveName,
          compressionLevel = compressionLevel,
          password = password,
          onProgress = { progress ->
            operationProgress.value = FileOperationProgress(
              operationLabel = progress.operationLabel,
              currentItemName = progress.currentEntryName,
              completedItems = progress.completedEntries,
              totalItems = progress.totalEntries,
              bytesProcessed = progress.bytesProcessed,
              totalBytes = progress.totalBytes,
            )
          },
        )
        clearSelection()
        categoryMediaRepository?.markDirtyAndScheduleRefresh()
        storageAnalyzerRepository?.invalidateAnalysis()
        archiveSessionCoordinator?.notifyArchiveUpdated(destination)
        _messages.tryEmit("Created \"$createdName\" in ${destination.title}")
        val current = breadcrumbs.value.lastOrNull() ?: BrowseLocation.Root
        if (current !is BrowseLocation.Root) {
          triggerLoadLocation(current, asRefresh = false)
        }
      } catch (ae: ArchiveException) {
        activeDialog.value = ExplorerDialog.CreateArchive(sources = sources, errorMessage = ae.message)
      } catch (_: CancellationException) {
        _messages.tryEmit("Compression cancelled")
      } catch (t: Throwable) {
        errorHandler.report(
          NovaError.OperationFailed("Compression Failed", t.message ?: "Unable to create ZIP archive."),
        )
      } finally {
        password?.fill('\u0000')
        operationProgress.value = null
      }
    }
  }

  fun cancelActiveOperation() {
    activeOperationJob?.cancel()
    operationProgress.value = null
  }

  private fun navigateTo(newBreadcrumbs: List<BrowseLocation>) {
    clearSelection()
    closeFolderSearch()
    breadcrumbs.value = newBreadcrumbs
    val target = newBreadcrumbs.lastOrNull() ?: BrowseLocation.Root
    loadLocationJob?.cancel()
    if (target is BrowseLocation.Root) {
      rawEntries.value = emptyList()
      directoryError.value = null
      isLoading.value = false
      isRefreshing.value = false
    } else {
      triggerLoadLocation(target, asRefresh = false)
    }
  }

  private fun triggerLoadLocation(
    location: BrowseLocation,
    showHiddenOverride: Boolean? = null,
    asRefresh: Boolean,
  ) {
    loadLocationJob?.cancel()
    loadLocationJob = viewModelScope.launch {
      loadLocation(location, showHiddenOverride = showHiddenOverride, asRefresh = asRefresh)
    }
  }

  private suspend fun loadLocation(
    location: BrowseLocation,
    showHiddenOverride: Boolean? = null,
    asRefresh: Boolean,
  ) {
    if (asRefresh) isRefreshing.value = true else isLoading.value = true
    directoryError.value = null
    val showHidden = showHiddenOverride ?: uiState.value.showHiddenFiles
    try {
      val result = storageRepository.listLocation(location, showHidden)
      if ((breadcrumbs.value.lastOrNull() ?: BrowseLocation.Root) != location) return
      when (result) {
        is NovaResult.Success -> {
          rawEntries.value = result.data
          directoryError.value = null
        }
        is NovaResult.Error -> {
          rawEntries.value = emptyList()
          directoryError.value = result.error
        }
        is NovaResult.Loading -> Unit
      }
    } finally {
      if (asRefresh) isRefreshing.value = false else isLoading.value = false
    }
  }

  private fun sortEntries(
    entries: List<BrowseEntry>,
    order: SortOrder,
    foldersFirst: Boolean,
  ): List<BrowseEntry> {
    val itemComparator: Comparator<BrowseEntry> = when (order) {
      SortOrder.NAME_ASC -> compareBy<BrowseEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
      SortOrder.NAME_DESC -> compareByDescending<BrowseEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
      SortOrder.DATE_DESC -> compareByDescending<BrowseEntry> { it.lastModifiedMillis }
      SortOrder.DATE_ASC -> compareBy<BrowseEntry> { it.lastModifiedMillis }
      SortOrder.SIZE_DESC -> compareByDescending<BrowseEntry> { it.sizeBytes }
      SortOrder.SIZE_ASC -> compareBy<BrowseEntry> { it.sizeBytes }
      SortOrder.TYPE_ASC -> compareBy<BrowseEntry, String>(String.CASE_INSENSITIVE_ORDER) {
        if (it.isDirectory) "" else it.extensionLabel.ifEmpty { it.kind.label }
      }.thenBy<BrowseEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
      SortOrder.TYPE_DESC -> compareByDescending<BrowseEntry, String>(String.CASE_INSENSITIVE_ORDER) {
        if (it.isDirectory) "" else it.extensionLabel.ifEmpty { it.kind.label }
      }.thenBy<BrowseEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
    }
    val combined = if (foldersFirst) {
      compareBy<BrowseEntry> { !it.isDirectory }.then(itemComparator)
    } else {
      itemComparator
    }
    return entries.sortedWith(combined)
  }

  private data class ListingSnapshot(
    val breadcrumbs: List<BrowseLocation>,
    val currentLocation: BrowseLocation,
    val entries: List<BrowseEntry>,
    val viewMode: FileViewMode,
    val sortOrder: SortOrder,
    val foldersFirst: Boolean,
    val showFileExtensions: Boolean,
    val showHiddenFiles: Boolean,
    val directoryError: NovaError?,
    val isSearchingFolder: Boolean,
  )

  private data class InteractionSnapshot(
    val selected: Set<Uri>,
    val clipboard: FileClipboard?,
    val progress: FileOperationProgress?,
    val dialog: ExplorerDialog?,
    val searchOpen: Boolean,
  )

  private data class MetaSnapshot(
    val isLoading: Boolean,
    val isRefreshing: Boolean,
    val folderSearchQuery: String,
    val favoriteKeys: Set<String>,
  )
}
