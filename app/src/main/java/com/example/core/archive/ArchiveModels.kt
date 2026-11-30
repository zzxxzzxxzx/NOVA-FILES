package com.example.core.archive

import com.example.core.storage.BrowseEntry

enum class ArchiveFormat(
  val label: String,
  val canBrowse: Boolean,
  val canExtract: Boolean,
  val canCreate: Boolean,
  val supportsPassword: Boolean,
) {
  ZIP(
    label = "ZIP Archive",
    canBrowse = true,
    canExtract = true,
    canCreate = true,
    supportsPassword = true,
  ),
  TAR(
    label = "TAR Archive",
    canBrowse = true,
    canExtract = true,
    canCreate = false,
    supportsPassword = false,
  ),
  TAR_GZ(
    label = "TAR.GZ Compressed Archive",
    canBrowse = true,
    canExtract = true,
    canCreate = false,
    supportsPassword = false,
  ),
  GZIP(
    label = "GZIP Compressed File",
    canBrowse = true,
    canExtract = true,
    canCreate = false,
    supportsPassword = false,
  ),
  SEVEN_Z(
    label = "7-Zip Archive",
    canBrowse = true,
    canExtract = true,
    canCreate = false,
    supportsPassword = true,
  ),
  RAR(
    label = "RAR Archive",
    canBrowse = false,
    canExtract = false,
    canCreate = false,
    supportsPassword = false,
  ),
  UNSUPPORTED(
    label = "Unsupported Archive",
    canBrowse = false,
    canExtract = false,
    canCreate = false,
    supportsPassword = false,
  ),
}

enum class ArchiveCompressionLevel(val label: String, val description: String) {
  STORE("Store", "No compression • Fastest"),
  FAST("Fast", "Light compression • Quick"),
  NORMAL("Normal", "Balanced size & speed"),
  MAXIMUM("Maximum", "Smallest size • Slower"),
}

enum class ArchiveConflictPolicy(val label: String, val description: String) {
  RENAME("Rename", "Keep both files by adding a number"),
  SKIP("Skip", "Leave existing file untouched"),
  REPLACE("Replace", "Overwrite existing file at destination"),
}

enum class ArchiveSortOption(val label: String) {
  NAME_ASC("Name (A → Z)"),
  NAME_DESC("Name (Z → A)"),
  SIZE_DESC("Size (Largest)"),
  SIZE_ASC("Size (Smallest)"),
  TYPE_ASC("Type (A → Z)"),
}

data class ArchiveSecurityConfig(
  val maxTotalExtractedBytes: Long = 2L * 1024L * 1024L * 1024L,
  val maxSingleFileBytes: Long = 1024L * 1024L * 1024L,
  val maxEntryCount: Int = 10_000,
  val maxNestingDepth: Int = 16,
  val maxCompressionRatio: Double = 100.0,
)

data class ArchiveEntryItem(
  val fullPath: String,
  val name: String,
  val parentPath: String,
  val isDirectory: Boolean,
  val uncompressedSize: Long,
  val compressedSize: Long,
  val lastModifiedMillis: Long,
  val isEncrypted: Boolean = false,
  val isSymlink: Boolean = false,
  val childCount: Int = 0,
) {
  val extensionLabel: String
    get() = if (isDirectory || !name.contains('.')) "" else name.substringAfterLast('.', "").lowercase()
}

data class ArchiveMetadata(
  val archiveName: String,
  val format: ArchiveFormat,
  val totalEntries: Int,
  val fileCount: Int,
  val folderCount: Int,
  val totalCompressedSize: Long,
  val totalUncompressedSize: Long,
  val isEncrypted: Boolean,
  val lastModifiedMillis: Long,
  val locationLabel: String,
  val capabilitySummary: String,
)

data class ArchiveInspectionResult(
  val sourceEntry: BrowseEntry,
  val metadata: ArchiveMetadata,
  val entries: List<ArchiveEntryItem>,
  val requiresPasswordForListing: Boolean = false,
  val unsupportedReason: String? = null,
)

data class ArchiveOperationProgress(
  val operationLabel: String,
  val currentEntryName: String,
  val completedEntries: Int,
  val totalEntries: Int,
  val bytesProcessed: Long = 0L,
  val totalBytes: Long = 0L,
) {
  val fraction: Float
    get() = when {
      totalBytes > 0L -> (bytesProcessed.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
      totalEntries > 0 -> (completedEntries.toFloat() / totalEntries.toFloat()).toFloat().coerceIn(0f, 1f)
      else -> 0f
    }
}

sealed class ArchiveException(message: String, cause: Throwable? = null) : Exception(message, cause) {
  class PasswordRequired(message: String = "This archive or entry is password-protected.") : ArchiveException(message)
  class WrongPassword(message: String = "Incorrect archive password.") : ArchiveException(message)
  class SecurityViolation(message: String) : ArchiveException(message)
  class CorruptedOrUnsupported(message: String, cause: Throwable? = null) : ArchiveException(message, cause)
}

object ArchiveFormatDetector {

  fun detect(name: String, mimeType: String?): ArchiveFormat {
    val lower = name.lowercase()
    val mime = mimeType?.lowercase()?.substringBefore(';')?.trim()
    return when {
      lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> ArchiveFormat.TAR_GZ
      lower.endsWith(".zip") || mime == "application/zip" || mime == "application/x-zip-compressed" -> ArchiveFormat.ZIP
      lower.endsWith(".tar") || mime == "application/x-tar" -> ArchiveFormat.TAR
      lower.endsWith(".gz") || mime == "application/gzip" || mime == "application/x-gzip" -> ArchiveFormat.GZIP
      lower.endsWith(".7z") || mime == "application/x-7z-compressed" -> ArchiveFormat.SEVEN_Z
      lower.endsWith(".rar") || mime == "application/x-rar-compressed" || mime == "application/vnd.rar" -> ArchiveFormat.RAR
      else -> ArchiveFormat.UNSUPPORTED
    }
  }

  fun isKnownArchive(entry: BrowseEntry): Boolean {
    if (entry.isDirectory) return false
    return detect(entry.name, entry.mimeType) != ArchiveFormat.UNSUPPORTED
  }
}
