package com.example.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.favorites.FavoriteItem
import com.example.core.favorites.RecentFileItem
import com.example.core.favorites.entryKeySet
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.storage.FileViewMode
import com.example.core.storage.MediaCategory
import com.example.core.ui.components.ItemContextAction
import com.example.core.ui.components.NovaActionSheet
import com.example.core.ui.components.NovaAdaptiveLayoutBox
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaErrorState
import com.example.core.ui.components.NovaFileItem
import com.example.core.ui.components.NovaFloatingActionButton
import com.example.core.ui.components.NovaFolderItem
import com.example.core.ui.components.NovaLoadingIndicator
import com.example.core.ui.components.NovaQuickAccessTile
import com.example.core.ui.components.NovaSectionHeader
import com.example.core.ui.components.NovaSheetActionRow
import com.example.core.ui.components.NovaStorageUsageCard
import com.example.core.ui.components.NovaTopBar
import com.example.core.ui.components.NovaTopBarAction
import com.example.core.ui.components.NovaWindowWidthClass
import com.example.core.ui.components.solidBadgeTint
import com.example.feature.explorer.FilePropertiesDialog
import com.example.feature.permissions.StoragePermissionStatusBanner
import com.example.feature.recent.formatRelativeOpenedTime
import com.example.navigation.NovaRoute
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  uiState: HomeUiState,
  onNavigate: (NovaRoute) -> Unit,
  onRefreshStorage: () -> Unit,
  onRequestFullStorageAccess: () -> Unit = {},
  onOpenInternalStorage: () -> Unit = { onNavigate(NovaRoute.Explorer) },
  onOpenDownloads: () -> Unit = { onNavigate(NovaRoute.Explorer) },
  onOpenRecentFile: (RecentFileItem) -> Unit = {},
  onOpenFavorite: (FavoriteItem) -> Unit = {},
  onOpenLocation: (BrowseEntry) -> Unit = {},
  onToggleFavorite: (BrowseEntry) -> Unit = {},
  onRemoveRecent: (RecentFileItem) -> Unit = {},
  onInstallApk: (BrowseEntry) -> Unit = {},
  onShareEntry: (BrowseEntry) -> Unit = {},
  onInspectProperties: (BrowseEntry) -> Unit = {},
  onDismissProperties: () -> Unit = {},
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var overflowExpanded by remember { mutableStateOf(false) }
  var showQuickSheet by remember { mutableStateOf(false) }

  Box(modifier = modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
      NovaTopBar(
        title = stringResource(R.string.app_name),
        subtitle = uiState.greeting,
        leadingBadge = {
          Box(
            modifier = Modifier
              .size(36.dp)
              .clip(MaterialTheme.shapes.small)
              .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.Folder,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(20.dp),
            )
          }
        },
        actions = {
          NovaTopBarAction(
            icon = Icons.Filled.Search,
            contentDescription = stringResource(R.string.cd_open_search),
            onClick = { onNavigate(NovaRoute.Search) },
            modifier = Modifier.testTag("home_search_button"),
          )
          Box {
            IconButton(
              onClick = { overflowExpanded = true },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("home_overflow_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.cd_more_options),
                tint = MaterialTheme.colorScheme.onSurface,
              )
            }
            DropdownMenu(
              expanded = overflowExpanded,
              onDismissRequest = { overflowExpanded = false },
            ) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_settings)) },
                leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                modifier = Modifier.testTag("home_settings_button"),
                onClick = {
                  overflowExpanded = false
                  onNavigate(NovaRoute.Settings)
                },
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.storage_title)) },
                leadingIcon = { Icon(Icons.Filled.Analytics, contentDescription = null) },
                onClick = {
                  overflowExpanded = false
                  onNavigate(NovaRoute.Storage)
                },
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.trash_title)) },
                leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                onClick = {
                  overflowExpanded = false
                  onNavigate(NovaRoute.Trash)
                },
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.home_refresh)) },
                leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                onClick = {
                  overflowExpanded = false
                  onRefreshStorage()
                },
              )
            }
          }
        },
      )

      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        NovaAdaptiveLayoutBox { widthClass ->
        val quickAccessColumns = if (widthClass == NovaWindowWidthClass.COMPACT) 3 else 5

        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = NovaTheme.spacing.screenHorizontal)
            .padding(top = NovaTheme.spacing.xs, bottom = NovaTheme.spacing.xxl + 56.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .widthIn(max = 820.dp),
            verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sectionGap),
          ) {
            uiState.permissionSnapshot?.let { permSnap ->
              if (!permSnap.isGranted) {
                StoragePermissionStatusBanner(
                  snapshot = permSnap,
                  onGrantClick = onRequestFullStorageAccess,
                )
              }
            }

            // Storage Overview Card (Panel 1)
            NovaStorageUsageCard(
              volume = uiState.primaryVolume,
              isLoading = uiState.isLoadingStorage,
              onClick = { onNavigate(NovaRoute.Storage) },
              onRefresh = onRefreshStorage,
              modifier = Modifier.testTag("home_storage_hero_card"),
            )

            // 3x3 Quick Access Grid matching Panel 1
            Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
              val quickItems = listOf(
                QuickAccessEntry(
                  label = stringResource(R.string.qa_internal_storage),
                  icon = Icons.Filled.Smartphone,
                  color = MaterialTheme.colorScheme.primary,
                  route = NovaRoute.Explorer,
                  testTag = "qa_internal",
                ),
                QuickAccessEntry(
                  label = stringResource(R.string.qa_downloads),
                  icon = Icons.Filled.Download,
                  color = NovaColors.SheetAccent,
                  route = NovaRoute.Explorer,
                  testTag = "qa_downloads",
                ),
                QuickAccessEntry(
                  label = stringResource(R.string.qa_favorites),
                  icon = Icons.Filled.Star,
                  color = NovaTheme.surface.folderTint,
                  route = NovaRoute.Favorites,
                  testTag = "qa_favorites",
                ),
                QuickAccessEntry(
                  label = stringResource(R.string.qa_recent),
                  icon = Icons.Filled.History,
                  color = NovaColors.RecentAccent,
                  route = NovaRoute.RecentFiles,
                  testTag = "qa_recent",
                ),
                QuickAccessEntry(
                  label = stringResource(R.string.qa_images),
                  icon = Icons.Filled.Image,
                  color = NovaColors.RecentAccent,
                  route = NovaRoute.CategoryDetail(MediaCategory.IMAGES.name),
                  testTag = "qa_images",
                ),
                QuickAccessEntry(
                  label = stringResource(R.string.qa_videos),
                  icon = Icons.Filled.VideoFile,
                  color = NovaColors.VideoAccent,
                  route = NovaRoute.CategoryDetail(MediaCategory.VIDEO.name),
                  testTag = "qa_videos",
                ),
                QuickAccessEntry(
                  label = stringResource(R.string.qa_documents),
                  icon = Icons.Filled.Description,
                  color = MaterialTheme.colorScheme.primary,
                  route = NovaRoute.CategoryDetail(MediaCategory.DOCUMENTS.name),
                  testTag = "qa_documents",
                ),
                QuickAccessEntry(
                  label = stringResource(R.string.qa_audio),
                  icon = Icons.Filled.AudioFile,
                  color = NovaColors.AudioAccent,
                  route = NovaRoute.CategoryDetail(MediaCategory.AUDIO.name),
                  testTag = "qa_audio",
                ),
                QuickAccessEntry(
                  label = stringResource(R.string.qa_archives),
                  icon = Icons.Filled.Archive,
                  color = NovaColors.ArchiveAccent,
                  route = NovaRoute.CategoryDetail(MediaCategory.ARCHIVES.name),
                  testTag = "qa_archives",
                ),
              )

              quickItems.chunked(quickAccessColumns).forEach { rowItems ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs),
                ) {
                  rowItems.forEach { item ->
                    NovaQuickAccessTile(
                      title = item.label,
                      icon = item.icon,
                      accentColor = item.color,
                      onClick = {
                        when (item.testTag) {
                          "qa_internal" -> onOpenInternalStorage()
                          "qa_downloads" -> onOpenDownloads()
                          else -> onNavigate(item.route)
                        }
                      },
                      modifier = Modifier
                        .weight(1f)
                        .testTag(item.testTag),
                    )
                  }
                  repeat(quickAccessColumns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                  }
                }
              }
            }

            // Recent Files Section
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              NovaSectionHeader(
                title = stringResource(R.string.home_recent_files),
                actionLabel = stringResource(R.string.home_see_all),
                onAction = { onNavigate(NovaRoute.RecentFiles) },
              )

              if (uiState.recentError != null) {
                NovaErrorState(
                  title = stringResource(R.string.home_recent_files),
                  description = uiState.recentError,
                  onRetry = onRefreshStorage,
                )
              }
              if (uiState.isLoadingRecent && uiState.recentFiles.isEmpty()) {
                NovaLoadingIndicator(label = "Loading recent files…")
              } else if (uiState.recentFiles.isEmpty()) {
                NovaEmptyState(
                  icon = Icons.Filled.History,
                  title = stringResource(R.string.home_recent_empty_title),
                  description = stringResource(R.string.home_recent_empty_desc),
                )
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  uiState.recentFiles.forEach { item ->
                    val entry = item.entry
                    val isFav = entryKeySet(entry).any { it in uiState.favoriteKeys }
                    val subtitle = if (!item.isAvailable) {
                      "Unavailable • Moved or deleted"
                    } else {
                      "${ByteFormatter.format(entry.sizeBytes)} • ${formatRelativeOpenedTime(item.lastOpenedAtMillis)}"
                    }
                    NovaFileItem(
                      entry = entry,
                      viewMode = FileViewMode.LIST,
                      showExtension = uiState.themeSettings.showFileExtensions,
                      isFavorite = isFav,
                      showFavoriteAction = true,
                      showOpenLocationAction = item.isAvailable,
                      showRemoveFromRecentAction = true,
                      isUnavailable = !item.isAvailable,
                      subtitleOverride = subtitle,
                      allowMutatingActions = false,
                      onClick = { onOpenRecentFile(item) },
                      onAction = { action ->
                        when (action) {
                          ItemContextAction.INSTALL_APK -> onInstallApk(entry)
                          ItemContextAction.TOGGLE_FAVORITE -> onToggleFavorite(entry)
                          ItemContextAction.OPEN_LOCATION -> onOpenLocation(entry)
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

            // Favorites Section
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              NovaSectionHeader(
                title = stringResource(R.string.home_favorites),
                actionLabel = stringResource(R.string.home_see_all),
                onAction = { onNavigate(NovaRoute.Favorites) },
              )

              if (uiState.favoritesError != null) {
                NovaErrorState(
                  title = stringResource(R.string.home_favorites),
                  description = uiState.favoritesError,
                  onRetry = onRefreshStorage,
                )
              }
              if (uiState.isLoadingFavorites && uiState.favorites.isEmpty()) {
                NovaLoadingIndicator(label = "Loading favorites…")
              } else if (uiState.favorites.isEmpty()) {
                val favTint = NovaTheme.surface.folderTint
                NovaCard(
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_favorites_card"),
                  onClick = { onNavigate(NovaRoute.Favorites) },
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Box(
                      modifier = Modifier
                        .size(40.dp)
                        .clip(NovaTheme.shapes.chip)
                        .background(solidBadgeTint(favTint, NovaTheme.surface.surfacePrimary)),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = favTint,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = stringResource(R.string.home_favorites_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                      Text(
                        text = stringResource(R.string.home_favorites_empty_desc),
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
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  uiState.favorites.forEach { fav ->
                    val entry = fav.entry
                    val subtitle = if (!fav.isAvailable) {
                      "Unavailable • Moved or deleted"
                    } else if (entry.isDirectory) {
                      if (entry.locationLabel.isNotBlank()) "Folder • ${entry.locationLabel}" else "Folder"
                    } else {
                      if (entry.locationLabel.isNotBlank()) {
                        "${ByteFormatter.format(entry.sizeBytes)} • ${entry.locationLabel}"
                      } else {
                        ByteFormatter.format(entry.sizeBytes)
                      }
                    }
                    val onAction: (ItemContextAction) -> Unit = { action ->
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
                        subtitle = subtitle,
                        viewMode = FileViewMode.LIST,
                        isHidden = entry.isHidden,
                        isFavorite = true,
                        showFavoriteAction = true,
                        showOpenLocationAction = fav.isAvailable,
                        isUnavailable = !fav.isAvailable,
                        allowMutatingActions = false,
                        onClick = { onOpenFavorite(fav) },
                        onAction = onAction,
                      )
                    } else {
                      NovaFileItem(
                        entry = entry,
                        viewMode = FileViewMode.LIST,
                        showExtension = uiState.themeSettings.showFileExtensions,
                        isFavorite = true,
                        showFavoriteAction = true,
                        showOpenLocationAction = fav.isAvailable,
                        isUnavailable = !fav.isAvailable,
                        subtitleOverride = subtitle,
                        allowMutatingActions = false,
                        onClick = { onOpenFavorite(fav) },
                        onAction = onAction,
                      )
                    }
                  }
                }
              }
            }

            // Trash Recovery Banner (only surfaced on Home when recoverable items exist)
            if (uiState.trashCount > 0) {
              val trashTint = MaterialTheme.colorScheme.error
              NovaCard(
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("home_trash_card"),
                onClick = { onNavigate(NovaRoute.Trash) },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Box(
                    modifier = Modifier
                      .size(40.dp)
                      .clip(NovaTheme.shapes.chip)
                      .background(solidBadgeTint(trashTint, NovaTheme.surface.surfacePrimary)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Filled.DeleteOutline,
                      contentDescription = null,
                      tint = trashTint,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = stringResource(R.string.trash_title),
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = "${uiState.trashCount} recoverable item(s) • ${ByteFormatter.format(uiState.trashBytes)}",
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
          }
        }
      }
      }
    }

    NovaFloatingActionButton(
      icon = Icons.Filled.Add,
      contentDescription = stringResource(R.string.home_quick_jump),
      onClick = { showQuickSheet = true },
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 16.dp, bottom = 16.dp)
        .testTag("home_quick_fab"),
    )
  }

  if (showQuickSheet) {
    NovaActionSheet(
      headerTitle = stringResource(R.string.home_quick_access),
      onDismiss = { showQuickSheet = false },
    ) {
      NovaSheetActionRow(
        icon = Icons.Filled.FolderOpen,
        label = stringResource(R.string.qa_internal_storage),
        onClick = {
          showQuickSheet = false
          onOpenInternalStorage()
        },
      )
      NovaSheetActionRow(
        icon = Icons.Filled.Download,
        label = stringResource(R.string.qa_downloads),
        onClick = {
          showQuickSheet = false
          onOpenDownloads()
        },
      )
      NovaSheetActionRow(
        icon = Icons.Filled.Analytics,
        label = stringResource(R.string.storage_title),
        onClick = {
          showQuickSheet = false
          onNavigate(NovaRoute.Storage)
        },
      )
      NovaSheetActionRow(
        icon = Icons.Filled.DeleteOutline,
        label = stringResource(R.string.trash_title),
        onClick = {
          showQuickSheet = false
          onNavigate(NovaRoute.Trash)
        },
      )
    }
  }

  uiState.propertiesDialog?.let { info ->
    FilePropertiesDialog(info = info, onDismiss = onDismissProperties)
  }
}

private data class QuickAccessEntry(
  val label: String,
  val icon: ImageVector,
  val color: Color,
  val route: NovaRoute,
  val testTag: String,
)
