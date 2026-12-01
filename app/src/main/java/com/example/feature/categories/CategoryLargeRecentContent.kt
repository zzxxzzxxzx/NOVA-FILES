package com.example.feature.categories

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.categories.CategoryItem
import com.example.core.categories.SizeThresholdPreset
import com.example.core.favorites.entryKeySet
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseEntryKind
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.solidBadgeTint
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme

@Composable
fun LargeFilesContent(
  items: List<CategoryItem>,
  activeThreshold: SizeThresholdPreset,
  selectedUris: Set<Uri>,
  favoriteKeys: Set<String> = emptySet(),
  isSelectionMode: Boolean,
  showExtensions: Boolean,
  onSelectThreshold: (SizeThresholdPreset) -> Unit,
  onOpenItem: (CategoryItem) -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onLongPressItem: (BrowseEntry) -> Unit,
  onToggleFavorite: ((BrowseEntry) -> Unit)? = null,
  onShareItem: (BrowseEntry) -> Unit,
  onDeleteItem: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
  onGoToLocation: ((BrowseEntry) -> Unit)?,
) {
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(SizeThresholdPreset.entries) { preset ->
        FilterChip(
          selected = activeThreshold == preset,
          onClick = { onSelectThreshold(preset) },
          label = { Text(preset.label, style = MaterialTheme.typography.labelMedium) },
        )
      }
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(items, key = { it.entry.uri.toString() }) { item ->
        val isFav = entryKeySet(item.entry).any { it in favoriteKeys }
        GenericCategoryItemRow(
          item = item,
          isSelected = item.entry.uri in selectedUris,
          isFavorite = isFav,
          isSelectionMode = isSelectionMode,
          showExtension = showExtensions,
          showThumbnailPreview = false,
          subtitleOverride = "${ByteFormatter.format(item.entry.sizeBytes)} • ${item.displayLocation}",
          loadVideoThumbnail = { null },
          loadAudioArtwork = { null },
          onClick = { if (isSelectionMode) onToggleSelect(item.entry) else onOpenItem(item) },
          onLongClick = { onLongPressItem(item.entry) },
          onToggleFavorite = onToggleFavorite?.let { fn -> { fn(item.entry) } },
          onShare = { onShareItem(item.entry) },
          onDelete = { onDeleteItem(item.entry) },
          onProperties = { onInspectProperties(item.entry) },
          onGoToLocation = onGoToLocation?.let { fn -> { fn(item.entry) } },
        )
      }
    }
  }
}

