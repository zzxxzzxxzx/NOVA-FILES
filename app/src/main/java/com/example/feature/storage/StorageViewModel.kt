package com.example.feature.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.result.NovaResult
import com.example.core.storage.StorageCapabilitySnapshot
import com.example.core.storage.StorageFoundationRepository
import com.example.core.storage.StorageVolumeSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StorageUiState(
  val volumes: List<StorageVolumeSummary> = emptyList(),
  val capabilities: StorageCapabilitySnapshot? = null,
  val isLoading: Boolean = true,
  val errorMessage: String? = null,
)

class StorageViewModel(
  private val storageRepository: StorageFoundationRepository,
) : ViewModel() {

  val uiState: StateFlow<StorageUiState> =
    combine(
      storageRepository.volumes,
      storageRepository.capabilitySnapshot,
    ) { volumeResult, snapshot ->
      when (volumeResult) {
        is NovaResult.Loading ->
          StorageUiState(capabilities = snapshot, isLoading = true)
        is NovaResult.Success ->
          StorageUiState(
            volumes = volumeResult.data,
            capabilities = snapshot,
            isLoading = false,
          )
        is NovaResult.Error ->
          StorageUiState(
            capabilities = snapshot,
            isLoading = false,
            errorMessage = volumeResult.error.message,
          )
      }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = StorageUiState(),
    )

  init {
    refresh()
  }

  fun refresh() {
    viewModelScope.launch {
      storageRepository.refresh()
    }
  }
}
