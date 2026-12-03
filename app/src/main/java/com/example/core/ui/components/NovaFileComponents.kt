package com.example.core.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme
import java.text.DateFormat
import java.util.Date

enum class ItemContextAction {
  INSTALL_APK,
  TOGGLE_FAVORITE,
  OPEN_LOCATION,
  REMOVE_FROM_RECENT,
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
  isFavorite: Boolean = false,
  showFavoriteAction: Boolean = false,
  showOpenLocationAction: Boolean = false,
  isUnavailable: Boolean = false,
  allowMutatingActions: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val accentColor = NovaTheme.surface.folderTint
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
      isFavorite = isFavorite,
      showFavoriteAction = showFavoriteAction,
      showOpenLocationAction = showOpenLocationAction,
      showRemoveFromRecentAction = false,
      isUnavailable = isUnavailable,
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
      isFavorite = isFavorite,
      showFavoriteAction = showFavoriteAction,
      showOpenLocationAction = showOpenLocationAction,
      showRemoveFromRecentAction = false,
      isUnavailable = isUnavailable,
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
  isFavorite: Boolean = false,
  showFavoriteAction: Boolean = false,
  showOpenLocationAction: Boolean = false,
  showRemoveFromRecentAction: Boolean = false,
  isUnavailable: Boolean = false,
  subtitleOverride: String? = null,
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
  val subtitle = subtitleOverride ?: if (dateText.isNotEmpty()) "$sizeText • $dateText" else sizeText
  val (icon, tint) = iconAndColorForKind(entry.kind)
  val isApk = entry.kind == BrowseEntryKind.APK || entry.extensionLabel.equals("apk", ignoreCase = true)

  if (viewMode == FileViewMode.GRID) {
    NovaEntryGridCard(
      name = displayName,
      subtitle = subtitle,
      icon = icon,
      accentColor = tint,
      isDirectory = false,
      isApk = isApk,
      isSelectionMode = isSelectionMode,
      isSelected = isSelected,
      isHidden = entry.isHidden,
      isFavorite = isFavorite,
      showFavoriteAction = showFavoriteAction,
      showOpenLocationAction = showOpenLocationAction,
      showRemoveFromRecentAction = showRemoveFromRecentAction,
      isUnavailable = isUnavailable,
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
      isApk = isApk,
      isSelectionMode = isSelectionMode,
      isSelected = isSelected,
      isHidden = entry.isHidden,
      isFavorite = isFavorite,
      showFavoriteAction = showFavoriteAction,
      showOpenLocationAction = showOpenLocationAction,
      showRemoveFromRecentAction = showRemoveFromRecentAction,
      isUnavailable = isUnavailable,
      allowMutatingActions = allowMutatingActions,
      onClick = onClick,
      onLongClick = onLongClick,
      onAction = onAction,
      modifier = modifier,
    )
  }
}

