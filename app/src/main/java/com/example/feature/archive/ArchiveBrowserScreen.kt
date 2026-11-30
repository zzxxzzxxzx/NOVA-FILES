package com.example.feature.archive

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.archive.ArchiveEntryItem
import com.example.core.archive.ArchiveOperationProgress
import com.example.core.archive.ArchiveSortOption
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaGlassButton
import com.example.core.ui.components.NovaGlassCard
import com.example.core.ui.components.NovaIconActionButton
import com.example.core.ui.components.NovaLoadingIndicator
import com.example.core.ui.components.NovaPrimaryButton
import com.example.core.ui.components.NovaSearchBar
import com.example.core.ui.components.NovaTopBar
import com.example.ui.theme.NovaPalette
import com.example.ui.theme.NovaTheme

@Composable
fun ArchiveBrowserScreen(
  uiState: ArchiveBrowserUiState,
  viewModel: ArchiveBrowserViewModel,
  onNavigateBack: () -> Unit,
  onOpenViewer: (String) -> Unit,
  onOpenExternal: (BrowseEntry) -> Unit,
  onShareEntry: (BrowseEntry) -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val safLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree(),
  ) { uri: Uri? ->
    uri?.let(viewModel::onSafTreeSelected)
  }

  LaunchedEffect(viewModel) {
    viewModel.messages.collect { onShowMessage(it) }
  }

  LaunchedEffect(viewModel) {
    viewModel.navEvents.collect { event ->
      when (event) {
        is ArchiveNavEvent.OpenViewer -> onOpenViewer(event.uriString)
      }
    }
  }

  BackHandler(
    enabled = uiState.isSelectionMode || uiState.searchQuery.isNotBlank() || uiState.currentFolderPath.isNotEmpty(),
  ) {
    viewModel.handleBack()
  }

  val archiveEntry = uiState.sourceEntry
  val meta = uiState.metadata

  Column(modifier = modifier.fillMaxSize()) {
    if (uiState.isSelectionMode) {
      NovaTopBar(
        title = "${uiState.selectedPaths.size} selected",
        subtitle = meta?.archiveName ?: "Archive Selection",
        onNavigateBack = viewModel::clearSelection,
        actions = {
          NovaIconActionButton(
            icon = Icons.Filled.SelectAll,
            contentDescription = stringResource(R.string.browse_select_all),
            onClick = viewModel::selectAllVisible,
          )
          NovaIconActionButton(
            icon = Icons.Filled.Close,
            contentDescription = stringResource(R.string.browse_deselect_all),
            onClick = viewModel::clearSelection,
          )
        },
      )
    } else {
      val subtitle = if (meta != null) {
        "${meta.format.label} • ${meta.fileCount} files • ${ByteFormatter.format(meta.totalCompressedSize)}"
      } else {
        "Inspecting archive…"
      }
      NovaTopBar(
        title = archiveEntry?.name ?: "Archive Browser",
        subtitle = subtitle,
        onNavigateBack = onNavigateBack,
        actions = {
          if (meta != null) {
            NovaIconActionButton(
              icon = Icons.Filled.Info,
              contentDescription = "Archive details",
              onClick = viewModel::showDetailsDialog,
              modifier = Modifier.testTag("archive_details_button"),
            )
          }
          ArchiveSortButton(
            activeSort = uiState.sortOption,
            onSelectSort = viewModel::setSortOption,
          )
          NovaIconActionButton(
            icon = Icons.Filled.Refresh,
            contentDescription = stringResource(R.string.home_refresh),
            onClick = viewModel::loadArchive,
          )
        },
      )
    }

    if (uiState.isPreviewPreparing) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    Column(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .padding(horizontal = NovaTheme.spacing.screenHorizontal),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 920.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Progress Card during extraction
        uiState.operationProgress?.let { progress ->
          ArchiveProgressCard(
            progress = progress,
            onCancel = viewModel::cancelActiveOperation,
          )
        }

        // Capability & Encryption Banner
        meta?.let { m ->
          NovaGlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = if (m.isEncrypted) Icons.Filled.Lock else Icons.Filled.Archive,
                  contentDescription = null,
                  tint = if (m.isEncrypted) NovaPalette.WarningAmber else MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = m.capabilitySummary,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (m.totalUncompressedSize > 0L) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Unpacked ${ByteFormatter.format(m.totalUncompressedSize)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }

        if (uiState.canBrowse) {
          NovaSearchBar(
            query = uiState.searchQuery,
            onQueryChange = viewModel::onSearchQueryChange,
            placeholder = "Search entries inside archive…",
            modifier = Modifier.testTag("archive_search_bar"),
          )

          if (uiState.searchQuery.isBlank()) {
            LazyRow(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              items(uiState.breadcrumbs.size) { index ->
                val (path, label) = uiState.breadcrumbs[index]
                val isLast = index == uiState.breadcrumbs.lastIndex
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { viewModel.navigateToBreadcrumb(path) }
                    .padding(horizontal = 4.dp),
                ) {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                      fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          when {
            uiState.isLoading -> {
              NovaLoadingIndicator(label = "Inspecting archive contents…")
            }
            uiState.requiresPasswordToBrowse -> {
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                  modifier = Modifier.padding(24.dp),
                ) {
                  NovaEmptyState(
                    icon = Icons.Filled.Lock,
                    title = "Password Protected Archive",
                    description = "Enter the archive password to view and extract its contents.",
                  )
                  NovaPrimaryButton(
                    text = "Enter Password",
                    icon = Icons.Filled.Lock,
                    onClick = viewModel::showPasswordPromptForBrowse,
                  )
                }
              }
            }
            uiState.unsupportedReason != null || uiState.errorMessage != null -> {
              val title = if (uiState.unsupportedReason != null) "Format Not Supported Internally" else "Unable to Open Archive"
              val message = uiState.unsupportedReason ?: uiState.errorMessage ?: "The archive could not be read."
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                  modifier = Modifier.padding(24.dp),
                ) {
                  NovaEmptyState(
                    icon = Icons.Outlined.WarningAmber,
                    title = title,
                    description = message,
                  )
                  if (archiveEntry != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                      NovaPrimaryButton(
                        text = stringResource(R.string.action_open_with),
                        icon = Icons.Outlined.OpenInNew,
                        onClick = { onOpenExternal(archiveEntry) },
                      )
                      NovaGlassButton(
                        text = stringResource(R.string.action_share),
                        icon = Icons.Filled.Share,
                        onClick = { onShareEntry(archiveEntry) },
                      )
                    }
                  }
                }
              }
            }
            uiState.visibleEntries.isEmpty() -> {
              NovaEmptyState(
                icon = Icons.Filled.FolderOpen,
                title = if (uiState.searchQuery.isNotBlank()) "No matching entries" else "Folder is empty",
                description = if (uiState.searchQuery.isNotBlank()) {
                  "Try another search query."
                } else {
                  "This archive directory contains no items."
                },
              )
            }
            else -> {
              LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = NovaTheme.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(uiState.visibleEntries, key = { it.fullPath }) { item ->
                  ArchiveEntryRow(
                    item = item,
                    isSelected = item.fullPath in uiState.selectedPaths,
                    isSelectionMode = uiState.isSelectionMode,
                    showFullPathHint = uiState.searchQuery.isNotBlank() && item.parentPath.isNotEmpty(),
                    onClick = {
                      if (uiState.isSelectionMode) {
                        viewModel.toggleSelection(item)
                      } else if (item.isDirectory) {
                        viewModel.openFolder(item)
                      } else {
                        viewModel.previewEntry(item)
                      }
                    },
                    onLongClick = { viewModel.enterSelectionWith(item) },
                  )
                }
              }
            }
          }
        }
      }
    }

    // Bottom Extract Action Bar
    AnimatedVisibility(visible = uiState.canExtract && uiState.operationProgress == null) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = NovaTheme.glass.surfaceElevatedFill,
        border = BorderStroke(1.dp, NovaTheme.glass.borderStroke),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = NovaTheme.spacing.screenHorizontal, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (uiState.isSelectionMode) {
            NovaGlassButton(
              text = "Clear",
              onClick = viewModel::clearSelection,
            )
            NovaPrimaryButton(
              text = "Extract Selected (${uiState.selectedPaths.size})",
              icon = Icons.Filled.Unarchive,
              onClick = viewModel::showExtractSelectedDialog,
              modifier = Modifier
                .weight(1f)
                .testTag("extract_selected_button"),
            )
          } else {
            if (meta != null) {
              NovaGlassButton(
                text = "Details",
                icon = Icons.Filled.Info,
                onClick = viewModel::showDetailsDialog,
              )
            }
            NovaPrimaryButton(
              text = "Extract All",
              icon = Icons.Filled.Unarchive,
              onClick = viewModel::showExtractAllDialog,
              modifier = Modifier
                .weight(1f)
                .testTag("extract_all_button"),
            )
          }
        }
      }
    }
  }

  when (val dialog = uiState.activeDialog) {
    is ArchiveDialogState.PasswordPrompt -> {
      ArchivePasswordDialog(
        title = dialog.title,
        message = dialog.message,
        isRetryError = dialog.isRetryError,
        onConfirm = { chars -> viewModel.submitPassword(chars, dialog.pendingAction) },
        onDismiss = viewModel::dismissDialog,
      )
    }
    is ArchiveDialogState.ExtractOptions -> {
      ExtractArchiveDialog(
        selectedOnly = dialog.selectedOnly,
        selectedCount = dialog.selectedCount,
        localWorkspaceLocation = uiState.localWorkspaceLocation,
        persistedTrees = uiState.persistedTrees,
        onRequestAuthorizeSaf = { safLauncher.launch(null) },
        onConfirm = { dest, subfolder, conflict ->
          viewModel.startExtraction(dialog.selectedOnly, dest, subfolder, conflict)
        },
        onDismiss = viewModel::dismissDialog,
      )
    }
    is ArchiveDialogState.ArchiveDetails -> {
      ArchiveDetailsDialog(
        metadata = dialog.metadata,
        onDismiss = viewModel::dismissDialog,
      )
    }
    null -> Unit
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArchiveEntryRow(
  item: ArchiveEntryItem,
  isSelected: Boolean,
  isSelectionMode: Boolean,
  showFullPathHint: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
) {
  val glass = NovaTheme.glass
  val (icon, tint) = iconAndColorForArchiveEntry(item)
  val subtitle = remember(item, showFullPathHint) {
    buildString {
      if (item.isDirectory) {
        append("${item.childCount} item(s)")
      } else {
        if (item.uncompressedSize > 0L) {
          append(ByteFormatter.format(item.uncompressedSize))
          if (item.compressedSize > 0L && item.compressedSize != item.uncompressedSize) {
            append(" (comp. ${ByteFormatter.format(item.compressedSize)})")
          }
        } else if (item.compressedSize > 0L) {
          append("Compressed ${ByteFormatter.format(item.compressedSize)}")
        } else {
          append("File")
        }
      }
      if (item.isEncrypted) append(" • Encrypted")
      if (showFullPathHint) append(" • ${item.parentPath}")
    }
  }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(NovaTheme.shapes.card)
      .minimumInteractiveComponentSize()
      .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    shape = NovaTheme.shapes.card,
    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else glass.surfaceFill,
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) MaterialTheme.colorScheme.primary else glass.borderStroke,
    ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(42.dp)
          .clip(NovaTheme.shapes.chip)
          .background(tint.copy(alpha = 0.16f))
          .border(1.dp, tint.copy(alpha = 0.3f), NovaTheme.shapes.chip),
        contentAlignment = Alignment.Center,
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = item.name,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (item.isEncrypted) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = "Encrypted",
          tint = NovaPalette.WarningAmber,
          modifier = Modifier
            .padding(horizontal = 6.dp)
            .size(16.dp),
        )
      }
      if (isSelectionMode) {
        Icon(
          imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
          contentDescription = if (isSelected) "Selected" else "Not selected",
          tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(4.dp),
        )
      }
    }
  }
}

