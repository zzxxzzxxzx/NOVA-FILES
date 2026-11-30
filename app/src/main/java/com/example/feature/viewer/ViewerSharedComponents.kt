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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InsertDriveFile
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.NovaGlassButton
import com.example.core.ui.components.NovaGlassCard
import com.example.core.ui.components.NovaPrimaryButton
import com.example.ui.theme.NovaTheme
import java.text.DateFormat
import java.util.Date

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
  containerColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
  contentColor: Color = MaterialTheme.colorScheme.onSurface,
  extraActions: @Composable RowScope.() -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Surface(
    modifier = modifier.fillMaxWidth(),
    color = containerColor,
    contentColor = contentColor,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = stringResource(R.string.cd_navigate_back),
        )
      }

      Column(
        modifier = Modifier
          .weight(1f)
          .padding(horizontal = 4.dp),
      ) {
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
    }
  }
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
    NovaGlassCard(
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
        NovaPrimaryButton(
          text = stringResource(R.string.viewer_open_external),
          icon = Icons.AutoMirrored.Rounded.OpenInNew,
          onClick = onOpenExternal,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          NovaGlassButton(
            text = stringResource(R.string.action_share),
            icon = Icons.Outlined.Share,
            onClick = onShare,
            modifier = Modifier.weight(1f),
          )
          NovaGlassButton(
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
