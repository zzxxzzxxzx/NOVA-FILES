package com.example.core.categories

import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseEntryKind
import com.example.core.storage.MediaCategory
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class CategorySourceKind(val label: String) {
  MEDIA_STORE("MediaStore"),
  SAF_TREE("SAF Folder"),
  APP_WORKSPACE("App Workspace"),
}

data class CategoryItem(
  val entry: BrowseEntry,
  val sourceKind: CategorySourceKind,
  val dateAddedMillis: Long,
  val hasExplicitAddedDate: Boolean,
  val width: Int? = null,
  val height: Int? = null,
  val durationMs: Long? = null,
  val title: String? = null,
  val artist: String? = null,
  val album: String? = null,
  val albumId: Long? = null,
  val relativePath: String? = null,
  val bucketName: String? = null,
  val explorerBreadcrumbsKey: String? = null,
) {
  val effectiveRecentTimestamp: Long
    get() = if (hasExplicitAddedDate && dateAddedMillis > 0L) dateAddedMillis else entry.lastModifiedMillis

  val resolutionLabel: String?
    get() = if (width != null && height != null && width > 0 && height > 0) "${width}×${height}" else null

  val displayLocation: String
    get() = when {
      !relativePath.isNullOrBlank() -> relativePath.trimEnd('/')
      entry.locationLabel.isNotBlank() -> entry.locationLabel
      else -> sourceKind.label
    }
}

data class ApkMetadata(
  val uriString: String,
  val packageName: String?,
  val appName: String?,
  val versionName: String?,
  val versionCode: Long?,
  val minSdk: Int?,
  val targetSdk: Int?,
  val isValid: Boolean,
  val errorMessage: String? = null,
  val icon: ImageBitmap? = null,
)

data class ArchiveFormatInfo(
  val formatLabel: String,
  val extension: String,
  val description: String,
  val extractionSupported: Boolean = false,
)

enum class AudioTab(val label: String) {
  SONGS("Songs"),
  ARTISTS("Artists"),
  ALBUMS("Albums"),
  RECENTLY_ADDED("Recently Added"),
}

data class AudioGroup(
  val key: String,
  val title: String,
  val subtitle: String,
  val items: List<CategoryItem>,
  val representativeAlbumId: Long? = null,
)

enum class CategorySortOption(val label: String) {
  DATE_DESC("Newest First"),
  DATE_ASC("Oldest First"),
  NAME_ASC("Name (A → Z)"),
  NAME_DESC("Name (Z → A)"),
  SIZE_DESC("Size (Largest)"),
  SIZE_ASC("Size (Smallest)"),
  DURATION_DESC("Duration (Longest)"),
}

enum class DateRangeFilter(val label: String, val windowMillis: Long?) {
  ALL("Any Date", null),
  TODAY("Today", 24L * 60L * 60L * 1000L),
  LAST_7_DAYS("7 Days", 7L * 24L * 60L * 60L * 1000L),
  LAST_30_DAYS("30 Days", 30L * 24L * 60L * 60L * 1000L),
}

enum class SizeThresholdPreset(val label: String, val minBytes: Long) {
  MB_1("> 1 MB", 1_000_000L),
  MB_10("> 10 MB", 10_000_000L),
  MB_50("> 50 MB", 50_000_000L),
  MB_100("> 100 MB", 100_000_000L),
  MB_500("> 500 MB", 500_000_000L),
}

enum class DocumentExtensionFilter(val label: String, val extensions: Set<String>) {
  ALL("All", emptySet()),
  PDF("PDF", setOf("pdf")),
  WORD("DOC/DOCX", setOf("doc", "docx", "rtf", "odt")),
  SPREADSHEET("XLS/XLSX", setOf("xls", "xlsx", "ods")),
  SLIDES("PPT/PPTX", setOf("ppt", "pptx", "odp")),
  TXT("TXT", setOf("txt", "log", "md", "markdown")),
  CSV("CSV", setOf("csv", "tsv")),
  JSON("JSON", setOf("json")),
  XML("XML", setOf("xml", "html", "htm")),
  OTHER("Other", emptySet()),
}

