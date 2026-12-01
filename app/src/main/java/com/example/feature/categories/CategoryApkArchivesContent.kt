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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.archive.ArchiveFormatDetector
import com.example.core.categories.ApkMetadata
import com.example.core.categories.CategoryCatalogHelper
import com.example.core.categories.CategoryItem
import com.example.core.favorites.entryKeySet
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.solidBadgeTint
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme

@Composable
fun ApkLibraryContent(
  items: List<CategoryItem>,
  selectedUris: Set<Uri>,
  favoriteKeys: Set<String> = emptySet(),
  isSelectionMode: Boolean,
  loadApkMetadata: suspend (CategoryItem) -> ApkMetadata,
  onInspectApk: (CategoryItem) -> Unit,
  onInstallApk: (BrowseEntry) -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onLongPressItem: (BrowseEntry) -> Unit,
  onToggleFavorite: ((BrowseEntry) -> Unit)? = null,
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
    items(items, key = { it.entry.uri.toString() }) { item ->
      val isFav = entryKeySet(item.entry).any { it in favoriteKeys }
      ApkRow(
        item = item,
        isSelected = item.entry.uri in selectedUris,
        isFavorite = isFav,
        isSelectionMode = isSelectionMode,
        loadApkMetadata = loadApkMetadata,
        onClick = { if (isSelectionMode) onToggleSelect(item.entry) else onInspectApk(item) },
        onLongClick = { onLongPressItem(item.entry) },
        onInstall = { onInstallApk(item.entry) },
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
private fun ApkRow(
  item: CategoryItem,
  isSelected: Boolean,
  isFavorite: Boolean,
  isSelectionMode: Boolean,
  loadApkMetadata: suspend (CategoryItem) -> ApkMetadata,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onInstall: () -> Unit,
  onToggleFavorite: (() -> Unit)?,
  onShare: () -> Unit,
  onDelete: () -> Unit,
  onProperties: () -> Unit,
  onGoToLocation: (() -> Unit)?,
) {
  val metadata by produceState<ApkMetadata?>(initialValue = null, item.entry.uri) {
    value = loadApkMetadata(item)
  }
  val surfaceTokens = NovaTheme.surface
  val apkTint = surfaceTokens.apkTint
  val titleText = metadata?.takeIf { it.isValid }?.appName ?: item.entry.name
  val subtitleText = when (val meta = metadata) {
    null -> "${ByteFormatter.format(item.entry.sizeBytes)} • Reading package info…"
    else -> if (meta.isValid) {
      buildString {
        append(meta.packageName ?: item.entry.name)
        meta.versionName?.let { append(" • v$it") }
        append(" • ${ByteFormatter.format(item.entry.sizeBytes)}")
      }
    } else {
      "Invalid APK • ${ByteFormatter.format(item.entry.sizeBytes)}"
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
          .background(solidBadgeTint(apkTint, MaterialTheme.colorScheme.surface)),
        contentAlignment = Alignment.Center,
      ) {
        val icon = metadata?.icon
        if (icon != null) {
          Image(
            bitmap = icon,
            contentDescription = titleText,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = if (metadata?.isValid == false) Icons.Outlined.WarningAmber else Icons.Filled.Android,
            contentDescription = null,
            tint = if (metadata?.isValid == false) MaterialTheme.colorScheme.error else apkTint,
          )
        }
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = titleText,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitleText,
          style = MaterialTheme.typography.bodySmall,
          color = if (metadata?.isValid == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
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
          extraItems = if (metadata?.isValid != false) {
            { dismiss ->
              DropdownMenuItem(
                text = { Text("Install APK") },
                leadingIcon = { Icon(Icons.Outlined.InstallMobile, contentDescription = null) },
                onClick = {
                  dismiss()
                  onInstall()
                },
              )
            }
          } else {
            null
          },
        )
      }
    }
  }
}

@Composable
fun ArchivesLibraryContent(
  items: List<CategoryItem>,
  selectedUris: Set<Uri>,
  favoriteKeys: Set<String> = emptySet(),
  isSelectionMode: Boolean,
  showExtensions: Boolean,
  onInspectArchive: (CategoryItem) -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onLongPressItem: (BrowseEntry) -> Unit,
  onToggleFavorite: ((BrowseEntry) -> Unit)? = null,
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
    items(items, key = { it.entry.uri.toString() }) { item ->
      val isFav = entryKeySet(item.entry).any { it in favoriteKeys }
      ArchiveRow(
        item = item,
        isSelected = item.entry.uri in selectedUris,
        isFavorite = isFav,
        isSelectionMode = isSelectionMode,
        showExtension = showExtensions,
        onClick = { if (isSelectionMode) onToggleSelect(item.entry) else onInspectArchive(item) },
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
private fun ArchiveRow(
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
  val archiveInfo = remember(item.entry.uri, item.entry.name) {
    CategoryCatalogHelper.recognizeArchive(item.entry)
  }
  val detectedFormat = remember(item.entry.uri, item.entry.name, item.entry.mimeType) {
    ArchiveFormatDetector.detect(item.entry.name, item.entry.mimeType)
  }
  val capabilityLabel = when {
    detectedFormat.canCreate -> "Browse & Extract"
    detectedFormat.canBrowse -> "Read & Extract"
    else -> "External app required"
  }
  val displayName = formatEntryDisplayName(item.entry, showExtension)
  val dateText = formatShortDate(item.entry.lastModifiedMillis)
  val subtitle = buildString {
    append(archiveInfo.extension)
    append(" • ")
    append(ByteFormatter.format(item.entry.sizeBytes))
    if (dateText.isNotEmpty()) append(" • $dateText")
    append(" • $capabilityLabel")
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
          .background(solidBadgeTint(NovaColors.ArchiveAccent, MaterialTheme.colorScheme.surface)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(imageVector = Icons.Filled.Archive, contentDescription = null, tint = NovaColors.ArchiveAccent)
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
