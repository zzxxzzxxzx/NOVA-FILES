package com.example.core.storage

import android.net.Uri
import java.util.Locale

enum class StorageVolumeKind(val label: String) {
  INTERNAL_SHARED("Internal Shared"),
  REMOVABLE_SD("Removable Storage"),
  USB_OTG("USB Storage"),
  SAF_TREE("Authorized Folder"),
}

enum class StorageAccessMechanism(val label: String) {
  FULL_FILESYSTEM("All Files Access"),
  SCOPED_MEDIA_STORE("Scoped MediaStore"),
  STORAGE_ACCESS_FRAMEWORK("Storage Access Framework"),
  DOCUMENT_FILE_TREE("DocumentFile Tree"),
  APP_SPECIFIC_SANDBOX("App Workspace"),
  LEGACY_COMPAT("Legacy Shared Storage"),
}

enum class MediaCategory(val label: String, val mechanism: StorageAccessMechanism) {
  IMAGES("Images", StorageAccessMechanism.SCOPED_MEDIA_STORE),
  VIDEO("Videos", StorageAccessMechanism.SCOPED_MEDIA_STORE),
  AUDIO("Audio", StorageAccessMechanism.SCOPED_MEDIA_STORE),
  DOCUMENTS("Documents", StorageAccessMechanism.STORAGE_ACCESS_FRAMEWORK),
  APK_FILES("APK Files", StorageAccessMechanism.DOCUMENT_FILE_TREE),
  ARCHIVES("Archives", StorageAccessMechanism.DOCUMENT_FILE_TREE),
  LARGE_FILES("Large Files", StorageAccessMechanism.STORAGE_ACCESS_FRAMEWORK),
  RECENTLY_ADDED("Recently Added", StorageAccessMechanism.SCOPED_MEDIA_STORE),
}

enum class FileViewMode(val key: String, val label: String) {
  LIST("list", "List"),
  GRID("grid", "Grid");

  companion object {
    fun fromKey(key: String?): FileViewMode =
      entries.firstOrNull { it.key == key } ?: LIST
  }
}

enum class SortOrder(val key: String, val label: String) {
  NAME_ASC("name_asc", "Name (A → Z)"),
  NAME_DESC("name_desc", "Name (Z → A)"),
  DATE_DESC("date_desc", "Date (Newest)"),
  DATE_ASC("date_asc", "Date (Oldest)"),
  SIZE_DESC("size_desc", "Size (Largest)"),
  SIZE_ASC("size_asc", "Size (Smallest)"),
  TYPE_ASC("type_asc", "Type (A → Z)"),
  TYPE_DESC("type_desc", "Type (Z → A)");

  companion object {
    fun fromKey(key: String?): SortOrder =
      entries.firstOrNull { it.key == key } ?: NAME_ASC
  }
}

enum class BrowseEntryKind(val label: String) {
  FOLDER("Folder"),
  IMAGE("Image"),
  VIDEO("Video"),
  AUDIO("Audio"),
  DOCUMENT("Document"),
  APK("Android Package (APK)"),
  ARCHIVE("Archive"),
  OTHER("File"),
}

sealed interface BrowseLocation {
  val title: String

  data object Root : BrowseLocation {
    override val title: String = "Browse"
  }

  data class SafFolder(
    val treeUri: Uri,
    val folderUri: Uri,
    override val title: String,
  ) : BrowseLocation

  data class LocalFolder(
    val path: String,
    val rootPath: String,
    override val title: String,
  ) : BrowseLocation
}

