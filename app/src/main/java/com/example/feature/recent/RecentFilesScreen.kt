package com.example.feature.recent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.storage.FileViewMode
import com.example.core.ui.components.ItemContextAction
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaFileItem
import com.example.core.ui.components.NovaIconActionButton
import com.example.core.ui.components.NovaTopBar
import com.example.feature.categories.formatShortDate
import com.example.feature.explorer.FilePropertiesDialog
import com.example.ui.theme.NovaTheme

@Composable
fun RecentFilesScreen(
  uiState: RecentFilesUiState,
  onNavigateBack: () -> Unit,
  onRefresh: () -> Unit = {},
  onOpenEntry: (BrowseEntry, List<BrowseEntry>) -> Unit = { _, _ -> },
  onShareEntry: (BrowseEntry) -> Unit = {},
  onInspectProperties: (BrowseEntry) -> Unit = {},
  onDismissProperties: () -> Unit = {},
  onShowMessage: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize()) {
    NovaTopBar(
      title = stringResource(R.string.recent_title),
      subtitle = "${uiState.items.size} file(s)",
      onNavigateBack = onNavigateBack,
      actions = {
        NovaIconActionButton(
          icon = Icons.Filled.Refresh,
          contentDescription = stringResource(R.string.home_refresh),
          onClick = onRefresh,
        )
      },
    )

    if (uiState.isScanning) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
          .widthIn(max = 760.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (uiState.items.isEmpty() && !uiState.isScanning) {
          NovaEmptyState(
            icon = Icons.Filled.History,
            title = stringResource(R.string.home_recent_empty_title),
            description = stringResource(R.string.recent_empty),
          )
        } else {
          Text(
            text = "Sorted by MediaStore Date Added or SAF/Workspace Last Modified.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          val allEntries = uiState.items.map { it.entry }
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs),
          ) {
            items(uiState.items, key = { it.entry.uri.toString() }) { item ->
              val timeLabel = if (item.hasExplicitAddedDate) "Added" else "Modified"
              val dateText = formatShortDate(item.effectiveRecentTimestamp)
              val note = "${ByteFormatter.format(item.entry.sizeBytes)} • $timeLabel $dateText"
              NovaFileItem(
                entry = item.entry.copy(locationLabel = note),
                viewMode = FileViewMode.LIST,
                showExtension = uiState.showFileExtensions,
                allowMutatingActions = false,
                onClick = { onOpenEntry(item.entry, allEntries) },
                onAction = { action ->
                  when (action) {
                    ItemContextAction.SHARE -> onShareEntry(item.entry)
                    ItemContextAction.PROPERTIES -> onInspectProperties(item.entry)
                    else -> onShowMessage("Open Categories or Browse to delete/modify ${item.entry.name}")
                  }
                },
              )
            }
          }
        }
      }
    }
  }

  uiState.propertiesDialog?.let { info ->
    FilePropertiesDialog(info = info, onDismiss = onDismissProperties)
  }
}
