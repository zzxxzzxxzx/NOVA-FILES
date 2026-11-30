package com.example.feature.storage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.analyzer.AnalyzerCategory
import com.example.core.analyzer.AnalyzerCatalogHelper
import com.example.core.analyzer.CleanupSectionSummary
import com.example.core.analyzer.DuplicateGroup
import com.example.core.analyzer.EmptyFolderEntry
import com.example.core.analyzer.LargeFileThresholdPreset
import com.example.core.analyzer.OldFileAgePreset
import com.example.core.categories.CategoryItem
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaGlassButton
import com.example.core.ui.components.NovaGlassCard
import com.example.core.ui.components.NovaPrimaryButton
import com.example.ui.theme.NovaPalette
import com.example.ui.theme.NovaTheme
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LargeFilesSection(
  items: List<CategoryItem>,
  activePreset: LargeFileThresholdPreset,
  customMinMb: Long,
  activeCategoryFilter: AnalyzerCategory?,
  sortDescending: Boolean,
  selectedMap: Map<android.net.Uri, BrowseEntry>,
  onSelectPreset: (LargeFileThresholdPreset) -> Unit,
  onSelectCategoryFilter: (AnalyzerCategory?) -> Unit,
  onToggleSort: () -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onOpenEntry: (BrowseEntry) -> Unit,
  onShareEntry: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
  onDeleteEntry: (BrowseEntry) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      LazyRow(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        items(LargeFileThresholdPreset.entries) { preset ->
          val label = if (preset == LargeFileThresholdPreset.CUSTOM && activePreset == preset) {
            ">${customMinMb} MB"
          } else {
            preset.label
          }
          FilterChip(
            selected = activePreset == preset,
            onClick = { onSelectPreset(preset) },
            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
          )
        }
      }
      IconButton(
        onClick = onToggleSort,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.Sort,
          contentDescription = if (sortDescending) "Largest first" else "Smallest first",
          tint = MaterialTheme.colorScheme.primary,
        )
      }
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      item {
        FilterChip(
          selected = activeCategoryFilter == null,
          onClick = { onSelectCategoryFilter(null) },
          label = { Text("All Types") },
        )
      }
      items(AnalyzerCategory.entries) { cat ->
        FilterChip(
          selected = activeCategoryFilter == cat,
          onClick = { onSelectCategoryFilter(if (activeCategoryFilter == cat) null else cat) },
          label = { Text(cat.label) },
        )
      }
    }

    if (items.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        NovaEmptyState(
          icon = Icons.Filled.FolderOpen,
          title = "No large files matched",
          description = "No accessible files exceeded the selected threshold. Lower the threshold or authorize more folders in Browse.",
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(items, key = { it.entry.uri.toString() }) { item ->
          AnalyzerFileRow(
            entry = item.entry,
            locationText = item.displayLocation,
            accentColor = colorForAnalyzerCategory(AnalyzerCatalogHelper.classifyCategory(item.entry)),
            isSelected = item.entry.uri in selectedMap,
            isSelectionMode = selectedMap.isNotEmpty(),
            onClick = {
              if (selectedMap.isNotEmpty()) onToggleSelect(item.entry) else onOpenEntry(item.entry)
            },
            onLongClick = { onToggleSelect(item.entry) },
            onShare = { onShareEntry(item.entry) },
            onProperties = { onInspectProperties(item.entry) },
            onDelete = { onDeleteEntry(item.entry) },
          )
        }
      }
    }
  }
}

