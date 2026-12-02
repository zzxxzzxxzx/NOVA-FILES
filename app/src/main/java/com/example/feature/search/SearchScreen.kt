package com.example.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.categories.DateRangeFilter
import com.example.core.categories.SizeThresholdPreset
import com.example.core.favorites.entryKeySet
import com.example.core.storage.BrowseEntry
import com.example.core.storage.FileViewMode
import com.example.core.ui.components.ItemContextAction
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaFileItem
import com.example.core.ui.components.NovaFilterChip
import com.example.core.ui.components.NovaFolderItem
import com.example.core.ui.components.NovaLoadingIndicator
import com.example.core.ui.components.NovaSearchBar
import com.example.core.ui.components.NovaTopBar
import com.example.feature.explorer.FilePropertiesDialog
import com.example.ui.theme.NovaTheme

@Composable
fun SearchScreen(
  uiState: SearchUiState,
  onQueryChange: (String) -> Unit,
  onFilterChange: (SearchFilter) -> Unit,
  onDateFilterChange: (DateRangeFilter) -> Unit,
  onToggleMinSize: (SizeThresholdPreset) -> Unit,
  onOpenEntry: (BrowseEntry) -> Unit,
  onOpenFolder: (BrowseEntry) -> Unit = {},
  onOpenLocation: (BrowseEntry) -> Unit = {},
  onToggleFavorite: (BrowseEntry) -> Unit = {},
  onInstallApk: (BrowseEntry) -> Unit = {},
  onShareEntry: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
  onDismissProperties: () -> Unit,
  onNavigateBack: () -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val hasCriteria = uiState.query.isNotBlank() ||
    uiState.filter != SearchFilter.ALL ||
    uiState.dateFilter != DateRangeFilter.ALL ||
    uiState.minSize != null

  val searchSubtitle = when {
    !hasCriteria -> stringResource(R.string.search_subtitle)
    uiState.isSearching -> "Searching accessible locations…"
    else -> "${uiState.results.size} result${if (uiState.results.size == 1) "" else "s"}"
  }

  Column(modifier = modifier.fillMaxSize()) {
    NovaTopBar(
      title = stringResource(R.string.search_title),
      subtitle = searchSubtitle,
      onNavigateBack = onNavigateBack,
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = NovaTheme.spacing.screenHorizontal)
        .padding(top = NovaTheme.spacing.xs),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 760.dp),
        verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs),
      ) {
        NovaSearchBar(
          query = uiState.query,
          onQueryChange = onQueryChange,
          placeholder = stringResource(R.string.search_placeholder),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(SearchFilter.entries) { filter ->
            NovaFilterChip(
              selected = uiState.filter == filter,
              label = filter.label,
              onClick = { onFilterChange(filter) },
            )
          }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(DateRangeFilter.entries) { df ->
            NovaFilterChip(
              selected = uiState.dateFilter == df,
              label = df.label,
              onClick = { onDateFilterChange(df) },
            )
          }
          items(listOf(SizeThresholdPreset.MB_10, SizeThresholdPreset.MB_100)) { threshold ->
            NovaFilterChip(
              selected = uiState.minSize == threshold,
              label = threshold.label,
              onClick = { onToggleMinSize(threshold) },
            )
          }
        }

        when {
          uiState.isSearching && uiState.results.isEmpty() -> {
            NovaLoadingIndicator(label = "Searching accessible locations…")
          }
          !hasCriteria -> {
            NovaEmptyState(
              icon = Icons.Filled.Search,
              title = stringResource(R.string.search_empty_title),
              description = stringResource(R.string.search_empty_desc),
            )
          }
          uiState.results.isEmpty() -> {
            NovaEmptyState(
              icon = Icons.Outlined.SearchOff,
              title = stringResource(R.string.search_no_results_title),
              description = stringResource(R.string.search_no_results_desc),
            )
          }
          else -> {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
              verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs),
            ) {
              items(uiState.results, key = { it.uri.toString() }) { entry ->
                val isFav = entryKeySet(entry).any { it in uiState.favoriteKeys }
                val handleAction: (ItemContextAction) -> Unit = { action ->
                  when (action) {
                    ItemContextAction.INSTALL_APK -> onInstallApk(entry)
                    ItemContextAction.TOGGLE_FAVORITE -> onToggleFavorite(entry)
                    ItemContextAction.OPEN_LOCATION -> onOpenLocation(entry)
                    ItemContextAction.SHARE -> onShareEntry(entry)
                    ItemContextAction.PROPERTIES -> onInspectProperties(entry)
                    else -> onShowMessage("Open Browse to modify ${entry.name}")
                  }
                }
                if (entry.isDirectory) {
                  NovaFolderItem(
                    name = entry.name,
                    subtitle = entry.locationLabel.ifBlank { "Folder" },
                    viewMode = FileViewMode.LIST,
                    isFavorite = isFav,
                    showFavoriteAction = true,
                    showOpenLocationAction = true,
                    allowMutatingActions = false,
                    onClick = { onOpenFolder(entry) },
                    onAction = handleAction,
                  )
                } else {
                  NovaFileItem(
                    entry = entry,
                    viewMode = FileViewMode.LIST,
                    showExtension = uiState.showFileExtensions,
                    isFavorite = isFav,
                    showFavoriteAction = true,
                    showOpenLocationAction = true,
                    allowMutatingActions = false,
                    onClick = { onOpenEntry(entry) },
                    onAction = handleAction,
                  )
                }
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
