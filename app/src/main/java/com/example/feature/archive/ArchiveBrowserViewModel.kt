package com.example.feature.archive

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.archive.ArchiveConflictPolicy
import com.example.core.archive.ArchiveEngine
import com.example.core.archive.ArchiveEntryItem
import com.example.core.archive.ArchiveException
import com.example.core.archive.ArchiveMetadata
import com.example.core.archive.ArchiveOperationProgress
import com.example.core.archive.ArchiveSessionCoordinator
import com.example.core.archive.ArchiveSortOption
import com.example.core.categories.CategoryMediaRepository
import com.example.core.error.ErrorHandler
import com.example.core.error.NovaError
import com.example.core.result.NovaResult
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.PersistedSafTree
import com.example.core.storage.StorageFoundationRepository
import com.example.core.viewer.ViewerManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface PendingPasswordAction {
  data object Inspect : PendingPasswordAction
  data class Preview(val entry: ArchiveEntryItem) : PendingPasswordAction
  data class Extract(
    val selectedPaths: Set<String>?,
    val destination: BrowseLocation,
    val createSubfolder: Boolean,
    val conflictPolicy: ArchiveConflictPolicy,
  ) : PendingPasswordAction
}

sealed interface ArchiveDialogState {
  data class PasswordPrompt(
    val title: String,
    val message: String,
    val isRetryError: Boolean,
    val pendingAction: PendingPasswordAction,
  ) : ArchiveDialogState

  data class ExtractOptions(
    val selectedOnly: Boolean,
    val selectedCount: Int,
  ) : ArchiveDialogState

  data class ArchiveDetails(
    val metadata: ArchiveMetadata,
  ) : ArchiveDialogState
}

sealed interface ArchiveNavEvent {
  data class OpenViewer(val uriString: String) : ArchiveNavEvent
}

data class ArchiveBrowserUiState(
  val sourceEntry: BrowseEntry? = null,
  val metadata: ArchiveMetadata? = null,
  val visibleEntries: List<ArchiveEntryItem> = emptyList(),
  val totalEntriesCount: Int = 0,
  val currentFolderPath: String = "",
  val breadcrumbs: List<Pair<String, String>> = listOf("" to "Root"),
  val searchQuery: String = "",
  val sortOption: ArchiveSortOption = ArchiveSortOption.NAME_ASC,
  val selectedPaths: Set<String> = emptySet(),
  val isLoading: Boolean = true,
  val isPreviewPreparing: Boolean = false,
  val requiresPasswordToBrowse: Boolean = false,
  val unsupportedReason: String? = null,
  val errorMessage: String? = null,
  val operationProgress: ArchiveOperationProgress? = null,
  val activeDialog: ArchiveDialogState? = null,
  val persistedTrees: List<PersistedSafTree> = emptyList(),
  val localWorkspaceLocation: BrowseLocation.LocalFolder? = null,
) {
  val isSelectionMode: Boolean get() = selectedPaths.isNotEmpty()
  val canBrowse: Boolean get() = metadata?.format?.canBrowse == true && unsupportedReason == null && errorMessage == null && !requiresPasswordToBrowse
  val canExtract: Boolean get() = metadata?.format?.canExtract == true && unsupportedReason == null && errorMessage == null
}