@Composable
fun DuplicatesSection(
  groups: List<DuplicateGroup>,
  scanCompleted: Boolean,
  skippedCount: Int,
  isScanning: Boolean,
  selectedMap: Map<android.net.Uri, BrowseEntry>,
  onRunDuplicateScan: () -> Unit,
  onSelectExtras: (DuplicateGroup) -> Unit,
  onCompareGroup: (DuplicateGroup) -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onOpenEntry: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    NovaGlassCard(modifier = Modifier.fillMaxWidth(), elevated = true) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Staged Content Duplicate Check",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "Stage 1: Size match • Stage 2: Streamed SHA-256 • Stage 3: Byte comparison",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        NovaPrimaryButton(
          text = if (scanCompleted) "Re-scan" else "Scan",
          icon = Icons.Filled.Refresh,
          onClick = onRunDuplicateScan,
          enabled = !isScanning,
          modifier = Modifier.testTag("duplicate_scan_button"),
        )
      }
      if (scanCompleted) {
        Spacer(modifier = Modifier.height(6.dp))
        val totalDupReclaim = groups.sumOf { it.reclaimableBytes }
        Text(
          text = "${groups.size} duplicate group(s) • ${ByteFormatter.format(totalDupReclaim)} reclaimable" +
            if (skippedCount > 0) " • $skippedCount unreadable skipped" else "",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }

    when {
      !scanCompleted -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          NovaEmptyState(
            icon = Icons.Filled.FileCopy,
            title = "Ready to check for duplicates",
            description = "Tap Scan to group same-size accessible files, compute SHA-256 digests, and verify byte contents without altering any files.",
            actionLabel = "Start Duplicate Scan",
            actionIcon = Icons.Filled.Refresh,
            onAction = onRunDuplicateScan,
          )
        }
      }
      groups.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          NovaEmptyState(
            icon = Icons.Filled.VerifiedUser,
            title = "No duplicate files found",
            description = "All inspected accessible files have unique verified contents.",
          )
        }
      }
      else -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(groups, key = { it.groupId }) { group ->
            DuplicateGroupCard(
              group = group,
              selectedMap = selectedMap,
              onSelectExtras = { onSelectExtras(group) },
              onCompare = { onCompareGroup(group) },
              onToggleSelect = onToggleSelect,
              onOpenEntry = onOpenEntry,
              onInspectProperties = onInspectProperties,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DuplicateGroupCard(
  group: DuplicateGroup,
  selectedMap: Map<android.net.Uri, BrowseEntry>,
  onSelectExtras: () -> Unit,
  onCompare: () -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onOpenEntry: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
) {
  NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${group.items.size} identical copies • ${ByteFormatter.format(group.sizeBytes)} each",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "SHA-256 ${group.sha256.take(12)}… • Byte verified • Reclaim ${ByteFormatter.format(group.reclaimableBytes)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 6.dp, bottom = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      TextButton(onClick = onSelectExtras) {
        Text("Select extras (keep newest)")
      }
      TextButton(onClick = onCompare) {
        Icon(Icons.Filled.Compare, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Compare")
      }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      group.items.forEach { item ->
        val selected = item.entry.uri in selectedMap
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(NovaTheme.shapes.chip)
            .minimumInteractiveComponentSize()
            .background(
              if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
              else MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
            )
            .clickable { onToggleSelect(item.entry) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (selected) "Selected" else "Not selected",
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = item.entry.name,
              style = MaterialTheme.typography.bodyMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = item.displayLocation,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          TextButton(onClick = { onOpenEntry(item.entry) }) {
            Text("Open")
          }
          IconButton(
            onClick = { onInspectProperties(item.entry) },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Outlined.Info, contentDescription = "Properties", modifier = Modifier.size(18.dp))
          }
        }
      }
    }
  }
}

@Composable
fun OldFilesSection(
  items: List<CategoryItem>,
  activePreset: OldFileAgePreset,
  customDays: Int,
  selectedMap: Map<android.net.Uri, BrowseEntry>,
  onSelectPreset: (OldFileAgePreset) -> Unit,
  onToggleSelect: (BrowseEntry) -> Unit,
  onOpenEntry: (BrowseEntry) -> Unit,
  onShareEntry: (BrowseEntry) -> Unit,
  onInspectProperties: (BrowseEntry) -> Unit,
  onDeleteEntry: (BrowseEntry) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(OldFileAgePreset.entries) { preset ->
        val label = if (preset == OldFileAgePreset.CUSTOM && activePreset == preset) {
          "Custom ($customDays d)"
        } else {
          preset.label
        }
        FilterChip(
          selected = activePreset == preset,
          onClick = { onSelectPreset(preset) },
          label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        )
      }
    }

    NovaGlassCard(
      modifier = Modifier.fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Filled.History,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Based on Last Modified timestamps. Last modified does not necessarily reflect when a file was last opened.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (items.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        NovaEmptyState(
          icon = Icons.Filled.History,
          title = "No old files matched",
          description = "No accessible files match the selected modified-date threshold.",
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(items, key = { it.entry.uri.toString() }) { item ->
          AnalyzerFileRow(
            entry = item.entry,
            locationText = item.displayLocation,
            accentColor = colorForAnalyzerCategory(AnalyzerCatalogHelper.classifyCategory(item.entry)),
            isSelected = item.entry.uri in selectedMap,
            isSelectionMode = selectedMap.isNotEmpty(),
            onClick = {
              if (selectedMap.isNotEmpty()) onToggleSelect(item.entry) else onOpenEntry(item.entry)
            },
            onLongClick = { onToggleSelect(item.entry) },
            onShare = { onShareEntry(item.entry) },
            onProperties = { onInspectProperties(item.entry) },
            onDelete = { onDeleteEntry(item.entry) },
          )
        }
      }
    }
  }
}

