package com.example.feature.recent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.favorites.RecentFileItem
import com.example.core.favorites.entryKeySet
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.storage.FileViewMode
import com.example.core.ui.components.ItemContextAction
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaFileItem
import com.example.core.ui.components.NovaIconActionButton
import com.example.core.ui.components.NovaLoadingIndicator
import com.example.core.ui.components.NovaTopBar
import com.example.feature.explorer.FilePropertiesDialog
import com.example.ui.theme.NovaTheme

@Composable
fun RecentFilesScreen(
  uiState: RecentFilesUiState,
  onNavigateBack: () -> Unit,
  onRefresh: () -> Unit = {},
  onOpenRecent: (RecentFileItem) -> Unit = {},
  onOpenLocation: (RecentFileItem) -> Unit = {},
  onToggleFavorite: (BrowseEntry) -> Unit = {},
  onRemoveRecent: (RecentFileItem) -> Unit = {},
  onRemoveUnavailable: () -> Unit = {},
  onRequestClearHistory: () -> Unit = {},
  onConfirmClearHistory: () -> Unit = {},
  onDismissClearHistory: () -> Unit = {},
  onShareEntry: (BrowseEntry) -> Unit = {},
  onInspectProperties: (BrowseEntry) -> Unit = {},
  onDismissProperties: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize()) {
    NovaTopBar(
      title = stringResource(R.string.recent_title),
      subtitle = if (uiState.items.isNotEmpty()) {
        "${uiState.items.size} opened file(s)"
      } else {
        stringResource(R.string.recent_subtitle)
      },
      onNavigateBack = onNavigateBack,
      actions = {
        if (uiState.items.isNotEmpty()) {
          NovaIconActionButton(
            icon = Icons.Filled.DeleteSweep,
            contentDescription = stringResource(R.string.action_clear_history),
            onClick = onRequestClearHistory,
            modifier = Modifier.testTag("recent_clear_history_button"),
          )
        }
        NovaIconActionButton(
          icon = Icons.Filled.Refresh,
          contentDescription = stringResource(R.string.home_refresh),
          onClick = onRefresh,
          modifier = Modifier.testTag("recent_refresh_button"),
        )
      },
    )

    if (uiState.isRefreshing) {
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
        if (uiState.unavailableCount > 0) {
          NovaCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Outlined.WarningAmber,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = "${uiState.unavailableCount} file(s) are no longer available.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              TextButton(onClick = onRemoveUnavailable) {
                Icon(
                  imageVector = Icons.Filled.CleaningServices,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Clean up")
              }
            }
          }
        }

        if (uiState.errorMessage != null) {
          NovaCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("recent_error_card"),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Outlined.ErrorOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = uiState.errorMessage,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              TextButton(onClick = onRefresh) {
                Text("Retry")
              }
            }
          }
        }

        if ((uiState.isLoading || uiState.isRefreshing) && uiState.items.isEmpty()) {
          NovaLoadingIndicator(
            label = "Loading recent files…",
            modifier = Modifier.testTag("recent_loading_indicator"),
          )
        } else if (uiState.items.isEmpty() && !uiState.isRefreshing) {
          NovaEmptyState(
            icon = Icons.Filled.History,
            title = stringResource(R.string.home_recent_empty_title),
            description = stringResource(R.string.recent_empty),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs),
          ) {
            items(uiState.items, key = { it.canonicalKey }) { item ->
              val entry = item.entry
              val isFavorite = entryKeySet(entry).any { it in uiState.favoriteKeys }
              val subtitle = if (!item.isAvailable) {
                "Unavailable • File moved, deleted, or permission revoked"
              } else {
                buildString {
                  append(ByteFormatter.format(entry.sizeBytes))
                  append(" • ")
                  append(formatRelativeOpenedTime(item.lastOpenedAtMillis))
                  if (entry.locationLabel.isNotBlank()) {
                    append(" • ")
                    append(entry.locationLabel)
                  }
                }
              }

              NovaFileItem(
                entry = entry,
                viewMode = FileViewMode.LIST,
                showExtension = uiState.showFileExtensions,
                isFavorite = isFavorite,
                showFavoriteAction = true,
                showOpenLocationAction = item.isAvailable,
                showRemoveFromRecentAction = true,
                isUnavailable = !item.isAvailable,
                subtitleOverride = subtitle,
                allowMutatingActions = false,
                onClick = { onOpenRecent(item) },
                onAction = { action ->
                  when (action) {
                    ItemContextAction.TOGGLE_FAVORITE -> onToggleFavorite(entry)
                    ItemContextAction.OPEN_LOCATION -> onOpenLocation(item)
                    ItemContextAction.REMOVE_FROM_RECENT -> onRemoveRecent(item)
                    ItemContextAction.SHARE -> onShareEntry(entry)
                    ItemContextAction.PROPERTIES -> onInspectProperties(entry)
                    else -> Unit
                  }
                },
              )
            }
          }
        }
      }
    }
  }

  if (uiState.showClearConfirmDialog) {
    AlertDialog(
      onDismissRequest = onDismissClearHistory,
      title = { Text(stringResource(R.string.action_clear_history)) },
      text = {
        Text(
          text = "Remove all entries from your recently opened files history? This will not delete the actual files from storage.",
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        TextButton(onClick = onConfirmClearHistory) {
          Text(
            text = stringResource(R.string.action_clear_history),
            color = MaterialTheme.colorScheme.error,
          )
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissClearHistory) {
          Text(stringResource(R.string.browse_cancel))
        }
      },
    )
  }

  uiState.propertiesDialog?.let { info ->
    FilePropertiesDialog(info = info, onDismiss = onDismissProperties)
  }
}
