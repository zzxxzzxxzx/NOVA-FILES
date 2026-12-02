package com.example.feature.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaOutlinedButton
import com.example.core.ui.components.NovaPrimaryButton
import com.example.ui.theme.NovaTheme
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerTopBar(
  title: String,
  subtitle: String? = null,
  onBack: () -> Unit,
  onOpenWith: () -> Unit,
  onShare: () -> Unit,
  onRename: (() -> Unit)? = null,
  onProperties: () -> Unit,
  onDelete: (() -> Unit)? = null,
  isFavorite: Boolean = false,
  onToggleFavorite: (() -> Unit)? = null,
  containerColor: Color = MaterialTheme.colorScheme.surface,
  contentColor: Color = MaterialTheme.colorScheme.onSurface,
  extraActions: @Composable RowScope.() -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  TopAppBar(
    modifier = modifier,
    windowInsets = WindowInsets.statusBars,
    colors = TopAppBarDefaults.topAppBarColors(
      containerColor = containerColor,
      navigationIconContentColor = contentColor,
      titleContentColor = contentColor,
      actionIconContentColor = contentColor,
    ),
    navigationIcon = {
      IconButton(
        onClick = onBack,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = stringResource(R.string.cd_navigate_back),
        )
      }
    },
    title = {
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    },
    actions = {
      if (onToggleFavorite != null) {
        IconButton(
          onClick = onToggleFavorite,
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
            contentDescription = stringResource(
              if (isFavorite) R.string.action_remove_favorite else R.string.action_add_favorite,
            ),
            tint = if (isFavorite) NovaTheme.surface.folderTint else contentColor,
          )
        }
      }

      extraActions()

      Box {
        IconButton(
          onClick = { menuExpanded = true },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Filled.MoreVert,
            contentDescription = stringResource(R.string.cd_more_options),
          )
        }
        DropdownMenu(
          expanded = menuExpanded,
          onDismissRequest = { menuExpanded = false },
        ) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.action_open_with)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
            onClick = {
              menuExpanded = false
              onOpenWith()
            },
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.action_share)) },
            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
            onClick = {
              menuExpanded = false
              onShare()
            },
          )
          if (onToggleFavorite != null) {
            DropdownMenuItem(
              text = {
                Text(
                  stringResource(
                    if (isFavorite) R.string.action_remove_favorite else R.string.action_add_favorite,
                  ),
                )
              },
              leadingIcon = {
                Icon(
                  imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                  contentDescription = null,
                  tint = if (isFavorite) NovaTheme.surface.folderTint else MaterialTheme.colorScheme.onSurface,
                )
              },
              onClick = {
                menuExpanded = false
                onToggleFavorite()
              },
            )
          }
          if (onRename != null) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.action_rename)) },
              leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onRename()
              },
            )
          }
          DropdownMenuItem(
            text = { Text(stringResource(R.string.action_details)) },
            leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
            onClick = {
              menuExpanded = false
              onProperties()
            },
          )
          if (onDelete != null) {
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
                menuExpanded = false
                onDelete()
              },
            )
          }
        }
      }
    },
  )
}

@Composable
fun UnsupportedViewerContent(
  entry: BrowseEntry,
  title: String = stringResource(R.string.viewer_unsupported_title),
  description: String = stringResource(R.string.viewer_unsupported_desc),
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
  onProperties: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val modifiedLabel = remember(entry.lastModifiedMillis) {
    if (entry.lastModifiedMillis > 0L) {
      DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(entry.lastModifiedMillis))
    } else {
      "Unknown"
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .padding(NovaTheme.spacing.screenHorizontal),
    contentAlignment = Alignment.Center,
  ) {
    NovaCard(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 520.dp),
      elevated = true,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.InsertDriveFile,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(48.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "${entry.name} • ${ByteFormatter.format(entry.sizeBytes)} • $modifiedLabel",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.secondary,
        )
        if (!entry.mimeType.isNullOrBlank()) {
          Text(
            text = entry.mimeType,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        val isApk = com.example.core.storage.FileLauncher.isApkEntry(entry)
        NovaPrimaryButton(
          text = if (isApk) "Install APK" else stringResource(R.string.viewer_open_external),
          icon = Icons.AutoMirrored.Rounded.OpenInNew,
          onClick = onOpenExternal,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          NovaOutlinedButton(
            text = stringResource(R.string.action_share),
            icon = Icons.Outlined.Share,
            onClick = onShare,
            modifier = Modifier.weight(1f),
          )
          NovaOutlinedButton(
            text = stringResource(R.string.action_details),
            icon = Icons.Outlined.Info,
            onClick = onProperties,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}
