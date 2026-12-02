package com.example.feature.trash

import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.analyzer.StorageAnalyzerRepository
import com.example.core.categories.CategoryMediaRepository
import com.example.core.favorites.FavoritesRepository
import com.example.core.favorites.RecentFilesRepository
import com.example.core.storage.FileViewMode
import com.example.core.trash.MissingRestoreParent
import com.example.core.trash.RestoreConflict
import com.example.core.trash.RestoreConflictResolution
import com.example.core.trash.RestoreOutcome
import com.example.core.trash.TrashItem
import com.example.core.trash.TrashRepository
import com.example.core.trash.TrashSortOrder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface TrashDialog {
  data class ConfirmPermanentDelete(val items: List<TrashItem>) : TrashDialog
  data class ConfirmEmptyTrash(val count: Int, val totalBytes: Long) : TrashDialog
  data class RestoreConflictPrompt(
    val conflict: RestoreConflict,
    val pendingItems: List<TrashItem>,
    val recreateMissingParents: Boolean,
  ) : TrashDialog

  data class MissingParentPrompt(
    val missing: MissingRestoreParent,
    val pendingItems: List<TrashItem>,
  ) : TrashDialog

  data class ItemDetails(val item: TrashItem) : TrashDialog
}

data class TrashUiState(
  val items: List<TrashItem> = emptyList(),
  val totalTrashCount: Int = 0,
  val totalTrashBytes: Long = 0L,
  val searchQuery: String = "",
  val sortOrder: TrashSortOrder = TrashSortOrder.DELETED_DESC,
  val viewMode: FileViewMode = FileViewMode.LIST,
  val selectedIds: Set<String> = emptySet(),
  val isLoading: Boolean = true,
  val isBusy: Boolean = false,
  val errorMessage: String? = null,
  val activeDialog: TrashDialog? = null,
) {
  val isSelectionMode: Boolean get() = selectedIds.isNotEmpty()
  val selectedItems: List<TrashItem> get() = items.filter { it.id in selectedIds }
  val allSelected: Boolean get() = items.isNotEmpty() && items.all { it.id in selectedIds }
}