/**
 * Clean borderless list row matching the reference specification:
 * - Unselected rows sit directly on the canvas with crisp leading icon/badge and trailing overflow menu.
 * - Selection mode displays a left-side circular checkmark/radio indicator and tonal highlight only on selected items.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NovaEntryListRow(
  name: String,
  subtitle: String,
  icon: ImageVector,
  accentColor: Color,
  isDirectory: Boolean,
  isApk: Boolean = false,
  isSelectionMode: Boolean,
  isSelected: Boolean,
  isHidden: Boolean,
  isFavorite: Boolean,
  showFavoriteAction: Boolean,
  showOpenLocationAction: Boolean,
  showRemoveFromRecentAction: Boolean,
  isUnavailable: Boolean,
  allowMutatingActions: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onAction: (ItemContextAction) -> Unit,
  modifier: Modifier = Modifier,
) {
  val rowBackground = if (isSelected) {
    MaterialTheme.colorScheme.primaryContainer
  } else {
    Color.Transparent
  }
  val effectiveAlpha = when {
    isUnavailable -> 0.65f
    isHidden -> 0.72f
    else -> 1f
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(NovaTheme.shapes.card)
      .background(rowBackground)
      .alpha(effectiveAlpha)
      .minimumInteractiveComponentSize()
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick,
      )
      .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (isSelectionMode) {
      Icon(
        imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
        contentDescription = null,
        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
          .padding(end = 10.dp)
          .size(22.dp),
      )
    }

    if (isDirectory) {
      Box(
        modifier = Modifier.size(40.dp),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(34.dp),
        )
      }
    } else {
      val badgeFill = solidBadgeTint(
        accentColor = accentColor,
        baseSurface = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
      )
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
          tint = accentColor,
          modifier = Modifier.size(20.dp),
        )
      }
    }

    Spacer(modifier = Modifier.width(12.dp))

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Text(
          text = name,
          style = MaterialTheme.typography.titleSmall,
          color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        if (isFavorite) {
          Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = stringResource(R.string.favorites_title),
            tint = NovaTheme.surface.folderTint,
            modifier = Modifier.size(13.dp),
          )
        }
      }
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = if (isUnavailable) {
          MaterialTheme.colorScheme.error
        } else if (isSelected) {
          MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (!isSelectionMode || isSelected) {
      NovaItemActionMenu(
        isDirectory = isDirectory,
        onAction = onAction,
        isApk = isApk,
        isFavorite = isFavorite,
        showFavoriteAction = showFavoriteAction,
        showOpenLocationAction = showOpenLocationAction,
        showRemoveFromRecentAction = showRemoveFromRecentAction,
        isUnavailable = isUnavailable,
        allowMutatingActions = allowMutatingActions,
        itemTitle = name,
        itemSubtitle = subtitle,
        itemIcon = icon,
        itemAccentColor = accentColor,
      )
    }
  }
}

@Composable
private fun NovaEntryGridCard(
  name: String,
  subtitle: String,
  icon: ImageVector,
  accentColor: Color,
  isDirectory: Boolean,
  isApk: Boolean = false,
  isSelectionMode: Boolean,
  isSelected: Boolean,
  isHidden: Boolean,
  isFavorite: Boolean,
  showFavoriteAction: Boolean,
  showOpenLocationAction: Boolean,
  showRemoveFromRecentAction: Boolean,
  isUnavailable: Boolean,
  allowMutatingActions: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onAction: (ItemContextAction) -> Unit,
  modifier: Modifier = Modifier,
) {
  val containerColor = if (isSelected) {
    MaterialTheme.colorScheme.primaryContainer
  } else {
    NovaTheme.surface.surfacePrimary
  }
  val badgeFill = solidBadgeTint(accentColor, containerColor)
  val effectiveAlpha = when {
    isUnavailable -> 0.68f
    isHidden -> 0.72f
    else -> 1f
  }

  NovaSelectableCard(
    selected = isSelected,
    onClick = onClick,
    onLongClick = onLongClick,
    modifier = modifier
      .fillMaxWidth()
      .alpha(effectiveAlpha),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        if (isDirectory) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(38.dp),
          )
        } else {
          Box(
            modifier = Modifier
              .size(NovaTheme.iconSizes.badgeBox)
              .clip(NovaTheme.shapes.chip)
              .background(badgeFill),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(NovaTheme.iconSizes.lg),
            )
          }
        }
        if (isSelectionMode) {
          Checkbox(
            checked = isSelected,
            onCheckedChange = null,
          )
        } else {
          NovaItemActionMenu(
            isDirectory = isDirectory,
            onAction = onAction,
            isApk = isApk,
            isFavorite = isFavorite,
            showFavoriteAction = showFavoriteAction,
            showOpenLocationAction = showOpenLocationAction,
            showRemoveFromRecentAction = showRemoveFromRecentAction,
            isUnavailable = isUnavailable,
            allowMutatingActions = allowMutatingActions,
            itemTitle = name,
            itemSubtitle = subtitle,
            itemIcon = icon,
            itemAccentColor = accentColor,
          )
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = name,
          style = MaterialTheme.typography.titleSmall,
          color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        if (isFavorite) {
          Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = stringResource(R.string.favorites_title),
            tint = NovaTheme.surface.folderTint,
            modifier = Modifier.size(14.dp),
          )
        }
      }
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = if (isUnavailable) {
          MaterialTheme.colorScheme.error
        } else if (isSelected) {
          MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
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
  isApk: Boolean = false,
  isFavorite: Boolean = false,
  showFavoriteAction: Boolean = false,
  showOpenLocationAction: Boolean = false,
  showRemoveFromRecentAction: Boolean = false,
  isUnavailable: Boolean = false,
  allowMutatingActions: Boolean = true,
  modifier: Modifier = Modifier,
  itemTitle: String? = null,
  itemSubtitle: String? = null,
  itemIcon: ImageVector? = null,
  itemAccentColor: Color = MaterialTheme.colorScheme.primary,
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

    if (expanded) {
      NovaActionSheet(
        onDismiss = { expanded = false },
        headerTitle = itemTitle,
        headerSubtitle = itemSubtitle,
        headerIcon = itemIcon,
        headerAccentColor = itemAccentColor,
      ) {
        if (isApk && !isDirectory && !isUnavailable) {
          NovaSheetActionRow(
            icon = Icons.Outlined.InstallMobile,
            label = "Install APK",
            onClick = {
              expanded = false
              onAction(ItemContextAction.INSTALL_APK)
            },
          )
        }
        if (showFavoriteAction) {
          NovaSheetActionRow(
            icon = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
            label = stringResource(
              if (isFavorite) R.string.action_remove_favorite else R.string.action_add_favorite,
            ),
            tint = if (isFavorite) NovaTheme.surface.folderTint else null,
            onClick = {
              expanded = false
              onAction(ItemContextAction.TOGGLE_FAVORITE)
            },
          )
        }
        if (showOpenLocationAction) {
          NovaSheetActionRow(
            icon = Icons.Outlined.FolderOpen,
            label = stringResource(R.string.action_open_location),
            onClick = {
              expanded = false
              onAction(ItemContextAction.OPEN_LOCATION)
            },
          )
        }
        if (showRemoveFromRecentAction) {
          NovaSheetActionRow(
            icon = Icons.Outlined.Close,
            label = stringResource(R.string.action_remove_recent),
            onClick = {
              expanded = false
              onAction(ItemContextAction.REMOVE_FROM_RECENT)
            },
          )
        }
        if (!isDirectory && !isUnavailable) {
          NovaSheetActionRow(
            icon = Icons.Outlined.Share,
            label = stringResource(R.string.action_share),
            onClick = {
              expanded = false
              onAction(ItemContextAction.SHARE)
            },
          )
        }
        if (allowMutatingActions && !isUnavailable) {
          NovaSheetActionRow(
            icon = Icons.Outlined.ContentCopy,
            label = stringResource(R.string.action_copy),
            onClick = {
              expanded = false
              onAction(ItemContextAction.COPY)
            },
          )
          NovaSheetActionRow(
            icon = Icons.Outlined.DriveFileMove,
            label = stringResource(R.string.action_move),
            onClick = {
              expanded = false
              onAction(ItemContextAction.MOVE)
            },
          )
          NovaSheetActionRow(
            icon = Icons.Outlined.DriveFileRenameOutline,
            label = stringResource(R.string.action_rename),
            onClick = {
              expanded = false
              onAction(ItemContextAction.RENAME)
            },
          )
          NovaSheetActionRow(
            icon = Icons.Outlined.FolderZip,
            label = stringResource(R.string.action_compress),
            onClick = {
              expanded = false
              onAction(ItemContextAction.COMPRESS)
            },
          )
        }
        if (!isUnavailable) {
          NovaSheetActionRow(
            icon = Icons.Outlined.Info,
            label = stringResource(R.string.action_details),
            onClick = {
              expanded = false
              onAction(ItemContextAction.PROPERTIES)
            },
          )
        }
        if (allowMutatingActions && !isUnavailable) {
          NovaSheetActionRow(
            icon = Icons.Outlined.DeleteOutline,
            label = stringResource(R.string.action_delete),
            isDestructive = true,
            onClick = {
              expanded = false
              onAction(ItemContextAction.DELETE)
            },
          )
        }
      }
    }
  }
}

@Composable
private fun iconAndColorForKind(kind: BrowseEntryKind): Pair<ImageVector, Color> =
  when (kind) {
    BrowseEntryKind.FOLDER -> Icons.Filled.Folder to NovaTheme.surface.folderTint
    BrowseEntryKind.IMAGE -> Icons.Filled.Image to MaterialTheme.colorScheme.primary
    BrowseEntryKind.VIDEO -> Icons.Filled.VideoFile to NovaColors.VideoAccent
    BrowseEntryKind.AUDIO -> Icons.Filled.AudioFile to NovaColors.AudioAccent
    BrowseEntryKind.DOCUMENT -> Icons.Filled.Description to MaterialTheme.colorScheme.tertiary
    BrowseEntryKind.APK -> Icons.Filled.Android to NovaTheme.surface.apkTint
    BrowseEntryKind.ARCHIVE -> Icons.Filled.Archive to NovaColors.ArchiveAccent
    BrowseEntryKind.OTHER -> Icons.Filled.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
  }
