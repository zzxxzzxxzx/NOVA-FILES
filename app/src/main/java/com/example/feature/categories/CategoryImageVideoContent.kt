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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.categories.CategoryCatalogHelper
import com.example.core.categories.CategoryItem
import com.example.core.favorites.entryKeySet
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.storage.FileViewMode
import com.example.ui.theme.NovaTheme
import java.text.DateFormat
import java.util.Date

@Composable
fun ImagesGalleryContent(
  items: List<CategoryItem>,
  groupedImages: List<Pair<String, List<CategoryItem>>>,
  groupByDate: Boolean,
  selectedUris: Set<Uri>,
  favoriteKeys: Set<String> = emptySet(),
  isSelectionMode: Boolean,
  showExtensions: Boolean,
  onOpenItem: (CategoryItem) -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onLongPressItem: (BrowseEntry) -> Unit,
  onToggleFavorite: ((BrowseEntry) -> Unit)? = null,
  onShareItem: (BrowseEntry) -> Unit,
  onDeleteItem: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
  onGoToLocation: ((BrowseEntry) -> Unit)?,
) {
  LazyVerticalGrid(
    columns = GridCells.Adaptive(minSize = 118.dp),
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (groupByDate && groupedImages.isNotEmpty()) {
      groupedImages.forEach { (dateLabel, groupItems) ->
        item(key = "header_$dateLabel", span = { GridItemSpan(maxLineSpan) }) {
          Text(
            text = "$dateLabel (${groupItems.size})",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
          )
        }
        items(groupItems, key = { it.entry.uri.toString() }) { item ->
          val isFav = entryKeySet(item.entry).any { it in favoriteKeys }
          ImageGridTile(
            item = item,
            isSelected = item.entry.uri in selectedUris,
            isFavorite = isFav,
            isSelectionMode = isSelectionMode,
            showExtension = showExtensions,
            onClick = {
              if (isSelectionMode) onToggleSelect(item.entry) else onOpenItem(item)
            },
            onLongClick = { onLongPressItem(item.entry) },
            onToggleFavorite = onToggleFavorite?.let { fn -> { fn(item.entry) } },
            onShare = { onShareItem(item.entry) },
            onDelete = { onDeleteItem(item.entry) },
            onProperties = { onInspectProperties(item.entry) },
            onGoToLocation = onGoToLocation?.let { fn -> { fn(item.entry) } },
          )
        }
      }
    } else {
      items(items, key = { it.entry.uri.toString() }) { item ->
        val isFav = entryKeySet(item.entry).any { it in favoriteKeys }
        ImageGridTile(
          item = item,
          isSelected = item.entry.uri in selectedUris,
          isFavorite = isFav,
          isSelectionMode = isSelectionMode,
          showExtension = showExtensions,
          onClick = {
            if (isSelectionMode) onToggleSelect(item.entry) else onOpenItem(item)
          },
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
private fun ImageGridTile(
  item: CategoryItem,
  isSelected: Boolean,
  isFavorite: Boolean,
  isSelectionMode: Boolean,
  showExtension: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onToggleFavorite: (() -> Unit)?,
  onShare: () -> Unit,
  onDelete: () -> Unit,
  onProperties: () -> Unit,
  onGoToLocation: (() -> Unit)?,
) {
  val context = LocalContext.current
  val surfaceTokens = NovaTheme.surface
  val displayName = formatEntryDisplayName(item.entry, showExtension)
  val dateLabel = remember(item.effectiveRecentTimestamp) {
    formatShortDate(item.effectiveRecentTimestamp)
  }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(NovaTheme.shapes.card)
      .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    shape = NovaTheme.shapes.card,
    color = if (isSelected) surfaceTokens.selectedFill else surfaceTokens.surfacePrimary,
    border = BorderStroke(
      width = if (isSelected) 2.dp else 1.dp,
      color = if (isSelected) surfaceTokens.selectedBorder else surfaceTokens.border,
    ),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(1f)
          .background(surfaceTokens.surfaceSubtle),
      ) {
        val request = remember(item.entry.uri) {
          ImageRequest.Builder(context)
            .data(item.entry.uri)
            .size(360, 360)
            .crossfade(true)
            .build()
        }
        AsyncImage(
          model = request,
          contentDescription = displayName,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        if (isFavorite && !isSelectionMode) {
          Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = "Favorite",
            tint = NovaTheme.surface.folderTint,
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(6.dp)
              .size(18.dp)
              .background(Color.Black.copy(alpha = 0.45f), CircleShape)
              .padding(2.dp),
          )
        }
        if (isSelectionMode) {
          Icon(
            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (isSelected) "Selected" else "Not selected",
            tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(6.dp)
              .size(22.dp)
              .background(Color.Black.copy(alpha = 0.35f), CircleShape),
          )
        } else {
          Box(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(2.dp),
          ) {
            CategoryItemMenuButton(
              isFavorite = isFavorite,
              onToggleFavorite = onToggleFavorite,
              onShare = onShare,
              onDelete = onDelete,
              onProperties = onProperties,
              onGoToLocation = onGoToLocation,
              iconTint = Color.White,
              badgeBackground = Color.Black.copy(alpha = 0.4f),
            )
          }
        }
      }
      Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
        Text(
          text = displayName,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (dateLabel.isNotEmpty()) dateLabel else ByteFormatter.format(item.entry.sizeBytes),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun VideoLibraryContent(
  items: List<CategoryItem>,
  viewMode: FileViewMode,
  selectedUris: Set<Uri>,
  favoriteKeys: Set<String> = emptySet(),
  isSelectionMode: Boolean,
  showExtensions: Boolean,
  loadThumbnail: suspend (Uri) -> ImageBitmap?,
  onOpenItem: (CategoryItem) -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onLongPressItem: (BrowseEntry) -> Unit,
  onToggleFavorite: ((BrowseEntry) -> Unit)? = null,
  onShareItem: (BrowseEntry) -> Unit,
  onDeleteItem: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
  onGoToLocation: ((BrowseEntry) -> Unit)?,
) {
  if (viewMode == FileViewMode.GRID) {
    LazyVerticalGrid(
      columns = GridCells.Adaptive(minSize = 160.dp),
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(items, key = { it.entry.uri.toString() }) { item ->
        val isFav = entryKeySet(item.entry).any { it in favoriteKeys }
        VideoGridCard(
          item = item,
          isSelected = item.entry.uri in selectedUris,
          isFavorite = isFav,
          isSelectionMode = isSelectionMode,
          showExtension = showExtensions,
          loadThumbnail = loadThumbnail,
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
  } else {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(items, key = { it.entry.uri.toString() }) { item ->
        val isFav = entryKeySet(item.entry).any { it in favoriteKeys }
        VideoListRow(
          item = item,
          isSelected = item.entry.uri in selectedUris,
          isFavorite = isFav,
          isSelectionMode = isSelectionMode,
          showExtension = showExtensions,
          loadThumbnail = loadThumbnail,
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
private fun VideoGridCard(
  item: CategoryItem,
  isSelected: Boolean,
  isFavorite: Boolean,
  isSelectionMode: Boolean,
  showExtension: Boolean,
  loadThumbnail: suspend (Uri) -> ImageBitmap?,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onToggleFavorite: (() -> Unit)?,
  onShare: () -> Unit,
  onDelete: () -> Unit,
  onProperties: () -> Unit,
  onGoToLocation: (() -> Unit)?,
) {
  val thumbnail by produceState<ImageBitmap?>(initialValue = null, item.entry.uri) {
    value = loadThumbnail(item.entry.uri)
  }
  val surfaceTokens = NovaTheme.surface
  val displayName = formatEntryDisplayName(item.entry, showExtension)
  val durationText = CategoryCatalogHelper.formatDuration(item.durationMs)
  val subtitleParts = buildList {
    add(ByteFormatter.format(item.entry.sizeBytes))
    item.resolutionLabel?.let(::add)
    val date = formatShortDate(item.entry.lastModifiedMillis)
    if (date.isNotEmpty()) add(date)
  }.joinToString(" • ")

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(NovaTheme.shapes.card)
      .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    shape = NovaTheme.shapes.card,
    color = if (isSelected) surfaceTokens.selectedFill else surfaceTokens.surfacePrimary,
    border = BorderStroke(
      width = if (isSelected) 2.dp else 1.dp,
      color = if (isSelected) surfaceTokens.selectedBorder else surfaceTokens.border,
    ),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(16f / 10f)
          .background(surfaceTokens.surfaceSubtle),
        contentAlignment = Alignment.Center,
      ) {
        if (thumbnail != null) {
          Image(
            bitmap = thumbnail!!,
            contentDescription = displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = Icons.Filled.VideoFile,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(34.dp),
          )
        }
        Box(
          modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
          )
        }
        if (item.durationMs != null && item.durationMs > 0L) {
          Text(
            text = durationText,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(6.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.72f))
              .padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
        if (isFavorite && !isSelectionMode) {
          Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = "Favorite",
            tint = NovaTheme.surface.folderTint,
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(6.dp)
              .size(18.dp)
              .background(Color.Black.copy(alpha = 0.45f), CircleShape)
              .padding(2.dp),
          )
        }
        if (isSelectionMode) {
          Icon(
            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (isSelected) "Selected" else "Not selected",
            tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(6.dp)
              .size(22.dp),
          )
        } else {
          Box(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(2.dp),
          ) {
            CategoryItemMenuButton(
              isFavorite = isFavorite,
              onToggleFavorite = onToggleFavorite,
              onShare = onShare,
              onDelete = onDelete,
              onProperties = onProperties,
              onGoToLocation = onGoToLocation,
              iconTint = Color.White,
              badgeBackground = Color.Black.copy(alpha = 0.45f),
            )
          }
        }
      }
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = displayName,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitleParts,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoListRow(
  item: CategoryItem,
  isSelected: Boolean,
  isFavorite: Boolean,
  isSelectionMode: Boolean,
  showExtension: Boolean,
  loadThumbnail: suspend (Uri) -> ImageBitmap?,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onToggleFavorite: (() -> Unit)?,
  onShare: () -> Unit,
  onDelete: () -> Unit,
  onProperties: () -> Unit,
  onGoToLocation: (() -> Unit)?,
) {
  val thumbnail by produceState<ImageBitmap?>(initialValue = null, item.entry.uri) {
    value = loadThumbnail(item.entry.uri)
  }
  val surfaceTokens = NovaTheme.surface
  val displayName = formatEntryDisplayName(item.entry, showExtension)
  val subtitleParts = buildList {
    if (item.durationMs != null && item.durationMs > 0L) {
      add(CategoryCatalogHelper.formatDuration(item.durationMs))
    }
    add(ByteFormatter.format(item.entry.sizeBytes))
    item.resolutionLabel?.let(::add)
    val date = formatShortDate(item.entry.lastModifiedMillis)
    if (date.isNotEmpty()) add(date)
  }.joinToString(" • ")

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
        .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .width(84.dp)
          .height(54.dp)
          .clip(NovaTheme.shapes.chip)
          .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
      ) {
        if (thumbnail != null) {
          Image(
            bitmap = thumbnail!!,
            contentDescription = displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = Icons.Filled.VideoFile,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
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
          text = subtitleParts,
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

@Composable
fun CategoryItemMenuButton(
  isFavorite: Boolean = false,
  onToggleFavorite: (() -> Unit)? = null,
  onShare: () -> Unit,
  onDelete: () -> Unit,
  onProperties: () -> Unit,
  onGoToLocation: (() -> Unit)? = null,
  extraItems: (@Composable (dismissMenu: () -> Unit) -> Unit)? = null,
  iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  badgeBackground: Color = Color.Transparent,
) {
  var expanded by remember { mutableStateOf(false) }

  Box {
    IconButton(
      onClick = { expanded = true },
      modifier = Modifier
        .minimumInteractiveComponentSize()
        .then(
          if (badgeBackground != Color.Transparent) {
            Modifier.background(badgeBackground, CircleShape)
          } else {
            Modifier
          },
        ),
    ) {
      Icon(
        imageVector = Icons.Filled.MoreVert,
        contentDescription = "Item options",
        tint = iconTint,
      )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      extraItems?.invoke { expanded = false }
      if (onToggleFavorite != null) {
        DropdownMenuItem(
          text = { Text(if (isFavorite) "Remove from Favorites" else "Add to Favorites") },
          leadingIcon = {
            Icon(
              imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
              contentDescription = null,
              tint = if (isFavorite) NovaTheme.surface.folderTint else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          onClick = {
            expanded = false
            onToggleFavorite()
          },
        )
      }
      if (onGoToLocation != null) {
        DropdownMenuItem(
          text = { Text("Open File Location") },
          leadingIcon = { Icon(Icons.Outlined.FolderOpen, contentDescription = null) },
          onClick = {
            expanded = false
            onGoToLocation()
          },
        )
      }
      DropdownMenuItem(
        text = { Text("Share") },
        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
        onClick = {
          expanded = false
          onShare()
        },
      )
      DropdownMenuItem(
        text = { Text("Properties") },
        leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
        onClick = {
          expanded = false
          onProperties()
        },
      )
      DropdownMenuItem(
        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
        leadingIcon = {
          Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        },
        onClick = {
          expanded = false
          onDelete()
        },
      )
    }
  }
}

fun formatEntryDisplayName(entry: BrowseEntry, showExtension: Boolean): String {
  return if (showExtension || !entry.name.contains('.') || (entry.name.startsWith(".") && entry.name.count { it == '.' } == 1)) {
    entry.name
  } else {
    entry.name.substringBeforeLast('.')
  }
}

fun formatShortDate(millis: Long): String {
  if (millis <= 0L) return ""
  return DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))
}
