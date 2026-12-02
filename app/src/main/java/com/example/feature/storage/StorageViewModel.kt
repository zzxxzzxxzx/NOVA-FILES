package com.example.feature.storage

import android.content.IntentSender
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.analyzer.AnalyzerCategory
import com.example.core.analyzer.AnalyzerCatalogHelper
import com.example.core.analyzer.AnalyzerScanProgress
import com.example.core.analyzer.CleanupCandidateItem
import com.example.core.analyzer.CleanupCategoryKind
import com.example.core.analyzer.CleanupSectionSummary
import com.example.core.analyzer.DuplicateGroup
import com.example.core.analyzer.EmptyFolderEntry
import com.example.core.analyzer.LargeFileThresholdPreset
import com.example.core.analyzer.OldFileAgePreset
import com.example.core.analyzer.StorageAnalysisSnapshot
import com.example.core.analyzer.StorageAnalyzerRepository
import com.example.core.categories.CategoryItem
import com.example.core.categories.CategoryMediaRepository
import com.example.core.error.ErrorHandler
import com.example.core.favorites.FavoritesRepository
import com.example.core.favorites.RecentFilesRepository
import com.example.core.result.NovaResult
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.storage.FilePropertiesInfo
import com.example.core.storage.StorageCapabilitySnapshot
import com.example.core.storage.StorageFoundationRepository
import com.example.core.storage.StoragePermissionSnapshot
import com.example.core.storage.StorageVolumeSummary
import com.example.core.trash.TrashRepository
import com.example.core.trash.UnsupportedTrashCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class StorageAnalyzerTab(val label: String) {
  OVERVIEW("Overview"),
  LARGE_FILES("Large Files"),
  DUPLICATES("Duplicates"),
  OLD_FILES("Old Files"),
  EMPTY_FOLDERS("Empty Folders"),
  CLEANUP("Cleanup"),
}

sealed interface StorageDialogState {
  data class ConfirmDelete(val entries: List<BrowseEntry>) : StorageDialogState
  data class ConfirmPermanentDeleteFallback(val candidates: List<UnsupportedTrashCandidate>) : StorageDialogState
  data class Properties(val info: FilePropertiesInfo) : StorageDialogState
  data class CompareDuplicates(val group: DuplicateGroup) : StorageDialogState
  data object CustomLargeThreshold : StorageDialogState
  data object CustomOldDateRange : StorageDialogState
  data class CleanupReview(val entries: List<BrowseEntry>, val totalBytes: Long) : StorageDialogState
}

data class StorageUiState(
  val volumes: List<StorageVolumeSummary> = emptyList(),
  val capabilities: StorageCapabilitySnapshot? = null,
  val permissionSnapshot: StoragePermissionSnapshot? = null,
  val isLoading: Boolean = true,
  val errorMessage: String? = null,
  val activeTab: StorageAnalyzerTab = StorageAnalyzerTab.OVERVIEW,
  val analysisSnapshot: StorageAnalysisSnapshot = StorageAnalysisSnapshot(),
  val scanProgress: AnalyzerScanProgress? = null,
  val selectedChartCategory: AnalyzerCategory? = null,
  val largeThresholdPreset: LargeFileThresholdPreset = LargeFileThresholdPreset.MB_100,
  val customLargeMinMb: Long = 50L,
  val largeCategoryFilter: AnalyzerCategory? = null,
  val largeSortDescending: Boolean = true,
  val largeFiles: List<CategoryItem> = emptyList(),
  val oldAgePreset: OldFileAgePreset = OldFileAgePreset.DAYS_90,
  val customOldDays: Int = 60,
  val customDateFromMillis: Long? = null,
  val customDateToMillis: Long? = null,
  val oldFiles: List<CategoryItem> = emptyList(),
  val cleanupSections: List<CleanupSectionSummary> = emptyList(),
  val estimatedReclaimableBytes: Long = 0L,
  val selectedEntriesMap: Map<Uri, BrowseEntry> = emptyMap(),
  val isDeleting: Boolean = false,
  val activeDialog: StorageDialogState? = null,
) {
  val selectedEntries: List<BrowseEntry> get() = selectedEntriesMap.values.toList()
  val isSelectionMode: Boolean get() = selectedEntriesMap.isNotEmpty()
  val selectedTotalBytes: Long get() = selectedEntriesMap.values.sumOf { it.sizeBytes.coerceAtLeast(0L) }
  val isScanning: Boolean get() = scanProgress != null
}