@Composable
fun EmptyFoldersSection(
  folders: List<EmptyFolderEntry>,
  selectedMap: Map<android.net.Uri, BrowseEntry>,
  onToggleSelect: (BrowseEntry) -> Unit,
  onSelectAllEmpty: () -> Unit,
  onDeleteSelectedEmpty: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    NovaGlassCard(
      modifier = Modifier.fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${folders.size} empty accessible folder(s)",
            style = MaterialTheme.typography.titleSmall,
          )
          Text(
            text = "Only folders inside App Workspace & authorized SAF trees are inspected.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (folders.isNotEmpty()) {
          TextButton(onClick = onSelectAllEmpty) {
            Text("Select All")
          }
        }
      }
    }

    if (folders.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        NovaEmptyState(
          icon = Icons.Filled.FolderOff,
          title = "No empty folders detected",
          description = "All scanned directories in App Workspace and authorized SAF folders contain files or subfolders.",
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(folders, key = { it.entry.uri.toString() }) { folder ->
          val selected = folder.entry.uri in selectedMap
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .clip(NovaTheme.shapes.card)
              .minimumInteractiveComponentSize()
              .clickable { onToggleSelect(folder.entry) },
            shape = NovaTheme.shapes.card,
            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else NovaTheme.glass.surfaceFill,
            border = BorderStroke(
              width = if (selected) 1.5.dp else 1.dp,
              color = if (selected) MaterialTheme.colorScheme.primary else NovaTheme.glass.borderStroke,
            ),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.FolderOff,
                contentDescription = null,
                tint = NovaPalette.WarningAmberBright,
                modifier = Modifier.size(22.dp),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = folder.entry.name,
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${folder.displayPath} • Depth ${folder.depth}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Icon(
                imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Not selected",
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
      if (selectedMap.isNotEmpty()) {
        NovaPrimaryButton(
          text = "Delete ${selectedMap.size} Selected Empty Folder(s)",
          icon = Icons.Filled.DeleteSweep,
          onClick = onDeleteSelectedEmpty,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}

@Composable
fun CleanupAssistantSection(
  sections: List<CleanupSectionSummary>,
  estimatedReclaimableBytes: Long,
  selectedMap: Map<android.net.Uri, BrowseEntry>,
  selectedTotalBytes: Long,
  onToggleSelect: (BrowseEntry) -> Unit,
  onSelectSectionItems: (List<BrowseEntry>) -> Unit,
  onReviewCleanup: () -> Unit,
  onRunDuplicateScan: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    NovaGlassCard(modifier = Modifier.fillMaxWidth(), elevated = true) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Estimated Reclaimable Space",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = ByteFormatter.format(estimatedReclaimableBytes),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "Selected for review: ${selectedMap.size} item(s) • ${ByteFormatter.format(selectedTotalBytes)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Icon(
          imageVector = Icons.Filled.CleaningServices,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(32.dp),
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Guided cleanup only removes user-selected accessible items after explicit confirmation. Private app caches and system files are never touched.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (selectedMap.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        NovaPrimaryButton(
          text = "Review & Clean (${selectedMap.size})",
          icon = Icons.Filled.DeleteSweep,
          onClick = onReviewCleanup,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("cleanup_review_button"),
        )
      }
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = NovaTheme.spacing.xxl),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(sections, key = { it.kind.name }) { section ->
        NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${section.kind.label} (${section.items.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = section.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              text = ByteFormatter.format(section.totalReclaimableBytes),
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
          }

          if (section.items.isEmpty()) {
            if (section.kind == com.example.core.analyzer.CleanupCategoryKind.DUPLICATES) {
              Spacer(modifier = Modifier.height(6.dp))
              NovaGlassButton(
                text = "Scan for Duplicates",
                icon = Icons.Filled.Refresh,
                onClick = onRunDuplicateScan,
              )
            }
          } else {
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
              TextButton(
                onClick = { onSelectSectionItems(section.items.map { it.entry }) },
              ) {
                Text("Select all in section")
              }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              section.items.take(8).forEach { candidate ->
                val selected = candidate.entry.uri in selectedMap
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(NovaTheme.shapes.chip)
                    .minimumInteractiveComponentSize()
                    .background(
                      if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                      else MaterialTheme.colorScheme.surface.copy(alpha = 0.3f),
                    )
                    .clickable { onToggleSelect(candidate.entry) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = candidate.entry.name,
                      style = MaterialTheme.typography.bodyMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = candidate.subtitle,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
              if (section.items.size > 8) {
                Text(
                  text = "+ ${section.items.size - 8} more item(s) available in dedicated tab",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(top = 4.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AnalyzerFileRow(
  entry: BrowseEntry,
  locationText: String,
  accentColor: androidx.compose.ui.graphics.Color,
  isSelected: Boolean,
  isSelectionMode: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onShare: () -> Unit,
  onProperties: () -> Unit,
  onDelete: () -> Unit,
) {
  val modifiedLabel = remember(entry.lastModifiedMillis) {
    if (entry.lastModifiedMillis > 0L) {
      DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entry.lastModifiedMillis))
    } else {
      "Unknown date"
    }
  }
  var menuOpen by remember { mutableStateOf(false) }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(NovaTheme.shapes.card)
      .minimumInteractiveComponentSize()
      .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    shape = NovaTheme.shapes.card,
    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else NovaTheme.glass.surfaceFill,
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) MaterialTheme.colorScheme.primary else NovaTheme.glass.borderStroke,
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
          .size(42.dp)
          .clip(NovaTheme.shapes.chip)
          .background(accentColor.copy(alpha = 0.16f))
          .border(1.dp, accentColor.copy(alpha = 0.3f), NovaTheme.shapes.chip),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.InsertDriveFile,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(21.dp),
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = entry.name,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${ByteFormatter.format(entry.sizeBytes)} • $modifiedLabel",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
        )
        Text(
          text = locationText,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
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
        Box {
          IconButton(
            onClick = { menuOpen = true },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Filled.MoreVert, contentDescription = "More actions")
          }
          DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
              text = { Text("Properties") },
              leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
              onClick = {
                menuOpen = false
                onProperties()
              },
            )
            DropdownMenuItem(
              text = { Text("Share") },
              leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
              onClick = {
                menuOpen = false
                onShare()
              },
            )
            DropdownMenuItem(
              text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
              leadingIcon = {
                Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
              },
              onClick = {
                menuOpen = false
                onDelete()
              },
            )
          }
        }
      }
    }
  }
}
