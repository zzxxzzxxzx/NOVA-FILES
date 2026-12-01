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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.categories.AudioGroup
import com.example.core.categories.AudioTab
import com.example.core.categories.CategoryCatalogHelper
import com.example.core.categories.CategoryItem
import com.example.core.categories.DocumentExtensionFilter
import com.example.core.favorites.entryKeySet
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.solidBadgeTint
import com.example.core.viewer.ViewerKind
import com.example.core.viewer.ViewerManager
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioLibraryContent(
  uiState: CategoryDetailUiState,
  onSelectTab: (AudioTab) -> Unit,
  onSelectGroup: (String?) -> Unit,
  loadArtwork: suspend (CategoryItem) -> ImageBitmap?,
  onOpenTrack: (CategoryItem, List<CategoryItem>) -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onLongPressItem: (BrowseEntry) -> Unit,
  onToggleFavorite: ((BrowseEntry) -> Unit)? = null,
  onShareItem: (BrowseEntry) -> Unit,
  onDeleteItem: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
  onGoToLocation: ((BrowseEntry) -> Unit)?,
) {
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SecondaryTabRow(
      selectedTabIndex = AudioTab.entries.indexOf(uiState.audioTab),
      containerColor = Color.Transparent,
    ) {
      AudioTab.entries.forEach { tab ->
        Tab(
          selected = uiState.audioTab == tab,
          onClick = { onSelectTab(tab) },
          text = {
            Text(
              text = tab.label,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              style = MaterialTheme.typography.labelMedium,
            )
          },
        )
      }
    }

    when (uiState.audioTab) {
      AudioTab.SONGS, AudioTab.RECENTLY_ADDED -> {
        AudioTrackList(
          tracks = uiState.items,
          selectedUris = uiState.selectedUris,
          favoriteKeys = uiState.favoriteKeys,
          isSelectionMode = uiState.isSelectionMode,
          loadArtwork = loadArtwork,
          onOpenTrack = { track -> onOpenTrack(track, uiState.items) },
          onToggleSelect = onToggleSelect,
          onLongPressItem = onLongPressItem,
          onToggleFavorite = onToggleFavorite,
          onShareItem = onShareItem,
          onDeleteItem = onDeleteItem,
          onInspectProperties = onInspectProperties,
          onGoToLocation = onGoToLocation,
        )
      }
      AudioTab.ARTISTS -> {
        val selectedArtist = uiState.selectedAudioGroupKey?.let { key ->
          uiState.audioArtists.firstOrNull { it.key == key }
        }
        if (selectedArtist != null) {
          AudioGroupDetailList(
            group = selectedArtist,
            selectedUris = uiState.selectedUris,
            favoriteKeys = uiState.favoriteKeys,
            isSelectionMode = uiState.isSelectionMode,
            loadArtwork = loadArtwork,
            onBackToGroups = { onSelectGroup(null) },
            onOpenTrack = { track -> onOpenTrack(track, selectedArtist.items) },
            onToggleSelect = onToggleSelect,
            onLongPressItem = onLongPressItem,
            onToggleFavorite = onToggleFavorite,
            onShareItem = onShareItem,
            onDeleteItem = onDeleteItem,
            onInspectProperties = onInspectProperties,
            onGoToLocation = onGoToLocation,
          )
        } else {
          AudioGroupList(
            groups = uiState.audioArtists,
            isAlbumMode = false,
            loadArtwork = loadArtwork,
            onSelectGroup = { group -> onSelectGroup(group.key) },
          )
        }
      }
      AudioTab.ALBUMS -> {
        val selectedAlbum = uiState.selectedAudioGroupKey?.let { key ->
          uiState.audioAlbums.firstOrNull { it.key == key }
        }
        if (selectedAlbum != null) {
          AudioGroupDetailList(
            group = selectedAlbum,
            selectedUris = uiState.selectedUris,
            favoriteKeys = uiState.favoriteKeys,
            isSelectionMode = uiState.isSelectionMode,
            loadArtwork = loadArtwork,
            onBackToGroups = { onSelectGroup(null) },
            onOpenTrack = { track -> onOpenTrack(track, selectedAlbum.items) },
            onToggleSelect = onToggleSelect,
            onLongPressItem = onLongPressItem,
            onToggleFavorite = onToggleFavorite,
            onShareItem = onShareItem,
            onDeleteItem = onDeleteItem,
            onInspectProperties = onInspectProperties,
            onGoToLocation = onGoToLocation,
          )
        } else {
          AudioGroupList(
            groups = uiState.audioAlbums,
            isAlbumMode = true,
            loadArtwork = loadArtwork,
            onSelectGroup = { group -> onSelectGroup(group.key) },
          )
        }
      }
    }
  }
}

