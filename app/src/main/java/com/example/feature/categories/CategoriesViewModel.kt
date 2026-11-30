package com.example.feature.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.categories.CategoryMediaRepository
import com.example.core.storage.MediaCategory
import com.example.core.storage.MediaStoreAccessContract
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CategoryDescriptor(
  val category: MediaCategory,
  val collectionSpec: MediaStoreAccessContract.CollectionSpec,
  val itemCount: Int? = null,
)

data class CategoriesUiState(
  val descriptors: List<CategoryDescriptor> = emptyList(),
  val isScanning: Boolean = true,
  val mediaStoreCount: Int = 0,
  val safAndWorkspaceCount: Int = 0,
)

class CategoriesViewModel(
  private val categoryRepository: CategoryMediaRepository,
) : ViewModel() {

  val uiState: StateFlow<CategoriesUiState> =
    combine(
      categoryRepository.snapshot,
      categoryRepository.isScanning,
    ) { snapshot, scanning ->
      val hasData = snapshot.lastUpdatedMillis > 0L
      val descriptors = MediaCategory.entries.map { category ->
        CategoryDescriptor(
          category = category,
          collectionSpec = MediaStoreAccessContract.collectionFor(category),
          itemCount = if (hasData) snapshot.countsByCategory[category] ?: 0 else null,
        )
      }
      CategoriesUiState(
        descriptors = descriptors,
        isScanning = scanning,
        mediaStoreCount = snapshot.mediaStoreCount,
        safAndWorkspaceCount = snapshot.safAndWorkspaceCount,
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
          )
        },
        isScanning = true,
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
}
