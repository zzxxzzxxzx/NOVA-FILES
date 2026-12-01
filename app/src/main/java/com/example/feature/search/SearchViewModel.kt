package com.example.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.categories.CategoryCatalogHelper
import com.example.core.categories.CategoryMediaRepository
import com.example.core.categories.CategorySortOption
import com.example.core.categories.DateRangeFilter
import com.example.core.categories.SizeThresholdPreset
import com.example.core.favorites.FavoritesRepository
import com.example.core.result.NovaResult
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseEntryKind
import com.example.core.storage.BrowseLocation
import com.example.core.storage.FilePropertiesInfo
import com.example.core.storage.StorageFoundationRepository
import com.example.core.theme.ThemePreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SearchFilter(val label: String) {
  ALL("All"),
  IMAGES("Images"),
  VIDEOS("Videos"),
  AUDIO("Audio"),
  DOCUMENTS("Documents"),
  APKS("APKs"),
  ARCHIVES("Archives"),
  OTHERS("Other"),
}

data class SearchUiState(
  val query: String = "",
  val filter: SearchFilter = SearchFilter.ALL,
  val dateFilter: DateRangeFilter = DateRangeFilter.ALL,
  val minSize: SizeThresholdPreset? = null,
  val results: List<BrowseEntry> = emptyList(),
  val favoriteKeys: Set<String> = emptySet(),
  val showFileExtensions: Boolean = true,
  val isSearching: Boolean = false,
  val propertiesDialog: FilePropertiesInfo? = null,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
  private val storageRepository: StorageFoundationRepository,
  private val categoryRepository: CategoryMediaRepository,
  private val themePreferencesRepository: ThemePreferencesRepository,
  private val favoritesRepository: FavoritesRepository? = null,
) : ViewModel() {

  private val query = MutableStateFlow("")
  private val filter = MutableStateFlow(SearchFilter.ALL)
  private val dateFilter = MutableStateFlow(DateRangeFilter.ALL)
  private val minSize = MutableStateFlow<SizeThresholdPreset?>(null)
  private val propertiesDialog = MutableStateFlow<FilePropertiesInfo?>(null)

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val favoriteKeysFlow = favoritesRepository?.favoriteKeys ?: flowOf(emptySet())

  init {
    viewModelScope.launch {
      categoryRepository.ensureLoaded(force = false)
    }
  }

  private val folderMatchesFlow =
    combine(
      query.debounce(250),
      themePreferencesRepository.themeSettings,
    ) { q, settings -> q to settings.showHiddenFiles }
      .flatMapLatest { (q, showHidden) ->
        flow {
          if (q.isBlank()) {
            emit(false to emptyList())
          } else {
            emit(true to emptyList())
            when (
              val result = storageRepository.fileOperationEngine.searchInLocation(
                location = BrowseLocation.Root,
                query = q,
                showHidden = showHidden,
              )
            ) {
              is NovaResult.Success -> emit(false to result.data.filter { it.isDirectory })
              is NovaResult.Error -> emit(false to emptyList())
              is NovaResult.Loading -> Unit
            }
          }
        }
      }

  private val filterControlsFlow =
    combine(query, filter, dateFilter, minSize) { q, f, df, ms ->
      SearchControls(q, f, df, ms)
    }

  val uiState: StateFlow<SearchUiState> =
    combine(
      filterControlsFlow,
      categoryRepository.snapshot,
      folderMatchesFlow,
      combine(themePreferencesRepository.themeSettings, favoriteKeysFlow) { settings, favKeys ->
        settings to favKeys
      },
      propertiesDialog,
    ) { controls, snapshot, (searchingFolders, folderMatches), (settings, favKeys), props ->
      val hasQueryOrFilter = controls.query.isNotBlank() ||
        controls.filter != SearchFilter.ALL ||
        controls.dateFilter != DateRangeFilter.ALL ||
        controls.minSize != null

      val fileResults = if (!hasQueryOrFilter) {
        emptyList()
      } else {
        CategoryCatalogHelper.filterAndSort(
          items = snapshot.items,
          query = controls.query,
          dateFilter = controls.dateFilter,
          minSizeBytes = controls.minSize?.minBytes,
          sortOption = CategorySortOption.DATE_DESC,
        ).map { it.entry }
      }

      val combinedEntries = if (!hasQueryOrFilter) {
        emptyList()
      } else {
        val includeFolders = controls.filter == SearchFilter.ALL &&
          controls.dateFilter == DateRangeFilter.ALL &&
          controls.minSize == null &&
          controls.query.isNotBlank()
        if (includeFolders) {
          folderMatches + fileResults
        } else {
          fileResults
        }
      }

      val filtered = combinedEntries.filter { entry ->
        when (controls.filter) {
          SearchFilter.ALL -> true
          SearchFilter.IMAGES -> entry.kind == BrowseEntryKind.IMAGE
          SearchFilter.VIDEOS -> entry.kind == BrowseEntryKind.VIDEO
          SearchFilter.AUDIO -> entry.kind == BrowseEntryKind.AUDIO
          SearchFilter.DOCUMENTS -> entry.kind == BrowseEntryKind.DOCUMENT
          SearchFilter.APKS -> entry.kind == BrowseEntryKind.APK
          SearchFilter.ARCHIVES -> entry.kind == BrowseEntryKind.ARCHIVE
          SearchFilter.OTHERS -> entry.kind == BrowseEntryKind.OTHER
        }
      }

      SearchUiState(
        query = controls.query,
        filter = controls.filter,
        dateFilter = controls.dateFilter,
        minSize = controls.minSize,
        results = filtered.take(300),
        favoriteKeys = favKeys,
        showFileExtensions = settings.showFileExtensions,
        isSearching = searchingFolders,
        propertiesDialog = props,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = SearchUiState(),
    )

  fun onQueryChange(newQuery: String) {
    query.value = newQuery
  }

  fun onFilterChange(newFilter: SearchFilter) {
    filter.value = newFilter
  }

  fun onDateFilterChange(newDateFilter: DateRangeFilter) {
    dateFilter.value = newDateFilter
  }

  fun onToggleMinSize(preset: SizeThresholdPreset) {
    minSize.value = if (minSize.value == preset) null else preset
  }

  fun openProperties(entry: BrowseEntry) {
    viewModelScope.launch {
      propertiesDialog.value = storageRepository.fileOperationEngine.inspectProperties(entry)
    }
  }

  fun dismissProperties() {
    propertiesDialog.value = null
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

  fun resolveFolderBreadcrumbs(entry: BrowseEntry, openDirectory: Boolean): List<BrowseLocation>? =
    favoritesRepository?.resolveExplorerBreadcrumbs(entry, openDirectoryTarget = openDirectory)
      ?: if (!openDirectory) categoryRepository.resolveExplorerBreadcrumbs(entry) else null

  private data class SearchControls(
    val query: String,
    val filter: SearchFilter,
    val dateFilter: DateRangeFilter,
    val minSize: SizeThresholdPreset?,
  )
}
