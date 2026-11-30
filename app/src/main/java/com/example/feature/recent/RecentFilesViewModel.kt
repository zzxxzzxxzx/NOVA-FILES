package com.example.feature.recent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.categories.CategoryCatalogHelper
import com.example.core.categories.CategoryItem
import com.example.core.categories.CategoryMediaRepository
import com.example.core.categories.CategorySortOption
import com.example.core.categories.DateRangeFilter
import com.example.core.storage.BrowseEntry
import com.example.core.storage.FilePropertiesInfo
import com.example.core.storage.MediaCategory
import com.example.core.storage.StorageFoundationRepository
import com.example.core.theme.ThemePreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RecentFilesUiState(
  val items: List<CategoryItem> = emptyList(),
  val isScanning: Boolean = true,
  val showFileExtensions: Boolean = true,
  val propertiesDialog: FilePropertiesInfo? = null,
)

class RecentFilesViewModel(
  private val categoryRepository: CategoryMediaRepository,
  private val storageRepository: StorageFoundationRepository,
  private val themePreferencesRepository: ThemePreferencesRepository,
) : ViewModel() {

  private val propertiesDialog = MutableStateFlow<FilePropertiesInfo?>(null)

  val uiState: StateFlow<RecentFilesUiState> =
    combine(
      categoryRepository.snapshot,
      categoryRepository.isScanning,
      themePreferencesRepository.themeSettings,
      propertiesDialog,
    ) { snapshot, scanning, settings, props ->
      val recent = CategoryCatalogHelper.filterAndSort(
        items = snapshot.items.filter { CategoryCatalogHelper.matchesCategory(it, MediaCategory.RECENTLY_ADDED) },
        query = "",
        dateFilter = DateRangeFilter.ALL,
        sortOption = CategorySortOption.DATE_DESC,
      ).take(CategoryCatalogHelper.RECENT_FILES_LIMIT)
      RecentFilesUiState(
        items = recent,
        isScanning = scanning,
        showFileExtensions = settings.showFileExtensions,
        propertiesDialog = props,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = RecentFilesUiState(),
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

  fun inspectProperties(entry: BrowseEntry) {
    viewModelScope.launch {
      propertiesDialog.value = storageRepository.fileOperationEngine.inspectProperties(entry)
    }
  }

  fun dismissProperties() {
    propertiesDialog.value = null
  }
}
