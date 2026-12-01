package com.example.feature.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.error.ErrorHandler
import com.example.core.error.NovaError
import com.example.core.favorites.FavoritesRepository
import com.example.core.favorites.RecentFilesRepository
import com.example.core.result.NovaResult
import com.example.core.storage.BrowseEntry
import com.example.core.storage.FilePropertiesInfo
import com.example.core.storage.StorageFoundationRepository
import com.example.core.viewer.ViewerManager
import com.example.core.viewer.ViewerSession
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ViewerDialog {
  data class Rename(val entry: BrowseEntry, val errorMessage: String? = null) : ViewerDialog
  data class ConfirmDelete(val entry: BrowseEntry) : ViewerDialog
  data class Properties(val info: FilePropertiesInfo) : ViewerDialog
}

class ViewerHostViewModel(
  private val viewerManager: ViewerManager,
  private val storageRepository: StorageFoundationRepository,
  private val errorHandler: ErrorHandler,
  private val favoritesRepository: FavoritesRepository? = null,
  private val recentFilesRepository: RecentFilesRepository? = null,
) : ViewModel() {

  val session: StateFlow<ViewerSession?> = viewerManager.currentSession

  val favoriteKeys: StateFlow<Set<String>> =
    favoritesRepository?.favoriteKeys ?: MutableStateFlow(emptySet())

  private val _activeDialog = MutableStateFlow<ViewerDialog?>(null)
  val activeDialog: StateFlow<ViewerDialog?> = _activeDialog.asStateFlow()

  private val _isEntryReadable = MutableStateFlow(true)
  val isEntryReadable: StateFlow<Boolean> = _isEntryReadable.asStateFlow()

  private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val events: SharedFlow<String> = _events.asSharedFlow()

  private val _navigateBack = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
  val navigateBack: SharedFlow<Unit> = _navigateBack.asSharedFlow()

  fun verifyAccess(entry: BrowseEntry) {
    viewModelScope.launch {
      val readable = viewerManager.isUriReadable(entry)
      _isEntryReadable.value = readable
      if (readable && !entry.isDirectory) {
        recentFilesRepository?.recordOpened(entry)
      }
    }
  }

  fun onImagePageChanged(entry: BrowseEntry) {
    viewerManager.updateCurrentEntry(entry)
    if (!entry.isDirectory) {
      viewModelScope.launch {
        recentFilesRepository?.recordOpened(entry)
      }
    }
  }

  fun onAudioTrackChanged(entry: BrowseEntry) {
    viewerManager.updateCurrentEntry(entry)
    if (!entry.isDirectory) {
      viewModelScope.launch {
        recentFilesRepository?.recordOpened(entry)
      }
    }
  }

  fun toggleFavorite(entry: BrowseEntry) {
    val repo = favoritesRepository ?: return
    viewModelScope.launch {
      val added = repo.toggleFavorite(entry)
      val msg = if (added) {
        "Added \"${entry.name}\" to Favorites"
      } else {
        "Removed \"${entry.name}\" from Favorites"
      }
      _events.tryEmit(msg)
    }
  }

  fun showRenameDialog(entry: BrowseEntry) {
    _activeDialog.value = ViewerDialog.Rename(entry)
  }

  fun showDeleteDialog(entry: BrowseEntry) {
    _activeDialog.value = ViewerDialog.ConfirmDelete(entry)
  }

  fun showProperties(entry: BrowseEntry) {
    viewModelScope.launch {
      val info = storageRepository.fileOperationEngine.inspectProperties(entry)
      _activeDialog.value = ViewerDialog.Properties(info)
    }
  }

  fun dismissDialog() {
    _activeDialog.value = null
  }

  fun confirmRename(entry: BrowseEntry, newName: String) {
    val currentSession = session.value
    viewModelScope.launch {
      when (val result = storageRepository.fileOperationEngine.rename(entry, newName)) {
        is NovaResult.Success -> {
          _activeDialog.value = null
          viewerManager.notifyRenamed(entry.uri, result.data, currentSession?.sourceLocation)
          favoritesRepository?.onEntryRenamed(entry, result.data)
          recentFilesRepository?.onEntryRenamed(entry, result.data)
          _events.tryEmit("Renamed to \"${result.data}\"")
        }
        is NovaResult.Error -> {
          _activeDialog.value = ViewerDialog.Rename(entry, errorMessage = result.error.message)
        }
        is NovaResult.Loading -> Unit
      }
    }
  }

  fun confirmDelete(entry: BrowseEntry) {
    val currentSession = session.value
    _activeDialog.value = null
    viewModelScope.launch {
      when (val result = storageRepository.fileOperationEngine.delete(listOf(entry)) {}) {
        is NovaResult.Success -> {
          viewerManager.notifyDeleted(entry.uri, currentSession?.sourceLocation)
          favoritesRepository?.onEntriesDeleted(listOf(entry))
          recentFilesRepository?.onEntriesDeleted(listOf(entry))
          _events.tryEmit("Deleted \"${entry.name}\"")
          _navigateBack.tryEmit(Unit)
        }
        is NovaResult.Error -> {
          errorHandler.report(result.error)
        }
        is NovaResult.Loading -> Unit
      }
    }
  }

  fun reportReadError(message: String) {
    errorHandler.tryReport(NovaError.StorageAccessDenied(message))
  }
}
