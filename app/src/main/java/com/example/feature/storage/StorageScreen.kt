package com.example.feature.storage

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.analyzer.AnalyzerCategory
import com.example.core.analyzer.AnalyzerScanProgress
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.storage.MediaCategory
import com.example.core.storage.StorageVolumeKind
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaFilterChip
import com.example.core.ui.components.NovaOutlinedButton
import com.example.core.ui.components.NovaStorageUsageCard
import com.example.core.ui.components.NovaTopBar
import com.example.feature.explorer.ConfirmDeleteDialog
import com.example.feature.explorer.ConfirmUnsupportedPermanentDeleteDialog
import com.example.feature.explorer.FilePropertiesDialog
import com.example.feature.permissions.StoragePermissionStatusBanner
import com.example.ui.theme.NovaTheme

@Composable
fun StorageScreen(
  uiState: StorageUiState,
  viewModel: StorageViewModel,
  onNavigateBack: () -> Unit,
  onOpenEntry: (BrowseEntry, List<BrowseEntry>) -> Unit,
  onOpenCategory: (MediaCategory) -> Unit,
  onShareEntries: (List<BrowseEntry>) -> Unit,
  onOpenTrash: () -> Unit = {},
  onRequestFullStorageAccess: () -> Unit = {},
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val safLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree(),
  ) { uri ->
    if (uri != null) {
      viewModel.onSafTreeSelected(uri)
    }
  }

  val mediaDeleteLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    viewModel.onMediaStoreDeleteCompleted(result.resultCode == Activity.RESULT_OK)
  }

  LaunchedEffect(viewModel) {
    viewModel.messages.collect { msg -> onShowMessage(msg) }
  }

  LaunchedEffect(viewModel) {
    viewModel.mediaStoreDeleteRequests.collect { sender ->
      mediaDeleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, viewModel) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshIfStale()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  BackHandler(enabled = uiState.isSelectionMode || uiState.activeTab != StorageAnalyzerTab.OVERVIEW) {
    when {
      uiState.isSelectionMode -> viewModel.clearSelection()
      uiState.activeTab != StorageAnalyzerTab.OVERVIEW -> viewModel.selectTab(StorageAnalyzerTab.OVERVIEW)
    }
  }

  var overflowExpanded by remember { mutableStateOf(false) }

  Column(modifier = modifier.fillMaxSize()) {
    if (uiState.isSelectionMode) {
      NovaTopBar(
        title = "${uiState.selectedEntries.size} selected",
        subtitle = "${ByteFormatter.format(uiState.selectedTotalBytes)} total",
        isSelectionMode = true,
        onNavigateBack = viewModel::clearSelection,
      )
    } else {
      NovaTopBar(
        title = stringResource(R.string.storage_title),
        onNavigateBack = onNavigateBack,
        actions = {
          Box {
            IconButton(
              onClick = { overflowExpanded = true },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("storage_overflow_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.cd_more_options),
                tint = MaterialTheme.colorScheme.onSurface,
              )
            }
            DropdownMenu(
              expanded = overflowExpanded,
              onDismissRequest = { overflowExpanded = false },
            ) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.trash_title)) },
                leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                modifier = Modifier.testTag("storage_trash_button"),
                onClick = {
                  overflowExpanded = false
                  onOpenTrash()
                },
              )
              DropdownMenuItem(
                text = { Text("Authorize Storage Folder") },
                leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                modifier = Modifier.testTag("storage_authorize_saf_button"),
                onClick = {
                  overflowExpanded = false
                  safLauncher.launch(null)
                },
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.home_refresh)) },
                leadingIcon = { Icon(Icons.Outlined.Refresh, contentDescription = null) },
                modifier = Modifier.testTag("storage_refresh_button"),
                onClick = {
                  overflowExpanded = false
                  viewModel.refresh(force = true)
                },
              )
            }
          }
        },
      )
    }

    Column(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .padding(horizontal = NovaTheme.spacing.screenHorizontal)
        .padding(top = NovaTheme.spacing.xs),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 820.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          items(StorageAnalyzerTab.entries) { tab ->
            NovaFilterChip(
              selected = uiState.activeTab == tab,
              label = tab.label,
              onClick = { viewModel.selectTab(tab) },
              modifier = Modifier.testTag("storage_tab_${tab.name.lowercase()}"),
            )
          }
        }

        uiState.scanProgress?.let { progress ->
          AnalyzerProgressBanner(
            progress = progress,
            onCancel = viewModel::cancelScan,
          )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          when (uiState.activeTab) {
            StorageAnalyzerTab.OVERVIEW -> OverviewTabContent(
              uiState = uiState,
              onRefresh = { viewModel.refresh(force = true) },
              onAuthorizeSaf = { safLauncher.launch(null) },
              onRequestFullStorageAccess = onRequestFullStorageAccess,
              onSelectChartCategory = viewModel::selectChartCategory,
              onOpenCategory = { analyzerCat ->
                val linked = analyzerCat.linkedMediaCategory
                if (linked != null) {
                  onOpenCategory(linked)
                } else {
                  viewModel.setLargeCategoryFilter(AnalyzerCategory.OTHER)
                  viewModel.selectTab(StorageAnalyzerTab.LARGE_FILES)
                }
              },
              onManageLargeFiles = { viewModel.selectTab(StorageAnalyzerTab.LARGE_FILES) },
            )
            StorageAnalyzerTab.LARGE_FILES -> LargeFilesSection(
              items = uiState.largeFiles,
              activePreset = uiState.largeThresholdPreset,
              customMinMb = uiState.customLargeMinMb,
              activeCategoryFilter = uiState.largeCategoryFilter,
              sortDescending = uiState.largeSortDescending,
              selectedMap = uiState.selectedEntriesMap,
              onSelectPreset = viewModel::setLargeThresholdPreset,
              onSelectCategoryFilter = viewModel::setLargeCategoryFilter,
              onToggleSort = viewModel::toggleLargeSortDirection,
              onToggleSelect = viewModel::toggleSelection,
              onOpenEntry = { entry ->
                onOpenEntry(entry, uiState.largeFiles.map { it.entry })
              },
              onShareEntry = { entry -> onShareEntries(listOf(entry)) },
              onInspectProperties = viewModel::inspectProperties,
              onDeleteEntry = { entry -> viewModel.requestDelete(listOf(entry)) },
            )
            StorageAnalyzerTab.DUPLICATES -> DuplicatesSection(
              groups = uiState.analysisSnapshot.duplicateGroups,
              scanCompleted = uiState.analysisSnapshot.duplicateScanCompleted,
              skippedCount = uiState.analysisSnapshot.duplicateSkippedCount,
              isScanning = uiState.isScanning,
              selectedMap = uiState.selectedEntriesMap,
              onRunDuplicateScan = viewModel::runDuplicateScan,
              onSelectExtras = viewModel::selectDuplicateExtras,
              onCompareGroup = viewModel::openDuplicateCompare,
              onToggleSelect = viewModel::toggleSelection,
              onOpenEntry = { entry -> onOpenEntry(entry, listOf(entry)) },
              onInspectProperties = viewModel::inspectProperties,
            )
            StorageAnalyzerTab.OLD_FILES -> OldFilesSection(
              items = uiState.oldFiles,
              activePreset = uiState.oldAgePreset,
              customDays = uiState.customOldDays,
              selectedMap = uiState.selectedEntriesMap,
              onSelectPreset = viewModel::setOldAgePreset,
              onToggleSelect = viewModel::toggleSelection,
              onOpenEntry = { entry ->
                onOpenEntry(entry, uiState.oldFiles.map { it.entry })
              },
              onShareEntry = { entry -> onShareEntries(listOf(entry)) },
              onInspectProperties = viewModel::inspectProperties,
              onDeleteEntry = { entry -> viewModel.requestDelete(listOf(entry)) },
            )
            StorageAnalyzerTab.EMPTY_FOLDERS -> EmptyFoldersSection(
              folders = uiState.analysisSnapshot.emptyFolders,
              selectedMap = uiState.selectedEntriesMap,
              onToggleSelect = viewModel::toggleSelection,
              onSelectAllEmpty = {
                viewModel.selectEntries(uiState.analysisSnapshot.emptyFolders.map { it.entry })
              },
              onDeleteSelectedEmpty = {
                viewModel.requestDelete(uiState.selectedEntries)
              },
            )
            StorageAnalyzerTab.CLEANUP -> CleanupAssistantSection(
              sections = uiState.cleanupSections,
              estimatedReclaimableBytes = uiState.estimatedReclaimableBytes,
              selectedMap = uiState.selectedEntriesMap,
              selectedTotalBytes = uiState.selectedTotalBytes,
              onToggleSelect = viewModel::toggleSelection,
              onSelectSectionItems = viewModel::selectEntries,
              onReviewCleanup = viewModel::openCleanupReview,
              onRunDuplicateScan = viewModel::runDuplicateScan,
            )
          }
        }
      }
    }

    if (uiState.isSelectionMode && uiState.activeTab != StorageAnalyzerTab.EMPTY_FOLDERS) {
      SelectionActionFooter(
        selectedEntries = uiState.selectedEntries,
        selectedTotalBytes = uiState.selectedTotalBytes,
        isDeleting = uiState.isDeleting,
        onShare = { onShareEntries(uiState.selectedEntries.filterNot { it.isDirectory }) },
        onDelete = { viewModel.requestDelete(uiState.selectedEntries) },
      )
    }
  }

  when (val dlg = uiState.activeDialog) {
    is StorageDialogState.ConfirmDelete -> ConfirmDeleteDialog(
      entries = dlg.entries,
      onConfirm = { viewModel.confirmDelete(dlg.entries) },
      onDismiss = viewModel::dismissDialog,
    )
    is StorageDialogState.ConfirmPermanentDeleteFallback -> ConfirmUnsupportedPermanentDeleteDialog(
      candidates = dlg.candidates,
      onConfirmPermanentDelete = {
        viewModel.confirmPermanentDeleteFallback(dlg.candidates.map { it.entry })
      },
      onDismiss = viewModel::dismissDialog,
    )
    is StorageDialogState.Properties -> FilePropertiesDialog(
      info = dlg.info,
      onDismiss = viewModel::dismissDialog,
    )
    is StorageDialogState.CompareDuplicates -> DuplicateCompareDialog(
      group = dlg.group,
      selectedMap = uiState.selectedEntriesMap,
      onToggleSelect = viewModel::toggleSelection,
      onSelectExtras = {
        viewModel.selectDuplicateExtras(dlg.group)
        viewModel.dismissDialog()
      },
      onDismiss = viewModel::dismissDialog,
    )
    StorageDialogState.CustomLargeThreshold -> CustomLargeThresholdDialog(
      currentMinMb = uiState.customLargeMinMb,
      onConfirm = viewModel::applyCustomLargeThresholdMb,
      onDismiss = viewModel::dismissDialog,
    )
    StorageDialogState.CustomOldDateRange -> CustomOldDateRangeDialog(
      currentDays = uiState.customOldDays,
      currentFromMillis = uiState.customDateFromMillis,
      currentToMillis = uiState.customDateToMillis,
      onConfirm = viewModel::applyCustomOldDaysOrRange,
      onDismiss = viewModel::dismissDialog,
    )
    is StorageDialogState.CleanupReview -> CleanupReviewDialog(
      entries = dlg.entries,
      totalBytes = dlg.totalBytes,
      onConfirmDelete = { viewModel.confirmDelete(dlg.entries) },
      onDismiss = viewModel::dismissDialog,
    )
    null -> Unit
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewTabContent(
  uiState: StorageUiState,
  onRefresh: () -> Unit,
  onAuthorizeSaf: () -> Unit,
  onRequestFullStorageAccess: () -> Unit,
  onSelectChartCategory: (AnalyzerCategory?) -> Unit,
  onOpenCategory: (AnalyzerCategory) -> Unit,
  onManageLargeFiles: () -> Unit,
) {
  val snap = uiState.analysisSnapshot
  val primaryVolume = uiState.volumes.firstOrNull {
    it.kind == StorageVolumeKind.INTERNAL_SHARED
  } ?: uiState.volumes.firstOrNull()

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(bottom = NovaTheme.spacing.xxl),
    verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sectionGap),
  ) {
    uiState.permissionSnapshot?.let { permSnap ->
      if (!permSnap.isGranted) {
        StoragePermissionStatusBanner(
          snapshot = permSnap,
          onGrantClick = onRequestFullStorageAccess,
        )
      }
    }

    StorageCategoryDonutSection(
      breakdowns = snap.categoryBreakdowns,
      analyzedTotalBytes = snap.analyzedTotalBytes,
      analyzedFileCount = snap.analyzedFileCount,
      selectedCategory = uiState.selectedChartCategory,
      onSelectChartSlice = onSelectChartCategory,
      onOpenCategory = onOpenCategory,
      deviceUsedPercentage = primaryVolume?.usedPercentage,
      onManageLargeFiles = onManageLargeFiles,
    )

    Text(
      text = stringResource(R.string.storage_volumes_header),
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
    )

    if (uiState.volumes.isEmpty()) {
      NovaStorageUsageCard(
        volume = null,
        isLoading = uiState.isLoading,
        onRefresh = onRefresh,
      )
    } else {
      uiState.volumes.forEach { volume ->
        NovaStorageUsageCard(
          volume = volume,
          isLoading = uiState.isLoading,
          onRefresh = if (volume == primaryVolume) onRefresh else null,
        )
      }
    }

    NovaCard(modifier = Modifier.fillMaxWidth()) {
      Text(
        text = "Accessible Storage vs. System Storage",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(6.dp))
      val deviceUsedLabel = primaryVolume?.let { ByteFormatter.format(it.usedBytes) } ?: "Unavailable"
      Text(
        text = "Device Used: $deviceUsedLabel • Analyzed Accessible Files: ${ByteFormatter.format(snap.analyzedTotalBytes)} (${snap.analyzedFileCount} files, ${snap.scannedSafTreeCount} SAF tree(s))",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (snap.isPartialAnalysis) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top) {
          Icon(
            imageVector = Icons.Filled.Info,
            contentDescription = null,
            tint = NovaTheme.surface.warningTint,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
              text = if (uiState.permissionSnapshot?.isGranted == true) {
                "OS-Protected Areas Excluded"
              } else {
                "Partial Storage Analysis (Limited Access)"
              },
              style = MaterialTheme.typography.labelMedium,
              color = NovaTheme.surface.warningTint,
            )
            snap.incompleteReasons.forEach { reason ->
              Text(
                text = "• $reason",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (uiState.permissionSnapshot?.isGranted != true) {
            NovaOutlinedButton(
              text = "Grant Full Access",
              icon = Icons.Filled.Info,
              onClick = onRequestFullStorageAccess,
            )
          }
          NovaOutlinedButton(
            text = "Authorize SAF Folder",
            icon = Icons.Filled.CreateNewFolder,
            onClick = onAuthorizeSaf,
          )
        }
      }
    }

    uiState.capabilities?.let { caps ->
      Text(
        text = stringResource(R.string.storage_capabilities_header),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      NovaCard(
        modifier = Modifier.fillMaxWidth(),
        elevated = true,
      ) {
        CapabilityRow("Android API Level", "API ${caps.apiLevel}")
        CapabilityRow("Scoped Storage", if (caps.scopedStorageEnforced) "Enforced (API 29+)" else "Legacy Compat")
        CapabilityRow("Photo Picker", if (caps.photoPickerAvailable) "Available" else "SAF Fallback")
        CapabilityRow("SAF DocumentFile", "Active (${caps.persistedSafTreeCount} tree grants)")
        CapabilityRow("Permission Posture", caps.leastPrivilegeStatus.label)
      }
    }
  }
}

@Composable
private fun AnalyzerProgressBanner(
  progress: AnalyzerScanProgress,
  onCancel: () -> Unit,
) {
  NovaCard(
    modifier = Modifier.fillMaxWidth(),
    elevated = true,
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = progress.phaseLabel,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = progress.detail,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      TextButton(onClick = onCancel) {
        Text("Cancel")
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    val fraction = progress.fraction
    if (fraction != null) {
      LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(CircleShape),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        strokeCap = StrokeCap.Round,
      )
    } else {
      LinearProgressIndicator(
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(CircleShape),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        strokeCap = StrokeCap.Round,
      )
    }
  }
}

@Composable
private fun SelectionActionFooter(
  selectedEntries: List<BrowseEntry>,
  selectedTotalBytes: Long,
  isDeleting: Boolean,
  onShare: () -> Unit,
  onDelete: () -> Unit,
) {
  val hasFiles = selectedEntries.any { !it.isDirectory }
  Surface(
    modifier = Modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${selectedEntries.size} item(s) • ${ByteFormatter.format(selectedTotalBytes)}",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (hasFiles) {
            NovaOutlinedButton(
              text = "Share",
              icon = Icons.Outlined.Share,
              onClick = onShare,
              enabled = !isDeleting,
            )
          }
          NovaOutlinedButton(
            text = if (isDeleting) "Deleting…" else "Delete",
            icon = Icons.Filled.DeleteSweep,
            onClick = onDelete,
            enabled = !isDeleting,
            isDestructive = true,
          )
        }
      }
    }
  }
}

@Composable
private fun CapabilityRow(label: String, value: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(34.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
