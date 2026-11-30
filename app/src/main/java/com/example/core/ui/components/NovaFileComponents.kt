package com.example.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseEntryKind
import com.example.core.storage.ByteFormatter
import com.example.core.storage.FileViewMode
import com.example.ui.theme.NovaPalette
import com.example.ui.theme.NovaTheme
import java.text.DateFormat
import java.util.Date

enum class ItemContextAction {
  COPY,
  MOVE,
  RENAME,
  COMPRESS,
  DELETE,
  SHARE,
  PROPERTIES,
}

@Composable
fun NovaFolderItem(
  name: String,
  subtitle: String,
  viewMode: FileViewMode,
  onClick: () -> Unit,
  onLongClick: () -> Unit = {},
  onAction: (ItemContextAction) -> Unit,
  isSelectionMode: Boolean = false,
  isSelected: Boolean = false,
  isHidden: Boolean = false,
  allowMutatingActions: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val accentColor = NovaPalette.WarningAmberBright
  if (viewMode == FileViewMode.GRID) {
    NovaEntryGridCard(
      name = name,
      subtitle = subtitle,
      icon = Icons.Filled.Folder,
      accentColor = accentColor,
      isDirectory = true,
      isSelectionMode = isSelectionMode,
      isSelected = isSelected,
      isHidden = isHidden,
      allowMutatingActions = allowMutatingActions,
      onClick = onClick,
      onLongClick = onLongClick,
      onAction = onAction,
      modifier = modifier,
    )
  } else {
    NovaEntryListRow(
      name = name,
      subtitle = subtitle,
      icon = Icons.Filled.Folder,
      accentColor = accentColor,
      isDirectory = true,
      isSelectionMode = isSelectionMode,
      isSelected = isSelected,
      isHidden = isHidden,
      allowMutatingActions = allowMutatingActions,
      onClick = onClick,
      onLongClick = onLongClick,
      onAction = onAction,
      modifier = modifier,
    )
  }
}

