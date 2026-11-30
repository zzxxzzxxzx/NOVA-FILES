package com.example.core.analyzer

import com.example.core.categories.CategoryItem
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseEntryKind
import com.example.core.storage.MediaCategory

enum class AnalyzerCategory(
  val label: String,
  val linkedMediaCategory: MediaCategory?,
) {
  IMAGES("Images", MediaCategory.IMAGES),
  VIDEOS("Videos", MediaCategory.VIDEO),
  AUDIO("Audio", MediaCategory.AUDIO),
  DOCUMENTS("Documents", MediaCategory.DOCUMENTS),
  APK_FILES("APK Files", MediaCategory.APK_FILES),
  ARCHIVES("Archives", MediaCategory.ARCHIVES),
  OTHER("Other Files", null),
}

data class CategoryStorageBreakdown(
  val category: AnalyzerCategory,
  val totalBytes: Long,
  val fileCount: Int,
  val fraction: Float,
) {
  val percentage: Int
    get() = (fraction * 100f).toInt().coerceIn(0, 100)
}

enum class LargeFileThresholdPreset(val label: String, val minBytes: Long) {
  MB_100("Above 100 MB", 100_000_000L),
  MB_500("Above 500 MB", 500_000_000L),
  GB_1("Above 1 GB", 1_000_000_000L),
  CUSTOM("Custom", 50_000_000L),
}

enum class OldFileAgePreset(val label: String, val days: Int) {
  DAYS_30("Older than 30 days", 30),
  DAYS_90("Older than 90 days", 90),
  DAYS_180("Older than 180 days", 180),
  CUSTOM("Custom", 60),
}

data class DuplicateGroup(
  val groupId: String,
  val sizeBytes: Long,
  val sha256: String,
  val byteVerified: Boolean,
  val items: List<CategoryItem>,
) {
  val reclaimableBytes: Long
    get() = if (items.size > 1) sizeBytes * (items.size - 1) else 0L
}

data class EmptyFolderEntry(
  val entry: BrowseEntry,
  val displayPath: String,
  val depth: Int,
  val sourceLabel: String,
)

enum class CleanupCategoryKind(val label: String) {
  DUPLICATES("Duplicate Copies"),
  LARGE_FILES("Large Files (>100 MB)"),
  OLD_FILES("Old Files (>90 days)"),
  EMPTY_FOLDERS("Empty Folders"),
  ARCHIVES("Archive Files"),
}

data class CleanupCandidateItem(
  val id: String,
  val kind: CleanupCategoryKind,
  val entry: BrowseEntry,
  val subtitle: String,
  val reclaimableBytes: Long,
)

data class CleanupSectionSummary(
  val kind: CleanupCategoryKind,
  val description: String,
  val items: List<CleanupCandidateItem>,
) {
  val totalReclaimableBytes: Long
    get() = items.sumOf { it.reclaimableBytes.coerceAtLeast(0L) }
}

data class AnalyzerScanProgress(
  val phaseLabel: String,
  val detail: String,
  val completed: Int = 0,
  val total: Int = 0,
) {
  val fraction: Float?
    get() = if (total > 0) (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
}

data class StorageAnalysisSnapshot(
  val analyzedTotalBytes: Long = 0L,
  val analyzedFileCount: Int = 0,
  val categoryBreakdowns: List<CategoryStorageBreakdown> = emptyList(),
  val allAnalyzedItems: List<CategoryItem> = emptyList(),
  val duplicateGroups: List<DuplicateGroup> = emptyList(),
  val duplicateScanCompleted: Boolean = false,
  val duplicateSkippedCount: Int = 0,
  val emptyFolders: List<EmptyFolderEntry> = emptyList(),
  val emptyFoldersSkippedCount: Int = 0,
  val scannedSafTreeCount: Int = 0,
  val incompleteReasons: List<String> = emptyList(),
  val lastAnalyzedMillis: Long = 0L,
) {
  val isPartialAnalysis: Boolean
    get() = incompleteReasons.isNotEmpty()
}

object AnalyzerCatalogHelper {

  fun classifyCategory(entry: BrowseEntry): AnalyzerCategory =
    when (entry.kind) {
      BrowseEntryKind.IMAGE -> AnalyzerCategory.IMAGES
      BrowseEntryKind.VIDEO -> AnalyzerCategory.VIDEOS
      BrowseEntryKind.AUDIO -> AnalyzerCategory.AUDIO
      BrowseEntryKind.DOCUMENT -> AnalyzerCategory.DOCUMENTS
      BrowseEntryKind.APK -> AnalyzerCategory.APK_FILES
      BrowseEntryKind.ARCHIVE -> AnalyzerCategory.ARCHIVES
      BrowseEntryKind.FOLDER,
      BrowseEntryKind.OTHER -> AnalyzerCategory.OTHER
    }

  fun computeCategoryBreakdowns(items: List<CategoryItem>): List<CategoryStorageBreakdown> {
    val grouped = items.groupBy { classifyCategory(it.entry) }
    val grandTotal = items.sumOf { it.entry.sizeBytes.coerceAtLeast(0L) }
    return AnalyzerCategory.entries.map { category ->
      val matching = grouped[category].orEmpty()
      val catBytes = matching.sumOf { it.entry.sizeBytes.coerceAtLeast(0L) }
      val fraction = if (grandTotal > 0L) (catBytes.toDouble() / grandTotal.toDouble()).toFloat() else 0f
      CategoryStorageBreakdown(
        category = category,
        totalBytes = catBytes,
        fileCount = matching.size,
        fraction = fraction.coerceIn(0f, 1f),
      )
    }.sortedByDescending { it.totalBytes }
  }

  fun filterLargeFiles(
    items: List<CategoryItem>,
    minBytes: Long,
    categoryFilter: AnalyzerCategory? = null,
    sortDescending: Boolean = true,
  ): List<CategoryItem> {
    val filtered = items.filter { item ->
      item.entry.sizeBytes >= minBytes &&
        (categoryFilter == null || classifyCategory(item.entry) == categoryFilter)
    }
    return if (sortDescending) {
      filtered.sortedByDescending { it.entry.sizeBytes }
    } else {
      filtered.sortedBy { it.entry.sizeBytes }
    }
  }

  fun filterOldFiles(
    items: List<CategoryItem>,
    olderThanDays: Int,
    nowMillis: Long = System.currentTimeMillis(),
    customFromMillis: Long? = null,
    customToMillis: Long? = null,
  ): List<CategoryItem> {
    val cutoffMillis = nowMillis - olderThanDays.coerceAtLeast(1).toLong() * DAY_MILLIS
    return items.filter { item ->
      val modified = item.entry.lastModifiedMillis
      if (modified <= 0L) {
        false
      } else if (customFromMillis != null || customToMillis != null) {
        val afterStart = customFromMillis == null || modified >= customFromMillis
        val beforeEnd = customToMillis == null || modified <= customToMillis
        afterStart && beforeEnd
      } else {
        modified <= cutoffMillis
      }
    }.sortedBy { it.entry.lastModifiedMillis }
  }

  fun computeEstimatedReclaimableBytes(sections: List<CleanupSectionSummary>): Long {
    // Deduplicate file URIs across sections when summing overall reclaimable space so the same file isn't counted twice.
    val seen = HashSet<String>()
    var total = 0L
    for (section in sections) {
      for (item in section.items) {
        if (seen.add(item.entry.uri.toString())) {
          total += item.reclaimableBytes.coerceAtLeast(0L)
        }
      }
    }
    return total
  }

  const val DAY_MILLIS = 24L * 60L * 60L * 1000L
}
