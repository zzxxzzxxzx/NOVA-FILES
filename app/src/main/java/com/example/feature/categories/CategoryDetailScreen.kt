package com.example.feature.categories

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.archive.ArchiveFormatDetector
import com.example.core.categories.ApkMetadata
import com.example.core.categories.ArchiveFormatInfo
import com.example.core.categories.CategoryItem
import com.example.core.categories.CategorySortOption
import com.example.core.categories.DateRangeFilter
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.ByteFormatter
import com.example.core.storage.FileViewMode
import com.example.core.storage.MediaCategory
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaFilterChip
import com.example.core.ui.components.NovaIconActionButton
import com.example.core.ui.components.NovaLoadingIndicator
import com.example.core.ui.components.NovaPrimaryButton
import com.example.core.ui.components.NovaSearchBar
import com.example.core.ui.components.NovaTopBar
import com.example.core.ui.components.solidBadgeTint
import com.example.feature.explorer.ConfirmDeleteDialog
import com.example.feature.explorer.ConfirmUnsupportedPermanentDeleteDialog
import com.example.feature.explorer.FilePropertiesDialog
import com.example.ui.theme.NovaTheme

@Composable
fun CategoryDetailScreen(
  uiState: CategoryDetailUiState,
  viewModel: CategoryDetailViewModel,
  onNavigateBack: () -> Unit,
  onOpenViewer: (BrowseEntry, List<BrowseEntry>) -> Unit,
  onOpenArchive: (BrowseEntry) -> Unit,
  onOpenExternal: (BrowseEntry) -> Unit,
  onInstallApk: (BrowseEntry) -> Unit,
  onShareEntries: (List<BrowseEntry>) -> Unit,
  onNavigateToLocation: (List<BrowseLocation>) -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current

  val safLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree(),
  ) { uri: Uri? ->
    uri?.let(viewModel::onSafTreeSelected)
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

  BackHandler(enabled = uiState.isSelectionMode || uiState.selectedAudioGroupKey != null) {
    when {
      uiState.isSelectionMode -> viewModel.clearSelection()
      uiState.selectedAudioGroupKey != null -> viewModel.selectAudioGroup(null)
    }
  }

  val onGoToLocation: (BrowseEntry) -> Unit = { entry ->
    val crumbs = viewModel.resolveParentBreadcrumbs(entry)
    if (crumbs != null) {
      onNavigateToLocation(crumbs)
    } else {
      onShowMessage("Location is managed by scoped MediaStore (${entry.locationLabel.ifBlank { "Device Media" }})")
    }
  }

  val onOpenItem: (CategoryItem, List<CategoryItem>) -> Unit = { item, peerItems ->
    if (ArchiveFormatDetector.isKnownArchive(item.entry)) {
      onOpenArchive(item.entry)
    } else {
      onOpenViewer(item.entry, peerItems.map { it.entry })
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    if (uiState.isSelectionMode) {
      NovaTopBar(
        title = "${uiState.selectedUris.size} selected",
        subtitle = ByteFormatter.format(uiState.selectedItems.sumOf { it.entry.sizeBytes }),
        onNavigateBack = viewModel::clearSelection,
        actions = {
          NovaIconActionButton(
            icon = if (uiState.areAllSelectedFavorited) Icons.Filled.Star else Icons.Outlined.StarOutline,
            contentDescription = if (uiState.areAllSelectedFavorited) {
              stringResource(R.string.action_remove_favorite)
            } else {
              stringResource(R.string.action_add_favorite)
            },
            onClick = { viewModel.toggleSelectionFavorite(uiState.selectedItems.map { it.entry }) },
          )
          NovaIconActionButton(
            icon = Icons.Filled.SelectAll,
            contentDescription = stringResource(R.string.browse_select_all),
            onClick = {
              if (uiState.allSelected) viewModel.clearSelection() else viewModel.selectAll()
            },
          )
          NovaIconActionButton(
            icon = Icons.Filled.Share,
            contentDescription = stringResource(R.string.action_share),
            onClick = { onShareEntries(uiState.selectedItems.map { it.entry }) },
          )
          NovaIconActionButton(
            icon = Icons.Filled.DeleteOutline,
            contentDescription = stringResource(R.string.action_delete),
            onClick = { viewModel.requestDelete(uiState.selectedItems.map { it.entry }) },
          )
        },
      )
    } else {
      val summarySubtitle = "${uiState.items.size} file(s) • ${ByteFormatter.format(uiState.totalVisibleBytes)}"
      NovaTopBar(
        title = uiState.category.label,
        subtitle = summarySubtitle,
        onNavigateBack = onNavigateBack,
        actions = {
          if (uiState.category == MediaCategory.IMAGES) {
            NovaIconActionButton(
              icon = Icons.Filled.CalendarMonth,
              contentDescription = "Group by date",
              onClick = viewModel::toggleGroupByDate,
            )
          }
          if (uiState.category == MediaCategory.VIDEO) {
            val nextMode = if (uiState.viewMode == FileViewMode.GRID) FileViewMode.LIST else FileViewMode.GRID
            NovaIconActionButton(
              icon = if (uiState.viewMode == FileViewMode.GRID) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
              contentDescription = if (nextMode == FileViewMode.LIST) stringResource(R.string.cd_list_view) else stringResource(R.string.cd_grid_view),
              onClick = { viewModel.setViewMode(nextMode) },
            )
          }
          SortMenuButton(
            category = uiState.category,
            activeSort = uiState.sortOption,
            onSelectSort = viewModel::setSortOption,
          )
          NovaIconActionButton(
            icon = Icons.Filled.Refresh,
            contentDescription = stringResource(R.string.home_refresh),
            onClick = viewModel::refresh,
          )
        },
      )
    }

    if (uiState.isScanning || uiState.isDeleting) {
      LinearProgressIndicator(
        modifier = Modifier.fillMaxWidth(),
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      )
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = NovaTheme.spacing.screenHorizontal),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 920.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        NovaSearchBar(
          query = uiState.searchQuery,
          onQueryChange = viewModel::onSearchQueryChange,
          placeholder = "Search ${uiState.category.label.lowercase()} by name or extension…",
          modifier = Modifier.testTag("category_detail_search_bar"),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(DateRangeFilter.entries) { filter ->
            NovaFilterChip(
              selected = uiState.dateFilter == filter,
              label = filter.label,
              onClick = { viewModel.setDateFilter(filter) },
            )
          }
          item {
            NovaFilterChip(
              selected = false,
              label = "Authorize Folder",
              onClick = { safLauncher.launch(null) },
              leadingIcon = {
                Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
              },
            )
          }
        }

        when {
          uiState.isScanning && uiState.items.isEmpty() -> {
            NovaLoadingIndicator(label = "Scanning ${uiState.category.label.lowercase()}…")
          }
          uiState.items.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(24.dp),
              ) {
                NovaEmptyState(
                  icon = Icons.Filled.FolderOpen,
                  title = "No ${uiState.category.label.lowercase()} found",
                  description = "No accessible files matched in MediaStore, App Workspace, or authorized SAF folders. Authorize a folder (e.g., Downloads, Pictures, Documents) to include more files.",
                )
                NovaPrimaryButton(
                  text = stringResource(R.string.browse_grant_saf),
                  onClick = { safLauncher.launch(null) },
                  icon = Icons.Filled.CreateNewFolder,
                )
              }
            }
          }
          else -> {
            when (uiState.category) {
              MediaCategory.IMAGES -> ImagesGalleryContent(
                items = uiState.items,
                groupedImages = uiState.groupedImages,
                groupByDate = uiState.groupByDate,
                selectedUris = uiState.selectedUris,
                favoriteKeys = uiState.favoriteKeys,
                isSelectionMode = uiState.isSelectionMode,
                showExtensions = uiState.showFileExtensions,
                onOpenItem = { item -> onOpenItem(item, uiState.items) },
                onToggleSelect = viewModel::toggleSelection,
                onLongPressItem = viewModel::enterSelectionWith,
                onToggleFavorite = viewModel::toggleFavorite,
                onShareItem = { onShareEntries(listOf(it)) },
                onDeleteItem = { viewModel.requestDelete(listOf(it)) },
                onInspectProperties = viewModel::inspectProperties,
                onGoToLocation = onGoToLocation,
              )
              MediaCategory.VIDEO -> VideoLibraryContent(
                items = uiState.items,
                viewMode = uiState.viewMode,
                selectedUris = uiState.selectedUris,
                favoriteKeys = uiState.favoriteKeys,
                isSelectionMode = uiState.isSelectionMode,
                showExtensions = uiState.showFileExtensions,
                loadThumbnail = viewModel::loadVideoThumbnail,
                onOpenItem = { item -> onOpenItem(item, uiState.items) },
                onToggleSelect = viewModel::toggleSelection,
                onLongPressItem = viewModel::enterSelectionWith,
                onToggleFavorite = viewModel::toggleFavorite,
                onShareItem = { onShareEntries(listOf(it)) },
                onDeleteItem = { viewModel.requestDelete(listOf(it)) },
                onInspectProperties = viewModel::inspectProperties,
                onGoToLocation = onGoToLocation,
              )
              MediaCategory.AUDIO -> AudioLibraryContent(
                uiState = uiState,
                onSelectTab = viewModel::setAudioTab,
                onSelectGroup = viewModel::selectAudioGroup,
                loadArtwork = viewModel::loadAudioArtwork,
                onOpenTrack = { track, playlist -> onOpenItem(track, playlist) },
                onToggleSelect = viewModel::toggleSelection,
                onLongPressItem = viewModel::enterSelectionWith,
                onToggleFavorite = viewModel::toggleFavorite,
                onShareItem = { onShareEntries(listOf(it)) },
                onDeleteItem = { viewModel.requestDelete(listOf(it)) },
                onInspectProperties = viewModel::inspectProperties,
                onGoToLocation = onGoToLocation,
              )
              MediaCategory.DOCUMENTS -> DocumentsContent(
                items = uiState.items,
                activeFilter = uiState.docFilter,
                selectedUris = uiState.selectedUris,
                favoriteKeys = uiState.favoriteKeys,
                isSelectionMode = uiState.isSelectionMode,
                showExtensions = uiState.showFileExtensions,
                onSelectFilter = viewModel::setDocFilter,
                onOpenItem = { item -> onOpenItem(item, uiState.items) },
                onToggleSelect = viewModel::toggleSelection,
                onLongPressItem = viewModel::enterSelectionWith,
                onToggleFavorite = viewModel::toggleFavorite,
                onShareItem = { onShareEntries(listOf(it)) },
                onDeleteItem = { viewModel.requestDelete(listOf(it)) },
                onInspectProperties = viewModel::inspectProperties,
                onGoToLocation = onGoToLocation,
              )
              MediaCategory.APK_FILES -> ApkLibraryContent(
                items = uiState.items,
                selectedUris = uiState.selectedUris,
                favoriteKeys = uiState.favoriteKeys,
                isSelectionMode = uiState.isSelectionMode,
                loadApkMetadata = viewModel::loadApkMetadata,
                onInspectApk = viewModel::inspectApk,
                onInstallApk = onInstallApk,
                onToggleSelect = viewModel::toggleSelection,
                onLongPressItem = viewModel::enterSelectionWith,
                onToggleFavorite = viewModel::toggleFavorite,
                onShareItem = { onShareEntries(listOf(it)) },
                onDeleteItem = { viewModel.requestDelete(listOf(it)) },
                onInspectProperties = viewModel::inspectProperties,
                onGoToLocation = onGoToLocation,
              )
              MediaCategory.ARCHIVES -> ArchivesLibraryContent(
                items = uiState.items,
                selectedUris = uiState.selectedUris,
                favoriteKeys = uiState.favoriteKeys,
                isSelectionMode = uiState.isSelectionMode,
                showExtensions = uiState.showFileExtensions,
                onInspectArchive = { item -> onOpenArchive(item.entry) },
                onToggleSelect = viewModel::toggleSelection,
                onLongPressItem = viewModel::enterSelectionWith,
                onToggleFavorite = viewModel::toggleFavorite,
                onShareItem = { onShareEntries(listOf(it)) },
                onDeleteItem = { viewModel.requestDelete(listOf(it)) },
                onInspectProperties = viewModel::inspectProperties,
                onGoToLocation = onGoToLocation,
              )
              MediaCategory.LARGE_FILES -> LargeFilesContent(
                items = uiState.items,
                activeThreshold = uiState.sizeThreshold,
                selectedUris = uiState.selectedUris,
                favoriteKeys = uiState.favoriteKeys,
                isSelectionMode = uiState.isSelectionMode,
                showExtensions = uiState.showFileExtensions,
                onSelectThreshold = viewModel::setSizeThreshold,
                onOpenItem = { item -> onOpenItem(item, uiState.items) },
                onToggleSelect = viewModel::toggleSelection,
                onLongPressItem = viewModel::enterSelectionWith,
                onToggleFavorite = viewModel::toggleFavorite,
                onShareItem = { onShareEntries(listOf(it)) },
                onDeleteItem = { viewModel.requestDelete(listOf(it)) },
                onInspectProperties = viewModel::inspectProperties,
                onGoToLocation = onGoToLocation,
              )
              MediaCategory.RECENTLY_ADDED -> RecentlyAddedContent(
                items = uiState.items,
                selectedUris = uiState.selectedUris,
                favoriteKeys = uiState.favoriteKeys,
                isSelectionMode = uiState.isSelectionMode,
                showExtensions = uiState.showFileExtensions,
                loadVideoThumbnail = viewModel::loadVideoThumbnail,
                loadAudioArtwork = viewModel::loadAudioArtwork,
                onOpenItem = { item -> onOpenItem(item, uiState.items) },
                onToggleSelect = viewModel::toggleSelection,
                onLongPressItem = viewModel::enterSelectionWith,
                onToggleFavorite = viewModel::toggleFavorite,
                onShareItem = { onShareEntries(listOf(it)) },
                onDeleteItem = { viewModel.requestDelete(listOf(it)) },
                onInspectProperties = viewModel::inspectProperties,
                onGoToLocation = onGoToLocation,
              )
            }
          }
        }
      }
    }
  }

  when (val dialog = uiState.activeDialog) {
    is CategoryDialogState.ConfirmDelete -> {
      ConfirmDeleteDialog(
        entries = dialog.entries,
        onConfirm = { viewModel.confirmDelete(dialog.entries) },
        onDismiss = viewModel::dismissDialog,
      )
    }
    is CategoryDialogState.ConfirmPermanentDeleteFallback -> {
      ConfirmUnsupportedPermanentDeleteDialog(
        candidates = dialog.candidates,
        onConfirmPermanentDelete = {
          viewModel.confirmPermanentDeleteFallback(dialog.candidates.map { it.entry })
        },
        onDismiss = viewModel::dismissDialog,
      )
    }
    is CategoryDialogState.Properties -> {
      FilePropertiesDialog(
        info = dialog.info,
        onDismiss = viewModel::dismissDialog,
      )
    }
    is CategoryDialogState.ApkDetails -> {
      ApkPackageInfoDialog(
        item = dialog.item,
        metadata = dialog.metadata,
        onInstall = {
          viewModel.dismissDialog()
          onInstallApk(dialog.item.entry)
        },
        onShare = {
          viewModel.dismissDialog()
          onShareEntries(listOf(dialog.item.entry))
        },
        onDelete = {
          viewModel.dismissDialog()
          viewModel.requestDelete(listOf(dialog.item.entry))
        },
        onDismiss = viewModel::dismissDialog,
      )
    }
    is CategoryDialogState.ArchiveDetails -> {
      ArchiveInfoDialog(
        item = dialog.item,
        info = dialog.info,
        onOpenExternal = {
          viewModel.dismissDialog()
          onOpenExternal(dialog.item.entry)
        },
        onShare = {
          viewModel.dismissDialog()
          onShareEntries(listOf(dialog.item.entry))
        },
        onDismiss = viewModel::dismissDialog,
      )
    }
    null -> Unit
  }
}