class StorageViewModel(
  private val storageRepository: StorageFoundationRepository,
  private val analyzerRepository: StorageAnalyzerRepository,
  private val categoryRepository: CategoryMediaRepository,
  private val errorHandler: ErrorHandler,
  private val favoritesRepository: FavoritesRepository? = null,
  private val recentFilesRepository: RecentFilesRepository? = null,
  private val trashRepository: TrashRepository? = null,
) : ViewModel() {

  private val activeTab = MutableStateFlow(StorageAnalyzerTab.OVERVIEW)
  private val selectedChartCategory = MutableStateFlow<AnalyzerCategory?>(null)
  private val largeThresholdPreset = MutableStateFlow(LargeFileThresholdPreset.MB_100)
  private val customLargeMinMb = MutableStateFlow(50L)
  private val largeCategoryFilter = MutableStateFlow<AnalyzerCategory?>(null)
  private val largeSortDescending = MutableStateFlow(true)
  private val oldAgePreset = MutableStateFlow(OldFileAgePreset.DAYS_90)
  private val customOldDays = MutableStateFlow(60)
  private val customDateFromMillis = MutableStateFlow<Long?>(null)
  private val customDateToMillis = MutableStateFlow<Long?>(null)
  private val selectedEntriesMap = MutableStateFlow<Map<Uri, BrowseEntry>>(emptyMap())
  private val isDeleting = MutableStateFlow(false)
  private val activeDialog = MutableStateFlow<StorageDialogState?>(null)

  private var activeScanJob: Job? = null
  private var pendingMediaStoreDeleteEntries: List<BrowseEntry> = emptyList()
  private var pendingMediaStoreActionIsTrash: Boolean = false

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val _mediaStoreDeleteRequests = MutableSharedFlow<IntentSender>(extraBufferCapacity = 4)
  val mediaStoreDeleteRequests: SharedFlow<IntentSender> = _mediaStoreDeleteRequests.asSharedFlow()

  private val largeFilterFlow = combine(
    largeThresholdPreset,
    customLargeMinMb,
    largeCategoryFilter,
    largeSortDescending,
  ) { preset, customMb, catFilter, desc ->
    LargeFilterConfig(preset, customMb, catFilter, desc)
  }

  private val oldFilterFlow = combine(
    oldAgePreset,
    customOldDays,
    customDateFromMillis,
    customDateToMillis,
  ) { preset, customDays, fromMs, toMs ->
    OldFilterConfig(preset, customDays, fromMs, toMs)
  }

  private val interactionFlow = combine(
    activeTab,
    selectedChartCategory,
    selectedEntriesMap,
    isDeleting,
    activeDialog,
  ) { tab, chartCat, sel, deleting, dlg ->
    InteractionSnapshot(tab, chartCat, sel, deleting, dlg)
  }

  val uiState: StateFlow<StorageUiState> =
    combine(
      combine(
        storageRepository.volumes,
        storageRepository.capabilitySnapshot,
        storageRepository.permissionSnapshot,
        analyzerRepository.snapshot,
        analyzerRepository.scanProgress,
      ) { vol, caps, permSnap, snap, prog -> BaseSnapshot(vol, caps, permSnap, snap, prog) },
      largeFilterFlow,
      oldFilterFlow,
      interactionFlow,
    ) { base, largeCfg, oldCfg, interaction ->
      val volumeList = (base.volumes as? NovaResult.Success)?.data.orEmpty()
      val volumeLoading = base.volumes is NovaResult.Loading
      val volumeError = (base.volumes as? NovaResult.Error)?.error?.message
      val snap = base.analysis

      val largeMinBytes = if (largeCfg.preset == LargeFileThresholdPreset.CUSTOM) {
        largeCfg.customMb.coerceAtLeast(1L) * 1_000_000L
      } else {
        largeCfg.preset.minBytes
      }
      val largeFiles = AnalyzerCatalogHelper.filterLargeFiles(
        items = snap.allAnalyzedItems,
        minBytes = largeMinBytes,
        categoryFilter = largeCfg.categoryFilter,
        sortDescending = largeCfg.sortDesc,
      )

      val effectiveDays = if (oldCfg.preset == OldFileAgePreset.CUSTOM) {
        oldCfg.customDays.coerceAtLeast(1)
      } else {
        oldCfg.preset.days
      }
      val oldFiles = AnalyzerCatalogHelper.filterOldFiles(
        items = snap.allAnalyzedItems,
        olderThanDays = effectiveDays,
        customFromMillis = if (oldCfg.preset == OldFileAgePreset.CUSTOM) oldCfg.fromMillis else null,
        customToMillis = if (oldCfg.preset == OldFileAgePreset.CUSTOM) oldCfg.toMillis else null,
      )

      val cleanupSections = buildCleanupSections(snap)
      val reclaimableTotal = AnalyzerCatalogHelper.computeEstimatedReclaimableBytes(cleanupSections)

      StorageUiState(
        volumes = volumeList,
        capabilities = base.caps,
        permissionSnapshot = base.permissionSnapshot,
        isLoading = volumeLoading && snap.lastAnalyzedMillis == 0L,
        errorMessage = volumeError,
        activeTab = interaction.activeTab,
        analysisSnapshot = snap,
        scanProgress = base.progress,
        selectedChartCategory = interaction.selectedChartCategory,
        largeThresholdPreset = largeCfg.preset,
        customLargeMinMb = largeCfg.customMb,
        largeCategoryFilter = largeCfg.categoryFilter,
        largeSortDescending = largeCfg.sortDesc,
        largeFiles = largeFiles,
        oldAgePreset = oldCfg.preset,
        customOldDays = oldCfg.customDays,
        customDateFromMillis = oldCfg.fromMillis,
        customDateToMillis = oldCfg.toMillis,
        oldFiles = oldFiles,
        cleanupSections = cleanupSections,
        estimatedReclaimableBytes = reclaimableTotal,
        selectedEntriesMap = interaction.selectedMap,
        isDeleting = interaction.isDeleting,
        activeDialog = interaction.activeDialog,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = StorageUiState(),
    )

  init {
    refresh(force = false, includeDuplicates = false)
  }

  fun refresh(
    force: Boolean = true,
    includeDuplicates: Boolean = uiState.value.analysisSnapshot.duplicateScanCompleted,
  ) {
    activeScanJob?.cancel()
    activeScanJob = viewModelScope.launch {
      try {
        analyzerRepository.runAnalysis(forceRefresh = force, includeDuplicates = includeDuplicates)
      } catch (_: CancellationException) {
        _messages.tryEmit("Storage scan cancelled")
      }
    }
  }

  fun refreshIfStale() {
    val snap = uiState.value.analysisSnapshot
    if (snap.lastAnalyzedMillis > 0L && analyzerRepository.isAnalysisStale() && !uiState.value.isScanning) {
      refresh(force = false, includeDuplicates = snap.duplicateScanCompleted)
    }
  }

  fun runDuplicateScan() {
    refresh(force = false, includeDuplicates = true)
  }

  fun cancelScan() {
    activeScanJob?.cancel()
  }

  fun selectTab(tab: StorageAnalyzerTab) {
    activeTab.value = tab
    if (tab == StorageAnalyzerTab.DUPLICATES && !uiState.value.analysisSnapshot.duplicateScanCompleted && !uiState.value.isScanning) {
      runDuplicateScan()
    }
  }

  fun selectChartCategory(category: AnalyzerCategory?) {
    selectedChartCategory.value = if (selectedChartCategory.value == category) null else category
  }

  fun setLargeThresholdPreset(preset: LargeFileThresholdPreset) {
    if (preset == LargeFileThresholdPreset.CUSTOM) {
      activeDialog.value = StorageDialogState.CustomLargeThreshold
    } else {
      largeThresholdPreset.value = preset
    }
  }

  fun applyCustomLargeThresholdMb(mb: Long) {
    customLargeMinMb.value = mb.coerceIn(1L, 50_000L)
    largeThresholdPreset.value = LargeFileThresholdPreset.CUSTOM
    activeDialog.value = null
  }

  fun setLargeCategoryFilter(category: AnalyzerCategory?) {
    largeCategoryFilter.value = category
  }

  fun toggleLargeSortDirection() {
    largeSortDescending.value = !largeSortDescending.value
  }

  fun setOldAgePreset(preset: OldFileAgePreset) {
    if (preset == OldFileAgePreset.CUSTOM) {
      activeDialog.value = StorageDialogState.CustomOldDateRange
    } else {
      customDateFromMillis.value = null
      customDateToMillis.value = null
      oldAgePreset.value = preset
    }
  }

  fun applyCustomOldDaysOrRange(days: Int, fromMillis: Long?, toMillis: Long?) {
    customOldDays.value = days.coerceIn(1, 3650)
    customDateFromMillis.value = fromMillis
    customDateToMillis.value = toMillis
    oldAgePreset.value = OldFileAgePreset.CUSTOM
    activeDialog.value = null
  }

  fun toggleSelection(entry: BrowseEntry) {
    val current = selectedEntriesMap.value.toMutableMap()
    if (entry.uri in current) {
      current.remove(entry.uri)
    } else {
      current[entry.uri] = entry
    }
    selectedEntriesMap.value = current
  }

  fun selectEntries(entries: List<BrowseEntry>) {
    if (entries.isEmpty()) return
    val current = selectedEntriesMap.value.toMutableMap()
    entries.forEach { current[it.uri] = it }
    selectedEntriesMap.value = current
  }

  fun selectDuplicateExtras(group: DuplicateGroup) {
    if (group.items.size < 2) return
    val sortedKeepNewest = group.items.sortedByDescending { it.entry.lastModifiedMillis }
    val extras = sortedKeepNewest.drop(1).map { it.entry }
    selectEntries(extras)
    _messages.tryEmit("Selected ${extras.size} duplicate copy(ies), keeping newest file")
  }

  fun clearSelection() {
    selectedEntriesMap.value = emptyMap()
  }

  fun onSafTreeSelected(uri: Uri) {
    viewModelScope.launch {
      when (val res = storageRepository.registerSafTree(uri)) {
        is NovaResult.Success -> {
          _messages.tryEmit("Authorized \"${res.data.displayName}\"")
          refresh(force = true)
        }
        is NovaResult.Error -> errorHandler.report(res.error)
        is NovaResult.Loading -> Unit
      }
    }
  }

  fun inspectProperties(entry: BrowseEntry) {
    viewModelScope.launch {
      val info = storageRepository.fileOperationEngine.inspectProperties(entry)
      activeDialog.value = StorageDialogState.Properties(info)
    }
  }

  fun openDuplicateCompare(group: DuplicateGroup) {
    activeDialog.value = StorageDialogState.CompareDuplicates(group)
  }

  fun openCleanupReview() {
    val selected = selectedEntriesMap.value.values.toList()
    if (selected.isEmpty()) return
    activeDialog.value = StorageDialogState.CleanupReview(
      entries = selected,
      totalBytes = selected.sumOf { it.sizeBytes.coerceAtLeast(0L) },
    )
  }

  fun requestDelete(entries: List<BrowseEntry>) {
    if (entries.isNotEmpty()) {
      activeDialog.value = StorageDialogState.ConfirmDelete(entries)
    }
  }

  fun confirmDelete(entries: List<BrowseEntry>) {
    activeDialog.value = null
    if (entries.isEmpty()) return

    val trash = trashRepository
    if (trash == null) {
      confirmPermanentDeleteFallback(entries)
      return
    }

    viewModelScope.launch {
      isDeleting.value = true
      try {
        val outcome = trash.moveToTrash(entries)
        if (outcome.trashedEntries.isNotEmpty()) {
          favoritesRepository?.onEntriesDeleted(outcome.trashedEntries)
          recentFilesRepository?.onEntriesDeleted(outcome.trashedEntries)
          clearSelection()
          analyzerRepository.invalidateAnalysis()
          categoryRepository.refreshIfNeeded(force = true)
          refresh(force = false)
          val freedLabel = outcome.trashedEntries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
          val suffix = if (freedLabel > 0L) " (~${ByteFormatter.format(freedLabel)})" else ""
          _messages.tryEmit("Moved ${outcome.trashedCount} item(s) to Trash$suffix")
        }
        outcome.mediaStoreConsentIntent?.let { sender ->
          pendingMediaStoreDeleteEntries = outcome.mediaStorePendingEntries
          pendingMediaStoreActionIsTrash = true
          _mediaStoreDeleteRequests.tryEmit(sender)
        }
        if (outcome.unsupportedCandidates.isNotEmpty()) {
          activeDialog.value = StorageDialogState.ConfirmPermanentDeleteFallback(outcome.unsupportedCandidates)
        } else if (outcome.failedMessages.isNotEmpty()) {
          _messages.tryEmit(outcome.failedMessages.first())
        }
      } finally {
        isDeleting.value = false
      }
    }
  }

  fun confirmPermanentDeleteFallback(entries: List<BrowseEntry>) {
    activeDialog.value = null
    if (entries.isEmpty()) return

    val expectedReclaimed = entries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    viewModelScope.launch {
      isDeleting.value = true
      try {
        val mediaStoreEntries = entries.filter { it.uri.authority == MediaStore.AUTHORITY }
        val nonMediaEntries = entries.filter { it.uri.authority != MediaStore.AUTHORITY }

        var deletedCount = 0
        val deletedEntries = mutableListOf<BrowseEntry>()
        if (nonMediaEntries.isNotEmpty()) {
          when (val result = storageRepository.fileOperationEngine.delete(nonMediaEntries) {}) {
            is NovaResult.Success -> {
              deletedCount += result.data
              deletedEntries += nonMediaEntries
            }
            is NovaResult.Error -> errorHandler.report(result.error)
            is NovaResult.Loading -> Unit
          }
        }

        if (mediaStoreEntries.isNotEmpty()) {
          when (val directRes = storageRepository.fileOperationEngine.delete(mediaStoreEntries) {}) {
            is NovaResult.Success -> {
              deletedCount += directRes.data
              deletedEntries += mediaStoreEntries
            }
            is NovaResult.Error -> {
              val uris = mediaStoreEntries.map { it.uri }
              val sender = storageRepository.fileOperationEngine.createMediaStoreDeleteIntentSender(uris)
              if (sender != null) {
                pendingMediaStoreDeleteEntries = mediaStoreEntries
                pendingMediaStoreActionIsTrash = false
                _mediaStoreDeleteRequests.tryEmit(sender)
              } else {
                errorHandler.report(directRes.error)
              }
            }
            is NovaResult.Loading -> Unit
          }
        }

        if (deletedCount > 0) {
          favoritesRepository?.onEntriesDeleted(deletedEntries)
          recentFilesRepository?.onEntriesDeleted(deletedEntries)
          clearSelection()
          analyzerRepository.invalidateAnalysis()
          categoryRepository.refreshIfNeeded(force = true)
          refresh(force = false)
          val freedLabel = if (expectedReclaimed > 0L) " (~${ByteFormatter.format(expectedReclaimed)} freed)" else ""
          _messages.tryEmit("Permanently deleted $deletedCount item(s)$freedLabel")
        }
      } finally {
        isDeleting.value = false
      }
    }
  }

  fun onMediaStoreDeleteCompleted(confirmed: Boolean) {
    val pending = pendingMediaStoreDeleteEntries
    val wasTrash = pendingMediaStoreActionIsTrash
    pendingMediaStoreDeleteEntries = emptyList()
    pendingMediaStoreActionIsTrash = false
    if (confirmed) {
      clearSelection()
      analyzerRepository.invalidateAnalysis()
      viewModelScope.launch {
        if (wasTrash && pending.isNotEmpty()) {
          val count = trashRepository?.completeMediaStoreTrashConsent(pending, true) ?: pending.size
          _messages.tryEmit("Moved $count media file(s) to Trash")
        } else {
          _messages.tryEmit("Permanently deleted selected media files")
        }
        if (pending.isNotEmpty()) {
          favoritesRepository?.onEntriesDeleted(pending)
          recentFilesRepository?.onEntriesDeleted(pending)
        }
        categoryRepository.refreshIfNeeded(force = true)
        refresh(force = false)
      }
    } else if (pending.isNotEmpty()) {
      _messages.tryEmit(if (wasTrash) "Move to Trash cancelled" else "Delete cancelled")
    }
  }

  fun dismissDialog() {
    activeDialog.value = null
  }

  private fun buildCleanupSections(snap: StorageAnalysisSnapshot): List<CleanupSectionSummary> {
    val dupCandidates = snap.duplicateGroups.flatMap { group ->
      val sorted = group.items.sortedByDescending { it.entry.lastModifiedMillis }
      sorted.drop(1).map { item ->
        CleanupCandidateItem(
          id = "dup_${item.entry.uri}",
          kind = CleanupCategoryKind.DUPLICATES,
          entry = item.entry,
          subtitle = "Duplicate of ${sorted.first().entry.name} • ${ByteFormatter.format(item.entry.sizeBytes)}",
          reclaimableBytes = item.entry.sizeBytes,
        )
      }
    }

    val largeCandidates = AnalyzerCatalogHelper.filterLargeFiles(
      items = snap.allAnalyzedItems,
      minBytes = LargeFileThresholdPreset.MB_100.minBytes,
    ).take(40).map { item ->
      CleanupCandidateItem(
        id = "large_${item.entry.uri}",
        kind = CleanupCategoryKind.LARGE_FILES,
        entry = item.entry,
        subtitle = "${ByteFormatter.format(item.entry.sizeBytes)} • ${item.displayLocation}",
        reclaimableBytes = item.entry.sizeBytes,
      )
    }

    val oldCandidates = AnalyzerCatalogHelper.filterOldFiles(
      items = snap.allAnalyzedItems,
      olderThanDays = 90,
    ).take(40).map { item ->
      CleanupCandidateItem(
        id = "old_${item.entry.uri}",
        kind = CleanupCategoryKind.OLD_FILES,
        entry = item.entry,
        subtitle = "${ByteFormatter.format(item.entry.sizeBytes)} • ${item.displayLocation}",
        reclaimableBytes = item.entry.sizeBytes,
      )
    }

    val emptyCandidates = snap.emptyFolders.map { folder ->
      CleanupCandidateItem(
        id = "empty_${folder.entry.uri}",
        kind = CleanupCategoryKind.EMPTY_FOLDERS,
        entry = folder.entry,
        subtitle = folder.displayPath,
        reclaimableBytes = 0L,
      )
    }

    val archiveCandidates = snap.allAnalyzedItems
      .filter { AnalyzerCatalogHelper.classifyCategory(it.entry) == AnalyzerCategory.ARCHIVES }
      .sortedByDescending { it.entry.sizeBytes }
      .take(40)
      .map { item ->
        CleanupCandidateItem(
          id = "arc_${item.entry.uri}",
          kind = CleanupCategoryKind.ARCHIVES,
          entry = item.entry,
          subtitle = "${ByteFormatter.format(item.entry.sizeBytes)} • ${item.displayLocation}",
          reclaimableBytes = item.entry.sizeBytes,
        )
      }

    return listOf(
      CleanupSectionSummary(
        kind = CleanupCategoryKind.DUPLICATES,
        description = if (snap.duplicateScanCompleted) {
          "Verified duplicate copies (keeping 1 newest copy per group)"
        } else {
          "Run duplicate scan in the Duplicates tab to detect identical files"
        },
        items = dupCandidates,
      ),
      CleanupSectionSummary(
        kind = CleanupCategoryKind.LARGE_FILES,
        description = "Accessible files larger than 100 MB",
        items = largeCandidates,
      ),
      CleanupSectionSummary(
        kind = CleanupCategoryKind.OLD_FILES,
        description = "Files not modified in over 90 days (modified date != last opened)",
        items = oldCandidates,
      ),
      CleanupSectionSummary(
        kind = CleanupCategoryKind.EMPTY_FOLDERS,
        description = "Empty directories inside App Workspace & authorized SAF folders",
        items = emptyCandidates,
      ),
      CleanupSectionSummary(
        kind = CleanupCategoryKind.ARCHIVES,
        description = "Compressed packages that may already be extracted",
        items = archiveCandidates,
      ),
    )
  }

  private data class BaseSnapshot(
    val volumes: NovaResult<List<StorageVolumeSummary>>,
    val caps: StorageCapabilitySnapshot,
    val permissionSnapshot: StoragePermissionSnapshot,
    val analysis: StorageAnalysisSnapshot,
    val progress: AnalyzerScanProgress?,
  )

  private data class LargeFilterConfig(
    val preset: LargeFileThresholdPreset,
    val customMb: Long,
    val categoryFilter: AnalyzerCategory?,
    val sortDesc: Boolean,
  )

  private data class OldFilterConfig(
    val preset: OldFileAgePreset,
    val customDays: Int,
    val fromMillis: Long?,
    val toMillis: Long?,
  )

  private data class InteractionSnapshot(
    val activeTab: StorageAnalyzerTab,
    val selectedChartCategory: AnalyzerCategory?,
    val selectedMap: Map<Uri, BrowseEntry>,
    val isDeleting: Boolean,
    val activeDialog: StorageDialogState?,
  )
}
