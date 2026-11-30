package com.example.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.result.NovaResult
import com.example.core.storage.BrowseEntry
import com.example.core.storage.StorageCapabilitySnapshot
import com.example.core.storage.StorageFoundationRepository
import com.example.core.storage.StorageVolumeSummary
import com.example.core.theme.ThemePreferencesRepository
import com.example.core.theme.ThemeSettings
import com.example.core.viewer.ViewerManager
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
  val greeting: String = "Welcome",
  val primaryVolume: StorageVolumeSummary? = null,
  val totalVolumes: Int = 0,
  val capabilitySnapshot: StorageCapabilitySnapshot? = null,
  val themeSettings: ThemeSettings = ThemeSettings(),
  val recentFiles: List<BrowseEntry> = emptyList(),
  val favoriteCount: Int = 0,
  val isLoadingStorage: Boolean = true,
  val errorMessage: String? = null,
)

class HomeViewModel(
  private val storageRepository: StorageFoundationRepository,
  private val themePreferencesRepository: ThemePreferencesRepository,
  private val viewerManager: ViewerManager? = null,
) : ViewModel() {

  private val recentEntries = MutableStateFlow<List<BrowseEntry>>(emptyList())

  val uiState: StateFlow<HomeUiState> =
    combine(
      storageRepository.volumes,
      storageRepository.capabilitySnapshot,
      storageRepository.persistedTrees,
      themePreferencesRepository.themeSettings,
      recentEntries,
    ) { volumeResult, capabilities, trees, theme, recent ->
      val greeting = computeGreeting()
      when (volumeResult) {
        is NovaResult.Loading ->
          HomeUiState(
            greeting = greeting,
            capabilitySnapshot = capabilities,
            themeSettings = theme,
            recentFiles = recent,
            favoriteCount = trees.size,
            isLoadingStorage = true,
          )
        is NovaResult.Success ->
          HomeUiState(
            greeting = greeting,
            primaryVolume = volumeResult.data.firstOrNull(),
            totalVolumes = volumeResult.data.size,
            capabilitySnapshot = capabilities,
            themeSettings = theme,
            recentFiles = recent,
            favoriteCount = trees.size,
            isLoadingStorage = false,
          )
        is NovaResult.Error ->
          HomeUiState(
            greeting = greeting,
            capabilitySnapshot = capabilities,
            themeSettings = theme,
            recentFiles = recent,
            favoriteCount = trees.size,
            isLoadingStorage = false,
            errorMessage = volumeResult.error.message,
          )
      }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = HomeUiState(greeting = computeGreeting()),
    )

  init {
    refreshStorage()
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
      val collected = mutableListOf<BrowseEntry>()
      val workspaceLoc = storageRepository.getLocalWorkspaceLocation()
      val workspaceRes = storageRepository.listLocation(workspaceLoc, showHidden = false)
      if (workspaceRes is NovaResult.Success) {
        collected.addAll(workspaceRes.data.filter { !it.isDirectory })
      }
      val firstTree = storageRepository.persistedTrees.value.firstOrNull()
      if (firstTree != null) {
        val safRes = storageRepository.listSafChildren(firstTree.uri)
        if (safRes is NovaResult.Success) {
          collected.addAll(safRes.data.filter { !it.isDirectory })
        }
      }
      recentEntries.value =
        collected
          .sortedByDescending { it.lastModifiedMillis }
          .take(4)
    }
  }

  private fun computeGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
      hour < 12 -> "Good Morning!"
      hour < 17 -> "Good Afternoon!"
      else -> "Good Evening!"
    }
  }
}
