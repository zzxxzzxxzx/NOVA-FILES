package com.example.feature.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.error.ErrorHandler
import com.example.core.error.NovaError
import com.example.core.favorites.FavoritesRepository
import com.example.core.favorites.RecentFilesRepository
import com.example.core.result.NovaResult
import android.content.IntentSender
import com.example.core.analyzer.StorageAnalyzerRepository
import com.example.core.categories.CategoryMediaRepository
import com.example.core.storage.BrowseEntry
import com.example.core.storage.FilePropertiesInfo
import com.example.core.storage.StorageFoundationRepository
import com.example.core.trash.TrashRepository
import com.example.core.trash.UnsupportedTrashCandidate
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
  data class ConfirmPermanentDeleteFallback(val candidates: List<UnsupportedTrashCandidate>) : ViewerDialog
  data class Properties(val info: FilePropertiesInfo) : ViewerDialog
}

class ViewerHostViewModel(
  private val viewerManager: ViewerManager,
  private val storageRepository: StorageFoundationRepository,
  private val errorHandler: ErrorHandler,
  private val favoritesRepository: FavoritesRepository? = null,
  private val recentFilesRepository: RecentFilesRepository? = null,
  private val trashRepository: TrashRepository? = null,
  private val categoryMediaRepository: CategoryMediaRepository? = null,
  private val storageAnalyzerRepository: StorageAnalyzerRepository? = null,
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

  private val _mediaStoreTrashRequests = MutableSharedFlow<IntentSender>(extraBufferCapacity = 4)
  val mediaStoreTrashRequests: SharedFlow<IntentSender> = _mediaStoreTrashRequests.asSharedFlow()

  private var pendingMediaStoreTrashEntry: BrowseEntry? = null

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
          categoryMediaRepository?.markDirtyAndScheduleRefresh()
          storageAnalyzerRepository?.invalidateAnalysis()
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
    val trash = trashRepository
    if (trash == null) {
      confirmPermanentDeleteFallback(entry)
      return
    }

    viewModelScope.launch {
      val outcome = trash.moveToTrash(listOf(entry))
      if (outcome.trashedEntries.isNotEmpty()) {
        viewerManager.notifyDeleted(entry.uri, currentSession?.sourceLocation)
        favoritesRepository?.onEntriesDeleted(outcome.trashedEntries)
        recentFilesRepository?.onEntriesDeleted(outcome.trashedEntries)
        categoryMediaRepository?.markDirtyAndScheduleRefresh()
        storageAnalyzerRepository?.invalidateAnalysis()
        _events.tryEmit("Moved \"${entry.name}\" to Trash")
        _navigateBack.tryEmit(Unit)
        return@launch
      }
      outcome.mediaStoreConsentIntent?.let { sender ->
        pendingMediaStoreTrashEntry = outcome.mediaStorePendingEntries.firstOrNull() ?: entry
        _mediaStoreTrashRequests.tryEmit(sender)
        return@launch
      }
      if (outcome.unsupportedCandidates.isNotEmpty()) {
        _activeDialog.value = ViewerDialog.ConfirmPermanentDeleteFallback(outcome.unsupportedCandidates)
      } else if (outcome.failedMessages.isNotEmpty()) {
        errorHandler.report(NovaError.OperationFailed("Move to Trash Failed", outcome.failedMessages.first()))
      }
    }
  }

  fun onMediaStoreTrashCompleted(confirmed: Boolean) {
    val pending = pendingMediaStoreTrashEntry
    pendingMediaStoreTrashEntry = null
    if (confirmed && pending != null) {
      val currentSession = session.value
      viewModelScope.launch {
        trashRepository?.completeMediaStoreTrashConsent(listOf(pending), true)
        viewerManager.notifyDeleted(pending.uri, currentSession?.sourceLocation)
        favoritesRepository?.onEntriesDeleted(listOf(pending))
        recentFilesRepository?.onEntriesDeleted(listOf(pending))
        categoryMediaRepository?.markDirtyAndScheduleRefresh()
        storageAnalyzerRepository?.invalidateAnalysis()
        _events.tryEmit("Moved \"${pending.name}\" to Trash")
        _navigateBack.tryEmit(Unit)
      }
    } else if (!confirmed && pending != null) {
      _events.tryEmit("Move to Trash cancelled")
    }
  }

  fun confirmPermanentDeleteFallback(entry: BrowseEntry) {
    val currentSession = session.value
    _activeDialog.value = null
    viewModelScope.launch {
      when (val result = storageRepository.fileOperationEngine.delete(listOf(entry)) {}) {
        is NovaResult.Success -> {
          viewerManager.notifyDeleted(entry.uri, currentSession?.sourceLocation)
          favoritesRepository?.onEntriesDeleted(listOf(entry))
          recentFilesRepository?.onEntriesDeleted(listOf(entry))
          categoryMediaRepository?.markDirtyAndScheduleRefresh()
          storageAnalyzerRepository?.invalidateAnalysis()
          _events.tryEmit("Permanently deleted \"${entry.name}\"")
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
