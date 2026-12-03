package com.example.feature.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.categories.CategoryCatalogHelper
import com.example.core.categories.CategoryMediaRepository
import com.example.core.result.NovaResult
import com.example.core.storage.MediaCategory
import com.example.core.storage.MediaStoreAccessContract
import com.example.core.storage.StorageFoundationRepository
import com.example.core.storage.StorageVolumeKind
import com.example.core.storage.StorageVolumeSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CategoryDescriptor(
  val category: MediaCategory,
  val collectionSpec: MediaStoreAccessContract.CollectionSpec,
  val itemCount: Int? = null,
  val totalBytes: Long = 0L,
)

data class CategoriesUiState(
  val descriptors: List<CategoryDescriptor> = emptyList(),
  val isScanning: Boolean = true,
  val mediaStoreCount: Int = 0,
  val safAndWorkspaceCount: Int = 0,
  val primaryVolume: StorageVolumeSummary? = null,
)

class CategoriesViewModel(
  private val categoryRepository: CategoryMediaRepository,
  private val storageRepository: StorageFoundationRepository,
) : ViewModel() {

  val uiState: StateFlow<CategoriesUiState> =
    combine(
      categoryRepository.snapshot,
      categoryRepository.isScanning,
      storageRepository.volumes,
    ) { snapshot, scanning, volumesResult ->
      val hasData = snapshot.lastUpdatedMillis > 0L
      val bytesByCategory = if (hasData) {
        MediaCategory.entries.associateWith { category ->
          snapshot.items
            .asSequence()
            .filter { CategoryCatalogHelper.matchesCategory(it, category) }
            .sumOf { it.entry.sizeBytes.coerceAtLeast(0L) }
        }
      } else {
        emptyMap()
      }
      val descriptors = MediaCategory.entries.map { category ->
        CategoryDescriptor(
          category = category,
          collectionSpec = MediaStoreAccessContract.collectionFor(category),
          itemCount = if (hasData) snapshot.countsByCategory[category] ?: 0 else null,
          totalBytes = bytesByCategory[category] ?: 0L,
        )
      }
      val volumes = (volumesResult as? NovaResult.Success)?.data.orEmpty()
      val primary = volumes.firstOrNull { it.kind == StorageVolumeKind.INTERNAL_SHARED }
        ?: volumes.firstOrNull()
      CategoriesUiState(
        descriptors = descriptors,
        isScanning = scanning,
        mediaStoreCount = snapshot.mediaStoreCount,
        safAndWorkspaceCount = snapshot.safAndWorkspaceCount,
        primaryVolume = primary,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = CategoriesUiState(
        descriptors = MediaCategory.entries.map { category ->
          CategoryDescriptor(
            category = category,
            collectionSpec = MediaStoreAccessContract.collectionFor(category),
            itemCount = null,
            totalBytes = 0L,
          )
        },
        isScanning = true,
      ),
    )

  init {
    viewModelScope.launch {
      categoryRepository.ensureLoaded(force = false)
      storageRepository.refresh()
    }
  }

  fun refresh() {
    viewModelScope.launch {
      categoryRepository.refreshIfNeeded(force = true)
      storageRepository.refresh()
    }
  }
}