@Composable
private fun ArchiveProgressCard(
  progress: ArchiveOperationProgress,
  onCancel: () -> Unit,
) {
  NovaGlassCard(modifier = Modifier.fillMaxWidth(), elevated = true) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = progress.operationLabel,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = progress.currentEntryName,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      TextButton(onClick = onCancel) {
        Text("Cancel")
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    LinearProgressIndicator(
      progress = { progress.fraction },
      modifier = Modifier
        .fillMaxWidth()
        .height(6.dp)
        .clip(CircleShape),
      strokeCap = StrokeCap.Round,
    )
    Spacer(modifier = Modifier.height(4.dp))
    val detail = if (progress.totalBytes > 0L) {
      "${ByteFormatter.format(progress.bytesProcessed)} / ${ByteFormatter.format(progress.totalBytes)}"
    } else {
      "${progress.completedEntries} / ${progress.totalEntries} item(s)"
    }
    Text(
      text = detail,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.secondary,
    )
  }
}

@Composable
private fun ArchiveSortButton(
  activeSort: ArchiveSortOption,
  onSelectSort: (ArchiveSortOption) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    NovaIconActionButton(
      icon = Icons.AutoMirrored.Filled.Sort,
      contentDescription = "Sort entries",
      onClick = { expanded = true },
    )
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      ArchiveSortOption.entries.forEach { option ->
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
private fun iconAndColorForArchiveEntry(item: ArchiveEntryItem): Pair<ImageVector, Color> {
  if (item.isDirectory) return Icons.Filled.Folder to NovaPalette.WarningAmberBright
  return when (item.extensionLabel) {
    "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp" ->
      Icons.Filled.Image to MaterialTheme.colorScheme.primary
    "mp4", "mkv", "mov", "webm", "avi" ->
      Icons.Filled.VideoFile to MaterialTheme.colorScheme.secondary
    "mp3", "aac", "wav", "ogg", "flac", "m4a" ->
      Icons.Filled.AudioFile to Color(0xFFEC4899)
    "pdf", "txt", "md", "json", "xml", "csv", "log", "kt", "java", "doc", "docx" ->
      Icons.Filled.Description to MaterialTheme.colorScheme.tertiary
    "zip", "tar", "gz", "tgz", "7z", "rar" ->
      Icons.Filled.Archive to Color(0xFF8B5CF6)
    else -> Icons.Filled.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
  }
}
