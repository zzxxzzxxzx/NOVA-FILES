package com.example.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.core.ui.components.NovaAdaptiveLayoutBox
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaFileItem
import com.example.core.ui.components.NovaFolderItem
import com.example.core.ui.components.NovaIconActionButton
import com.example.core.ui.components.NovaLoadingIndicator
import com.example.core.ui.components.NovaQuickAccessTile
import com.example.core.ui.components.NovaStorageUsageCard
import com.example.core.ui.components.NovaWindowWidthClass
import com.example.core.ui.components.solidBadgeTint
import com.example.feature.explorer.FilePropertiesDialog
import com.example.feature.permissions.StoragePermissionStatusBanner
import com.example.feature.recent.formatRelativeOpenedTime
import com.example.navigation.NovaRoute
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme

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
  onShareEntry: (BrowseEntry) -> Unit = {},
  onInspectProperties: (BrowseEntry) -> Unit = {},
  onDismissProperties: () -> Unit = {},
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    // Simplified Minimal Header
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(
          horizontal = NovaTheme.spacing.screenHorizontal,
          vertical = NovaTheme.spacing.sm,
        ),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(NovaTheme.shapes.chip)
            .background(MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
          Text(
            text = "NOVA Files",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = uiState.greeting,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NovaIconActionButton(
          icon = Icons.Filled.DeleteOutline,
          contentDescription = stringResource(R.string.trash_title),
          onClick = { onNavigate(NovaRoute.Trash) },
          modifier = Modifier.testTag("home_trash_button"),
        )
        NovaIconActionButton(
          icon = Icons.Filled.Search,
          contentDescription = stringResource(R.string.cd_open_search),
          onClick = { onNavigate(NovaRoute.Search) },
          modifier = Modifier.testTag("home_search_button"),
        )
        NovaIconActionButton(
          icon = Icons.Filled.Settings,
          contentDescription = stringResource(R.string.cd_open_settings),
          onClick = { onNavigate(NovaRoute.Settings) },
          modifier = Modifier.testTag("home_settings_button"),
        )
      }
    }

    HorizontalDivider(color = NovaTheme.surface.border)

    NovaAdaptiveLayoutBox { widthClass ->
      val quickAccessColumns = if (widthClass == NovaWindowWidthClass.COMPACT) 4 else 8

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = NovaTheme.spacing.screenHorizontal)
          .padding(top = NovaTheme.spacing.md, bottom = NovaTheme.spacing.xxl),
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

          // Storage Overview
          NovaStorageUsageCard(
            volume = uiState.primaryVolume,
            isLoading = uiState.isLoadingStorage,
            onClick = { onNavigate(NovaRoute.Storage) },
            onRefresh = onRefreshStorage,
            modifier = Modifier.testTag("home_storage_hero_card"),
          )

          // Quick Access Grid
          Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
            SectionHeader(
              title = stringResource(R.string.home_quick_access),
              actionLabel = stringResource(R.string.home_see_all),
              onAction = { onNavigate(NovaRoute.Categories) },
            )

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
                color = MaterialTheme.colorScheme.secondary,
                route = NovaRoute.Explorer,
                testTag = "qa_downloads",
              ),
              QuickAccessEntry(
                label = stringResource(R.string.qa_images),
                icon = Icons.Filled.Image,
                color = MaterialTheme.colorScheme.primary,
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
                color = NovaTheme.surface.successTint,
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

          // Minimal File-Category Summaries
          Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
            SectionHeader(
              title = stringResource(R.string.categories_title),
              actionLabel = stringResource(R.string.home_see_all),
              onAction = { onNavigate(NovaRoute.Categories) },
            )
            val summaryCategories = listOf(
              MediaCategory.IMAGES to Icons.Filled.Image,
              MediaCategory.VIDEO to Icons.Filled.VideoFile,
              MediaCategory.AUDIO to Icons.Filled.AudioFile,
              MediaCategory.DOCUMENTS to Icons.Filled.Description,
              MediaCategory.APK_FILES to Icons.Filled.Android,
              MediaCategory.ARCHIVES to Icons.Filled.Archive,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
              items(summaryCategories, key = { it.first.name }) { (category, icon) ->
                val count = uiState.categoryCounts[category]
                Surface(
                  onClick = { onNavigate(NovaRoute.CategoryDetail(category.name)) },
                  shape = NovaTheme.shapes.chip,
                  color = NovaTheme.surface.surfacePrimary,
                  border = BorderStroke(1.dp, NovaTheme.surface.border),
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = icon,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(18.dp),
                    )
                    Text(
                      text = category.label,
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (count != null) {
                      Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                      )
                    }
                  }
                }
              }
            }
          }

          // Recent Files Section (Recently Opened)
          Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
            SectionHeader(
              title = stringResource(R.string.home_recent_files),
              actionLabel = stringResource(R.string.home_see_all),
              onAction = { onNavigate(NovaRoute.RecentFiles) },
            )

            if (uiState.recentError != null) {
              HomeSectionErrorCard(
                message = uiState.recentError,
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
              Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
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
          Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
            SectionHeader(
              title = stringResource(R.string.home_favorites),
              actionLabel = stringResource(R.string.home_see_all),
              onAction = { onNavigate(NovaRoute.Favorites) },
            )

            if (uiState.favoritesError != null) {
              HomeSectionErrorCard(
                message = uiState.favoritesError,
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
                      .size(44.dp)
                      .clip(NovaTheme.shapes.chip)
                      .background(solidBadgeTint(favTint, MaterialTheme.colorScheme.surface)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Star,
                      contentDescription = null,
                      tint = favTint,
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
              Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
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

          // Trash & Recovery Summary Entry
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
                  .size(44.dp)
                  .clip(NovaTheme.shapes.chip)
                  .background(solidBadgeTint(trashTint, MaterialTheme.colorScheme.surface)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.DeleteOutline,
                  contentDescription = null,
                  tint = trashTint,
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
                  text = if (uiState.trashCount == 0) {
                    stringResource(R.string.trash_home_empty_desc)
                  } else {
                    "${uiState.trashCount} item(s) • ${ByteFormatter.format(uiState.trashBytes)}"
                  },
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

  uiState.propertiesDialog?.let { info ->
    FilePropertiesDialog(info = info, onDismiss = onDismissProperties)
  }
}

@Composable
private fun HomeSectionErrorCard(
  message: String,
  onRetry: () -> Unit,
) {
  NovaCard(
    modifier = Modifier.fillMaxWidth(),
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
          text = message,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      TextButton(onClick = onRetry) {
        Text("Retry")
      }
    }
  }
}

@Composable
private fun SectionHeader(
  title: String,
  actionLabel: String,
  onAction: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
    )
    TextButton(onClick = onAction) {
      Text(
        text = actionLabel,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

private data class QuickAccessEntry(
  val label: String,
  val icon: ImageVector,
  val color: Color,
  val route: NovaRoute,
  val testTag: String,
)
