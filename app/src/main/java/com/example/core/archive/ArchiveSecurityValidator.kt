package com.example.core.archive

import com.example.core.storage.FileNameValidator
import java.io.File

object ArchiveSecurityValidator {

  private const val RATIO_CHECK_MIN_BYTES = 10L * 1024L * 1024L

  /**
   * Validates and normalizes an archive entry path against ZIP Slip, path traversal,
   * absolute paths, invalid filenames, symlinks, and excessive nesting depth.
   */
  fun validateAndNormalizeSegments(
    rawPath: String,
    isSymlink: Boolean,
    config: ArchiveSecurityConfig,
  ): List<String> {
    if (isSymlink) {
      throw ArchiveException.SecurityViolation("Blocked symbolic link entry \"$rawPath\" for security.")
    }
    if (rawPath.contains('\u0000')) {
      throw ArchiveException.SecurityViolation("Blocked archive entry containing null bytes.")
    }

    val normalized = rawPath.replace('\\', '/')
    if (normalized.startsWith("/") || normalized.startsWith("//")) {
      throw ArchiveException.SecurityViolation("Blocked absolute archive path: \"$rawPath\".")
    }
    if (normalized.length >= 2 && normalized[0].isLetter() && normalized[1] == ':') {
      throw ArchiveException.SecurityViolation("Blocked drive-qualified archive path: \"$rawPath\".")
    }

    val rawParts = normalized.split('/').filter { it.isNotEmpty() }
    if (rawParts.isEmpty()) {
      throw ArchiveException.SecurityViolation("Archive entry has an empty path.")
    }
    if (rawParts.size > config.maxNestingDepth) {
      throw ArchiveException.SecurityViolation(
        "Archive entry exceeds maximum nesting depth (${config.maxNestingDepth}): \"$rawPath\".",
      )
    }

    for (segment in rawParts) {
      if (segment == "." || segment == "..") {
        throw ArchiveException.SecurityViolation("Blocked directory traversal segment in \"$rawPath\".")
      }
      val validation = FileNameValidator.validate(segment)
      if (validation is FileNameValidator.ValidationResult.Invalid) {
        throw ArchiveException.SecurityViolation("Unsafe entry name \"$segment\": ${validation.reason}")
      }
    }
    return rawParts
  }

  /**
   * Ensures local extraction destination remains strictly inside [destinationRoot].
   */
  fun resolveSafeLocalTarget(
    destinationRoot: File,
    validatedSegments: List<String>,
  ): File {
    var current = destinationRoot
    for (segment in validatedSegments) {
      current = File(current, segment)
    }
    val rootCanonical = destinationRoot.canonicalPath.trimEnd(File.separatorChar) + File.separatorChar
    val targetCanonical = current.canonicalPath
    if (targetCanonical != destinationRoot.canonicalPath && !targetCanonical.startsWith(rootCanonical)) {
      throw ArchiveException.SecurityViolation(
        "Blocked path escape attempt outside destination directory: ${validatedSegments.joinToString("/")}",
      )
    }
    return current
  }

  fun checkEntryCount(count: Int, config: ArchiveSecurityConfig) {
    if (count > config.maxEntryCount) {
      throw ArchiveException.SecurityViolation(
        "Archive contains too many entries ($count > limit ${config.maxEntryCount}).",
      )
    }
  }

  fun checkDecompressionLimits(
    entryName: String,
    entryBytesWritten: Long,
    totalBytesWritten: Long,
    compressedSizeHint: Long,
    config: ArchiveSecurityConfig,
  ) {
    if (entryBytesWritten > config.maxSingleFileBytes) {
      throw ArchiveException.SecurityViolation(
        "Entry \"$entryName\" exceeds maximum allowed single-file size (${config.maxSingleFileBytes / (1024 * 1024)} MB).",
      )
    }
    if (totalBytesWritten > config.maxTotalExtractedBytes) {
      throw ArchiveException.SecurityViolation(
        "Extraction aborted: total decompressed size exceeds security limit (${config.maxTotalExtractedBytes / (1024 * 1024)} MB).",
      )
    }
    if (compressedSizeHint > 0L && entryBytesWritten >= RATIO_CHECK_MIN_BYTES) {
      val ratio = entryBytesWritten.toDouble() / compressedSizeHint.toDouble()
      if (ratio > config.maxCompressionRatio) {
        throw ArchiveException.SecurityViolation(
          "Potential decompression bomb blocked in \"$entryName\" (compression ratio ${ratio.toInt()}x exceeds ${config.maxCompressionRatio.toInt()}x).",
        )
      }
    }
  }
}
