package com.example.feature.explorer

import android.app.Activity
import android.content.IntentSender
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.archive.ArchiveCompressionLevel
import com.example.core.favorites.entryKeySet
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.ByteFormatter
import com.example.core.storage.ClipboardMode
import com.example.core.storage.FileClipboard
import com.example.core.storage.FileViewMode
import com.example.core.storage.PersistedSafTree
import com.example.core.storage.SortOrder
import com.example.core.ui.components.ItemContextAction
import com.example.core.ui.components.NovaAdaptiveLayoutBox
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaErrorState
import com.example.core.ui.components.NovaFileItem
import com.example.core.ui.components.NovaFilterChip
import com.example.core.ui.components.NovaFolderItem
import com.example.core.ui.components.NovaIconActionButton
import com.example.core.ui.components.NovaLoadingIndicator
import com.example.core.ui.components.NovaOutlinedButton
import com.example.core.ui.components.NovaPrimaryButton
import com.example.core.ui.components.NovaSearchBar
import com.example.core.ui.components.NovaTopBar
import com.example.core.ui.components.NovaWindowWidthClass
import com.example.core.ui.components.solidBadgeTint
import com.example.feature.permissions.PermissionStateChip
import com.example.feature.permissions.StoragePermissionStatusBanner
import com.example.ui.theme.NovaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorerScreen(
  uiState: ExplorerUiState,
  onSafTreeSelected: (android.net.Uri) -> Unit,
  onReleaseTree: (android.net.Uri) -> Unit,
  onOpenTree: (PersistedSafTree) -> Unit,
  onOpenLocalWorkspace: () -> Unit,
  onOpenLocalFolder: (BrowseLocation.LocalFolder) -> Unit,
  onRequestFullStorageAccess: () -> Unit,
  onOpenFolder: (BrowseEntry) -> Unit,
  onOpenFile: (BrowseEntry) -> Unit,
  onBreadcrumbClick: (Int) -> Unit,
  onNavigateUp: () -> Boolean,
  onRefresh: () -> Unit,
  onSetViewMode: (FileViewMode) -> Unit,
  onSetSortOrder: (SortOrder) -> Unit,
  onToggleFoldersFirst: (Boolean) -> Unit,
  onToggleHiddenFiles: (Boolean) -> Unit,
  onToggleSelection: (BrowseEntry) -> Unit,
  onEnterSelectionWith: (BrowseEntry) -> Unit,
  onSelectAll: () -> Unit,
  onClearSelection: () -> Unit,
  onOpenFolderSearch: () -> Unit,
  onCloseFolderSearch: () -> Unit,
  onFolderSearchQueryChange: (String) -> Unit,
  onOpenGlobalSearch: () -> Unit,
  onShowCreateFolder: () -> Unit,
  onCreateFolder: (String) -> Unit,
  onShowRename: (BrowseEntry) -> Unit,
  onRenameEntry: (BrowseEntry, String) -> Unit,
  onShowDelete: (List<BrowseEntry>) -> Unit,
  onConfirmDelete: (List<BrowseEntry>) -> Unit,
  onConfirmPermanentDeleteFallback: (List<BrowseEntry>) -> Unit = {},
  mediaStoreTrashRequests: kotlinx.coroutines.flow.SharedFlow<IntentSender>? = null,
  onMediaStoreTrashCompleted: (Boolean) -> Unit = {},
  onOpenTrash: () -> Unit = {},
  onStageClipboard: (ClipboardMode, List<BrowseEntry>) -> Unit,
  onClearClipboard: () -> Unit,
  onExecutePaste: () -> Unit,
  onCancelOperation: () -> Unit,
  onShareEntries: (List<BrowseEntry>) -> Unit,
  onShowProperties: (BrowseEntry) -> Unit,
  onShowCreateArchive: (List<BrowseEntry>) -> Unit,
  onCreateZipArchive: (List<BrowseEntry>, BrowseLocation, String, ArchiveCompressionLevel, CharArray?) -> Unit,
  onToggleFavorite: (BrowseEntry) -> Unit = {},
  onToggleSelectionFavorite: (List<BrowseEntry>) -> Unit = {},
  onDismissDialog: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(enabled = !uiState.isAtRoot || uiState.isSelectionMode || uiState.folderSearchActive) {
    onNavigateUp()
  }

  val mediaTrashLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    onMediaStoreTrashCompleted(result.resultCode == Activity.RESULT_OK)
  }

  LaunchedEffect(mediaStoreTrashRequests) {
    mediaStoreTrashRequests?.collect { sender ->
      mediaTrashLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }
  }

  val safLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree(),
    onResult = { uri ->
      if (uri != null) onSafTreeSelected(uri)
    },
  )

  val currentTitle = uiState.currentLocation.title
  val breadcrumbListState = rememberLazyListState()
  LaunchedEffect(uiState.breadcrumbs.size) {
    if (uiState.breadcrumbs.isNotEmpty()) {
      breadcrumbListState.animateScrollToItem((uiState.breadcrumbs.size - 1).coerceAtLeast(0))
    }
  }

  val folderSubtitle = remember(
    uiState.isAtRoot,
    uiState.folderSearchActive,
    uiState.folderSearchQuery,
    uiState.isLoading,
    uiState.directoryError,
    uiState.entries,
  ) {
    when {
      uiState.isAtRoot -> "Accessible storage scopes"
      uiState.folderSearchActive && uiState.folderSearchQuery.isNotBlank() ->
        "Filter: ${uiState.entries.size} match(es)"
      uiState.isLoading -> "Loading folder…"
      uiState.directoryError != null -> "Unable to read folder"
      uiState.entries.isEmpty() -> "Empty folder"
      else -> {
        val folders = uiState.entries.count { it.isDirectory }
        val files = uiState.entries.size - folders
        buildList {
          if (folders > 0) add("$folders folder${if (folders == 1) "" else "s"}")
          if (files > 0) add("$files file${if (files == 1) "" else "s"}")
        }.joinToString(" • ")
      }
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    if (uiState.isSelectionMode) {
      val selectedBytes = remember(uiState.selectedEntries) {
        uiState.selectedEntries.sumOf { it.sizeBytes }
      }
      val allSelected = uiState.entries.isNotEmpty() && uiState.selectedUris.size >= uiState.entries.size
      NovaTopBar(
        title = stringResource(R.string.browse_selected_count, uiState.selectedUris.size),
        subtitle = ByteFormatter.format(selectedBytes),
        isSelectionMode = true,
        onNavigateBack = onClearSelection,
        actions = {
          TextButton(
            onClick = { if (allSelected) onClearSelection() else onSelectAll() },
            modifier = Modifier.testTag("browse_select_all_button"),
          ) {
            Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              if (allSelected) {
                stringResource(R.string.browse_deselect_all)
              } else {
                stringResource(R.string.browse_select_all)
              },
            )
          }
        },
      )
    } else {
      NovaTopBar(
        title = currentTitle,
        subtitle = folderSubtitle,
        onNavigateBack = if (!uiState.isAtRoot) ({ onNavigateUp() }) else null,
        actions = {
          NovaIconActionButton(
            icon = Icons.Filled.Search,
            contentDescription = stringResource(R.string.cd_open_search),
            onClick = {
              if (uiState.isAtRoot) {
                onOpenGlobalSearch()
              } else if (uiState.folderSearchActive) {
                onCloseFolderSearch()
              } else {
                onOpenFolderSearch()
              }
            },
            modifier = Modifier.testTag("browse_search_button"),
          )
          if (!uiState.isAtRoot) {
            NovaIconActionButton(
              icon = Icons.Filled.CreateNewFolder,
              contentDescription = stringResource(R.string.browse_new_folder),
              onClick = onShowCreateFolder,
              modifier = Modifier.testTag("browse_new_folder_button"),
            )
          }
          NovaIconActionButton(
            icon = Icons.Filled.DeleteOutline,
            contentDescription = stringResource(R.string.trash_title),
            onClick = onOpenTrash,
            modifier = Modifier.testTag("browse_trash_button"),
          )
          NovaIconActionButton(
            icon = Icons.Filled.Refresh,
            contentDescription = stringResource(R.string.home_refresh),
            onClick = onRefresh,
            modifier = Modifier.testTag("browse_refresh_button"),
          )
        },
      )
    }

    NovaAdaptiveLayoutBox { widthClass ->
      val gridColumns =
        when (widthClass) {
          NovaWindowWidthClass.COMPACT -> 2
          NovaWindowWidthClass.MEDIUM -> 3
          NovaWindowWidthClass.EXPANDED -> 4
        }

      Column(modifier = Modifier.fillMaxSize()) {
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
              .widthIn(max = 880.dp),
          ) {
            // Compact Inline Debounced Folder Search Bar
            AnimatedVisibility(visible = uiState.folderSearchActive && !uiState.isAtRoot) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                NovaSearchBar(
                  query = uiState.folderSearchQuery,
                  onQueryChange = onFolderSearchQueryChange,
                  placeholder = stringResource(R.string.browse_filter_placeholder),
                  modifier = Modifier.weight(1f),
                )
                TextButton(
                  onClick = onCloseFolderSearch,
                  modifier = Modifier.testTag("browse_close_search_button"),
                ) {
                  Text("Close")
                }
              }
            }

            // Full-width Auto-Scrolling Breadcrumb Trail when inside a folder
            if (!uiState.isAtRoot) {
              LazyRow(
                state = breadcrumbListState,
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                itemsIndexed(uiState.breadcrumbs) { index, crumb ->
                  val isLast = index == uiState.breadcrumbs.lastIndex
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                      .clip(MaterialTheme.shapes.small)
                      .background(
                        if (isLast) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                      )
                      .minimumInteractiveComponentSize()
                      .clickable(enabled = !isLast) { onBreadcrumbClick(index) }
                      .padding(horizontal = 8.dp, vertical = 4.dp),
                  ) {
                    Text(
                      text = crumb.title,
                      style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Medium,
                      ),
                      color = if (isLast) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                      } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      },
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  if (!isLast) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }

            // Sort, Display Options & View Mode Toolbar
            if (!uiState.isAtRoot || uiState.persistedTrees.isNotEmpty()) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                if (!uiState.isAtRoot) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    SortAndDisplayChip(
                      currentOrder = uiState.sortOrder,
                      foldersFirst = uiState.foldersFirst,
                      showHiddenFiles = uiState.showHiddenFiles,
                      onSelectOrder = onSetSortOrder,
                      onToggleFoldersFirst = onToggleFoldersFirst,
                      onToggleHiddenFiles = onToggleHiddenFiles,
                    )
                    if (uiState.showHiddenFiles) {
                      Text(
                        text = "Hidden on",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                      )
                    }
                  }
                } else {
                  Text(
                    text = "Layout",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }

                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  val listSelected = uiState.viewMode == FileViewMode.LIST
                  val gridSelected = uiState.viewMode == FileViewMode.GRID
                  IconButton(
                    onClick = { onSetViewMode(FileViewMode.LIST) },
                    modifier = Modifier
                      .clip(MaterialTheme.shapes.small)
                      .background(
                        if (listSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                      )
                      .minimumInteractiveComponentSize()
                      .testTag("browse_view_list_button"),
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.ViewList,
                      contentDescription = stringResource(R.string.cd_list_view),
                      tint = if (listSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                      } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      },
                    )
                  }

                  IconButton(
                    onClick = { onSetViewMode(FileViewMode.GRID) },
                    modifier = Modifier
                      .clip(MaterialTheme.shapes.small)
                      .background(
                        if (gridSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                      )
                      .minimumInteractiveComponentSize()
                      .testTag("browse_view_grid_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.GridView,
                      contentDescription = stringResource(R.string.cd_grid_view),
                      tint = if (gridSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                      } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      },
                    )
                  }
                }
              }
            }

            // Operation Progress Banner
            uiState.operationProgress?.let { progress ->
              OperationProgressBanner(
                progress = progress,
                onCancel = onCancelOperation,
                modifier = Modifier.padding(vertical = 6.dp),
              )
            }

            // Clipboard Banner (Copy / Move)
            uiState.clipboard?.let { clip ->
              ClipboardActionBar(
                clipboard = clip,
                canPasteHere = uiState.canPasteHere,
                onPasteHere = onExecutePaste,
                onCancel = onClearClipboard,
                modifier = Modifier.padding(vertical = 6.dp),
              )
            }

            Spacer(modifier = Modifier.height(6.dp))

            PullToRefreshBox(
              isRefreshing = uiState.isRefreshing,
              onRefresh = onRefresh,
              modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
              if (uiState.isAtRoot) {
                BrowseRootContent(
                  uiState = uiState,
                  gridColumns = gridColumns,
                  onAuthorizeFolder = { safLauncher.launch(null) },
                  onOpenLocalWorkspace = onOpenLocalWorkspace,
                  onOpenLocalFolder = onOpenLocalFolder,
                  onRequestFullStorageAccess = onRequestFullStorageAccess,
                  onOpenTree = onOpenTree,
                  onReleaseTree = onReleaseTree,
                )
              } else {
                BrowseDirectoryContent(
                  uiState = uiState,
                  gridColumns = gridColumns,
                  onEntryClick = { entry ->
                    if (uiState.isSelectionMode) {
                      onToggleSelection(entry)
                    } else if (entry.isDirectory) {
                      onOpenFolder(entry)
                    } else {
                      onOpenFile(entry)
                    }
                  },
                  onEntryLongClick = { entry -> onEnterSelectionWith(entry) },
                  onEntryAction = { entry, action ->
                    when (action) {
                      ItemContextAction.INSTALL_APK -> onOpenFile(entry)
                      ItemContextAction.TOGGLE_FAVORITE -> onToggleFavorite(entry)
                      ItemContextAction.COPY -> onStageClipboard(ClipboardMode.COPY, listOf(entry))
                      ItemContextAction.MOVE -> onStageClipboard(ClipboardMode.MOVE, listOf(entry))
                      ItemContextAction.RENAME -> onShowRename(entry)
                      ItemContextAction.COMPRESS -> onShowCreateArchive(listOf(entry))
                      ItemContextAction.DELETE -> onShowDelete(listOf(entry))
                      ItemContextAction.SHARE -> onShareEntries(listOf(entry))
                      ItemContextAction.PROPERTIES -> onShowProperties(entry)
                      else -> Unit
                    }
                  },
                  onRefresh = onRefresh,
                )
              }
            }
          }
        }

        // One-Handed Bottom Contextual Selection Action Strip
        AnimatedVisibility(visible = uiState.isSelectionMode) {
          SelectionActionStrip(
            selectedEntries = uiState.selectedEntries,
            allSelectedFavorited = uiState.areAllSelectedFavorited,
            onToggleFavorite = { onToggleSelectionFavorite(uiState.selectedEntries) },
            onCopy = { onStageClipboard(ClipboardMode.COPY, uiState.selectedEntries) },
            onMove = { onStageClipboard(ClipboardMode.MOVE, uiState.selectedEntries) },
            onCompress = { onShowCreateArchive(uiState.selectedEntries) },
            onRename = {
              uiState.selectedEntries.singleOrNull()?.let(onShowRename)
            },
            onDelete = { onShowDelete(uiState.selectedEntries) },
            onShare = { onShareEntries(uiState.selectedEntries) },
            onProperties = {
              uiState.selectedEntries.singleOrNull()?.let(onShowProperties)
            },
          )
        }
      }
    }
  }

  when (val dialog = uiState.activeDialog) {
    is ExplorerDialog.CreateFolder -> {
      CreateFolderDialog(
        errorMessage = dialog.errorMessage,
        onConfirm = onCreateFolder,
        onDismiss = onDismissDialog,
      )
    }
    is ExplorerDialog.Rename -> {
      RenameEntryDialog(
        entry = dialog.entry,
        errorMessage = dialog.errorMessage,
        onConfirm = { newName -> onRenameEntry(dialog.entry, newName) },
        onDismiss = onDismissDialog,
      )
    }
    is ExplorerDialog.ConfirmDelete -> {
      ConfirmDeleteDialog(
        entries = dialog.entries,
        onConfirm = { onConfirmDelete(dialog.entries) },
        onDismiss = onDismissDialog,
      )
    }
    is ExplorerDialog.ConfirmPermanentDeleteFallback -> {
      ConfirmUnsupportedPermanentDeleteDialog(
        candidates = dialog.candidates,
        onConfirmPermanentDelete = {
          onConfirmPermanentDeleteFallback(dialog.candidates.map { it.entry })
        },
        onDismiss = onDismissDialog,
      )
    }
    is ExplorerDialog.Properties -> {
      FilePropertiesDialog(info = dialog.info, onDismiss = onDismissDialog)
    }
    is ExplorerDialog.CreateArchive -> {
      CreateZipArchiveDialog(
        sources = dialog.sources,
        currentLocation = uiState.currentLocation,
        localWorkspaceLocation = uiState.localWorkspaceLocation,
        persistedTrees = uiState.persistedTrees,
        errorMessage = dialog.errorMessage,
        onAuthorizeSafFolder = { safLauncher.launch(null) },
        onConfirm = { dest, name, level, pwd ->
          onCreateZipArchive(dialog.sources, dest, name, level, pwd)
        },
        onDismiss = onDismissDialog,
      )
    }
    null -> Unit
  }
}

