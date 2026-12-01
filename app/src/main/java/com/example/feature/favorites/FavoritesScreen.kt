package com.example.feature.favorites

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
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
import com.example.core.favorites.FavoriteItem
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.storage.FileViewMode
import com.example.core.ui.components.ItemContextAction
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaFileItem
import com.example.core.ui.components.NovaFolderItem
import com.example.core.ui.components.NovaIconActionButton
import com.example.core.ui.components.NovaLoadingIndicator
import com.example.core.ui.components.NovaTopBar
import com.example.feature.categories.formatShortDate
import com.example.feature.explorer.FilePropertiesDialog
import com.example.ui.theme.NovaTheme

@Composable
fun FavoritesScreen(
  uiState: FavoritesUiState,
  onNavigateBack: () -> Unit,
  onRefresh: () -> Unit,
  onSelectFilter: (FavoritesFilter) -> Unit,
  onOpenFavorite: (FavoriteItem) -> Unit,
  onOpenLocation: (FavoriteItem) -> Unit,
  onRemoveFavorite: (FavoriteItem) -> Unit,
  onRemoveUnavailable: () -> Unit,
  onShareEntry: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
  onDismissProperties: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize()) {
    NovaTopBar(
      title = stringResource(R.string.favorites_title),
      subtitle = if (uiState.totalCount > 0) {
        "${uiState.totalCount} pinned item(s)"
      } else {
        stringResource(R.string.favorites_subtitle)
      },
      onNavigateBack = onNavigateBack,
      actions = {
        NovaIconActionButton(
          icon = Icons.Filled.Refresh,
          contentDescription = stringResource(R.string.home_refresh),
          onClick = onRefresh,
          modifier = Modifier.testTag("favorites_refresh_button"),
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
        if (uiState.totalCount > 0) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(FavoritesFilter.entries) { filter ->
              FilterChip(
                selected = uiState.filter == filter,
                onClick = { onSelectFilter(filter) },
                label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
              )
            }
          }
        }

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
                  text = "${uiState.unavailableCount} pinned item(s) could not be found.",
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
              .testTag("favorites_error_card"),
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

        if (uiState.isLoading && uiState.items.isEmpty()) {
          NovaLoadingIndicator(
            label = "Loading favorites…",
            modifier = Modifier.testTag("favorites_loading_indicator"),
          )
        } else if (uiState.items.isEmpty() && !uiState.isRefreshing) {
          NovaEmptyState(
            icon = Icons.Filled.Star,
            title = if (uiState.totalCount == 0) {
              stringResource(R.string.home_favorites_empty_title)
            } else {
              "No ${uiState.filter.label.lowercase()} pinned"
            },
            description = stringResource(R.string.favorites_empty),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs),
          ) {
            items(uiState.items, key = { it.canonicalKey }) { item ->
              val entry = item.entry
              val pinnedDate = formatShortDate(item.addedAtMillis)
              val subtitle = if (!item.isAvailable) {
                "Unavailable • Moved, deleted, or permission revoked"
              } else if (entry.isDirectory) {
                buildString {
                  append("Folder")
                  if (entry.locationLabel.isNotBlank()) append(" • ${entry.locationLabel}")
                  if (pinnedDate.isNotEmpty()) append(" • Pinned $pinnedDate")
                }
              } else {
                buildString {
                  append(ByteFormatter.format(entry.sizeBytes))
                  if (entry.locationLabel.isNotBlank()) append(" • ${entry.locationLabel}")
                  if (pinnedDate.isNotEmpty()) append(" • Pinned $pinnedDate")
                }
              }

              val onAction: (ItemContextAction) -> Unit = { action ->
                when (action) {
                  ItemContextAction.TOGGLE_FAVORITE -> onRemoveFavorite(item)
                  ItemContextAction.OPEN_LOCATION -> onOpenLocation(item)
                  ItemContextAction.SHARE -> onShareEntry(entry)
                  ItemContextAction.PROPERTIES -> onInspectProperties(entry)
                  else -> Unit
                }
              }

              if (entry.isDirectory) {
                NovaFolderItem(
                  name = entry.name,
                  subtitle = subtitle,
                  viewMode = FileViewMode.LIST,
                  isHidden = entry.isHidden,
                  isFavorite = true,
                  showFavoriteAction = true,
                  showOpenLocationAction = item.isAvailable,
                  isUnavailable = !item.isAvailable,
                  allowMutatingActions = false,
                  onClick = { onOpenFavorite(item) },
                  onAction = onAction,
                )
              } else {
                NovaFileItem(
                  entry = entry,
                  viewMode = FileViewMode.LIST,
                  showExtension = uiState.showFileExtensions,
                  isFavorite = true,
                  showFavoriteAction = true,
                  showOpenLocationAction = item.isAvailable,
                  isUnavailable = !item.isAvailable,
                  subtitleOverride = subtitle,
                  allowMutatingActions = false,
                  onClick = { onOpenFavorite(item) },
                  onAction = onAction,
                )
              }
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