class TrashViewModel(
  private val trashRepository: TrashRepository,
  private val categoryRepository: CategoryMediaRepository? = null,
  private val analyzerRepository: StorageAnalyzerRepository? = null,
  private val favoritesRepository: FavoritesRepository? = null,
  private val recentFilesRepository: RecentFilesRepository? = null,
) : ViewModel() {

  private val searchQuery = MutableStateFlow("")
  private val sortOrder = MutableStateFlow(TrashSortOrder.DELETED_DESC)
  private val viewMode = MutableStateFlow(FileViewMode.LIST)
  private val selectedIds = MutableStateFlow<Set<String>>(emptySet())
  private val isBusy = MutableStateFlow(false)
  private val activeDialog = MutableStateFlow<TrashDialog?>(null)

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val _mediaStoreRestoreRequests = MutableSharedFlow<IntentSender>(extraBufferCapacity = 4)
  val mediaStoreRestoreRequests: SharedFlow<IntentSender> = _mediaStoreRestoreRequests.asSharedFlow()

  private val _mediaStoreDeleteRequests = MutableSharedFlow<IntentSender>(extraBufferCapacity = 4)
  val mediaStoreDeleteRequests: SharedFlow<IntentSender> = _mediaStoreDeleteRequests.asSharedFlow()

  private var pendingMediaStoreRestoreItems: List<TrashItem> = emptyList()
  private var pendingMediaStoreDeleteItems: List<TrashItem> = emptyList()

  val uiState: StateFlow<TrashUiState> =
    combine(
      combine(
        trashRepository.trashItems,
        trashRepository.isLoading,
        trashRepository.errorMessage,
      ) { items, loading, error -> Triple(items, loading, error) },
      combine(searchQuery, sortOrder, viewMode) { q, sort, mode -> Triple(q, sort, mode) },
      combine(selectedIds, isBusy, activeDialog) { sel, busy, dlg -> Triple(sel, busy, dlg) },
    ) { (allItems, loading, error), (q, sort, mode), (sel, busy, dlg) ->
      val filtered = filterAndSort(allItems, q, sort)
      val validSelected = sel.intersect(filtered.map { it.id }.toSet())
      TrashUiState(
        items = filtered,
        totalTrashCount = allItems.size,
        totalTrashBytes = allItems.sumOf { it.totalSizeBytes.coerceAtLeast(0L) },
        searchQuery = q,
        sortOrder = sort,
        viewMode = mode,
        selectedIds = validSelected,
        isLoading = loading,
        isBusy = busy,
        errorMessage = error,
        activeDialog = dlg,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = TrashUiState(),
    )

  init {
    refresh()
  }

  fun refresh() {
    viewModelScope.launch {
      trashRepository.refresh()
    }
  }

  fun onSearchQueryChange(query: String) {
    searchQuery.value = query
  }

  fun setSortOrder(order: TrashSortOrder) {
    sortOrder.value = order
  }

  fun setViewMode(mode: FileViewMode) {
    viewMode.value = mode
  }

  fun toggleSelection(item: TrashItem) {
    val cur = selectedIds.value
    selectedIds.value = if (item.id in cur) cur - item.id else cur + item.id
  }

  fun enterSelectionWith(item: TrashItem) {
    selectedIds.value = selectedIds.value + item.id
  }

  fun selectAll() {
    selectedIds.value = uiState.value.items.map { it.id }.toSet()
  }

  fun clearSelection() {
    selectedIds.value = emptySet()
  }

  fun showItemDetails(item: TrashItem) {
    activeDialog.value = TrashDialog.ItemDetails(item)
  }

  fun dismissDialog() {
    activeDialog.value = null
  }

  fun restoreItems(items: List<TrashItem>) {
    if (items.isEmpty()) return
    executeRestore(items = items, conflictResolution = null, recreateMissingParents = false)
  }

  fun resolveRestoreConflict(resolution: RestoreConflictResolution) {
    val prompt = activeDialog.value as? TrashDialog.RestoreConflictPrompt ?: return
    activeDialog.value = null
    if (resolution == RestoreConflictResolution.CANCEL) {
      val remaining = prompt.pendingItems.filterNot { it.id == prompt.conflict.item.id }
      if (remaining.isNotEmpty()) {
        executeRestore(remaining, conflictResolution = null, recreateMissingParents = prompt.recreateMissingParents)
      }
      return
    }
    executeRestore(
      items = listOf(prompt.conflict.item) + prompt.pendingItems.filterNot { it.id == prompt.conflict.item.id },
      conflictResolution = resolution,
      recreateMissingParents = prompt.recreateMissingParents,
    )
  }

  fun resolveMissingParent(createOrUseFallback: Boolean) {
    val prompt = activeDialog.value as? TrashDialog.MissingParentPrompt ?: return
    activeDialog.value = null
    if (!createOrUseFallback) {
      val remaining = prompt.pendingItems.filterNot { it.id == prompt.missing.item.id }
      if (remaining.isNotEmpty()) {
        executeRestore(remaining, conflictResolution = null, recreateMissingParents = false)
      }
      return
    }
    executeRestore(
      items = listOf(prompt.missing.item) + prompt.pendingItems.filterNot { it.id == prompt.missing.item.id },
      conflictResolution = null,
      recreateMissingParents = true,
    )
  }

  private fun executeRestore(
    items: List<TrashItem>,
    conflictResolution: RestoreConflictResolution?,
    recreateMissingParents: Boolean,
  ) {
    if (items.isEmpty()) return
    viewModelScope.launch {
      isBusy.value = true
      try {
        // If resolving conflict for the first item only, keep remaining separate if null resolution needed
        val outcome: RestoreOutcome = if (conflictResolution != null && items.size > 1) {
          val firstOutcome = trashRepository.restoreItems(
            items = listOf(items.first()),
            conflictResolution = conflictResolution,
            recreateMissingParents = recreateMissingParents,
          )
          if (firstOutcome.conflicts.isEmpty() && firstOutcome.missingParents.isEmpty()) {
            val restOutcome = trashRepository.restoreItems(
              items = items.drop(1),
              conflictResolution = null,
              recreateMissingParents = recreateMissingParents,
            )
            RestoreOutcome(
              restoredItems = firstOutcome.restoredItems + restOutcome.restoredItems,
              restoredEntries = firstOutcome.restoredEntries + restOutcome.restoredEntries,
              conflicts = restOutcome.conflicts,
              missingParents = restOutcome.missingParents,
              mediaStoreConsentIntent = restOutcome.mediaStoreConsentIntent ?: firstOutcome.mediaStoreConsentIntent,
              mediaStorePendingItems = firstOutcome.mediaStorePendingItems + restOutcome.mediaStorePendingItems,
              failedReasons = firstOutcome.failedReasons + restOutcome.failedReasons,
            )
          } else {
            firstOutcome
          }
        } else {
          trashRepository.restoreItems(
            items = items,
            conflictResolution = conflictResolution,
            recreateMissingParents = recreateMissingParents,
          )
        }

        if (outcome.restoredCount > 0) {
          clearSelection()
          onStorageChangedAfterRestore()
          _messages.tryEmit("Restored ${outcome.restoredCount} item(s)")
        }

        outcome.mediaStoreConsentIntent?.let { sender ->
          pendingMediaStoreRestoreItems = outcome.mediaStorePendingItems
          _mediaStoreRestoreRequests.tryEmit(sender)
        }

        when {
          outcome.conflicts.isNotEmpty() -> {
            val firstConflict = outcome.conflicts.first()
            val pending = outcome.conflicts.drop(1).map { it.item } +
              outcome.missingParents.map { it.item }
            activeDialog.value = TrashDialog.RestoreConflictPrompt(
              conflict = firstConflict,
              pendingItems = pending,
              recreateMissingParents = recreateMissingParents,
            )
          }
          outcome.missingParents.isNotEmpty() -> {
            val firstMissing = outcome.missingParents.first()
            val pending = outcome.missingParents.drop(1).map { it.item }
            activeDialog.value = TrashDialog.MissingParentPrompt(
              missing = firstMissing,
              pendingItems = pending,
            )
          }
          outcome.failedReasons.isNotEmpty() -> {
            _messages.tryEmit(outcome.failedReasons.first())
          }
        }
      } finally {
        isBusy.value = false
      }
    }
  }

  fun onMediaStoreRestoreCompleted(confirmed: Boolean) {
    val pending = pendingMediaStoreRestoreItems
    pendingMediaStoreRestoreItems = emptyList()
    if (confirmed && pending.isNotEmpty()) {
      viewModelScope.launch {
        val count = trashRepository.completeMediaStoreRestoreConsent(pending, true)
        clearSelection()
        onStorageChangedAfterRestore()
        _messages.tryEmit("Restored $count media item(s)")
      }
    } else if (!confirmed && pending.isNotEmpty()) {
      _messages.tryEmit("Restore cancelled")
    }
  }

  fun requestPermanentDelete(items: List<TrashItem>) {
    if (items.isNotEmpty()) {
      activeDialog.value = TrashDialog.ConfirmPermanentDelete(items)
    }
  }

  fun confirmPermanentDelete(items: List<TrashItem>) {
    activeDialog.value = null
    if (items.isEmpty()) return
    viewModelScope.launch {
      isBusy.value = true
      try {
        val outcome = trashRepository.permanentlyDelete(items)
        if (outcome.deletedCount > 0) {
          clearSelection()
          onStorageChangedAfterDelete(outcome.deletedItems)
          _messages.tryEmit("Permanently deleted ${outcome.deletedCount} item(s)")
        }
        outcome.mediaStoreConsentIntent?.let { sender ->
          pendingMediaStoreDeleteItems = outcome.mediaStorePendingItems
          _mediaStoreDeleteRequests.tryEmit(sender)
        }
        if (outcome.failedReasons.isNotEmpty()) {
          _messages.tryEmit(outcome.failedReasons.first())
        }
      } finally {
        isBusy.value = false
      }
    }
  }

  fun requestEmptyTrash() {
    val state = uiState.value
    if (state.totalTrashCount > 0) {
      activeDialog.value = TrashDialog.ConfirmEmptyTrash(
        count = state.totalTrashCount,
        totalBytes = state.totalTrashBytes,
      )
    }
  }

  fun confirmEmptyTrash() {
    activeDialog.value = null
    viewModelScope.launch {
      isBusy.value = true
      try {
        val outcome = trashRepository.emptyTrash()
        if (outcome.deletedCount > 0) {
          clearSelection()
          onStorageChangedAfterDelete(outcome.deletedItems)
          _messages.tryEmit("Trash emptied (${outcome.deletedCount} item(s) removed)")
        }
        outcome.mediaStoreConsentIntent?.let { sender ->
          pendingMediaStoreDeleteItems = outcome.mediaStorePendingItems
          _mediaStoreDeleteRequests.tryEmit(sender)
        }
        if (outcome.failedReasons.isNotEmpty()) {
          _messages.tryEmit(outcome.failedReasons.first())
        }
      } finally {
        isBusy.value = false
      }
    }
  }

  fun onMediaStorePermanentDeleteCompleted(confirmed: Boolean) {
    val pending = pendingMediaStoreDeleteItems
    pendingMediaStoreDeleteItems = emptyList()
    if (confirmed && pending.isNotEmpty()) {
      viewModelScope.launch {
        val count = trashRepository.completeMediaStorePermanentDeleteConsent(pending, true)
        clearSelection()
        onStorageChangedAfterDelete(pending)
        _messages.tryEmit("Permanently deleted $count media item(s)")
      }
    } else if (!confirmed && pending.isNotEmpty()) {
      _messages.tryEmit("Permanent delete cancelled")
    }
  }

  private suspend fun onStorageChangedAfterRestore() {
    analyzerRepository?.invalidateAnalysis()
    categoryRepository?.refreshIfNeeded(force = true)
    favoritesRepository?.refreshAvailability()
    recentFilesRepository?.refreshAvailability()
  }

  private suspend fun onStorageChangedAfterDelete(items: List<TrashItem>) {
    val entries = items.map { it.entry }
    analyzerRepository?.invalidateAnalysis()
    categoryRepository?.refreshIfNeeded(force = true)
    favoritesRepository?.onEntriesDeleted(entries)
    recentFilesRepository?.onEntriesDeleted(entries)
  }

  private fun filterAndSort(
    items: List<TrashItem>,
    query: String,
    sortOrder: TrashSortOrder,
  ): List<TrashItem> {
    val q = query.trim().lowercase()
    val filtered = if (q.isEmpty()) {
      items
    } else {
      items.filter { item ->
        item.entry.name.lowercase().contains(q) ||
          item.originalLocation.lowercase().contains(q) ||
          item.entry.kind.label.lowercase().contains(q)
      }
    }
    return when (sortOrder) {
      TrashSortOrder.DELETED_DESC -> filtered.sortedByDescending { it.trashedAtMillis }
      TrashSortOrder.DELETED_ASC -> filtered.sortedBy { it.trashedAtMillis }
      TrashSortOrder.NAME_ASC -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.entry.name })
      TrashSortOrder.NAME_DESC -> filtered.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.entry.name })
      TrashSortOrder.SIZE_DESC -> filtered.sortedByDescending { it.totalSizeBytes }
      TrashSortOrder.SIZE_ASC -> filtered.sortedBy { it.totalSizeBytes }
    }
  }
}