@Composable
private fun SortMenuButton(
  category: MediaCategory,
  activeSort: CategorySortOption,
  onSelectSort: (CategorySortOption) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val options = remember(category) {
    if (category == MediaCategory.VIDEO || category == MediaCategory.AUDIO) {
      CategorySortOption.entries
    } else {
      CategorySortOption.entries.filter { it != CategorySortOption.DURATION_DESC }
    }
  }

  Box {
    NovaIconActionButton(
      icon = Icons.AutoMirrored.Filled.Sort,
      contentDescription = "Sort",
      onClick = { expanded = true },
    )
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      options.forEach { option ->
        DropdownMenuItem(
          text = {
            Text(
              text = option.label,
              fontWeight = if (option == activeSort) FontWeight.Bold else FontWeight.Normal,
            )
          },
          onClick = {
            expanded = false
            onSelectSort(option)
          },
        )
      }
    }
  }
}

@Composable
private fun ApkPackageInfoDialog(
  item: CategoryItem,
  metadata: ApkMetadata,
  onInstall: () -> Unit,
  onShare: () -> Unit,
  onDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        val apkTint = NovaTheme.surface.apkTint
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(MaterialTheme.shapes.small)
            .background(solidBadgeTint(apkTint, MaterialTheme.colorScheme.surface)),
          contentAlignment = Alignment.Center,
        ) {
          if (metadata.icon != null) {
            Image(
              bitmap = metadata.icon,
              contentDescription = metadata.appName,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Icon(
              imageVector = if (metadata.isValid) Icons.Filled.Android else Icons.Outlined.WarningAmber,
              contentDescription = null,
              tint = if (metadata.isValid) apkTint else MaterialTheme.colorScheme.error,
            )
          }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = metadata.appName ?: item.entry.name)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!metadata.isValid) {
          Text(
            text = metadata.errorMessage ?: "Invalid or corrupted APK file.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
          )
        } else {
          InfoLine("Package Name", metadata.packageName ?: "Unknown")
          InfoLine("Version", "${metadata.versionName ?: "?"} (code ${metadata.versionCode ?: "?"})")
          metadata.minSdk?.let { min ->
            InfoLine("SDK Compatibility", "Min API $min • Target API ${metadata.targetSdk ?: "?"}")
          }
        }
        InfoLine("File Size", ByteFormatter.format(item.entry.sizeBytes))
        InfoLine("Location", item.displayLocation)
      }
    },
    confirmButton = {
      if (metadata.isValid) {
        TextButton(onClick = onInstall) {
          Text("Install APK")
        }
      } else {
        TextButton(onClick = onDismiss) {
          Text("Close")
        }
      }
    },
    dismissButton = {
      Row {
        TextButton(onClick = onShare) { Text("Share") }
        TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        if (metadata.isValid) {
          TextButton(onClick = onDismiss) { Text("Close") }
        }
      }
    },
  )
}

@Composable
private fun ArchiveInfoDialog(
  item: CategoryItem,
  info: ArchiveFormatInfo,
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = { Text(item.entry.name) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InfoLine("Format", "${info.formatLabel} (${info.extension})")
        InfoLine("Size", ByteFormatter.format(item.entry.sizeBytes))
        InfoLine("Location", item.displayLocation)
        Text(
          text = info.description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      TextButton(onClick = onOpenExternal) {
        Text("Open With")
      }
    },
    dismissButton = {
      Row {
        TextButton(onClick = onShare) { Text("Share") }
        TextButton(onClick = onDismiss) { Text("Close") }
      }
    },
  )
}

@Composable
private fun InfoLine(label: String, value: String) {
  Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
  }
}
