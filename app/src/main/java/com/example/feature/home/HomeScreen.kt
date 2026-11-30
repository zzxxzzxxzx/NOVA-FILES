package com.example.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.AudioFile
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ui.components.NovaAdaptiveLayoutBox
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaFileItem
import com.example.core.ui.components.NovaGlassCard
import com.example.core.ui.components.NovaIconActionButton
import com.example.core.ui.components.NovaQuickAccessTile
import com.example.core.ui.components.NovaStorageUsageCard
import com.example.core.ui.components.NovaWindowWidthClass
import com.example.feature.permissions.StoragePermissionStatusBanner
import com.example.navigation.NovaRoute
import com.example.ui.theme.NovaPalette
import com.example.ui.theme.NovaTheme

@Composable
fun HomeScreen(
  uiState: HomeUiState,
  onNavigate: (NovaRoute) -> Unit,
  onRefreshStorage: () -> Unit,
  onRequestFullStorageAccess: () -> Unit = {},
  onOpenInternalStorage: () -> Unit = { onNavigate(NovaRoute.Explorer) },
  onOpenDownloads: () -> Unit = { onNavigate(NovaRoute.Explorer) },
  onOpenRecentFile: (com.example.core.storage.BrowseEntry) -> Unit = {},
  onShareRecentFile: (com.example.core.storage.BrowseEntry) -> Unit = {},
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {

  Column(modifier = modifier.fillMaxWidth()) {
    // Branded NOVA Files Header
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
            .size(38.dp)
            .clip(NovaTheme.shapes.chip)
            .background(
              Brush.linearGradient(
                colors = listOf(
                  MaterialTheme.colorScheme.primary,
                  MaterialTheme.colorScheme.secondary,
                ),
              ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.35f), NovaTheme.shapes.chip),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Folder,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = buildAnnotatedString {
            append("NOVA ")
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
              append("Files")
            }
          },
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

    NovaAdaptiveLayoutBox { widthClass ->
      val quickAccessColumns = if (widthClass == NovaWindowWidthClass.COMPACT) 4 else 8

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = NovaTheme.spacing.screenHorizontal)
          .padding(bottom = NovaTheme.spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 820.dp),
          verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sectionGap),
        ) {
          // Greeting Header
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = uiState.greeting,
              style = MaterialTheme.typography.displaySmall,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = stringResource(R.string.app_tagline),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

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
                color = MaterialTheme.colorScheme.tertiary,
                route = NovaRoute.Explorer,
                testTag = "qa_downloads",
              ),
              QuickAccessEntry(
                label = stringResource(R.string.qa_images),
                icon = Icons.Filled.Image,
                color = MaterialTheme.colorScheme.secondary,
                route = NovaRoute.CategoryDetail(com.example.core.storage.MediaCategory.IMAGES.name),
                testTag = "qa_images",
              ),
              QuickAccessEntry(
                label = stringResource(R.string.qa_videos),
                icon = Icons.Filled.VideoFile,
                color = Color(0xFF6366F1),
                route = NovaRoute.CategoryDetail(com.example.core.storage.MediaCategory.VIDEO.name),
                testTag = "qa_videos",
              ),
              QuickAccessEntry(
                label = stringResource(R.string.qa_documents),
                icon = Icons.Filled.Description,
                color = Color(0xFF10B981),
                route = NovaRoute.CategoryDetail(com.example.core.storage.MediaCategory.DOCUMENTS.name),
                testTag = "qa_documents",
              ),
              QuickAccessEntry(
                label = stringResource(R.string.qa_audio),
                icon = Icons.Filled.AudioFile,
                color = Color(0xFFEC4899),
                route = NovaRoute.CategoryDetail(com.example.core.storage.MediaCategory.AUDIO.name),
                testTag = "qa_audio",
              ),
              QuickAccessEntry(
                label = stringResource(R.string.qa_favorites),
                icon = Icons.Filled.Star,
                color = NovaPalette.WarningAmberBright,
                route = NovaRoute.Favorites,
                testTag = "qa_favorites",
              ),
              QuickAccessEntry(
                label = stringResource(R.string.qa_recent),
                icon = Icons.Filled.History,
                color = Color(0xFF0EA5E9),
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

          // Recent Files Section
          Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
            SectionHeader(
              title = stringResource(R.string.home_recent_files),
              actionLabel = stringResource(R.string.home_see_all),
              onAction = { onNavigate(NovaRoute.RecentFiles) },
            )

            if (uiState.recentFiles.isEmpty()) {
              NovaEmptyState(
                icon = Icons.Filled.History,
                title = stringResource(R.string.home_recent_empty_title),
                description = stringResource(R.string.home_recent_empty_desc),
              )
            } else {
              Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
                uiState.recentFiles.forEach { entry ->
                  NovaFileItem(
                    entry = entry,
                    viewMode = com.example.core.storage.FileViewMode.LIST,
                    showExtension = uiState.themeSettings.showFileExtensions,
                    allowMutatingActions = false,
                    onClick = { onOpenRecentFile(entry) },
                    onAction = { action ->
                      when (action) {
                        com.example.core.ui.components.ItemContextAction.SHARE -> onShareRecentFile(entry)
                        com.example.core.ui.components.ItemContextAction.PROPERTIES -> onOpenRecentFile(entry)
                        else -> onShowMessage("${entry.name} — Open Browse to modify")
                      }
                    },
                  )
                }
              }
            }
          }

          // Favorites Shortcut Section
          Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
            SectionHeader(
              title = stringResource(R.string.home_favorites),
              actionLabel = stringResource(R.string.home_see_all),
              onAction = { onNavigate(NovaRoute.Favorites) },
            )

            NovaGlassCard(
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
                    .background(NovaPalette.WarningAmberBright.copy(alpha = 0.16f))
                    .border(
                      1.dp,
                      NovaPalette.WarningAmberBright.copy(alpha = 0.32f),
                      NovaTheme.shapes.chip,
                    ),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = NovaPalette.WarningAmberBright,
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
                    text = if (uiState.favoriteCount > 0) {
                      "${uiState.favoriteCount} authorized folder(s) available to pin"
                    } else {
                      stringResource(R.string.home_favorites_empty_desc)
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