@OptIn(FlowPreview::class)
class ArchiveBrowserViewModel(
  private val archiveEngine: ArchiveEngine,
  private val archiveSessionCoordinator: ArchiveSessionCoordinator,
  private val storageRepository: StorageFoundationRepository,
  private val viewerManager: ViewerManager,
  private val categoryMediaRepository: CategoryMediaRepository,
  private val errorHandler: ErrorHandler,
) : ViewModel() {

  private val sourceEntryState = MutableStateFlow<BrowseEntry?>(archiveSessionCoordinator.activeArchive.value)
  private val metadataState = MutableStateFlow<ArchiveMetadata?>(null)
  private val allEntriesState = MutableStateFlow<List<ArchiveEntryItem>>(emptyList())
  private val currentFolderPath = MutableStateFlow("")
  private val searchQuery = MutableStateFlow("")
  private val debouncedQuery = searchQuery.debounce(200)
  private val sortOption = MutableStateFlow(ArchiveSortOption.NAME_ASC)
  private val selectedPaths = MutableStateFlow<Set<String>>(emptySet())
  private val isLoading = MutableStateFlow(true)
  private val isPreviewPreparing = MutableStateFlow(false)
  private val requiresPasswordToBrowse = MutableStateFlow(false)
  private val unsupportedReason = MutableStateFlow<String?>(null)
  private val errorMessage = MutableStateFlow<String?>(null)
  private val operationProgress = MutableStateFlow<ArchiveOperationProgress?>(null)
  private val activeDialog = MutableStateFlow<ArchiveDialogState?>(null)

  private var sessionPassword: CharArray? = null
  private var inspectJob: Job? = null
  private var activeOperationJob: Job? = null

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val _navEvents = MutableSharedFlow<ArchiveNavEvent>(extraBufferCapacity = 4)
  val navEvents: SharedFlow<ArchiveNavEvent> = _navEvents.asSharedFlow()

  private val filterFlow = combine(
    allEntriesState,
    currentFolderPath,
    debouncedQuery,
    sortOption,
  ) { entries, folderPath, query, sort ->
    val base = if (query.isNotBlank()) {
      val trimmed = query.trim()
      entries.filter {
        it.name.contains(trimmed, ignoreCase = true) ||
          it.fullPath.contains(trimmed, ignoreCase = true)
      }
    } else {
      entries.filter { it.parentPath == folderPath }
    }
    sortEntries(base, sort)
  }

  private val statusFlow = combine(
    isLoading,
    isPreviewPreparing,
    requiresPasswordToBrowse,
    unsupportedReason,
    errorMessage,
  ) { loading, previewing, needsPass, unsupported, err ->
    StatusSnapshot(loading, previewing, needsPass, unsupported, err)
  }

  private val metaHeaderFlow = combine(
    sourceEntryState,
    metadataState,
    currentFolderPath,
    searchQuery,
    sortOption,
  ) { src, meta, folder, rawQuery, sort ->
    MetaSnapshot(src, meta, folder, rawQuery, sort)
  }

  val uiState: StateFlow<ArchiveBrowserUiState> = combine(
    metaHeaderFlow,
    filterFlow,
    allEntriesState,
    statusFlow,
    combine(
      selectedPaths,
      operationProgress,
      activeDialog,
      storageRepository.persistedTrees,
    ) { sel, prog, dlg, trees -> InteractionSnapshot(sel, prog, dlg, trees) },
  ) { metaSnap, visible, all, status, interaction ->
    ArchiveBrowserUiState(
      sourceEntry = metaSnap.sourceEntry,
      metadata = metaSnap.metadata,
      visibleEntries = visible,
      totalEntriesCount = all.size,
      currentFolderPath = metaSnap.folderPath,
      breadcrumbs = buildBreadcrumbs(metaSnap.folderPath),
      searchQuery = metaSnap.rawQuery,
      sortOption = metaSnap.sort,
      selectedPaths = interaction.selected,
      isLoading = status.loading,
      isPreviewPreparing = status.previewing,
      requiresPasswordToBrowse = status.requiresPasswordToBrowse,
      unsupportedReason = status.unsupportedReason,
      errorMessage = status.errorMessage,
      operationProgress = interaction.progress,
      activeDialog = interaction.dialog,
      persistedTrees = interaction.trees,
      localWorkspaceLocation = storageRepository.getLocalWorkspaceLocation(),
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = ArchiveBrowserUiState(
      sourceEntry = archiveSessionCoordinator.activeArchive.value,
      localWorkspaceLocation = storageRepository.getLocalWorkspaceLocation(),
    ),
  )

  init {
    viewModelScope.launch {
      storageRepository.refresh()
    }
    loadArchive()
  }

  fun loadArchive() {
    val entry = sourceEntryState.value ?: archiveSessionCoordinator.activeArchive.value
    sourceEntryState.value = entry
    if (entry == null) {
      isLoading.value = false
      errorMessage.value = "No archive selected."
      return
    }
    inspectJob?.cancel()
    inspectJob = viewModelScope.launch {
      inspectWithPassword(entry, sessionPassword)
    }
  }

  private suspend fun inspectWithPassword(entry: BrowseEntry, password: CharArray?) {
    isLoading.value = true
    errorMessage.value = null
    unsupportedReason.value = null
    requiresPasswordToBrowse.value = false
    try {
      val result = archiveEngine.inspectArchive(entry, password)
      metadataState.value = result.metadata
      allEntriesState.value = result.entries
      unsupportedReason.value = result.unsupportedReason
      requiresPasswordToBrowse.value = result.requiresPasswordForListing
    } catch (_: ArchiveException.PasswordRequired) {
      requiresPasswordToBrowse.value = true
      activeDialog.value = ArchiveDialogState.PasswordPrompt(
        title = "Password Required",
        message = "Enter password to inspect ${entry.name}.",
        isRetryError = false,
        pendingAction = PendingPasswordAction.Inspect,
      )
    } catch (_: ArchiveException.WrongPassword) {
      clearSessionPassword()
      requiresPasswordToBrowse.value = true
      activeDialog.value = ArchiveDialogState.PasswordPrompt(
        title = "Incorrect Password",
        message = "The password you entered did not unlock ${entry.name}.",
        isRetryError = true,
        pendingAction = PendingPasswordAction.Inspect,
      )
    } catch (sv: ArchiveException.SecurityViolation) {
      errorMessage.value = sv.message ?: "Archive blocked by security validation."
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      errorMessage.value = t.message ?: "Unable to read archive."
    } finally {
      isLoading.value = false
    }
  }

  fun openFolder(entry: ArchiveEntryItem) {
    if (!entry.isDirectory) return
    searchQuery.value = ""
    currentFolderPath.value = entry.fullPath
  }

  fun navigateToBreadcrumb(path: String) {
    searchQuery.value = ""
    currentFolderPath.value = path
  }

  fun handleBack(): Boolean {
    if (selectedPaths.value.isNotEmpty()) {
      selectedPaths.value = emptySet()
      return true
    }
    if (searchQuery.value.isNotBlank()) {
      searchQuery.value = ""
      return true
    }
    val current = currentFolderPath.value
    if (current.isNotEmpty()) {
      currentFolderPath.value = current.substringBeforeLast('/', "")
      return true
    }
    return false
  }

  fun onSearchQueryChange(q: String) {
    searchQuery.value = q
  }

  fun setSortOption(option: ArchiveSortOption) {
    sortOption.value = option
  }

  fun toggleSelection(item: ArchiveEntryItem) {
    val current = selectedPaths.value
    selectedPaths.value = if (item.fullPath in current) {
      current - item.fullPath
    } else {
      current + item.fullPath
    }
  }

  fun enterSelectionWith(item: ArchiveEntryItem) {
    selectedPaths.value = selectedPaths.value + item.fullPath
  }

  fun selectAllVisible() {
    selectedPaths.value = uiState.value.visibleEntries.mapTo(HashSet()) { it.fullPath }
  }

  fun clearSelection() {
    selectedPaths.value = emptySet()
  }

  fun showDetailsDialog() {
    val meta = metadataState.value ?: return
    activeDialog.value = ArchiveDialogState.ArchiveDetails(meta)
  }

  fun showExtractAllDialog() {
    if (!uiState.value.canExtract) return
    activeDialog.value = ArchiveDialogState.ExtractOptions(
      selectedOnly = false,
      selectedCount = allEntriesState.value.count { !it.isDirectory }.coerceAtLeast(1),
    )
  }

  fun showExtractSelectedDialog() {
    if (!uiState.value.canExtract || selectedPaths.value.isEmpty()) return
    activeDialog.value = ArchiveDialogState.ExtractOptions(
      selectedOnly = true,
      selectedCount = selectedPaths.value.size,
    )
  }

  fun showPasswordPromptForBrowse() {
    val name = sourceEntryState.value?.name ?: "archive"
    activeDialog.value = ArchiveDialogState.PasswordPrompt(
      title = "Password Required",
      message = "Enter password to open $name.",
      isRetryError = false,
      pendingAction = PendingPasswordAction.Inspect,
    )
  }

  fun dismissDialog() {
    activeDialog.value = null
  }

  fun onSafTreeSelected(uri: Uri) {
    viewModelScope.launch {
      when (val res = storageRepository.registerSafTree(uri)) {
        is NovaResult.Success -> _messages.tryEmit("Authorized \"${res.data.displayName}\"")
        is NovaResult.Error -> errorHandler.report(res.error)
        is NovaResult.Loading -> Unit
      }
    }
  }

  fun previewEntry(item: ArchiveEntryItem) {
    if (item.isDirectory) {
      openFolder(item)
      return
    }
    val archive = sourceEntryState.value ?: return
    viewModelScope.launch {
      runPreview(archive, item, sessionPassword)
    }
  }

  private suspend fun runPreview(
    archive: BrowseEntry,
    item: ArchiveEntryItem,
    password: CharArray?,
  ) {
    isPreviewPreparing.value = true
    try {
      val previewBrowseEntry = archiveEngine.extractEntryForPreview(archive, item, password)
      viewerManager.prepareViewer(previewBrowseEntry, listOf(previewBrowseEntry), null)
      _navEvents.tryEmit(ArchiveNavEvent.OpenViewer(previewBrowseEntry.uri.toString()))
    } catch (_: ArchiveException.PasswordRequired) {
      activeDialog.value = ArchiveDialogState.PasswordPrompt(
        title = "Encrypted Entry",
        message = "Enter password to preview ${item.name}.",
        isRetryError = false,
        pendingAction = PendingPasswordAction.Preview(item),
      )
    } catch (_: ArchiveException.WrongPassword) {
      clearSessionPassword()
      activeDialog.value = ArchiveDialogState.PasswordPrompt(
        title = "Incorrect Password",
        message = "Incorrect password for ${item.name}. Try again.",
        isRetryError = true,
        pendingAction = PendingPasswordAction.Preview(item),
      )
    } catch (sv: ArchiveException.SecurityViolation) {
      _messages.tryEmit(sv.message ?: "Blocked by security check.")
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      errorHandler.report(
        NovaError.OperationFailed("Preview Failed", t.message ?: "Unable to preview ${item.name}."),
      )
    } finally {
      isPreviewPreparing.value = false
    }
  }

  fun startExtraction(
    selectedOnly: Boolean,
    destination: BrowseLocation,
    createSubfolder: Boolean,
    conflictPolicy: ArchiveConflictPolicy,
  ) {
    activeDialog.value = null
    val paths = if (selectedOnly) selectedPaths.value.toSet() else null
    if (selectedOnly && paths.isNullOrEmpty()) return
    executeExtraction(paths, destination, createSubfolder, conflictPolicy, sessionPassword)
  }

  private fun executeExtraction(
    selectedPathsToExtract: Set<String>?,
    destination: BrowseLocation,
    createSubfolder: Boolean,
    conflictPolicy: ArchiveConflictPolicy,
    password: CharArray?,
  ) {
    val archive = sourceEntryState.value ?: return
    activeOperationJob?.cancel()
    activeOperationJob = viewModelScope.launch {
      try {
        val count = archiveEngine.extractEntries(
          archiveEntry = archive,
          selectedPaths = selectedPathsToExtract,
          destination = destination,
          createSubfolder = createSubfolder,
          conflictPolicy = conflictPolicy,
          password = password,
          onProgress = { progress -> operationProgress.value = progress },
        )
        if (selectedPathsToExtract != null) {
          selectedPaths.value = emptySet()
        }
        categoryMediaRepository.markDirtyAndScheduleRefresh()
        archiveSessionCoordinator.notifyArchiveUpdated(destination)
        _messages.tryEmit("Extracted $count item(s) to ${destination.title}")
      } catch (_: ArchiveException.PasswordRequired) {
        activeDialog.value = ArchiveDialogState.PasswordPrompt(
          title = "Password Required",
          message = "Enter password to extract ${archive.name}.",
          isRetryError = false,
          pendingAction = PendingPasswordAction.Extract(
            selectedPaths = selectedPathsToExtract,
            destination = destination,
            createSubfolder = createSubfolder,
            conflictPolicy = conflictPolicy,
          ),
        )
      } catch (_: ArchiveException.WrongPassword) {
        clearSessionPassword()
        activeDialog.value = ArchiveDialogState.PasswordPrompt(
          title = "Incorrect Password",
          message = "Incorrect password for ${archive.name}. Try again.",
          isRetryError = true,
          pendingAction = PendingPasswordAction.Extract(
            selectedPaths = selectedPathsToExtract,
            destination = destination,
            createSubfolder = createSubfolder,
            conflictPolicy = conflictPolicy,
          ),
        )
      } catch (sv: ArchiveException.SecurityViolation) {
        errorHandler.report(
          NovaError.OperationFailed("Blocked Unsafe Archive", sv.message ?: "Unsafe path or archive bomb detected."),
        )
      } catch (_: CancellationException) {
        _messages.tryEmit("Extraction cancelled")
      } catch (t: Throwable) {
        errorHandler.report(
          NovaError.OperationFailed("Extraction Failed", t.message ?: "Unable to extract archive."),
        )
      } finally {
        operationProgress.value = null
      }
    }
  }

  fun submitPassword(passwordChars: CharArray, pendingAction: PendingPasswordAction) {
    activeDialog.value = null
    setSessionPassword(passwordChars)
    passwordChars.fill('\u0000')
    val archive = sourceEntryState.value ?: return
    when (pendingAction) {
      PendingPasswordAction.Inspect -> {
        inspectJob?.cancel()
        inspectJob = viewModelScope.launch {
          inspectWithPassword(archive, sessionPassword)
        }
      }
      is PendingPasswordAction.Preview -> viewModelScope.launch {
        runPreview(archive, pendingAction.entry, sessionPassword)
      }
      is PendingPasswordAction.Extract -> {
        executeExtraction(
          selectedPathsToExtract = pendingAction.selectedPaths,
          destination = pendingAction.destination,
          createSubfolder = pendingAction.createSubfolder,
          conflictPolicy = pendingAction.conflictPolicy,
          password = sessionPassword,
        )
      }
    }
  }

  fun cancelActiveOperation() {
    activeOperationJob?.cancel()
    operationProgress.value = null
  }

  override fun onCleared() {
    clearSessionPassword()
    super.onCleared()
  }

  private fun setSessionPassword(chars: CharArray) {
    clearSessionPassword()
    sessionPassword = chars.copyOf()
  }

  private fun clearSessionPassword() {
    sessionPassword?.fill('\u0000')
    sessionPassword = null
  }

  private fun buildBreadcrumbs(folderPath: String): List<Pair<String, String>> {
    if (folderPath.isEmpty()) return listOf("" to "Root")
    val segments = folderPath.split('/').filter { it.isNotEmpty() }
    val out = mutableListOf("" to "Root")
    var acc = ""
    for (seg in segments) {
      acc = if (acc.isEmpty()) seg else "$acc/$seg"
      out.add(acc to seg)
    }
    return out
  }

  private fun sortEntries(
    entries: List<ArchiveEntryItem>,
    sort: ArchiveSortOption,
  ): List<ArchiveEntryItem> {
    val itemComparator: Comparator<ArchiveEntryItem> = when (sort) {
      ArchiveSortOption.NAME_ASC -> compareBy<ArchiveEntryItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
      ArchiveSortOption.NAME_DESC -> compareByDescending<ArchiveEntryItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
      ArchiveSortOption.SIZE_DESC -> compareByDescending<ArchiveEntryItem> { it.uncompressedSize }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
      ArchiveSortOption.SIZE_ASC -> compareBy<ArchiveEntryItem> { it.uncompressedSize }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
      ArchiveSortOption.TYPE_ASC -> compareBy<ArchiveEntryItem, String>(String.CASE_INSENSITIVE_ORDER) {
        if (it.isDirectory) "" else it.extensionLabel
      }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
    }
    return entries.sortedWith(compareBy<ArchiveEntryItem> { !it.isDirectory }.then(itemComparator))
  }

  private data class StatusSnapshot(
    val loading: Boolean,
    val previewing: Boolean,
    val requiresPasswordToBrowse: Boolean,
    val unsupportedReason: String?,
    val errorMessage: String?,
  )

  private data class MetaSnapshot(
    val sourceEntry: BrowseEntry?,
    val metadata: ArchiveMetadata?,
    val folderPath: String,
    val rawQuery: String,
    val sort: ArchiveSortOption,
  )

  private data class InteractionSnapshot(
    val selected: Set<String>,
    val progress: ArchiveOperationProgress?,
    val dialog: ArchiveDialogState?,
    val trees: List<PersistedSafTree>,
  )
}
