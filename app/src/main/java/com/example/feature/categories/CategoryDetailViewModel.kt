package com.example.feature.categories

import android.content.IntentSender
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.categories.ApkMetadata
import com.example.core.categories.ArchiveFormatInfo
import com.example.core.categories.AudioGroup
import com.example.core.categories.AudioTab
import com.example.core.categories.CategoryCatalogHelper
import com.example.core.categories.CategoryItem
import com.example.core.categories.CategoryMediaRepository
import com.example.core.categories.CategorySortOption
import com.example.core.categories.DateRangeFilter
import com.example.core.categories.DocumentExtensionFilter
import com.example.core.categories.SizeThresholdPreset
import com.example.core.error.ErrorHandler
import com.example.core.favorites.FavoritesRepository
import com.example.core.favorites.RecentFilesRepository
import com.example.core.favorites.entryKeySet
import com.example.core.result.NovaResult
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.FilePropertiesInfo
import com.example.core.storage.FileViewMode
import com.example.core.storage.MediaCategory
import com.example.core.storage.StorageFoundationRepository
import com.example.core.theme.ThemePreferencesRepository
import com.example.core.trash.TrashRepository
import com.example.core.trash.UnsupportedTrashCandidate
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CategoryDialogState {
  data class ConfirmDelete(val entries: List<BrowseEntry>) : CategoryDialogState
  data class ConfirmPermanentDeleteFallback(val candidates: List<UnsupportedTrashCandidate>) : CategoryDialogState
  data class Properties(val info: FilePropertiesInfo) : CategoryDialogState
  data class ApkDetails(val item: CategoryItem, val metadata: ApkMetadata) : CategoryDialogState
  data class ArchiveDetails(val item: CategoryItem, val info: ArchiveFormatInfo) : CategoryDialogState
}

data class CategoryDetailUiState(
  val category: MediaCategory,
  val items: List<CategoryItem> = emptyList(),
  val groupedImages: List<Pair<String, List<CategoryItem>>> = emptyList(),
  val audioArtists: List<AudioGroup> = emptyList(),
  val audioAlbums: List<AudioGroup> = emptyList(),
  val selectedAudioGroupKey: String? = null,
  val audioTab: AudioTab = AudioTab.SONGS,
  val docFilter: DocumentExtensionFilter = DocumentExtensionFilter.ALL,
  val sizeThreshold: SizeThresholdPreset = SizeThresholdPreset.MB_10,
  val dateFilter: DateRangeFilter = DateRangeFilter.ALL,
  val sortOption: CategorySortOption = CategorySortOption.DATE_DESC,
  val viewMode: FileViewMode = FileViewMode.GRID,
  val groupByDate: Boolean = true,
  val searchQuery: String = "",
  val showFileExtensions: Boolean = true,
  val selectedUris: Set<Uri> = emptySet(),
  val favoriteKeys: Set<String> = emptySet(),
  val isScanning: Boolean = true,
  val isDeleting: Boolean = false,
  val activeDialog: CategoryDialogState? = null,
) {
  val isSelectionMode: Boolean get() = selectedUris.isNotEmpty()
  val selectedItems: List<CategoryItem> get() = items.filter { it.entry.uri in selectedUris }
  val allSelected: Boolean get() = items.isNotEmpty() && items.all { it.entry.uri in selectedUris }
  val areAllSelectedFavorited: Boolean
    get() = selectedItems.isNotEmpty() && selectedItems.all { item -> entryKeySet(item.entry).any { it in favoriteKeys } }
  val totalVisibleBytes: Long get() = items.sumOf { it.entry.sizeBytes.coerceAtLeast(0L) }
}

