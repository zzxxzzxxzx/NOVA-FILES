package com.example.feature.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.storage.MediaCategory
import com.example.core.ui.components.NovaAdaptiveLayoutBox
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaCategoryCard
import com.example.core.ui.components.NovaIconActionButton
import com.example.core.ui.components.NovaTopBar
import com.example.core.ui.components.NovaWindowWidthClass
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme

@Composable
fun CategoriesScreen(
  uiState: CategoriesUiState,
  onOpenCategory: (MediaCategory) -> Unit,
  onOpenStorageAnalysis: () -> Unit,
  onOpenSearch: () -> Unit,
  onRefresh: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    NovaTopBar(
      title = stringResource(R.string.categories_title),
      subtitle = stringResource(R.string.categories_subtitle),
      actions = {
        NovaIconActionButton(
          icon = Icons.Filled.Refresh,
          contentDescription = stringResource(R.string.home_refresh),
          onClick = onRefresh,
          modifier = Modifier.testTag("categories_refresh_button"),
        )
        NovaIconActionButton(
          icon = Icons.Filled.Search,
          contentDescription = stringResource(R.string.cd_open_search),
          onClick = onOpenSearch,
          modifier = Modifier.testTag("categories_search_button"),
        )
      },
    )

    if (uiState.isScanning) {
      LinearProgressIndicator(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      )
    }

    NovaAdaptiveLayoutBox { widthClass ->
      val columns =
        when (widthClass) {
          NovaWindowWidthClass.COMPACT -> 2
          NovaWindowWidthClass.MEDIUM -> 3
          NovaWindowWidthClass.EXPANDED -> 4
        }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = NovaTheme.spacing.screenHorizontal)
          .padding(top = NovaTheme.spacing.xs, bottom = NovaTheme.spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 880.dp),
          verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sectionGap),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sm)) {
            uiState.descriptors.chunked(columns).forEach { rowItems ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sm),
              ) {
                rowItems.forEach { item ->
                  val (icon, tint) = categoryVisuals(item.category)
                  val subtitle = when {
                    item.itemCount != null -> {
                      val countText = "${item.itemCount} file${if (item.itemCount == 1) "" else "s"}"
                      if (item.category == MediaCategory.LARGE_FILES) "$countText (>10 MB)" else countText
                    }
                    uiState.isScanning -> "Scanning…"
                    else -> stringResource(R.string.categories_scoped_hint)
                  }
                  NovaCategoryCard(
                    title = item.category.label,
                    subtitle = subtitle,
                    icon = icon,
                    accentColor = tint,
                    onClick = { onOpenCategory(item.category) },
                    modifier = Modifier
                      .weight(1f)
                      .testTag("category_card_${item.category.name.lowercase()}"),
                  )
                }
                repeat(columns - rowItems.size) {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }

          // Storage Analysis Shortcut Card
          NovaCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("categories_storage_analysis_card"),
            elevated = true,
            onClick = onOpenStorageAnalysis,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(42.dp)
                  .clip(MaterialTheme.shapes.small)
                  .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.Analytics,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(21.dp),
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.categories_more_info),
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "${uiState.mediaStoreCount} MediaStore • ${uiState.safAndWorkspaceCount} SAF/Workspace files",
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

@Composable
private fun categoryVisuals(category: MediaCategory) =
  when (category) {
    MediaCategory.IMAGES -> Icons.Filled.Image to MaterialTheme.colorScheme.primary
    MediaCategory.VIDEO -> Icons.Filled.VideoFile to NovaColors.VideoAccent
    MediaCategory.AUDIO -> Icons.Filled.AudioFile to NovaColors.AudioAccent
    MediaCategory.DOCUMENTS -> Icons.Filled.Description to MaterialTheme.colorScheme.tertiary
    MediaCategory.APK_FILES -> Icons.Filled.Android to NovaTheme.surface.apkTint
    MediaCategory.ARCHIVES -> Icons.Filled.Archive to NovaColors.ArchiveAccent
    MediaCategory.LARGE_FILES -> Icons.Filled.Storage to NovaColors.LargeAccent
    MediaCategory.RECENTLY_ADDED -> Icons.Filled.History to NovaColors.RecentAccent
  }