@Composable
private fun AudioGroupDetailList(
  group: AudioGroup,
  selectedUris: Set<Uri>,
  favoriteKeys: Set<String>,
  isSelectionMode: Boolean,
  loadArtwork: suspend (CategoryItem) -> ImageBitmap?,
  onBackToGroups: () -> Unit,
  onOpenTrack: (CategoryItem) -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onLongPressItem: (BrowseEntry) -> Unit,
  onToggleFavorite: ((BrowseEntry) -> Unit)?,
  onShareItem: (BrowseEntry) -> Unit,
  onDeleteItem: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
  onGoToLocation: ((BrowseEntry) -> Unit)?,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(onClick = onBackToGroups) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
        Spacer(modifier = Modifier.width(6.dp))
        Text(group.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    AudioTrackList(
      tracks = group.items,
      selectedUris = selectedUris,
      favoriteKeys = favoriteKeys,
      isSelectionMode = isSelectionMode,
      loadArtwork = loadArtwork,
      onOpenTrack = onOpenTrack,
      onToggleSelect = onToggleSelect,
      onLongPressItem = onLongPressItem,
      onToggleFavorite = onToggleFavorite,
      onShareItem = onShareItem,
      onDeleteItem = onDeleteItem,
      onInspectProperties = onInspectProperties,
      onGoToLocation = onGoToLocation,
    )
  }
}