data class CategoryIndexSnapshot(
  val items: List<CategoryItem> = emptyList(),
  val mediaStoreCount: Int = 0,
  val safAndWorkspaceCount: Int = 0,
  val countsByCategory: Map<MediaCategory, Int> = emptyMap(),
  val lastUpdatedMillis: Long = 0L,
)

object CategoryCatalogHelper {

  const val DEFAULT_LARGE_FILE_BYTES = 10_000_000L
  const val RECENT_FILES_LIMIT = 150

  private val supportedArchiveExtensions = mapOf(
    "zip" to "ZIP Archive",
    "rar" to "RAR Archive",
    "7z" to "7-Zip Archive",
    "tar" to "TAR Tape Archive",
    "gz" to "GZIP Compressed Archive",
    "tgz" to "GZIP Compressed TAR",
    "bz2" to "BZIP2 Archive",
    "xz" to "XZ Archive",
  )

  private val namedDocGroupExtensions = setOf(
    "pdf", "doc", "docx", "rtf", "odt",
    "xls", "xlsx", "ods", "ppt", "pptx", "odp",
    "txt", "log", "md", "markdown",
    "csv", "tsv", "json", "xml", "html", "htm",
  )

  fun matchesCategory(
    item: CategoryItem,
    category: MediaCategory,
    largeThresholdBytes: Long = DEFAULT_LARGE_FILE_BYTES,
  ): Boolean = when (category) {
    MediaCategory.IMAGES -> item.entry.kind == BrowseEntryKind.IMAGE
    MediaCategory.VIDEO -> item.entry.kind == BrowseEntryKind.VIDEO
    MediaCategory.AUDIO -> item.entry.kind == BrowseEntryKind.AUDIO
    MediaCategory.DOCUMENTS -> item.entry.kind == BrowseEntryKind.DOCUMENT
    MediaCategory.APK_FILES -> item.entry.kind == BrowseEntryKind.APK
    MediaCategory.ARCHIVES -> item.entry.kind == BrowseEntryKind.ARCHIVE
    MediaCategory.LARGE_FILES -> !item.entry.isDirectory && item.entry.sizeBytes >= largeThresholdBytes
    MediaCategory.RECENTLY_ADDED -> !item.entry.isDirectory
  }

  fun matchesDocumentFilter(entry: BrowseEntry, filter: DocumentExtensionFilter): Boolean {
    if (entry.kind != BrowseEntryKind.DOCUMENT) return false
    val ext = entry.extensionLabel
    return when (filter) {
      DocumentExtensionFilter.ALL -> true
      DocumentExtensionFilter.OTHER -> ext !in namedDocGroupExtensions
      else -> ext in filter.extensions
    }
  }

  fun recognizeArchive(entry: BrowseEntry): ArchiveFormatInfo {
    val ext = entry.extensionLabel
    val label = supportedArchiveExtensions[ext] ?: "Compressed Archive"
    return ArchiveFormatInfo(
      formatLabel = label,
      extension = ext.uppercase(Locale.US).ifEmpty { "ARCHIVE" },
      description = "Archive extraction and compression will be introduced in Phase 6. " +
        "You can inspect properties, share, delete, or open this file with a compatible external app.",
      extractionSupported = false,
    )
  }

  fun filterAndSort(
    items: List<CategoryItem>,
    query: String,
    dateFilter: DateRangeFilter,
    minSizeBytes: Long? = null,
    sortOption: CategorySortOption,
    nowMillis: Long = System.currentTimeMillis(),
  ): List<CategoryItem> {
    val trimmed = query.trim()
    val cutoffMillis = dateFilter.windowMillis?.let { window ->
      if (dateFilter == DateRangeFilter.TODAY) startOfDayMillis(nowMillis) else nowMillis - window
    }

    val filtered = items.asSequence().filter { item ->
      val queryMatches = if (trimmed.isEmpty()) {
        true
      } else {
        item.entry.name.contains(trimmed, ignoreCase = true) ||
          item.entry.extensionLabel.equals(trimmed.removePrefix("."), ignoreCase = true) ||
          (item.title?.contains(trimmed, ignoreCase = true) == true) ||
          (item.artist?.contains(trimmed, ignoreCase = true) == true) ||
          (item.album?.contains(trimmed, ignoreCase = true) == true)
      }
      val dateMatches = cutoffMillis == null || item.effectiveRecentTimestamp >= cutoffMillis
      val sizeMatches = minSizeBytes == null || item.entry.sizeBytes >= minSizeBytes
      queryMatches && dateMatches && sizeMatches
    }.toList()

    return sortItems(filtered, sortOption)
  }

