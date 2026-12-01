package com.example.feature.trash

import android.app.Activity
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.storage.BrowseEntryKind
import com.example.core.storage.ByteFormatter
import com.example.core.storage.FileViewMode
import com.example.core.trash.RestoreConflictResolution
import com.example.core.trash.TrashBackend
import com.example.core.trash.TrashItem
import com.example.core.trash.TrashSortOrder
import com.example.core.ui.components.NovaAdaptiveLayoutBox
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaIconActionButton
import com.example.core.ui.components.NovaLoadingIndicator
import com.example.core.ui.components.NovaOutlinedButton
import com.example.core.ui.components.NovaPrimaryButton
import com.example.core.ui.components.NovaSearchBar
import com.example.core.ui.components.NovaTopBar
import com.example.core.ui.components.NovaWindowWidthClass
import com.example.core.ui.components.solidBadgeTint
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme
import java.text.DateFormat
import java.util.Date

@Composable
fun TrashScreen(
  uiState: TrashUiState,
  viewModel: TrashViewModel,
  onNavigateBack: () -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val restoreConsentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    viewModel.onMediaStoreRestoreCompleted(result.resultCode == Activity.RESULT_OK)
  }

  val deleteConsentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    viewModel.onMediaStorePermanentDeleteCompleted(result.resultCode == Activity.RESULT_OK)
  }

  LaunchedEffect(viewModel) {
    viewModel.messages.collect { msg -> onShowMessage(msg) }
  }
  LaunchedEffect(viewModel) {
    viewModel.mediaStoreRestoreRequests.collect { sender ->
      restoreConsentLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }
  }
  LaunchedEffect(viewModel) {
    viewModel.mediaStoreDeleteRequests.collect { sender ->
      deleteConsentLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }
  }

  BackHandler(enabled = uiState.isSelectionMode || uiState.searchQuery.isNotEmpty()) {
    when {
      uiState.isSelectionMode -> viewModel.clearSelection()
      uiState.searchQuery.isNotEmpty() -> viewModel.onSearchQueryChange("")
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    if (uiState.isSelectionMode) {
      NovaTopBar(
        title = "${uiState.selectedIds.size} selected",
        subtitle = ByteFormatter.format(uiState.selectedItems.sumOf { it.totalSizeBytes }),
        onNavigateBack = viewModel::clearSelection,
        actions = {
          NovaIconActionButton(
            icon = Icons.Filled.SelectAll,
            contentDescription = stringResource(R.string.browse_select_all),
            onClick = {
              if (uiState.allSelected) viewModel.clearSelection() else viewModel.selectAll()
            },
            modifier = Modifier.testTag("trash_select_all_button"),
          )
          NovaIconActionButton(
            icon = Icons.Filled.RestoreFromTrash,
            contentDescription = stringResource(R.string.trash_restore),
            onClick = { viewModel.restoreItems(uiState.selectedItems) },
            modifier = Modifier.testTag("trash_selection_restore_button"),
          )
          NovaIconActionButton(
            icon = Icons.Filled.DeleteForever,
            contentDescription = stringResource(R.string.trash_delete_permanently),
            onClick = { viewModel.requestPermanentDelete(uiState.selectedItems) },
            modifier = Modifier.testTag("trash_selection_delete_button"),
          )
        },
      )
    } else {
      val subtitle = if (uiState.totalTrashCount == 0) {
        stringResource(R.string.trash_subtitle_empty)
      } else {
        "${uiState.totalTrashCount} item(s) • ${ByteFormatter.format(uiState.totalTrashBytes)}"
      }
      NovaTopBar(
        title = stringResource(R.string.trash_title),
        subtitle = subtitle,
        onNavigateBack = onNavigateBack,
        actions = {
          TrashSortButton(
            activeSort = uiState.sortOrder,
            onSelectSort = viewModel::setSortOrder,
          )
          val nextMode = if (uiState.viewMode == FileViewMode.LIST) FileViewMode.GRID else FileViewMode.LIST
          NovaIconActionButton(
            icon = if (nextMode == FileViewMode.GRID) Icons.Filled.GridView else Icons.AutoMirrored.Rounded.ViewList,
            contentDescription = if (nextMode == FileViewMode.GRID) stringResource(R.string.cd_grid_view) else stringResource(R.string.cd_list_view),
            onClick = { viewModel.setViewMode(nextMode) },
            modifier = Modifier.testTag("trash_view_mode_button"),
          )
          if (uiState.totalTrashCount > 0) {
            NovaIconActionButton(
              icon = Icons.Filled.DeleteSweep,
              contentDescription = stringResource(R.string.trash_empty_action),
              onClick = viewModel::requestEmptyTrash,
              modifier = Modifier.testTag("trash_empty_button"),
            )
          }
          NovaIconActionButton(
            icon = Icons.Filled.Refresh,
            contentDescription = stringResource(R.string.home_refresh),
            onClick = viewModel::refresh,
            modifier = Modifier.testTag("trash_refresh_button"),
          )
        },
      )
    }

    if (uiState.isBusy) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    NovaAdaptiveLayoutBox { widthClass ->
      val gridColumns = when (widthClass) {
        NovaWindowWidthClass.COMPACT -> 2
        NovaWindowWidthClass.MEDIUM -> 3
        NovaWindowWidthClass.EXPANDED -> 4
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
            .widthIn(max = 880.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (uiState.totalTrashCount > 0 || uiState.searchQuery.isNotEmpty()) {
            NovaSearchBar(
              query = uiState.searchQuery,
              onQueryChange = viewModel::onSearchQueryChange,
              placeholder = stringResource(R.string.trash_search_placeholder),
              modifier = Modifier.testTag("trash_search_bar"),
            )
          }

          AnimatedVisibility(visible = uiState.isSelectionMode) {
            TrashSelectionActionBar(
              selectedCount = uiState.selectedIds.size,
              isBusy = uiState.isBusy,
              onRestore = { viewModel.restoreItems(uiState.selectedItems) },
              onDeleteForever = { viewModel.requestPermanentDelete(uiState.selectedItems) },
            )
          }

          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
              uiState.isLoading && uiState.items.isEmpty() -> {
                NovaLoadingIndicator(label = stringResource(R.string.trash_loading))
              }
              uiState.errorMessage != null && uiState.items.isEmpty() -> {
                NovaEmptyState(
                  icon = Icons.Outlined.ErrorOutline,
                  title = stringResource(R.string.trash_error_title),
                  description = uiState.errorMessage,
                  actionLabel = stringResource(R.string.home_refresh),
                  actionIcon = Icons.Filled.Refresh,
                  onAction = viewModel::refresh,
                )
              }
              uiState.items.isEmpty() -> {
                val isFilteredEmpty = uiState.totalTrashCount > 0 && uiState.searchQuery.isNotBlank()
                NovaEmptyState(
                  icon = Icons.Filled.DeleteOutline,
                  title = if (isFilteredEmpty) {
                    stringResource(R.string.trash_no_search_results_title)
                  } else {
                    stringResource(R.string.trash_empty_title)
                  },
                  description = if (isFilteredEmpty) {
                    stringResource(R.string.trash_no_search_results_desc)
                  } else {
                    stringResource(R.string.trash_empty_desc)
                  },
                )
              }
              uiState.viewMode == FileViewMode.GRID -> {
                LazyVerticalGrid(
                  columns = GridCells.Fixed(gridColumns),
                  modifier = Modifier.fillMaxSize(),
                  contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
                  verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs),
                  horizontalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs),
                ) {
                  items(uiState.items, key = { it.id }) { item ->
                    TrashGridCard(
                      item = item,
                      isSelectionMode = uiState.isSelectionMode,
                      isSelected = item.id in uiState.selectedIds,
                      onClick = {
                        if (uiState.isSelectionMode) {
                          viewModel.toggleSelection(item)
                        } else {
                          viewModel.showItemDetails(item)
                        }
                      },
                      onLongClick = { viewModel.enterSelectionWith(item) },
                      onRestore = { viewModel.restoreItems(listOf(item)) },
                      onDeletePermanently = { viewModel.requestPermanentDelete(listOf(item)) },
                      onDetails = { viewModel.showItemDetails(item) },
                    )
                  }
                }
              }
              else -> {
                LazyColumn(
                  modifier = Modifier.fillMaxSize(),
                  contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
                  verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs),
                ) {
                  items(uiState.items, key = { it.id }) { item ->
                    TrashListRow(
                      item = item,
                      isSelectionMode = uiState.isSelectionMode,
                      isSelected = item.id in uiState.selectedIds,
                      onClick = {
                        if (uiState.isSelectionMode) {
                          viewModel.toggleSelection(item)
                        } else {
                          viewModel.showItemDetails(item)
                        }
                      },
                      onLongClick = { viewModel.enterSelectionWith(item) },
                      onRestore = { viewModel.restoreItems(listOf(item)) },
                      onDeletePermanently = { viewModel.requestPermanentDelete(listOf(item)) },
                      onDetails = { viewModel.showItemDetails(item) },
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  when (val dlg = uiState.activeDialog) {
    is TrashDialog.ConfirmPermanentDelete -> {
      val count = dlg.items.size
      val msg = if (count == 1) {
        "Permanently delete \"${dlg.items.first().entry.name}\"? This cannot be undone."
      } else {
        "Permanently delete $count selected items? This cannot be undone."
      }
      AlertDialog(
        onDismissRequest = viewModel::dismissDialog,
        title = { Text(stringResource(R.string.trash_permanent_delete_title)) },
        text = { Text(msg) },
        confirmButton = {
          TextButton(
            onClick = { viewModel.confirmPermanentDelete(dlg.items) },
            modifier = Modifier.testTag("trash_confirm_permanent_delete_button"),
          ) {
            Text(
              text = stringResource(R.string.trash_delete_permanently),
              color = MaterialTheme.colorScheme.error,
            )
          }
        },
        dismissButton = {
          TextButton(onClick = viewModel::dismissDialog) {
            Text(stringResource(R.string.browse_cancel))
          }
        },
      )
    }

    is TrashDialog.ConfirmEmptyTrash -> {
      AlertDialog(
        onDismissRequest = viewModel::dismissDialog,
        title = { Text(stringResource(R.string.trash_empty_confirm_title)) },
        text = {
          Text(
            "Permanently delete all ${dlg.count} item(s) (${ByteFormatter.format(dlg.totalBytes)}) in Trash? This cannot be undone.",
          )
        },
        confirmButton = {
          TextButton(
            onClick = viewModel::confirmEmptyTrash,
            modifier = Modifier.testTag("trash_confirm_empty_button"),
          ) {
            Text(
              text = stringResource(R.string.trash_empty_action),
              color = MaterialTheme.colorScheme.error,
            )
          }
        },
        dismissButton = {
          TextButton(onClick = viewModel::dismissDialog) {
            Text(stringResource(R.string.browse_cancel))
          }
        },
      )
    }

    is TrashDialog.RestoreConflictPrompt -> {
      AlertDialog(
        onDismissRequest = { viewModel.resolveRestoreConflict(RestoreConflictResolution.CANCEL) },
        title = { Text(stringResource(R.string.trash_conflict_title)) },
        text = {
          Text(
            "\"${dlg.conflict.targetName}\" already exists in \"${dlg.conflict.destinationLabel}\". Choose how to restore safely without losing data:",
          )
        },
        confirmButton = {
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { viewModel.resolveRestoreConflict(RestoreConflictResolution.RENAME) }) {
              Text(stringResource(R.string.trash_conflict_keep_both))
            }
            TextButton(onClick = { viewModel.resolveRestoreConflict(RestoreConflictResolution.REPLACE) }) {
              Text(
                text = stringResource(R.string.trash_conflict_replace),
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        },
        dismissButton = {
          TextButton(onClick = { viewModel.resolveRestoreConflict(RestoreConflictResolution.CANCEL) }) {
            Text(stringResource(R.string.browse_cancel))
          }
        },
      )
    }

    is TrashDialog.MissingParentPrompt -> {
      AlertDialog(
        onDismissRequest = { viewModel.resolveMissingParent(false) },
        title = { Text(stringResource(R.string.trash_missing_parent_title)) },
        text = {
          Text(
            "The original location \"${dlg.missing.missingLocation}\" no longer exists. Create or fall back to its authorized folder root to restore \"${dlg.missing.item.entry.name}\"?",
          )
        },
        confirmButton = {
          TextButton(onClick = { viewModel.resolveMissingParent(true) }) {
            Text(stringResource(R.string.trash_restore_anyway))
          }
        },
        dismissButton = {
          TextButton(onClick = { viewModel.resolveMissingParent(false) }) {
            Text(stringResource(R.string.browse_cancel))
          }
        },
      )
    }

    is TrashDialog.ItemDetails -> {
      TrashItemDetailsDialog(
        item = dlg.item,
        onRestore = {
          viewModel.dismissDialog()
          viewModel.restoreItems(listOf(dlg.item))
        },
        onDeletePermanently = {
          viewModel.dismissDialog()
          viewModel.requestPermanentDelete(listOf(dlg.item))
        },
        onDismiss = viewModel::dismissDialog,
      )
    }

    null -> Unit
  }
}

@Composable
private fun TrashSelectionActionBar(
  selectedCount: Int,
  isBusy: Boolean,
  onRestore: () -> Unit,
  onDeleteForever: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = NovaTheme.shapes.card,
    color = NovaTheme.surface.surfacePrimary,
    border = BorderStroke(1.dp, NovaTheme.surface.border),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "$selectedCount selected",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NovaPrimaryButton(
          text = stringResource(R.string.trash_restore),
          icon = Icons.Filled.RestoreFromTrash,
          onClick = onRestore,
          enabled = !isBusy,
          modifier = Modifier.testTag("trash_bar_restore_button"),
        )
        NovaOutlinedButton(
          text = stringResource(R.string.trash_delete_short),
          icon = Icons.Filled.DeleteForever,
          onClick = onDeleteForever,
          enabled = !isBusy,
          modifier = Modifier.testTag("trash_bar_delete_button"),
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrashListRow(
  item: TrashItem,
  isSelectionMode: Boolean,
  isSelected: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onRestore: () -> Unit,
  onDeletePermanently: () -> Unit,
  onDetails: () -> Unit,
) {
  val tokens = NovaTheme.surface
  val borderColor = if (isSelected) tokens.selectedBorder else tokens.border
  val containerColor = if (isSelected) tokens.selectedFill else tokens.surfacePrimary
  val (icon, tint) = trashIconAndColor(item)
  val badgeFill = solidBadgeTint(tint, containerColor)
  val deletedAgo = remember(item.trashedAtMillis) { formatTrashTimestamp(item.trashedAtMillis) }
  val typeText = if (item.entry.isDirectory) {
    if (item.itemCount > 1) "Folder (${item.itemCount} items)" else "Folder"
  } else {
    item.entry.extensionLabel.ifEmpty { item.entry.kind.label }
  }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(NovaTheme.shapes.card)
      .minimumInteractiveComponentSize()
      .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    shape = NovaTheme.shapes.card,
    color = containerColor,
    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(42.dp)
          .clip(NovaTheme.shapes.chip)
          .background(badgeFill),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.size(21.dp),
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = item.entry.name,
          style = MaterialTheme.typography.titleSmall,
          color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "$typeText • ${ByteFormatter.format(item.totalSizeBytes)} • $deletedAgo",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "From: ${item.originalLocation}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (isSelectionMode) {
        Icon(
          imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
          contentDescription = if (isSelected) "Selected" else "Not selected",
          tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(12.dp),
        )
      } else {
        TrashItemOverflowMenu(
          onRestore = onRestore,
          onDeletePermanently = onDeletePermanently,
          onDetails = onDetails,
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrashGridCard(
  item: TrashItem,
  isSelectionMode: Boolean,
  isSelected: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onRestore: () -> Unit,
  onDeletePermanently: () -> Unit,
  onDetails: () -> Unit,
) {
  val tokens = NovaTheme.surface
  val borderColor = if (isSelected) tokens.selectedBorder else tokens.border
  val containerColor = if (isSelected) tokens.selectedFill else tokens.surfacePrimary
  val (icon, tint) = trashIconAndColor(item)
  val badgeFill = solidBadgeTint(tint, containerColor)
  val deletedAgo = remember(item.trashedAtMillis) { formatTrashTimestamp(item.trashedAtMillis) }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(NovaTheme.shapes.card)
      .minimumInteractiveComponentSize()
      .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    shape = NovaTheme.shapes.card,
    color = containerColor,
    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(NovaTheme.shapes.chip)
            .background(badgeFill),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
          )
        }
        if (isSelectionMode) {
          Icon(
            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (isSelected) "Selected" else "Not selected",
            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
          )
        } else {
          TrashItemOverflowMenu(
            onRestore = onRestore,
            onDeletePermanently = onDeletePermanently,
            onDetails = onDetails,
          )
        }
      }
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = item.entry.name,
        style = MaterialTheme.typography.titleSmall,
        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = "${ByteFormatter.format(item.totalSizeBytes)} • $deletedAgo",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = item.originalLocation,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun TrashItemOverflowMenu(
  onRestore: () -> Unit,
  onDeletePermanently: () -> Unit,
  onDetails: () -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    IconButton(
      onClick = { expanded = true },
      modifier = Modifier.minimumInteractiveComponentSize(),
    ) {
      Icon(
        imageVector = Icons.Filled.MoreVert,
        contentDescription = stringResource(R.string.cd_more_options),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      DropdownMenuItem(
        text = { Text(stringResource(R.string.trash_restore)) },
        leadingIcon = { Icon(Icons.Filled.RestoreFromTrash, contentDescription = null) },
        onClick = {
          expanded = false
          onRestore()
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(R.string.action_details)) },
        leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
        onClick = {
          expanded = false
          onDetails()
        },
      )
      DropdownMenuItem(
        text = {
          Text(
            text = stringResource(R.string.trash_delete_permanently),
            color = MaterialTheme.colorScheme.error,
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Filled.DeleteForever,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
          )
        },
        onClick = {
          expanded = false
          onDeletePermanently()
        },
      )
    }
  }
}

@Composable
private fun TrashSortButton(
  activeSort: TrashSortOrder,
  onSelectSort: (TrashSortOrder) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    NovaIconActionButton(
      icon = Icons.AutoMirrored.Rounded.Sort,
      contentDescription = stringResource(R.string.browse_sort_label),
      onClick = { expanded = true },
      modifier = Modifier.testTag("trash_sort_button"),
    )
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      TrashSortOrder.entries.forEach { order ->
        DropdownMenuItem(
          text = {
            Text(
              text = order.label,
              fontWeight = if (order == activeSort) FontWeight.Bold else FontWeight.Normal,
            )
          },
          onClick = {
            expanded = false
            onSelectSort(order)
          },
        )
      }
    }
  }
}

@Composable
private fun TrashItemDetailsDialog(
  item: TrashItem,
  onRestore: () -> Unit,
  onDeletePermanently: () -> Unit,
  onDismiss: () -> Unit,
) {
  val deletedDate = remember(item.trashedAtMillis) {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(item.trashedAtMillis))
  }
  val backendLabel = when (item.backend) {
    TrashBackend.LOCAL_VAULT -> "Local Storage Vault"
    TrashBackend.SAF_VAULT -> "SAF Document Vault"
    TrashBackend.MEDIA_STORE_NATIVE -> "Android MediaStore Trash"
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(item.entry.name) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TrashDetailRow("Type", if (item.entry.isDirectory) "Folder (${item.itemCount} item(s))" else item.entry.kind.label)
        TrashDetailRow("Size", ByteFormatter.format(item.totalSizeBytes))
        TrashDetailRow("Original Location", item.originalLocation)
        TrashDetailRow("Deleted On", deletedDate)
        TrashDetailRow("Storage Backend", backendLabel)
      }
    },
    confirmButton = {
      TextButton(onClick = onRestore) {
        Text(stringResource(R.string.trash_restore))
      }
    },
    dismissButton = {
      Row {
        TextButton(onClick = onDeletePermanently) {
          Text(
            text = stringResource(R.string.trash_delete_short),
            color = MaterialTheme.colorScheme.error,
          )
        }
        TextButton(onClick = onDismiss) {
          Text(stringResource(R.string.browse_cancel))
        }
      }
    },
  )
}

@Composable
private fun TrashDetailRow(label: String, value: String) {
  Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
  }
}

@Composable
private fun trashIconAndColor(item: TrashItem): Pair<ImageVector, Color> =
  when (item.entry.kind) {
    BrowseEntryKind.FOLDER -> Icons.Filled.Folder to NovaTheme.surface.folderTint
    BrowseEntryKind.IMAGE -> Icons.Filled.Image to MaterialTheme.colorScheme.primary
    BrowseEntryKind.VIDEO -> Icons.Filled.VideoFile to NovaColors.VideoAccent
    BrowseEntryKind.AUDIO -> Icons.Filled.AudioFile to NovaColors.AudioAccent
    BrowseEntryKind.DOCUMENT -> Icons.Filled.Description to MaterialTheme.colorScheme.tertiary
    BrowseEntryKind.APK -> Icons.Filled.Android to NovaTheme.surface.apkTint
    BrowseEntryKind.ARCHIVE -> Icons.Filled.Archive to NovaColors.ArchiveAccent
    BrowseEntryKind.OTHER -> Icons.Filled.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
  }

private fun formatTrashTimestamp(timestampMillis: Long): String {
  if (timestampMillis <= 0L) return "Unknown date"
  return DateUtils.getRelativeTimeSpanString(
    timestampMillis,
    System.currentTimeMillis(),
    DateUtils.MINUTE_IN_MILLIS,
  ).toString()
}