data class BrowseEntry(
  val uri: Uri,
  val name: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val lastModifiedMillis: Long,
  val mimeType: String?,
  val locationLabel: String = "",
  val isSafDocument: Boolean = true,
  val treeUri: Uri? = null,
  val parentUri: Uri? = null,
  val localPath: String? = null,
  val isHidden: Boolean = name.startsWith("."),
  val canRead: Boolean = true,
  val canWrite: Boolean = true,
  val childCount: Int? = null,
) {
  val kind: BrowseEntryKind
    get() {
      if (isDirectory) return BrowseEntryKind.FOLDER
      val ext = extensionLabel
      val mime = mimeType?.lowercase()?.substringBefore(';')?.trim()
      return when {
        mime?.startsWith("image/") == true || ext in imageExtensions -> BrowseEntryKind.IMAGE
        mime?.startsWith("video/") == true || ext in videoExtensions -> BrowseEntryKind.VIDEO
        mime?.startsWith("audio/") == true || ext in audioExtensions -> BrowseEntryKind.AUDIO
        ext == "apk" || mime == "application/vnd.android.package-archive" -> BrowseEntryKind.APK
        ext in archiveExtensions || mime in archiveMimeTypes -> BrowseEntryKind.ARCHIVE
        mime?.startsWith("text/") == true ||
          mime in documentMimeTypes ||
          ext in documentExtensions -> BrowseEntryKind.DOCUMENT
        else -> BrowseEntryKind.OTHER
      }
    }

  val extensionLabel: String
    get() = if (isDirectory || !name.contains('.')) "" else name.substringAfterLast('.', "").lowercase()

  companion object {
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")
    private val videoExtensions = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v", "ts")
    private val audioExtensions = setOf("mp3", "wav", "aac", "m4a", "flac", "ogg", "opus", "amr", "mid", "midi")
    private val archiveExtensions = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")
    private val archiveMimeTypes = setOf(
      "application/zip",
      "application/x-zip-compressed",
      "application/x-rar-compressed",
      "application/vnd.rar",
      "application/x-7z-compressed",
      "application/x-tar",
      "application/gzip",
      "application/x-gzip",
      "application/x-bzip2",
      "application/x-xz",
    )
    private val documentExtensions = setOf(
      "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
      "txt", "csv", "tsv", "json", "xml", "md", "markdown",
      "rtf", "odt", "ods", "odp", "log", "html", "htm", "yaml", "yml",
    )
    private val documentMimeTypes = setOf(
      "application/pdf",
      "application/msword",
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      "application/vnd.ms-excel",
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
      "application/vnd.ms-powerpoint",
      "application/vnd.openxmlformats-officedocument.presentationml.presentation",
      "application/vnd.oasis.opendocument.text",
      "application/vnd.oasis.opendocument.spreadsheet",
      "application/vnd.oasis.opendocument.presentation",
      "application/rtf",
      "application/json",
      "application/xml",
      "application/csv",
      "application/yaml",
      "application/x-yaml",
      "application/xhtml+xml",
    )
  }
}

enum class ClipboardMode(val label: String) {
  COPY("Copy"),
  MOVE("Move"),
}

data class FileClipboard(
  val mode: ClipboardMode,
  val items: List<BrowseEntry>,
)

data class FileOperationProgress(
  val operationLabel: String,
  val currentItemName: String,
  val completedItems: Int,
  val totalItems: Int,
  val bytesProcessed: Long = 0L,
  val totalBytes: Long = 0L,
) {
  val fraction: Float
    get() = when {
      totalBytes > 0L -> (bytesProcessed.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
      totalItems > 0 -> (completedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
      else -> 0f
    }
}

data class FilePropertiesInfo(
  val name: String,
  val typeLabel: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val lastModifiedMillis: Long,
  val mimeType: String?,
  val location: String,
  val directChildrenCount: Int? = null,
  val hiddenFlag: Boolean = false,
  val canRead: Boolean = true,
  val canWrite: Boolean = true,
)

enum class PermissionStatus(val label: String) {
  NOT_REQUIRED("Zero-Permission (SAF / Picker)"),
  GRANTED("Granted"),
  NOT_REQUESTED("Deferred Until Needed"),
  DENIED("Denied"),
}

data class StorageVolumeSummary(
  val id: String,
  val label: String,
  val kind: StorageVolumeKind,
  val accessMechanism: StorageAccessMechanism,
  val totalBytes: Long,
  val availableBytes: Long,
  val isRemovable: Boolean,
  val isMounted: Boolean,
  val rootUri: String? = null,
) {
  val usedBytes: Long
    get() = (totalBytes - availableBytes).coerceAtLeast(0L)

  val usedFraction: Float
    get() =
      if (totalBytes <= 0L) 0f
      else (usedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)

  val usedPercentage: Int
    get() = (usedFraction * 100f).toInt().coerceIn(0, 100)
}

data class PersistedSafTree(
  val uri: Uri,
  val displayName: String,
  val canRead: Boolean,
  val canWrite: Boolean,
  val persistedAtMillis: Long,
)

data class StorageCapabilitySnapshot(
  val apiLevel: Int,
  val scopedStorageEnforced: Boolean,
  val photoPickerAvailable: Boolean,
  val safTreeAccessSupported: Boolean,
  val persistedSafTreeCount: Int,
  val removableVolumeCount: Int,
  val leastPrivilegeStatus: PermissionStatus,
)

object ByteFormatter {
  fun format(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1000.0 && unitIndex < units.lastIndex) {
      value /= 1000.0
      unitIndex++
    }
    return if (unitIndex == 0) {
      "$bytes B"
    } else {
      String.format(Locale.US, "%.1f %s", value, units[unitIndex])
    }
  }
}