@Composable
private fun AudioGroupList(
  groups: List<AudioGroup>,
  isAlbumMode: Boolean,
  loadArtwork: suspend (CategoryItem) -> ImageBitmap?,
  onSelectGroup: (AudioGroup) -> Unit,
) {
  val surfaceTokens = NovaTheme.surface
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(groups, key = { it.key }) { group ->
      val repItem = group.items.firstOrNull()
      val artwork by produceState<ImageBitmap?>(initialValue = null, group.key) {
        value = repItem?.let { loadArtwork(it) }
      }
      Surface(
        onClick = { onSelectGroup(group) },
        modifier = Modifier.fillMaxWidth(),
        shape = NovaTheme.shapes.card,
        color = surfaceTokens.surfacePrimary,
        border = BorderStroke(1.dp, surfaceTokens.border),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(48.dp)
              .clip(NovaTheme.shapes.chip)
              .background(solidBadgeTint(NovaColors.AudioAccent, MaterialTheme.colorScheme.surface)),
            contentAlignment = Alignment.Center,
          ) {
            if (artwork != null && isAlbumMode) {
              Image(
                bitmap = artwork!!,
                contentDescription = group.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            } else {
              Icon(
                imageVector = if (isAlbumMode) Icons.Filled.Album else Icons.Filled.Person,
                contentDescription = null,
                tint = NovaColors.AudioAccent,
              )
            }
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = group.title,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = group.subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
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

@Composable
private fun AudioTrackList(
  tracks: List<CategoryItem>,
  selectedUris: Set<Uri>,
  favoriteKeys: Set<String>,
  isSelectionMode: Boolean,
  loadArtwork: suspend (CategoryItem) -> ImageBitmap?,
  onOpenTrack: (CategoryItem) -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onLongPressItem: (BrowseEntry) -> Unit,
  onToggleFavorite: ((BrowseEntry) -> Unit)?,
  onShareItem: (BrowseEntry) -> Unit,
  onDeleteItem: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
  onGoToLocation: ((BrowseEntry) -> Unit)?,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(tracks, key = { it.entry.uri.toString() }) { item ->
      val isFav = entryKeySet(item.entry).any { it in favoriteKeys }
      AudioTrackRow(
        item = item,
        isSelected = item.entry.uri in selectedUris,
        isFavorite = isFav,
        isSelectionMode = isSelectionMode,
        loadArtwork = loadArtwork,
        onClick = { if (isSelectionMode) onToggleSelect(item.entry) else onOpenTrack(item) },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AudioTrackRow(
  item: CategoryItem,
  isSelected: Boolean,
  isFavorite: Boolean,
  isSelectionMode: Boolean,
  loadArtwork: suspend (CategoryItem) -> ImageBitmap?,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onToggleFavorite: (() -> Unit)?,
  onShare: () -> Unit,
  onDelete: () -> Unit,
  onProperties: () -> Unit,
  onGoToLocation: (() -> Unit)?,
) {
  val artwork by produceState<ImageBitmap?>(initialValue = null, item.entry.uri) {
    value = loadArtwork(item)
  }
  val surfaceTokens = NovaTheme.surface
  val trackName = item.title?.takeIf { it.isNotBlank() } ?: item.entry.name.substringBeforeLast('.')
  val artistText = item.artist?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"
  val albumText = item.album?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Album"
  val durationText = if (item.durationMs != null && item.durationMs > 0L) {
    CategoryCatalogHelper.formatDuration(item.durationMs)
  } else {
    ByteFormatter.format(item.entry.sizeBytes)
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
          .background(solidBadgeTint(NovaColors.AudioAccent, MaterialTheme.colorScheme.surface)),
        contentAlignment = Alignment.Center,
      ) {
        if (artwork != null) {
          Image(
            bitmap = artwork!!,
            contentDescription = trackName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = Icons.Filled.AudioFile,
            contentDescription = null,
            tint = NovaColors.AudioAccent,
          )
        }
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = trackName,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "$artistText • $albumText • $durationText",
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
fun DocumentsContent(
  items: List<CategoryItem>,
  activeFilter: DocumentExtensionFilter,
  selectedUris: Set<Uri>,
  favoriteKeys: Set<String> = emptySet(),
  isSelectionMode: Boolean,
  showExtensions: Boolean,
  onSelectFilter: (DocumentExtensionFilter) -> Unit,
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
      items(DocumentExtensionFilter.entries) { filter ->
        FilterChip(
          selected = activeFilter == filter,
          onClick = { onSelectFilter(filter) },
          label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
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
        DocumentRow(
          item = item,
          isSelected = item.entry.uri in selectedUris,
          isFavorite = isFav,
          isSelectionMode = isSelectionMode,
          showExtension = showExtensions,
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
private fun DocumentRow(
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
  val surfaceTokens = NovaTheme.surface
  val ext = item.entry.extensionLabel.uppercase()
  val isInternallyPreviewable = remember(item.entry.uri, item.entry.mimeType) {
    val kind = ViewerManager.classify(item.entry.mimeType, item.entry.extensionLabel)
    kind == ViewerKind.PDF || kind == ViewerKind.TEXT
  }
  val (docIcon, accent) = when (item.entry.extensionLabel) {
    "pdf" -> Icons.Filled.PictureAsPdf to NovaColors.PdfAccent
    "xls", "xlsx", "csv", "ods", "tsv" -> Icons.Filled.TableChart to NovaColors.SheetAccent
    else -> Icons.Filled.Description to MaterialTheme.colorScheme.tertiary
  }
  val displayName = formatEntryDisplayName(item.entry, showExtension)
  val dateLabel = formatShortDate(item.entry.lastModifiedMillis)
  val modeLabel = if (isInternallyPreviewable) "In-App Viewer" else "External App"
  val subtitle = buildString {
    if (ext.isNotEmpty()) append("$ext • ")
    append(ByteFormatter.format(item.entry.sizeBytes))
    if (dateLabel.isNotEmpty()) append(" • $dateLabel")
    append(" • $modeLabel")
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
          .size(44.dp)
          .clip(NovaTheme.shapes.chip)
          .background(solidBadgeTint(accent, MaterialTheme.colorScheme.surface)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(imageVector = docIcon, contentDescription = null, tint = accent)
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
          text = subtitle,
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