@Composable
private fun SelectionActionStrip(
  selectedEntries: List<BrowseEntry>,
  allSelectedFavorited: Boolean,
  onToggleFavorite: () -> Unit,
  onCopy: () -> Unit,
  onMove: () -> Unit,
  onCompress: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
  onShare: () -> Unit,
  onProperties: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val single = selectedEntries.size == 1
  val hasFiles = selectedEntries.any { !it.isDirectory }

  Surface(
    modifier = modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
      LazyRow(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        item {
          ActionChipButton(
            icon = if (allSelectedFavorited) Icons.Filled.Star else Icons.Outlined.StarOutline,
            label = if (allSelectedFavorited) "Unstar" else "Favorite",
            onClick = onToggleFavorite,
            testTag = "selection_action_favorite",
          )
        }
        item {
          ActionChipButton(
            icon = Icons.Filled.ContentCopy,
            label = stringResource(R.string.action_copy),
            onClick = onCopy,
            testTag = "selection_action_copy",
          )
        }
        item {
          ActionChipButton(
            icon = Icons.Filled.DriveFileMove,
            label = stringResource(R.string.action_move),
            onClick = onMove,
            testTag = "selection_action_move",
          )
        }
        item {
          ActionChipButton(
            icon = Icons.Filled.FolderZip,
            label = stringResource(R.string.action_compress),
            onClick = onCompress,
            testTag = "selection_action_compress",
          )
        }
        if (single) {
          item {
            ActionChipButton(
              icon = Icons.Filled.DriveFileRenameOutline,
              label = stringResource(R.string.action_rename),
              onClick = onRename,
              testTag = "selection_action_rename",
            )
          }
        }
        if (hasFiles) {
          item {
            ActionChipButton(
              icon = Icons.Filled.Share,
              label = stringResource(R.string.action_share),
              onClick = onShare,
              testTag = "selection_action_share",
            )
          }
        }
        if (single) {
          item {
            ActionChipButton(
              icon = Icons.Filled.Info,
              label = stringResource(R.string.action_details),
              onClick = onProperties,
              testTag = "selection_action_properties",
            )
          }
        }
        item {
          ActionChipButton(
            icon = Icons.Filled.Delete,
            label = stringResource(R.string.action_delete),
            onClick = onDelete,
            isDestructive = true,
            testTag = "selection_action_delete",
          )
        }
      }
    }
  }
}