@Composable
fun NovaFileItem(
  entry: BrowseEntry,
  viewMode: FileViewMode,
  showExtension: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit = {},
  onAction: (ItemContextAction) -> Unit,
  isSelectionMode: Boolean = false,
  isSelected: Boolean = false,
  allowMutatingActions: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val displayName =
    if (showExtension || !entry.name.contains('.') || entry.name.startsWith(".") && entry.name.count { it == '.' } == 1) {
      entry.name
    } else {
      entry.name.substringBeforeLast('.')
    }
  val dateText = remember(entry.lastModifiedMillis) {
    if (entry.lastModifiedMillis > 0L) {
      DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entry.lastModifiedMillis))
    } else {
      ""
    }
  }
  val sizeText = ByteFormatter.format(entry.sizeBytes)
  val subtitle = if (dateText.isNotEmpty()) "$sizeText • $dateText" else sizeText
  val (icon, tint) = iconAndColorForKind(entry.kind)

  if (viewMode == FileViewMode.GRID) {
    NovaEntryGridCard(
      name = displayName,
      subtitle = subtitle,
      icon = icon,
      accentColor = tint,
      isDirectory = false,
      isSelectionMode = isSelectionMode,
      isSelected = isSelected,
      isHidden = entry.isHidden,
      allowMutatingActions = allowMutatingActions,
      onClick = onClick,
      onLongClick = onLongClick,
      onAction = onAction,
      modifier = modifier,
    )
  } else {
    NovaEntryListRow(
      name = displayName,
      subtitle = subtitle,
      icon = icon,
      accentColor = tint,
      isDirectory = false,
      isSelectionMode = isSelectionMode,
      isSelected = isSelected,
      isHidden = entry.isHidden,
      allowMutatingActions = allowMutatingActions,
      onClick = onClick,
      onLongClick = onLongClick,
      onAction = onAction,
      modifier = modifier,
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NovaEntryListRow(
  name: String,
  subtitle: String,
  icon: ImageVector,
  accentColor: Color,
  isDirectory: Boolean,
  isSelectionMode: Boolean,
  isSelected: Boolean,
  isHidden: Boolean,
  allowMutatingActions: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onAction: (ItemContextAction) -> Unit,
  modifier: Modifier = Modifier,
) {
  val glass = NovaTheme.glass
  val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else glass.borderStroke
  val containerColor = if (isSelected) {
    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
  } else {
    glass.surfaceFill
  }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .alpha(if (isHidden) 0.72f else 1f)
      .clip(NovaTheme.shapes.card)
      .minimumInteractiveComponentSize()
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick,
      ),
    shape = NovaTheme.shapes.card,
    color = containerColor,
    shadowElevation = glass.cardElevation,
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
          .size(44.dp)
          .clip(NovaTheme.shapes.chip)
          .background(accentColor.copy(alpha = 0.16f))
          .border(1.dp, accentColor.copy(alpha = 0.28f), NovaTheme.shapes.chip),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(22.dp),
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = name,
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
      if (isSelectionMode) {
        Icon(
          imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
          contentDescription = if (isSelected) "Selected" else "Not selected",
          tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(12.dp),
        )
      } else {
        NovaItemActionMenu(
          isDirectory = isDirectory,
          allowMutatingActions = allowMutatingActions,
          onAction = onAction,
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NovaEntryGridCard(
  name: String,
  subtitle: String,
  icon: ImageVector,
  accentColor: Color,
  isDirectory: Boolean,
  isSelectionMode: Boolean,
  isSelected: Boolean,
  isHidden: Boolean,
  allowMutatingActions: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onAction: (ItemContextAction) -> Unit,
  modifier: Modifier = Modifier,
) {
  val glass = NovaTheme.glass
  val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else glass.borderStroke
  val containerColor = if (isSelected) {
    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
  } else {
    glass.surfaceFill
  }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .alpha(if (isHidden) 0.72f else 1f)
      .clip(NovaTheme.shapes.card)
      .minimumInteractiveComponentSize()
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick,
      ),
    shape = NovaTheme.shapes.card,
    color = containerColor,
    shadowElevation = glass.cardElevation,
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
            .size(44.dp)
            .clip(NovaTheme.shapes.chip)
            .background(accentColor.copy(alpha = 0.16f))
            .border(1.dp, accentColor.copy(alpha = 0.28f), NovaTheme.shapes.chip),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(22.dp),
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
          NovaItemActionMenu(
            isDirectory = isDirectory,
            allowMutatingActions = allowMutatingActions,
            onAction = onAction,
          )
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = name,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun NovaItemActionMenu(
  isDirectory: Boolean,
  onAction: (ItemContextAction) -> Unit,
  allowMutatingActions: Boolean = true,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }

  Box(modifier = modifier) {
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

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      if (allowMutatingActions) {
        DropdownMenuItem(
          text = { Text(stringResource(R.string.action_copy)) },
          leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
          onClick = {
            expanded = false
            onAction(ItemContextAction.COPY)
          },
        )
        DropdownMenuItem(
          text = { Text(stringResource(R.string.action_move)) },
          leadingIcon = { Icon(Icons.Outlined.DriveFileMove, contentDescription = null) },
          onClick = {
            expanded = false
            onAction(ItemContextAction.MOVE)
          },
        )
        DropdownMenuItem(
          text = { Text(stringResource(R.string.action_rename)) },
          leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null) },
          onClick = {
            expanded = false
            onAction(ItemContextAction.RENAME)
          },
        )
        DropdownMenuItem(
          text = { Text(stringResource(R.string.action_compress)) },
          leadingIcon = { Icon(Icons.Outlined.FolderZip, contentDescription = null) },
          onClick = {
            expanded = false
            onAction(ItemContextAction.COMPRESS)
          },
        )
      }
      if (!isDirectory) {
        DropdownMenuItem(
          text = { Text(stringResource(R.string.action_share)) },
          leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
          onClick = {
            expanded = false
            onAction(ItemContextAction.SHARE)
          },
        )
      }
      DropdownMenuItem(
        text = { Text(stringResource(R.string.action_details)) },
        leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
        onClick = {
          expanded = false
          onAction(ItemContextAction.PROPERTIES)
        },
      )
      if (allowMutatingActions) {
        DropdownMenuItem(
          text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
          leadingIcon = {
            Icon(
              Icons.Outlined.DeleteOutline,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
            )
          },
          onClick = {
            expanded = false
            onAction(ItemContextAction.DELETE)
          },
        )
      }
    }
  }
}

@Composable
private fun iconAndColorForKind(kind: BrowseEntryKind): Pair<ImageVector, Color> =
  when (kind) {
    BrowseEntryKind.FOLDER -> Icons.Filled.Folder to NovaPalette.WarningAmberBright
    BrowseEntryKind.IMAGE -> Icons.Filled.Image to MaterialTheme.colorScheme.primary
    BrowseEntryKind.VIDEO -> Icons.Filled.VideoFile to MaterialTheme.colorScheme.secondary
    BrowseEntryKind.AUDIO -> Icons.Filled.AudioFile to Color(0xFFEC4899)
    BrowseEntryKind.DOCUMENT -> Icons.Filled.Description to MaterialTheme.colorScheme.tertiary
    BrowseEntryKind.APK -> Icons.Filled.Android to NovaPalette.WarningAmber
    BrowseEntryKind.ARCHIVE -> Icons.Filled.Archive to Color(0xFF8B5CF6)
    BrowseEntryKind.OTHER -> Icons.Filled.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
  }