@Composable
fun RecentlyAddedContent(
  items: List<CategoryItem>,
  selectedUris: Set<Uri>,
  favoriteKeys: Set<String> = emptySet(),
  isSelectionMode: Boolean,
  showExtensions: Boolean,
  loadVideoThumbnail: suspend (Uri) -> ImageBitmap?,
  loadAudioArtwork: suspend (CategoryItem) -> ImageBitmap?,
  onOpenItem: (CategoryItem) -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onLongPressItem: (BrowseEntry) -> Unit,
  onToggleFavorite: ((BrowseEntry) -> Unit)? = null,
  onShareItem: (BrowseEntry) -> Unit,
  onDeleteItem: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
  onGoToLocation: ((BrowseEntry) -> Unit)?,
) {
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = "MediaStore items use date added; SAF & Workspace files use last modified time.",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(items, key = { it.entry.uri.toString() }) { item ->
        val isFav = entryKeySet(item.entry).any { it in favoriteKeys }
        val dateText = formatShortDate(item.effectiveRecentTimestamp)
        val timeKindLabel = if (item.hasExplicitAddedDate) "Added" else "Modified"
        val subtitle = buildString {
          append(ByteFormatter.format(item.entry.sizeBytes))
          if (dateText.isNotEmpty()) append(" • $timeKindLabel $dateText")
          append(" • ${item.displayLocation}")
        }
        GenericCategoryItemRow(
          item = item,
          isSelected = item.entry.uri in selectedUris,
          isFavorite = isFav,
          isSelectionMode = isSelectionMode,
          showExtension = showExtensions,
          showThumbnailPreview = true,
          subtitleOverride = subtitle,
          loadVideoThumbnail = loadVideoThumbnail,
          loadAudioArtwork = loadAudioArtwork,
          onClick = { if (isSelectionMode) onToggleSelect(item.entry) else onOpenItem(item) },
          onLongClick = { onLongPressItem(item.entry) },
          onToggleFavorite = onToggleFavorite?.let { fn -> { fn(item.entry) } },
          onShare = { onShareItem(item.entry) },
          onDelete = { onDeleteItem(item.entry) },
          onProperties = { onInspectProperties(item.entry) },
          onGoToLocation = onGoToLocation?.let { fn -> { fn(item.entry) } },
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GenericCategoryItemRow(
  item: CategoryItem,
  isSelected: Boolean,
  isFavorite: Boolean = false,
  isSelectionMode: Boolean,
  showExtension: Boolean,
  showThumbnailPreview: Boolean,
  subtitleOverride: String,
  loadVideoThumbnail: suspend (Uri) -> ImageBitmap?,
  loadAudioArtwork: suspend (CategoryItem) -> ImageBitmap?,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onToggleFavorite: (() -> Unit)? = null,
  onShare: () -> Unit,
  onDelete: () -> Unit,
  onProperties: () -> Unit,
  onGoToLocation: (() -> Unit)?,
) {
  val context = LocalContext.current
  val surfaceTokens = NovaTheme.surface
  val displayName = formatEntryDisplayName(item.entry, showExtension)
  val (icon, tint) = when (item.entry.kind) {
    BrowseEntryKind.IMAGE -> Icons.Filled.Image to MaterialTheme.colorScheme.primary
    BrowseEntryKind.VIDEO -> Icons.Filled.VideoFile to NovaColors.VideoAccent
    BrowseEntryKind.AUDIO -> Icons.Filled.AudioFile to NovaColors.AudioAccent
    BrowseEntryKind.DOCUMENT -> Icons.Filled.Description to MaterialTheme.colorScheme.tertiary
    BrowseEntryKind.APK -> Icons.Filled.Android to surfaceTokens.apkTint
    BrowseEntryKind.ARCHIVE -> Icons.Filled.Archive to NovaColors.ArchiveAccent
    else -> Icons.Filled.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
  }

  val mediaBitmap by produceState<ImageBitmap?>(
    initialValue = null,
    key1 = item.entry.uri,
    key2 = showThumbnailPreview,
  ) {
    value = when {
      !showThumbnailPreview -> null
      item.entry.kind == BrowseEntryKind.VIDEO -> loadVideoThumbnail(item.entry.uri)
      item.entry.kind == BrowseEntryKind.AUDIO -> loadAudioArtwork(item)
      else -> null
    }
  }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(NovaTheme.shapes.card)
      .minimumInteractiveComponentSize()
      .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    shape = NovaTheme.shapes.card,
    color = if (isSelected) surfaceTokens.selectedFill else surfaceTokens.surfacePrimary,
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) surfaceTokens.selectedBorder else surfaceTokens.border,
    ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(46.dp)
          .clip(NovaTheme.shapes.chip)
          .background(solidBadgeTint(tint, MaterialTheme.colorScheme.surface)),
        contentAlignment = Alignment.Center,
      ) {
        when {
          showThumbnailPreview && item.entry.kind == BrowseEntryKind.IMAGE -> {
            val req = remember(item.entry.uri) {
              ImageRequest.Builder(context)
                .data(item.entry.uri)
                .size(160, 160)
                .crossfade(true)
                .build()
            }
            AsyncImage(
              model = req,
              contentDescription = displayName,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          }
          mediaBitmap != null -> {
            Image(
              bitmap = mediaBitmap!!,
              contentDescription = displayName,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          }
          else -> {
            Icon(imageVector = icon, contentDescription = null, tint = tint)
          }
        }
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = displayName,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitleOverride,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (isFavorite && !isSelectionMode) {
        Icon(
          imageVector = Icons.Filled.Star,
          contentDescription = "Favorite",
          tint = NovaTheme.surface.folderTint,
          modifier = Modifier.padding(end = 2.dp).size(16.dp),
        )
      }
      if (isSelectionMode) {
        Icon(
          imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
          contentDescription = if (isSelected) "Selected" else "Not selected",
          tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(12.dp),
        )
      } else {
        CategoryItemMenuButton(
          isFavorite = isFavorite,
          onToggleFavorite = onToggleFavorite,
          onShare = onShare,
          onDelete = onDelete,
          onProperties = onProperties,
          onGoToLocation = onGoToLocation,
        )
      }
    }
  }
}