  fun sortItems(items: List<CategoryItem>, sortOption: CategorySortOption): List<CategoryItem> =
    when (sortOption) {
      CategorySortOption.DATE_DESC -> items.sortedByDescending { it.effectiveRecentTimestamp }
      CategorySortOption.DATE_ASC -> items.sortedBy { it.effectiveRecentTimestamp }
      CategorySortOption.NAME_ASC -> items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.entry.name })
      CategorySortOption.NAME_DESC -> items.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.entry.name })
      CategorySortOption.SIZE_DESC -> items.sortedByDescending { it.entry.sizeBytes }
      CategorySortOption.SIZE_ASC -> items.sortedBy { it.entry.sizeBytes }
      CategorySortOption.DURATION_DESC -> items.sortedByDescending { it.durationMs ?: 0L }
    }

  fun groupByDateLabel(
    items: List<CategoryItem>,
    nowMillis: Long = System.currentTimeMillis(),
  ): List<Pair<String, List<CategoryItem>>> {
    val todayStart = startOfDayMillis(nowMillis)
    val yesterdayStart = todayStart - 24L * 60L * 60L * 1000L
    val weekStart = todayStart - 6L * 24L * 60L * 60L * 1000L
    val formatter = DateFormat.getDateInstance(DateFormat.MEDIUM)

    val ordered = linkedMapOf<String, MutableList<CategoryItem>>()
    items.forEach { item ->
      val ts = item.effectiveRecentTimestamp
      val label = when {
        ts <= 0L -> "Unknown Date"
        ts >= todayStart -> "Today"
        ts >= yesterdayStart -> "Yesterday"
        ts >= weekStart -> "This Week"
        else -> formatter.format(Date(ts))
      }
      ordered.getOrPut(label) { mutableListOf() }.add(item)
    }
    return ordered.entries.map { it.key to it.value }
  }

  fun buildAudioArtists(items: List<CategoryItem>): List<AudioGroup> =
    items
      .groupBy { it.artist?.takeIf { a -> a.isNotBlank() && a != "<unknown>" } ?: "Unknown Artist" }
      .entries
      .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.key })
      .map { (artist, tracks) ->
        AudioGroup(
          key = "artist:$artist",
          title = artist,
          subtitle = "${tracks.size} track(s)",
          items = tracks.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title ?: it.entry.name }),
          representativeAlbumId = tracks.firstNotNullOfOrNull { it.albumId },
        )
      }

  fun buildAudioAlbums(items: List<CategoryItem>): List<AudioGroup> =
    items
      .groupBy { it.album?.takeIf { a -> a.isNotBlank() && a != "<unknown>" } ?: "Unknown Album" }
      .entries
      .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.key })
      .map { (album, tracks) ->
        val artist = tracks.firstNotNullOfOrNull {
          it.artist?.takeIf { a -> a.isNotBlank() && a != "<unknown>" }
        } ?: "Various / Unknown Artist"
        AudioGroup(
          key = "album:$album",
          title = album,
          subtitle = "$artist • ${tracks.size} track(s)",
          items = tracks.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title ?: it.entry.name }),
          representativeAlbumId = tracks.firstNotNullOfOrNull { it.albumId },
        )
      }

  fun formatDuration(durationMs: Long?): String {
    if (durationMs == null || durationMs <= 0L) return "0:00"
    val totalSeconds = durationMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
  }

  fun albumArtUri(albumId: Long?): Uri? {
    if (albumId == null || albumId <= 0L) return null
    return Uri.parse("content://media/external/audio/albumart/$albumId")
  }

  private fun startOfDayMillis(nowMillis: Long): Long {
    val cal = Calendar.getInstance().apply {
      timeInMillis = nowMillis
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
  }
}