@OptIn(FlowPreview::class)
class CategoryDetailViewModel(
  private val category: MediaCategory,
  private val categoryRepository: CategoryMediaRepository,
  private val storageRepository: StorageFoundationRepository,
  private val themePreferencesRepository: ThemePreferencesRepository,
  private val errorHandler: ErrorHandler,
  private val favoritesRepository: FavoritesRepository? = null,
  private val recentFilesRepository: RecentFilesRepository? = null,
  private val trashRepository: TrashRepository? = null,
) : ViewModel() {

  private val searchQuery = MutableStateFlow("")
  private val debouncedQuery = searchQuery.debounce(200)
  private val dateFilter = MutableStateFlow(DateRangeFilter.ALL)
  private val docFilter = MutableStateFlow(DocumentExtensionFilter.ALL)
  private val sizeThreshold = MutableStateFlow(SizeThresholdPreset.MB_10)
  private val audioTab = MutableStateFlow(AudioTab.SONGS)
  private val selectedAudioGroupKey = MutableStateFlow<String?>(null)
  private val sortOption = MutableStateFlow(
    when (category) {
      MediaCategory.LARGE_FILES -> CategorySortOption.SIZE_DESC
      MediaCategory.RECENTLY_ADDED,
      MediaCategory.IMAGES,
      MediaCategory.VIDEO -> CategorySortOption.DATE_DESC
      MediaCategory.AUDIO -> CategorySortOption.NAME_ASC
      MediaCategory.DOCUMENTS,
      MediaCategory.APK_FILES,
      MediaCategory.ARCHIVES -> CategorySortOption.DATE_DESC
    },
  )
  private val viewMode = MutableStateFlow(
    when (category) {
      MediaCategory.IMAGES, MediaCategory.VIDEO -> FileViewMode.GRID
      else -> FileViewMode.LIST
    },
  )
  private val groupByDate = MutableStateFlow(category == MediaCategory.IMAGES)
  private val selectedUris = MutableStateFlow<Set<Uri>>(emptySet())
  private val isDeleting = MutableStateFlow(false)
  private val activeDialog = MutableStateFlow<CategoryDialogState?>(null)

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val _mediaStoreDeleteRequests = MutableSharedFlow<IntentSender>(extraBufferCapacity = 4)
  val mediaStoreDeleteRequests: SharedFlow<IntentSender> = _mediaStoreDeleteRequests.asSharedFlow()

  private val filterControlsFlow =
    combine(
      debouncedQuery,
      dateFilter,
      docFilter,
      sizeThreshold,
      sortOption,
    ) { q, df, docF, threshold, sort ->
      FilterControls(q, df, docF, threshold, sort)
    }

  private var pendingMediaStoreDeleteEntries: List<BrowseEntry> = emptyList()
  private var pendingMediaStoreActionIsTrash: Boolean = false

  private val favoriteKeysFlow = favoritesRepository?.favoriteKeys ?: flowOf(emptySet())

  private val presentationControlsFlow =
    combine(
      viewMode,
      groupByDate,
      audioTab,
      selectedAudioGroupKey,
      combine(themePreferencesRepository.themeSettings, favoriteKeysFlow) { settings, favKeys ->
        settings.showFileExtensions to favKeys
      },
    ) { vm, grouped, tab, groupKey, (showExt, favKeys) ->
      PresentationControls(vm, grouped, tab, groupKey, showExt, favKeys)
    }

  private val interactionFlow =
    combine(
      selectedUris,
      isDeleting,
      activeDialog,
      searchQuery,
    ) { selected, deleting, dialog, rawQuery ->
      InteractionState(selected, deleting, dialog, rawQuery)
    }

  val uiState: StateFlow<CategoryDetailUiState> =
    combine(
      categoryRepository.snapshot,
      categoryRepository.isScanning,
      filterControlsFlow,
      presentationControlsFlow,
      interactionFlow,
    ) { snapshot, scanning, filters, pres, interaction ->
      val baseItems = snapshot.items.filter { item ->
        CategoryCatalogHelper.matchesCategory(
          item = item,
          category = category,
          largeThresholdBytes = filters.threshold.minBytes,
        )
      }.let { list ->
        if (category == MediaCategory.DOCUMENTS) {
          list.filter { CategoryCatalogHelper.matchesDocumentFilter(it.entry, filters.docFilter) }
        } else {
          list
        }
      }

      val effectiveSort = if (category == MediaCategory.AUDIO && pres.audioTab == AudioTab.RECENTLY_ADDED) {
        CategorySortOption.DATE_DESC
      } else {
        filters.sort
      }

      val filtered = CategoryCatalogHelper.filterAndSort(
        items = baseItems,
        query = filters.query,
        dateFilter = filters.dateFilter,
        minSizeBytes = if (category == MediaCategory.LARGE_FILES) filters.threshold.minBytes else null,
        sortOption = effectiveSort,
      ).let { result ->
        if (category == MediaCategory.RECENTLY_ADDED) {
          result.take(CategoryCatalogHelper.RECENT_FILES_LIMIT)
        } else {
          result
        }
      }

      val groupedImages = if (category == MediaCategory.IMAGES && pres.groupByDate) {
        CategoryCatalogHelper.groupByDateLabel(filtered)
      } else {
        emptyList()
      }

      val artists = if (category == MediaCategory.AUDIO) CategoryCatalogHelper.buildAudioArtists(filtered) else emptyList()
      val albums = if (category == MediaCategory.AUDIO) CategoryCatalogHelper.buildAudioAlbums(filtered) else emptyList()

      CategoryDetailUiState(
        category = category,
        items = filtered,
        groupedImages = groupedImages,
        audioArtists = artists,
        audioAlbums = albums,
        selectedAudioGroupKey = pres.selectedAudioGroupKey,
        audioTab = pres.audioTab,
        docFilter = filters.docFilter,
        sizeThreshold = filters.threshold,
        dateFilter = filters.dateFilter,
        sortOption = effectiveSort,
        viewMode = pres.viewMode,
        groupByDate = pres.groupByDate,
        searchQuery = interaction.rawQuery,
        showFileExtensions = pres.showFileExtensions,
        selectedUris = interaction.selectedUris,
        favoriteKeys = pres.favoriteKeys,
        isScanning = scanning,
        isDeleting = interaction.isDeleting,
        activeDialog = interaction.activeDialog,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = CategoryDetailUiState(
        category = category,
        sortOption = sortOption.value,
        viewMode = viewMode.value,
        groupByDate = groupByDate.value,
      ),
    )

  init {
    viewModelScope.launch {
      categoryRepository.ensureLoaded(force = false)
    }
  }

  fun refresh() {
    viewModelScope.launch {
      categoryRepository.refreshIfNeeded(force = true)
    }
  }

  fun onSafTreeSelected(uri: Uri) {
    viewModelScope.launch {
      when (val res = storageRepository.registerSafTree(uri)) {
        is NovaResult.Success -> {
          _messages.tryEmit("Authorized \"${res.data.displayName}\"")
          categoryRepository.refreshIfNeeded(force = true)
        }
        is NovaResult.Error -> errorHandler.report(res.error)
        is NovaResult.Loading -> Unit
      }
    }
  }

  fun onSearchQueryChange(q: String) {
    searchQuery.value = q
  }

  fun setDateFilter(filter: DateRangeFilter) {
    dateFilter.value = filter
  }

  fun setDocFilter(filter: DocumentExtensionFilter) {
    docFilter.value = filter
  }

  fun setSizeThreshold(preset: SizeThresholdPreset) {
    sizeThreshold.value = preset
  }

  fun setSortOption(option: CategorySortOption) {
    sortOption.value = option
  }

  fun setViewMode(mode: FileViewMode) {
    viewModelScope.launch {
      viewMode.value = mode
    }
  }

  fun toggleGroupByDate() {
    groupByDate.value = !groupByDate.value
  }

  fun setAudioTab(tab: AudioTab) {
    audioTab.value = tab
    selectedAudioGroupKey.value = null
  }

  fun selectAudioGroup(groupKey: String?) {
    selectedAudioGroupKey.value = groupKey
  }

  fun toggleSelection(entry: BrowseEntry) {
    val current = selectedUris.value
    selectedUris.value = if (entry.uri in current) current - entry.uri else current + entry.uri
  }

  fun enterSelectionWith(entry: BrowseEntry) {
    selectedUris.value = selectedUris.value + entry.uri
  }

  fun selectAll() {
    selectedUris.value = uiState.value.items.map { it.entry.uri }.toSet()
  }

  fun clearSelection() {
    selectedUris.value = emptySet()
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

  fun toggleSelectionFavorite(entries: List<BrowseEntry>) {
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

  fun requestDelete(entries: List<BrowseEntry>) {
    if (entries.isNotEmpty()) {
      activeDialog.value = CategoryDialogState.ConfirmDelete(entries)
    }
  }

  fun confirmDelete(entries: List<BrowseEntry>) {
    activeDialog.value = null
    if (entries.isEmpty()) return

    val trash = trashRepository
    if (trash == null) {
      confirmPermanentDeleteFallback(entries)
      return
    }

    viewModelScope.launch {
      isDeleting.value = true
      try {
        val outcome = trash.moveToTrash(entries)
        if (outcome.trashedEntries.isNotEmpty()) {
          favoritesRepository?.onEntriesDeleted(outcome.trashedEntries)
          recentFilesRepository?.onEntriesDeleted(outcome.trashedEntries)
          clearSelection()
          _messages.tryEmit("Moved ${outcome.trashedCount} item(s) to Trash")
          categoryRepository.refreshIfNeeded(force = true)
        }
        outcome.mediaStoreConsentIntent?.let { sender ->
          pendingMediaStoreDeleteEntries = outcome.mediaStorePendingEntries
          pendingMediaStoreActionIsTrash = true
          _mediaStoreDeleteRequests.tryEmit(sender)
        }
        if (outcome.unsupportedCandidates.isNotEmpty()) {
          activeDialog.value = CategoryDialogState.ConfirmPermanentDeleteFallback(outcome.unsupportedCandidates)
        } else if (outcome.failedMessages.isNotEmpty()) {
          _messages.tryEmit(outcome.failedMessages.first())
        }
      } finally {
        isDeleting.value = false
      }
    }
  }

  fun confirmPermanentDeleteFallback(entries: List<BrowseEntry>) {
    activeDialog.value = null
    if (entries.isEmpty()) return

    viewModelScope.launch {
      isDeleting.value = true
      try {
        val mediaStoreUris = entries.filter { it.uri.authority == MediaStore.AUTHORITY }.map { it.uri }
        val nonMediaEntries = entries.filter { it.uri.authority != MediaStore.AUTHORITY }

        var deletedCount = 0
        val deletedEntries = mutableListOf<BrowseEntry>()
        if (nonMediaEntries.isNotEmpty()) {
          when (val result = storageRepository.fileOperationEngine.delete(nonMediaEntries) {}) {
            is NovaResult.Success -> {
              deletedCount += result.data
              deletedEntries.addAll(nonMediaEntries)
            }
            is NovaResult.Error -> errorHandler.report(result.error)
            is NovaResult.Loading -> Unit
          }
        }

        if (mediaStoreUris.isNotEmpty()) {
          val mediaEntries = entries.filter { it.uri.authority == MediaStore.AUTHORITY }
          when (val directRes = storageRepository.fileOperationEngine.delete(mediaEntries) {}) {
            is NovaResult.Success -> {
              deletedCount += directRes.data
              deletedEntries.addAll(mediaEntries)
            }
            is NovaResult.Error -> {
              val sender = storageRepository.fileOperationEngine.createMediaStoreDeleteIntentSender(mediaStoreUris)
              if (sender != null) {
                pendingMediaStoreDeleteEntries = mediaEntries
                pendingMediaStoreActionIsTrash = false
                _mediaStoreDeleteRequests.tryEmit(sender)
              } else {
                errorHandler.report(directRes.error)
              }
            }
            is NovaResult.Loading -> Unit
          }
        }

        if (deletedEntries.isNotEmpty()) {
          favoritesRepository?.onEntriesDeleted(deletedEntries)
          recentFilesRepository?.onEntriesDeleted(deletedEntries)
        }

        if (deletedCount > 0) {
          clearSelection()
          _messages.tryEmit("Permanently deleted $deletedCount file(s)")
          categoryRepository.refreshIfNeeded(force = true)
        }
      } finally {
        isDeleting.value = false
      }
    }
  }

  fun onMediaStoreDeleteCompleted(confirmed: Boolean) {
    val pending = pendingMediaStoreDeleteEntries
    val wasTrash = pendingMediaStoreActionIsTrash
    pendingMediaStoreDeleteEntries = emptyList()
    pendingMediaStoreActionIsTrash = false
    if (confirmed) {
      clearSelection()
      viewModelScope.launch {
        if (wasTrash && pending.isNotEmpty()) {
          val count = trashRepository?.completeMediaStoreTrashConsent(pending, true) ?: pending.size
          _messages.tryEmit("Moved $count media item(s) to Trash")
        } else {
          _messages.tryEmit("Permanently deleted selected media")
        }
        if (pending.isNotEmpty()) {
          favoritesRepository?.onEntriesDeleted(pending)
          recentFilesRepository?.onEntriesDeleted(pending)
        }
        categoryRepository.refreshIfNeeded(force = true)
      }
    } else if (pending.isNotEmpty()) {
      _messages.tryEmit(if (wasTrash) "Move to Trash cancelled" else "Delete cancelled")
    }
  }

  fun inspectProperties(entry: BrowseEntry) {
    viewModelScope.launch {
      val info = storageRepository.fileOperationEngine.inspectProperties(entry)
      activeDialog.value = CategoryDialogState.Properties(info)
    }
  }

  fun inspectApk(item: CategoryItem) {
    viewModelScope.launch {
      val metadata = categoryRepository.loadApkMetadata(item)
      activeDialog.value = CategoryDialogState.ApkDetails(item, metadata)
    }
  }

  fun inspectArchive(item: CategoryItem) {
    activeDialog.value = CategoryDialogState.ArchiveDetails(
      item = item,
      info = CategoryCatalogHelper.recognizeArchive(item.entry),
    )
  }

  fun dismissDialog() {
    activeDialog.value = null
  }

  fun resolveParentBreadcrumbs(entry: BrowseEntry): List<BrowseLocation>? =
    categoryRepository.resolveExplorerBreadcrumbs(entry)

  suspend fun loadVideoThumbnail(uri: Uri): ImageBitmap? =
    categoryRepository.loadVideoThumbnail(uri)

  suspend fun loadAudioArtwork(item: CategoryItem): ImageBitmap? =
    categoryRepository.loadAudioArtwork(item)

  suspend fun loadApkMetadata(item: CategoryItem): ApkMetadata =
    categoryRepository.loadApkMetadata(item)

  private data class FilterControls(
    val query: String,
    val dateFilter: DateRangeFilter,
    val docFilter: DocumentExtensionFilter,
    val threshold: SizeThresholdPreset,
    val sort: CategorySortOption,
  )

  private data class PresentationControls(
    val viewMode: FileViewMode,
    val groupByDate: Boolean,
    val audioTab: AudioTab,
    val selectedAudioGroupKey: String?,
    val showFileExtensions: Boolean,
    val favoriteKeys: Set<String>,
  )

  private data class InteractionState(
    val selectedUris: Set<Uri>,
    val isDeleting: Boolean,
    val activeDialog: CategoryDialogState?,
    val rawQuery: String,
  )
}