@Composable
private fun ActionChipButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  onClick: () -> Unit,
  isDestructive: Boolean = false,
  testTag: String? = null,
) {
  val tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
  TextButton(
    onClick = onClick,
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .let { if (testTag != null) it.testTag(testTag) else it },
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun ClipboardActionBar(
  clipboard: FileClipboard,
  canPasteHere: Boolean,
  onPasteHere: () -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  NovaCard(
    modifier = modifier.fillMaxWidth(),
    elevated = true,
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${clipboard.mode.label}: ${clipboard.items.size} item(s)",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = if (canPasteHere) "Ready to apply in this folder" else "Open a destination folder to paste",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = onCancel) {
          Text(stringResource(R.string.browse_cancel))
        }
        if (canPasteHere) {
          NovaPrimaryButton(
            text = if (clipboard.mode == ClipboardMode.COPY) {
              stringResource(R.string.browse_paste_here)
            } else {
              stringResource(R.string.browse_move_here)
            },
            icon = Icons.Filled.ContentPaste,
            onClick = onPasteHere,
          )
        }
      }
    }
  }
}

@Composable
private fun BrowseRootContent(
  uiState: ExplorerUiState,
  gridColumns: Int,
  onAuthorizeFolder: () -> Unit,
  onOpenLocalWorkspace: () -> Unit,
  onOpenLocalFolder: (BrowseLocation.LocalFolder) -> Unit,
  onRequestFullStorageAccess: () -> Unit,
  onOpenTree: (PersistedSafTree) -> Unit,
  onReleaseTree: (android.net.Uri) -> Unit,
) {
  val permSnapshot = uiState.permissionSnapshot
  val hasFullAccess = permSnapshot?.isGranted == true

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
    verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sm),
  ) {
    if (permSnapshot != null && !permSnapshot.isGranted) {
      item {
        StoragePermissionStatusBanner(
          snapshot = permSnapshot,
          onGrantClick = onRequestFullStorageAccess,
        )
      }
    }

    if (uiState.sharedStorageRoots.isNotEmpty()) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Shared Device Storage",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          permSnapshot?.let { PermissionStateChip(state = it.state) }
        }
      }

      items(uiState.sharedStorageRoots, key = { it.path }) { rootFolder ->
        val primaryVol = uiState.volumes.firstOrNull { !it.isRemovable } ?: uiState.volumes.firstOrNull()
        val subtitle = if (rootFolder.title.contains("Internal", ignoreCase = true) && primaryVol != null && primaryVol.totalBytes > 0L) {
          "${ByteFormatter.format(primaryVol.availableBytes)} free • ${rootFolder.path}"
        } else {
          rootFolder.path
        }
        NovaFolderItem(
          name = rootFolder.title,
          subtitle = subtitle,
          viewMode = FileViewMode.LIST,
          allowMutatingActions = false,
          onClick = { onOpenLocalFolder(rootFolder) },
          onAction = { onOpenLocalFolder(rootFolder) },
          modifier = Modifier.testTag("browse_shared_root_${rootFolder.title.lowercase().replace(' ', '_')}"),
        )
      }

      if (uiState.quickSharedFolders.isNotEmpty()) {
        item {
          LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(uiState.quickSharedFolders, key = { it.path }) { folder ->
              NovaFilterChip(
                selected = false,
                label = folder.title,
                onClick = { onOpenLocalFolder(folder) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                },
                modifier = Modifier.testTag("browse_quick_${folder.title.lowercase()}"),
              )
            }
          }
        }
      }
    }

    item {
      Text(
        text = stringResource(R.string.browse_accessible_locations),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
    }

    // Permitted App Workspace (real local File directory supporting hidden dot-files)
    item {
      NovaCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("browse_app_workspace_entry"),
        elevated = true,
        onClick = onOpenLocalWorkspace,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val workspaceTint = MaterialTheme.colorScheme.primary
          Box(
            modifier = Modifier
              .size(42.dp)
              .clip(MaterialTheme.shapes.small)
              .background(solidBadgeTint(workspaceTint, MaterialTheme.colorScheme.surfaceContainerLow)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.FolderSpecial,
              contentDescription = null,
              tint = workspaceTint,
              modifier = Modifier.size(21.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.browse_app_workspace),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(R.string.browse_app_workspace_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Optional SAF Document Providers (Fallback / Removable OTG)
    item {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Optional SAF Providers",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        NovaOutlinedButton(
          text = stringResource(R.string.browse_grant_saf),
          icon = Icons.Filled.CreateNewFolder,
          onClick = onAuthorizeFolder,
          modifier = Modifier.testTag("explorer_grant_saf_button"),
        )
      }
    }

    if (uiState.persistedTrees.isEmpty()) {
      item {
        NovaCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "No SAF folder trees added. Optional SAF authorization can still be used for USB OTG, SD cards, or individual folders when needed.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else if (uiState.viewMode == FileViewMode.GRID) {
      val rows = uiState.persistedTrees.chunked(gridColumns)
      items(rows) { rowTrees ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs),
        ) {
          rowTrees.forEach { tree ->
            NovaFolderItem(
              name = tree.displayName,
              subtitle = if (tree.canWrite) "SAF • Read & Write" else "SAF • Read only",
              viewMode = FileViewMode.GRID,
              onClick = { onOpenTree(tree) },
              onAction = { action ->
                if (action == ItemContextAction.DELETE) onReleaseTree(tree.uri) else onOpenTree(tree)
              },
              modifier = Modifier.weight(1f),
            )
          }
          repeat(gridColumns - rowTrees.size) {
            Spacer(modifier = Modifier.weight(1f))
          }
        }
      }
    } else {
      items(uiState.persistedTrees, key = { it.uri.toString() }) { tree ->
        NovaFolderItem(
          name = tree.displayName,
          subtitle = if (tree.canWrite) "SAF Tree • Read & Write" else "SAF Tree • Read only",
          viewMode = FileViewMode.LIST,
          onClick = { onOpenTree(tree) },
          onAction = { action ->
            if (action == ItemContextAction.DELETE) onReleaseTree(tree.uri) else onOpenTree(tree)
          },
        )
      }
    }

    // Platform Storage Protections Notice
    item {
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = stringResource(R.string.browse_protected_locations),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Spacer(modifier = Modifier.height(6.dp))
      NovaCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
          val protectedTint = MaterialTheme.colorScheme.secondary
          Box(
            modifier = Modifier
              .size(42.dp)
              .clip(MaterialTheme.shapes.small)
              .background(solidBadgeTint(protectedTint, MaterialTheme.colorScheme.surfaceContainer)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = protectedTint,
              modifier = Modifier.size(21.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = if (hasFullAccess) {
                "Platform-Protected Directories"
              } else {
                stringResource(R.string.browse_internal_root)
              },
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = if (hasFullAccess) {
                "Android OS continues to protect Android/data, Android/obb, system partitions, and other apps' private storage even when All files access is enabled."
              } else {
                "Grant Full Storage Access to browse Internal Shared Storage directly, or add individual folders using the optional SAF picker."
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!hasFullAccess) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NovaPrimaryButton(
                  text = "Grant Access",
                  icon = Icons.Filled.FolderOpen,
                  onClick = onRequestFullStorageAccess,
                )
                NovaOutlinedButton(
                  text = "Choose Folder (SAF)",
                  icon = Icons.Filled.CreateNewFolder,
                  onClick = onAuthorizeFolder,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BrowseDirectoryContent(
  uiState: ExplorerUiState,
  gridColumns: Int,
  onEntryClick: (BrowseEntry) -> Unit,
  onEntryLongClick: (BrowseEntry) -> Unit,
  onEntryAction: (BrowseEntry, ItemContextAction) -> Unit,
  onRefresh: () -> Unit,
) {
  when {
    uiState.isLoading || uiState.isSearchingFolder -> {
      NovaLoadingIndicator(label = "Reading directory contents…")
    }
    uiState.directoryError != null -> {
      NovaErrorState(
        title = uiState.directoryError.title,
        description = uiState.directoryError.message,
        retryLabel = stringResource(R.string.home_refresh),
        onRetry = onRefresh,
      )
    }
    uiState.entries.isEmpty() -> {
      NovaEmptyState(
        icon = Icons.Filled.FolderOpen,
        title = stringResource(R.string.browse_empty_folder_title),
        description = stringResource(R.string.browse_empty_folder_desc),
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
        items(uiState.entries, key = { it.uri.toString() }) { entry ->
          val isSelected = entry.uri in uiState.selectedUris
          val isFavorite = entryKeySet(entry).any { it in uiState.favoriteKeys }
          if (entry.isDirectory) {
            NovaFolderItem(
              name = entry.name,
              subtitle = if (entry.isHidden) "Hidden Folder" else "Folder",
              viewMode = FileViewMode.GRID,
              isSelectionMode = uiState.isSelectionMode,
              isSelected = isSelected,
              isHidden = entry.isHidden,
              isFavorite = isFavorite,
              showFavoriteAction = true,
              onClick = { onEntryClick(entry) },
              onLongClick = { onEntryLongClick(entry) },
              onAction = { action -> onEntryAction(entry, action) },
            )
          } else {
            NovaFileItem(
              entry = entry,
              viewMode = FileViewMode.GRID,
              showExtension = uiState.showFileExtensions,
              isSelectionMode = uiState.isSelectionMode,
              isSelected = isSelected,
              isFavorite = isFavorite,
              showFavoriteAction = true,
              onClick = { onEntryClick(entry) },
              onLongClick = { onEntryLongClick(entry) },
              onAction = { action -> onEntryAction(entry, action) },
            )
          }
        }
      }
    }
    else -> {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs),
      ) {
        items(uiState.entries, key = { it.uri.toString() }) { entry ->
          val isSelected = entry.uri in uiState.selectedUris
          val isFavorite = entryKeySet(entry).any { it in uiState.favoriteKeys }
          if (entry.isDirectory) {
            NovaFolderItem(
              name = entry.name,
              subtitle = if (entry.isHidden) "Hidden Folder" else "Folder",
              viewMode = FileViewMode.LIST,
              isSelectionMode = uiState.isSelectionMode,
              isSelected = isSelected,
              isHidden = entry.isHidden,
              isFavorite = isFavorite,
              showFavoriteAction = true,
              onClick = { onEntryClick(entry) },
              onLongClick = { onEntryLongClick(entry) },
              onAction = { action -> onEntryAction(entry, action) },
            )
          } else {
            NovaFileItem(
              entry = entry,
              viewMode = FileViewMode.LIST,
              showExtension = uiState.showFileExtensions,
              isSelectionMode = uiState.isSelectionMode,
              isSelected = isSelected,
              isFavorite = isFavorite,
              showFavoriteAction = true,
              onClick = { onEntryClick(entry) },
              onLongClick = { onEntryLongClick(entry) },
              onAction = { action -> onEntryAction(entry, action) },
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortAndDisplayChip(
  currentOrder: SortOrder,
  foldersFirst: Boolean,
  showHiddenFiles: Boolean,
  onSelectOrder: (SortOrder) -> Unit,
  onToggleFoldersFirst: (Boolean) -> Unit,
  onToggleHiddenFiles: (Boolean) -> Unit,
) {
  var showSheet by remember { mutableStateOf(false) }

  val chipLabel = when (currentOrder) {
    SortOrder.NAME_ASC -> "Name A–Z"
    SortOrder.NAME_DESC -> "Name Z–A"
    SortOrder.DATE_DESC -> "Newest"
    SortOrder.DATE_ASC -> "Oldest"
    SortOrder.SIZE_DESC -> "Largest"
    SortOrder.SIZE_ASC -> "Smallest"
    SortOrder.TYPE_ASC -> "Type A–Z"
    SortOrder.TYPE_DESC -> "Type Z–A"
  }

  NovaFilterChip(
    selected = false,
    label = chipLabel,
    onClick = { showSheet = true },
    modifier = Modifier.testTag("browse_sort_chip"),
    leadingIcon = {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.Sort,
        contentDescription = stringResource(R.string.browse_sort_label),
        modifier = Modifier.size(16.dp),
      )
    },
  )

  if (showSheet) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { showSheet = false },
      sheetState = sheetState,
      shape = MaterialTheme.shapes.extraLarge,
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = NovaTheme.spacing.xl),
      ) {
        Text(
          text = stringResource(R.string.browse_sort_label),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = NovaTheme.spacing.screenHorizontal, vertical = 8.dp),
        )
        SortOrder.entries.forEach { order ->
          val selected = order == currentOrder
          ListItem(
            headlineContent = {
              Text(
                text = order.label,
                style = MaterialTheme.typography.bodyLarge.copy(
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
              )
            },
            trailingContent = {
              RadioButton(
                selected = selected,
                onClick = {
                  showSheet = false
                  onSelectOrder(order)
                },
              )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                showSheet = false
                onSelectOrder(order)
              },
          )
        }
        HorizontalDivider(
          modifier = Modifier.padding(horizontal = NovaTheme.spacing.screenHorizontal, vertical = 8.dp),
          color = MaterialTheme.colorScheme.outlineVariant,
        )
        ListItem(
          headlineContent = {
            Text(
              text = stringResource(R.string.settings_folders_first),
              style = MaterialTheme.typography.bodyLarge,
            )
          },
          trailingContent = {
            Switch(
              checked = foldersFirst,
              onCheckedChange = onToggleFoldersFirst,
            )
          },
          colors = ListItemDefaults.colors(containerColor = Color.Transparent),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleFoldersFirst(!foldersFirst) },
        )
        ListItem(
          headlineContent = {
            Text(
              text = stringResource(R.string.settings_hidden_files),
              style = MaterialTheme.typography.bodyLarge,
            )
          },
          trailingContent = {
            Switch(
              checked = showHiddenFiles,
              onCheckedChange = onToggleHiddenFiles,
            )
          },
          colors = ListItemDefaults.colors(containerColor = Color.Transparent),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleHiddenFiles(!showHiddenFiles) },
        )
      }
    }
  }
}
