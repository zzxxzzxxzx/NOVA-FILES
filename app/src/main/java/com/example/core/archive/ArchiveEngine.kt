package com.example.core.archive

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import androidx.documentfile.provider.DocumentFile
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.FileNameValidator
import com.example.core.storage.LocalPermittedStorageManager
import com.example.core.storage.SafTreeAccessManager
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.FileHeader
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream

class ArchiveEngine(
  private val context: Context,
  private val safManager: SafTreeAccessManager,
  private val localManager: LocalPermittedStorageManager,
  private val dispatchers: DispatcherProvider,
  private val securityConfig: ArchiveSecurityConfig = ArchiveSecurityConfig(),
) {

  companion object {
    private const val STREAM_BUFFER_SIZE = 64 * 1024
    private const val MAX_PREVIEW_BYTES = 64L * 1024L * 1024L
  }

  private val workDir: File
    get() = File(context.cacheDir, "archive_work").apply { mkdirs() }

  private val previewDir: File
    get() = File(context.cacheDir, "archive_preview").apply { mkdirs() }

  suspend fun inspectArchive(
    entry: BrowseEntry,
    password: CharArray? = null,
  ): ArchiveInspectionResult = withContext(dispatchers.io) {
    val format = ArchiveFormatDetector.detect(entry.name, entry.mimeType)
    if (!format.canBrowse) {
      val reason = if (format == ArchiveFormat.RAR) {
        "RAR archives are recognized, but internal browsing and extraction are not enabled because RAR5 requires native decoders. Use Open With to launch an external archive app."
      } else {
        "This archive format is not supported for internal browsing."
      }
      return@withContext ArchiveInspectionResult(
        sourceEntry = entry,
        metadata = ArchiveMetadata(
          archiveName = entry.name,
          format = format,
          totalEntries = 0,
          fileCount = 0,
          folderCount = 0,
          totalCompressedSize = entry.sizeBytes,
          totalUncompressedSize = 0L,
          isEncrypted = false,
          lastModifiedMillis = entry.lastModifiedMillis,
          locationLabel = entry.locationLabel,
          capabilitySummary = "Format recognized • External app required",
        ),
        entries = emptyList(),
        unsupportedReason = reason,
      )
    }

    withLocalReadableArchiveFile(entry) { localArchiveFile ->
      when (format) {
        ArchiveFormat.ZIP -> inspectZipFile(entry, localArchiveFile, password)
        ArchiveFormat.TAR -> inspectTarStream(entry, format) { BufferedInputStream(localArchiveFile.inputStream()) }
        ArchiveFormat.TAR_GZ -> inspectTarStream(entry, format) {
          TarArchiveInputStream(GzipCompressorInputStream(BufferedInputStream(localArchiveFile.inputStream())))
        }
        ArchiveFormat.GZIP -> inspectSingleGzip(entry)
        ArchiveFormat.SEVEN_Z -> inspectSevenZFile(entry, localArchiveFile, password)
        ArchiveFormat.RAR,
        ArchiveFormat.UNSUPPORTED -> error("Unreachable")
      }
    }
  }

  suspend fun createZipArchive(
    sources: List<BrowseEntry>,
    destination: BrowseLocation,
    rawArchiveName: String,
    compressionLevel: ArchiveCompressionLevel,
    password: CharArray? = null,
    onProgress: (ArchiveOperationProgress) -> Unit,
  ): String = withContext(dispatchers.io) {
    if (sources.isEmpty()) throw ArchiveException.CorruptedOrUnsupported("Select at least one file or folder.")

    val sanitizedBase = when (val validation = FileNameValidator.validate(rawArchiveName)) {
      is FileNameValidator.ValidationResult.Valid -> validation.sanitized
      is FileNameValidator.ValidationResult.Invalid -> throw ArchiveException.CorruptedOrUnsupported(validation.reason)
    }
    val desiredName = if (sanitizedBase.endsWith(".zip", ignoreCase = true)) sanitizedBase else "$sanitizedBase.zip"
    val finalName = resolveUniqueArchiveName(destination, desiredName)

    val collectedInputs = collectCreationSources(sources)
    val totalInputBytes = collectedInputs.sumOf { if (it.isDirectory) 0L else it.sizeBytes.coerceAtLeast(0L) }
    ensureAvailableSpace(destination, totalInputBytes + 1024L * 1024L)

    val tempZip = File(workDir, "create_${System.nanoTime()}.tmp.zip")
    var bytesProcessed = 0L
    try {
      val useEncryption = password != null && password.isNotEmpty()
      val zipOut = if (useEncryption) {
        ZipOutputStream(tempZip.outputStream().buffered(), password)
      } else {
        ZipOutputStream(tempZip.outputStream().buffered())
      }

      zipOut.use { out ->
        collectedInputs.forEachIndexed { index, sourceItem ->
          currentCoroutineContext().ensureActive()
          onProgress(
            ArchiveOperationProgress(
              operationLabel = "Creating $finalName…",
              currentEntryName = sourceItem.archivePath,
              completedEntries = index,
              totalEntries = collectedInputs.size,
              bytesProcessed = bytesProcessed,
              totalBytes = totalInputBytes,
            ),
          )

          val params = ZipParameters().apply {
            isEncryptFiles = useEncryption && !sourceItem.isDirectory
            if (isEncryptFiles) {
              encryptionMethod = EncryptionMethod.AES
              aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            }
            compressionMethod = if (sourceItem.isDirectory || compressionLevel == ArchiveCompressionLevel.STORE) {
              CompressionMethod.STORE
            } else {
              CompressionMethod.DEFLATE
            }
            this.compressionLevel = when (compressionLevel) {
              ArchiveCompressionLevel.STORE -> CompressionLevel.NO_COMPRESSION
              ArchiveCompressionLevel.FAST -> CompressionLevel.FASTEST
              ArchiveCompressionLevel.NORMAL -> CompressionLevel.NORMAL
              ArchiveCompressionLevel.MAXIMUM -> CompressionLevel.ULTRA
            }
            fileNameInZip = if (sourceItem.isDirectory) {
              sourceItem.archivePath.trimEnd('/') + "/"
            } else {
              sourceItem.archivePath
            }
            if (sourceItem.lastModifiedMillis > 0L) {
              lastModifiedFileTime = sourceItem.lastModifiedMillis
            }
          }

          out.putNextEntry(params)
          if (!sourceItem.isDirectory) {
            sourceItem.openStream(context).use { input ->
              val buffer = ByteArray(STREAM_BUFFER_SIZE)
              while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read == -1) break
                out.write(buffer, 0, read)
                bytesProcessed += read
                onProgress(
                  ArchiveOperationProgress(
                    operationLabel = "Creating $finalName…",
                    currentEntryName = sourceItem.archivePath,
                    completedEntries = index,
                    totalEntries = collectedInputs.size,
                    bytesProcessed = bytesProcessed,
                    totalBytes = totalInputBytes,
                  ),
                )
              }
            }
          }
          out.closeEntry()
        }
      }

      commitStagedFileToDestination(tempZip, destination, finalName, "application/zip")
      finalName
    } finally {
      tempZip.delete()
    }
  }

  suspend fun extractEntries(
    archiveEntry: BrowseEntry,
    selectedPaths: Set<String>?,
    destination: BrowseLocation,
    createSubfolder: Boolean,
    conflictPolicy: ArchiveConflictPolicy,
    password: CharArray? = null,
    onProgress: (ArchiveOperationProgress) -> Unit,
  ): Int = withContext(dispatchers.io) {
    val format = ArchiveFormatDetector.detect(archiveEntry.name, archiveEntry.mimeType)
    if (!format.canExtract) {
      throw ArchiveException.CorruptedOrUnsupported("Extraction is not supported for ${archiveEntry.name}.")
    }

    val inspection = inspectArchive(archiveEntry, password)
    val targetEntries = filterEntriesForExtraction(inspection.entries, selectedPaths)
    if (targetEntries.isEmpty()) {
      throw ArchiveException.CorruptedOrUnsupported("No entries matched the extraction selection.")
    }

    val estimatedSize = targetEntries.sumOf { it.uncompressedSize.coerceAtLeast(0L) }
    ensureAvailableSpace(destination, estimatedSize)

    val effectiveDestination = if (createSubfolder) {
      createOrResolveSubfolder(destination, stripArchiveExtension(archiveEntry.name))
    } else {
      destination
    }

    val selectedPathSet = targetEntries.filter { !it.isDirectory }.mapTo(HashSet()) { it.fullPath }
    val selectedDirSet = targetEntries.filter { it.isDirectory }.mapTo(HashSet()) { it.fullPath.trimEnd('/') }

    withLocalReadableArchiveFile(archiveEntry) { localArchiveFile ->
      when (format) {
        ArchiveFormat.ZIP -> extractFromZip(
          archiveFile = localArchiveFile,
          selectedFilePaths = selectedPathSet,
          selectedDirPaths = selectedDirSet,
          destination = effectiveDestination,
          conflictPolicy = conflictPolicy,
          password = password,
          totalBytes = estimatedSize,
          onProgress = onProgress,
        )
        ArchiveFormat.TAR -> extractFromTar(
          streamFactory = { TarArchiveInputStream(BufferedInputStream(localArchiveFile.inputStream())) },
          selectedFilePaths = selectedPathSet,
          selectedDirPaths = selectedDirSet,
          destination = effectiveDestination,
          conflictPolicy = conflictPolicy,
          totalBytes = estimatedSize,
          onProgress = onProgress,
        )
        ArchiveFormat.TAR_GZ -> extractFromTar(
          streamFactory = {
            TarArchiveInputStream(GzipCompressorInputStream(BufferedInputStream(localArchiveFile.inputStream())))
          },
          selectedFilePaths = selectedPathSet,
          selectedDirPaths = selectedDirSet,
          destination = effectiveDestination,
          conflictPolicy = conflictPolicy,
          totalBytes = estimatedSize,
          onProgress = onProgress,
        )
        ArchiveFormat.GZIP -> extractSingleGzip(
          archiveFile = localArchiveFile,
          payloadName = targetEntries.first().name,
          destination = effectiveDestination,
          conflictPolicy = conflictPolicy,
          totalBytes = estimatedSize,
          onProgress = onProgress,
        )
        ArchiveFormat.SEVEN_Z -> extractFromSevenZ(
          archiveFile = localArchiveFile,
          selectedFilePaths = selectedPathSet,
          selectedDirPaths = selectedDirSet,
          destination = effectiveDestination,
          conflictPolicy = conflictPolicy,
          password = password,
          totalBytes = estimatedSize,
          onProgress = onProgress,
        )
        ArchiveFormat.RAR,
        ArchiveFormat.UNSUPPORTED -> error("Unreachable")
      }
    }
  }

  suspend fun extractEntryForPreview(
    archiveEntry: BrowseEntry,
    entryItem: ArchiveEntryItem,
    password: CharArray? = null,
  ): BrowseEntry = withContext(dispatchers.io) {
    if (entryItem.isDirectory) {
      throw ArchiveException.CorruptedOrUnsupported("Cannot preview a folder.")
    }
    if (entryItem.uncompressedSize > MAX_PREVIEW_BYTES) {
      throw ArchiveException.SecurityViolation(
        "File is larger than ${MAX_PREVIEW_BYTES / (1024 * 1024)} MB. Extract it to storage instead of previewing from cache.",
      )
    }

    val segments = ArchiveSecurityValidator.validateAndNormalizeSegments(
      rawPath = entryItem.fullPath,
      isSymlink = entryItem.isSymlink,
      config = securityConfig,
    )
    val safeName = segments.last()

    // Evict older preview cache files so cache stays bounded.
    previewDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(12)?.forEach { it.delete() }

    val sessionPreviewDir = File(previewDir, "p_${System.nanoTime()}").apply { mkdirs() }
    val previewFile = ArchiveSecurityValidator.resolveSafeLocalTarget(sessionPreviewDir, listOf(safeName))

    val format = ArchiveFormatDetector.detect(archiveEntry.name, archiveEntry.mimeType)
    withLocalReadableArchiveFile(archiveEntry) { localArchiveFile ->
      var copiedBytes = 0L
      try {
        when (format) {
          ArchiveFormat.ZIP -> {
            val zipFile = ZipFile(localArchiveFile)
            if (password != null && password.isNotEmpty()) {
              zipFile.setPassword(password)
            }
            val header = zipFile.fileHeaders.firstOrNull { normalizeArchivePath(it.fileName) == entryItem.fullPath }
              ?: throw ArchiveException.CorruptedOrUnsupported("Entry not found in ZIP archive.")
            if (header.isEncrypted && (password == null || password.isEmpty())) {
              throw ArchiveException.PasswordRequired()
            }
            try {
              zipFile.getInputStream(header).use { input ->
                copiedBytes = copyBoundedStream(
                  input = input,
                  output = previewFile.outputStream(),
                  entryName = safeName,
                  compressedHint = header.compressedSize,
                  runningTotalBefore = 0L,
                  maxTotalOverride = MAX_PREVIEW_BYTES,
                )
              }
            } catch (ze: ZipException) {
              if (ze.type == ZipException.Type.WRONG_PASSWORD) throw ArchiveException.WrongPassword()
              throw ArchiveException.CorruptedOrUnsupported(ze.message ?: "Unable to preview ZIP entry.", ze)
            }
          }
          ArchiveFormat.TAR, ArchiveFormat.TAR_GZ -> {
            val stream = if (format == ArchiveFormat.TAR_GZ) {
              TarArchiveInputStream(GzipCompressorInputStream(BufferedInputStream(localArchiveFile.inputStream())))
            } else {
              TarArchiveInputStream(BufferedInputStream(localArchiveFile.inputStream()))
            }
            stream.use { tarIn ->
              var found = false
              var tarEntry = tarIn.nextEntry
              while (tarEntry != null) {
                currentCoroutineContext().ensureActive()
                if (!tarEntry.isDirectory && normalizeArchivePath(tarEntry.name) == entryItem.fullPath) {
                  copiedBytes = copyBoundedStream(
                    input = tarIn,
                    output = previewFile.outputStream(),
                    entryName = safeName,
                    compressedHint = tarEntry.size,
                    runningTotalBefore = 0L,
                    maxTotalOverride = MAX_PREVIEW_BYTES,
                  )
                  found = true
                  break
                }
                tarEntry = tarIn.nextEntry
              }
              if (!found) throw ArchiveException.CorruptedOrUnsupported("Entry not found in TAR archive.")
            }
          }
          ArchiveFormat.GZIP -> {
            GzipCompressorInputStream(BufferedInputStream(localArchiveFile.inputStream())).use { gzIn ->
              copiedBytes = copyBoundedStream(
                input = gzIn,
                output = previewFile.outputStream(),
                entryName = safeName,
                compressedHint = localArchiveFile.length(),
                runningTotalBefore = 0L,
                maxTotalOverride = MAX_PREVIEW_BYTES,
              )
            }
          }
          ArchiveFormat.SEVEN_Z -> {
            openSevenZ(localArchiveFile, password).use { sevenZ ->
              var found = false
              var szEntry = sevenZ.nextEntry
              while (szEntry != null) {
                currentCoroutineContext().ensureActive()
                if (!szEntry.isDirectory && normalizeArchivePath(szEntry.name) == entryItem.fullPath) {
                  sevenZ.getInputStream(szEntry).use { input ->
                    copiedBytes = copyBoundedStream(
                      input = input,
                      output = previewFile.outputStream(),
                      entryName = safeName,
                      compressedHint = szEntry.size,
                      runningTotalBefore = 0L,
                      maxTotalOverride = MAX_PREVIEW_BYTES,
                    )
                  }
                  found = true
                  break
                }
                szEntry = sevenZ.nextEntry
              }
              if (!found) throw ArchiveException.CorruptedOrUnsupported("Entry not found in 7z archive.")
            }
          }
          ArchiveFormat.RAR,
          ArchiveFormat.UNSUPPORTED -> throw ArchiveException.CorruptedOrUnsupported("Preview unsupported for this format.")
        }
      } catch (t: Throwable) {
        previewFile.delete()
        sessionPreviewDir.delete()
        throw t
      }

      localManager.fileToBrowseEntry(previewFile).copy(
        sizeBytes = copiedBytes,
        locationLabel = "${archiveEntry.name}/${entryItem.parentPath}".trimEnd('/'),
        canWrite = false,
      )
    }
  }

  private fun inspectZipFile(
    sourceEntry: BrowseEntry,
    file: File,
    password: CharArray?,
  ): ArchiveInspectionResult {
    return try {
      val zipFile = ZipFile(file)
      if (!zipFile.isValidZipFile) {
        throw ArchiveException.CorruptedOrUnsupported("Invalid or corrupted ZIP archive.")
      }
      if (password != null && password.isNotEmpty()) {
        zipFile.setPassword(password)
      }
      val headers = zipFile.fileHeaders
      ArchiveSecurityValidator.checkEntryCount(headers.size, securityConfig)

      val items = mutableListOf<ArchiveEntryItem>()
      var anyEncrypted = zipFile.isEncrypted
      var totalUncompressed = 0L
      var totalCompressed = 0L

      for (header in headers) {
        val rawName = header.fileName
        val isSymlink = isZipSymlink(header)
        val segments = ArchiveSecurityValidator.validateAndNormalizeSegments(rawName, isSymlink, securityConfig)
        val cleanPath = segments.joinToString("/")
        val name = segments.last()
        val parent = if (segments.size > 1) segments.dropLast(1).joinToString("/") else ""
        if (header.isEncrypted) anyEncrypted = true
        if (!header.isDirectory) {
          totalUncompressed += header.uncompressedSize.coerceAtLeast(0L)
          totalCompressed += header.compressedSize.coerceAtLeast(0L)
        }
        items.add(
          ArchiveEntryItem(
            fullPath = cleanPath,
            name = name,
            parentPath = parent,
            isDirectory = header.isDirectory,
            uncompressedSize = if (header.isDirectory) 0L else header.uncompressedSize.coerceAtLeast(0L),
            compressedSize = if (header.isDirectory) 0L else header.compressedSize.coerceAtLeast(0L),
            lastModifiedMillis = header.lastModifiedTimeEpoch.coerceAtLeast(0L),
            isEncrypted = header.isEncrypted,
            isSymlink = isSymlink,
          ),
        )
      }

      val normalized = synthesizeMissingParentDirectories(items)
      ArchiveInspectionResult(
        sourceEntry = sourceEntry,
        metadata = ArchiveMetadata(
          archiveName = sourceEntry.name,
          format = ArchiveFormat.ZIP,
          totalEntries = normalized.size,
          fileCount = normalized.count { !it.isDirectory },
          folderCount = normalized.count { it.isDirectory },
          totalCompressedSize = totalCompressed.takeIf { it > 0L } ?: sourceEntry.sizeBytes,
          totalUncompressedSize = totalUncompressed,
          isEncrypted = anyEncrypted,
          lastModifiedMillis = sourceEntry.lastModifiedMillis,
          locationLabel = sourceEntry.locationLabel,
          capabilitySummary = if (anyEncrypted) {
            "Browse • Extract (Password Required) • Preview"
          } else {
            "Browse • Extract • Compress • Preview"
          },
        ),
        entries = normalized,
      )
    } catch (ae: ArchiveException) {
      throw ae
    } catch (ze: ZipException) {
      if (ze.type == ZipException.Type.WRONG_PASSWORD) throw ArchiveException.WrongPassword()
      throw ArchiveException.CorruptedOrUnsupported("Could not open ZIP archive: ${ze.message}", ze)
    } catch (t: Throwable) {
      throw ArchiveException.CorruptedOrUnsupported("Could not open ZIP archive: ${t.message}", t)
    }
  }

  private fun inspectTarStream(
    sourceEntry: BrowseEntry,
    format: ArchiveFormat,
    openTar: () -> InputStream,
  ): ArchiveInspectionResult {
    return try {
      val stream = openTar()
      val tarIn = if (stream is TarArchiveInputStream) stream else TarArchiveInputStream(stream)
      val items = mutableListOf<ArchiveEntryItem>()
      var totalUncompressed = 0L

      tarIn.use { input ->
        var entry: TarArchiveEntry? = input.nextEntry
        while (entry != null) {
          ArchiveSecurityValidator.checkEntryCount(items.size + 1, securityConfig)
          val segments = ArchiveSecurityValidator.validateAndNormalizeSegments(
            rawPath = entry.name,
            isSymlink = entry.isSymbolicLink,
            config = securityConfig,
          )
          val cleanPath = segments.joinToString("/")
          val name = segments.last()
          val parent = if (segments.size > 1) segments.dropLast(1).joinToString("/") else ""
          if (!entry.isDirectory) totalUncompressed += entry.size.coerceAtLeast(0L)
          items.add(
            ArchiveEntryItem(
              fullPath = cleanPath,
              name = name,
              parentPath = parent,
              isDirectory = entry.isDirectory,
              uncompressedSize = if (entry.isDirectory) 0L else entry.size.coerceAtLeast(0L),
              compressedSize = if (format == ArchiveFormat.TAR) entry.size.coerceAtLeast(0L) else 0L,
              lastModifiedMillis = entry.modTime?.time ?: 0L,
              isEncrypted = false,
              isSymlink = entry.isSymbolicLink,
            ),
          )
          entry = input.nextEntry
        }
      }

      val normalized = synthesizeMissingParentDirectories(items)
      ArchiveInspectionResult(
        sourceEntry = sourceEntry,
        metadata = ArchiveMetadata(
          archiveName = sourceEntry.name,
          format = format,
          totalEntries = normalized.size,
          fileCount = normalized.count { !it.isDirectory },
          folderCount = normalized.count { it.isDirectory },
          totalCompressedSize = sourceEntry.sizeBytes,
          totalUncompressedSize = totalUncompressed,
          isEncrypted = false,
          lastModifiedMillis = sourceEntry.lastModifiedMillis,
          locationLabel = sourceEntry.locationLabel,
          capabilitySummary = "Browse • Extract • Preview",
        ),
        entries = normalized,
      )
    } catch (ae: ArchiveException) {
      throw ae
    } catch (t: Throwable) {
      throw ArchiveException.CorruptedOrUnsupported("Could not read ${format.label}: ${t.message}", t)
    }
  }

  private fun inspectSingleGzip(sourceEntry: BrowseEntry): ArchiveInspectionResult {
    val payloadName = sourceEntry.name.removeSuffix(".gz").ifBlank { "${sourceEntry.name}.out" }
    val entryItem = ArchiveEntryItem(
      fullPath = payloadName,
      name = payloadName,
      parentPath = "",
      isDirectory = false,
      uncompressedSize = 0L,
      compressedSize = sourceEntry.sizeBytes,
      lastModifiedMillis = sourceEntry.lastModifiedMillis,
    )
    return ArchiveInspectionResult(
      sourceEntry = sourceEntry,
      metadata = ArchiveMetadata(
        archiveName = sourceEntry.name,
        format = ArchiveFormat.GZIP,
        totalEntries = 1,
        fileCount = 1,
        folderCount = 0,
        totalCompressedSize = sourceEntry.sizeBytes,
        totalUncompressedSize = 0L,
        isEncrypted = false,
        lastModifiedMillis = sourceEntry.lastModifiedMillis,
        locationLabel = sourceEntry.locationLabel,
        capabilitySummary = "Browse • Extract • Preview (Uncompressed size unavailable until extracted)",
      ),
      entries = listOf(entryItem),
    )
  }

  private fun inspectSevenZFile(
    sourceEntry: BrowseEntry,
    file: File,
    password: CharArray?,
  ): ArchiveInspectionResult {
    return try {
      val items = mutableListOf<ArchiveEntryItem>()
      var totalUncompressed = 0L
      var anyEncrypted = false

      openSevenZ(file, password).use { sevenZ ->
        for (entry in sevenZ.entries) {
          if (entry.isAntiItem) continue
          ArchiveSecurityValidator.checkEntryCount(items.size + 1, securityConfig)
          val segments = ArchiveSecurityValidator.validateAndNormalizeSegments(
            rawPath = entry.name,
            isSymlink = false,
            config = securityConfig,
          )
          val cleanPath = segments.joinToString("/")
          val name = segments.last()
          val parent = if (segments.size > 1) segments.dropLast(1).joinToString("/") else ""
          if (!entry.isDirectory) totalUncompressed += entry.size.coerceAtLeast(0L)
          items.add(
            ArchiveEntryItem(
              fullPath = cleanPath,
              name = name,
              parentPath = parent,
              isDirectory = entry.isDirectory,
              uncompressedSize = if (entry.isDirectory) 0L else entry.size.coerceAtLeast(0L),
              compressedSize = 0L,
              lastModifiedMillis = runCatching { entry.lastModifiedDate?.time ?: 0L }.getOrDefault(0L),
              isEncrypted = password != null && password.isNotEmpty(),
            ),
          )
        }
      }

      val normalized = synthesizeMissingParentDirectories(items)
      ArchiveInspectionResult(
        sourceEntry = sourceEntry,
        metadata = ArchiveMetadata(
          archiveName = sourceEntry.name,
          format = ArchiveFormat.SEVEN_Z,
          totalEntries = normalized.size,
          fileCount = normalized.count { !it.isDirectory },
          folderCount = normalized.count { it.isDirectory },
          totalCompressedSize = sourceEntry.sizeBytes,
          totalUncompressedSize = totalUncompressed,
          isEncrypted = anyEncrypted || (password != null && password.isNotEmpty()),
          lastModifiedMillis = sourceEntry.lastModifiedMillis,
          locationLabel = sourceEntry.locationLabel,
          capabilitySummary = "Browse • Extract • Preview",
        ),
        entries = normalized,
      )
    } catch (pre: PasswordRequiredException) {
      if (password != null && password.isNotEmpty()) {
        throw ArchiveException.WrongPassword()
      }
      throw ArchiveException.PasswordRequired()
    } catch (ae: ArchiveException) {
      throw ae
    } catch (t: Throwable) {
      if (t.message?.contains("password", ignoreCase = true) == true) {
        if (password != null && password.isNotEmpty()) throw ArchiveException.WrongPassword()
        throw ArchiveException.PasswordRequired()
      }
      throw ArchiveException.CorruptedOrUnsupported("Could not open 7z archive: ${t.message}", t)
    }
  }

  private suspend fun extractFromZip(
    archiveFile: File,
    selectedFilePaths: Set<String>,
    selectedDirPaths: Set<String>,
    destination: BrowseLocation,
    conflictPolicy: ArchiveConflictPolicy,
    password: CharArray?,
    totalBytes: Long,
    onProgress: (ArchiveOperationProgress) -> Unit,
  ): Int {
    val zipFile = ZipFile(archiveFile)
    if (password != null && password.isNotEmpty()) {
      zipFile.setPassword(password)
    }
    val headers = zipFile.fileHeaders.filter { header ->
      val clean = normalizeArchivePath(header.fileName)
      if (header.isDirectory) clean in selectedDirPaths else clean in selectedFilePaths
    }

    val dirCache = HashMap<String, DocumentFile?>()
    var extractedCount = 0
    var runningTotalBytes = 0L

    try {
      headers.forEachIndexed { index, header ->
        currentCoroutineContext().ensureActive()
        val segments = ArchiveSecurityValidator.validateAndNormalizeSegments(
          rawPath = header.fileName,
          isSymlink = isZipSymlink(header),
          config = securityConfig,
        )
        if (header.isDirectory) {
          ensureTargetDirectory(destination, segments, dirCache)
          extractedCount++
        } else {
          if (header.isEncrypted && (password == null || password.isEmpty())) {
            throw ArchiveException.PasswordRequired()
          }
          onProgress(
            ArchiveOperationProgress(
              operationLabel = "Extracting ZIP…",
              currentEntryName = segments.last(),
              completedEntries = index,
              totalEntries = headers.size,
              bytesProcessed = runningTotalBytes,
              totalBytes = totalBytes,
            ),
          )
          val outputTarget = prepareTargetFileOutput(destination, segments, conflictPolicy, dirCache)
          if (outputTarget != null) {
            zipFile.getInputStream(header).use { input ->
              val written = copyBoundedStream(
                input = input,
                output = outputTarget.openOutput(),
                entryName = segments.last(),
                compressedHint = header.compressedSize,
                runningTotalBefore = runningTotalBytes,
              )
              runningTotalBytes += written
            }
            extractedCount++
          }
        }
      }
      return extractedCount
    } catch (ze: ZipException) {
      if (ze.type == ZipException.Type.WRONG_PASSWORD) throw ArchiveException.WrongPassword()
      throw ArchiveException.CorruptedOrUnsupported(ze.message ?: "ZIP extraction failed.", ze)
    }
  }

  private suspend fun extractFromTar(
    streamFactory: () -> TarArchiveInputStream,
    selectedFilePaths: Set<String>,
    selectedDirPaths: Set<String>,
    destination: BrowseLocation,
    conflictPolicy: ArchiveConflictPolicy,
    totalBytes: Long,
    onProgress: (ArchiveOperationProgress) -> Unit,
  ): Int {
    val totalTargets = selectedFilePaths.size + selectedDirPaths.size
    val dirCache = HashMap<String, DocumentFile?>()
    var extractedCount = 0
    var runningTotalBytes = 0L

    streamFactory().use { tarIn ->
      var entry = tarIn.nextEntry
      while (entry != null) {
        currentCoroutineContext().ensureActive()
        val segments = ArchiveSecurityValidator.validateAndNormalizeSegments(
          rawPath = entry.name,
          isSymlink = entry.isSymbolicLink,
          config = securityConfig,
        )
        val clean = segments.joinToString("/")
        val matches = if (entry.isDirectory) clean in selectedDirPaths else clean in selectedFilePaths
        if (matches) {
          if (entry.isDirectory) {
            ensureTargetDirectory(destination, segments, dirCache)
            extractedCount++
          } else {
            onProgress(
              ArchiveOperationProgress(
                operationLabel = "Extracting archive…",
                currentEntryName = segments.last(),
                completedEntries = extractedCount,
                totalEntries = totalTargets.coerceAtLeast(1),
                bytesProcessed = runningTotalBytes,
                totalBytes = totalBytes,
              ),
            )
            val outputTarget = prepareTargetFileOutput(destination, segments, conflictPolicy, dirCache)
            if (outputTarget != null) {
              val written = copyBoundedStream(
                input = tarIn,
                output = outputTarget.openOutput(),
                entryName = segments.last(),
                compressedHint = entry.size,
                runningTotalBefore = runningTotalBytes,
              )
              runningTotalBytes += written
              extractedCount++
            }
          }
        }
        entry = tarIn.nextEntry
      }
    }
    return extractedCount
  }

  private suspend fun extractSingleGzip(
    archiveFile: File,
    payloadName: String,
    destination: BrowseLocation,
    conflictPolicy: ArchiveConflictPolicy,
    totalBytes: Long,
    onProgress: (ArchiveOperationProgress) -> Unit,
  ): Int {
    val segments = ArchiveSecurityValidator.validateAndNormalizeSegments(payloadName, false, securityConfig)
    val dirCache = HashMap<String, DocumentFile?>()
    onProgress(
      ArchiveOperationProgress(
        operationLabel = "Extracting GZIP…",
        currentEntryName = segments.last(),
        completedEntries = 0,
        totalEntries = 1,
        bytesProcessed = 0L,
        totalBytes = totalBytes,
      ),
    )
    val target = prepareTargetFileOutput(destination, segments, conflictPolicy, dirCache) ?: return 0
    GzipCompressorInputStream(BufferedInputStream(archiveFile.inputStream())).use { gzIn ->
      copyBoundedStream(
        input = gzIn,
        output = target.openOutput(),
        entryName = segments.last(),
        compressedHint = archiveFile.length(),
        runningTotalBefore = 0L,
      )
    }
    return 1
  }

  private suspend fun extractFromSevenZ(
    archiveFile: File,
    selectedFilePaths: Set<String>,
    selectedDirPaths: Set<String>,
    destination: BrowseLocation,
    conflictPolicy: ArchiveConflictPolicy,
    password: CharArray?,
    totalBytes: Long,
    onProgress: (ArchiveOperationProgress) -> Unit,
  ): Int {
    val totalTargets = selectedFilePaths.size + selectedDirPaths.size
    val dirCache = HashMap<String, DocumentFile?>()
    var extractedCount = 0
    var runningTotalBytes = 0L

    try {
      openSevenZ(archiveFile, password).use { sevenZ ->
        var entry = sevenZ.nextEntry
        while (entry != null) {
          currentCoroutineContext().ensureActive()
          if (!entry.isAntiItem) {
            val segments = ArchiveSecurityValidator.validateAndNormalizeSegments(
              rawPath = entry.name,
              isSymlink = false,
              config = securityConfig,
            )
            val clean = segments.joinToString("/")
            val matches = if (entry.isDirectory) clean in selectedDirPaths else clean in selectedFilePaths
            if (matches) {
              if (entry.isDirectory) {
                ensureTargetDirectory(destination, segments, dirCache)
                extractedCount++
              } else {
                onProgress(
                  ArchiveOperationProgress(
                    operationLabel = "Extracting 7-Zip…",
                    currentEntryName = segments.last(),
                    completedEntries = extractedCount,
                    totalEntries = totalTargets.coerceAtLeast(1),
                    bytesProcessed = runningTotalBytes,
                    totalBytes = totalBytes,
                  ),
                )
                val outputTarget = prepareTargetFileOutput(destination, segments, conflictPolicy, dirCache)
                if (outputTarget != null) {
                  sevenZ.getInputStream(entry).use { input ->
                    val written = copyBoundedStream(
                      input = input,
                      output = outputTarget.openOutput(),
                      entryName = segments.last(),
                      compressedHint = entry.size,
                      runningTotalBefore = runningTotalBytes,
                    )
                    runningTotalBytes += written
                  }
                  extractedCount++
                }
              }
            }
          }
          entry = sevenZ.nextEntry
        }
      }
      return extractedCount
    } catch (_: PasswordRequiredException) {
      if (password != null && password.isNotEmpty()) throw ArchiveException.WrongPassword()
      throw ArchiveException.PasswordRequired()
    } catch (ae: ArchiveException) {
      throw ae
    } catch (t: Throwable) {
      if (t.message?.contains("password", ignoreCase = true) == true) {
        if (password != null && password.isNotEmpty()) throw ArchiveException.WrongPassword()
        throw ArchiveException.PasswordRequired()
      }
      throw ArchiveException.CorruptedOrUnsupported("7z extraction failed: ${t.message}", t)
    }
  }

  private suspend fun copyBoundedStream(
    input: InputStream,
    output: OutputStream,
    entryName: String,
    compressedHint: Long,
    runningTotalBefore: Long,
    maxTotalOverride: Long? = null,
  ): Long {
    var entryBytes = 0L
    val effectiveMaxTotal = maxTotalOverride ?: securityConfig.maxTotalExtractedBytes
    output.use { out ->
      val buffer = ByteArray(STREAM_BUFFER_SIZE)
      while (true) {
        currentCoroutineContext().ensureActive()
        val read = input.read(buffer)
        if (read == -1) break
        entryBytes += read
        val totalNow = runningTotalBefore + entryBytes
        ArchiveSecurityValidator.checkDecompressionLimits(
          entryName = entryName,
          entryBytesWritten = entryBytes,
          totalBytesWritten = totalNow,
          compressedSizeHint = compressedHint,
          config = securityConfig.copy(maxTotalExtractedBytes = effectiveMaxTotal),
        )
        out.write(buffer, 0, read)
      }
      out.flush()
    }
    return entryBytes
  }

  private fun openSevenZ(file: File, password: CharArray?): SevenZFile {
    val builder = SevenZFile.builder().setFile(file)
    if (password != null && password.isNotEmpty()) {
      builder.setPassword(password)
    }
    return builder.get()
  }

  private suspend fun <T> withLocalReadableArchiveFile(
    entry: BrowseEntry,
    block: suspend (File) -> T,
  ): T {
    if (!entry.isSafDocument && !entry.localPath.isNullOrBlank()) {
      val file = File(entry.localPath)
      if (!file.exists() || !file.canRead()) {
        throw ArchiveException.CorruptedOrUnsupported("Archive file cannot be read.")
      }
      return block(file)
    }
    val tempFile = File(workDir, "read_${System.nanoTime()}_${entry.name.take(32).replace(Regex("[^A-Za-z0-9._-]"), "_")}")
    return try {
      val input = context.contentResolver.openInputStream(entry.uri)
        ?: throw ArchiveException.CorruptedOrUnsupported("Permission denied or archive stream unavailable.")
      input.use { src ->
        tempFile.outputStream().use { dst ->
          val buffer = ByteArray(STREAM_BUFFER_SIZE)
          while (true) {
            currentCoroutineContext().ensureActive()
            val read = src.read(buffer)
            if (read == -1) break
            dst.write(buffer, 0, read)
          }
          dst.flush()
        }
      }
      block(tempFile)
    } finally {
      tempFile.delete()
    }
  }

  private fun isZipSymlink(header: FileHeader): Boolean {
    val attrs = header.externalFileAttributes ?: return false
    if (attrs.size < 4) return false
    val unixMode = ((attrs[3].toInt() and 0xFF) shl 8) or (attrs[2].toInt() and 0xFF)
    return (unixMode and 0xF000) == 0xA000
  }

  private fun normalizeArchivePath(raw: String): String =
    raw.replace('\\', '/').trim('/').replace(Regex("/+"), "/")

  private fun synthesizeMissingParentDirectories(entries: List<ArchiveEntryItem>): List<ArchiveEntryItem> {
    val byPath = LinkedHashMap<String, ArchiveEntryItem>()
    for (entry in entries) {
      byPath[entry.fullPath] = entry
      val parts = entry.fullPath.split('/')
      for (i in 1 until parts.size) {
        val dirPath = parts.take(i).joinToString("/")
        if (dirPath !in byPath) {
          val dirName = parts[i - 1]
          val dirParent = if (i > 1) parts.take(i - 1).joinToString("/") else ""
          byPath[dirPath] = ArchiveEntryItem(
            fullPath = dirPath,
            name = dirName,
            parentPath = dirParent,
            isDirectory = true,
            uncompressedSize = 0L,
            compressedSize = 0L,
            lastModifiedMillis = 0L,
          )
        }
      }
    }
    val childCounts = byPath.values.groupingBy { it.parentPath }.eachCount()
    return byPath.values.map { item ->
      if (item.isDirectory) item.copy(childCount = childCounts[item.fullPath] ?: 0) else item
    }
  }

  private fun filterEntriesForExtraction(
    allEntries: List<ArchiveEntryItem>,
    selectedPaths: Set<String>?,
  ): List<ArchiveEntryItem> {
    if (selectedPaths == null) return allEntries
    val selectedDirs = allEntries
      .filter { it.isDirectory && it.fullPath in selectedPaths }
      .map { it.fullPath }
    return allEntries.filter { item ->
      item.fullPath in selectedPaths || selectedDirs.any { dir -> item.fullPath.startsWith("$dir/") }
    }
  }

  private suspend fun collectCreationSources(roots: List<BrowseEntry>): List<CreationSourceItem> {
    val out = mutableListOf<CreationSourceItem>()
    for (root in roots) {
      currentCoroutineContext().ensureActive()
      collectCreationRecursive(root, root.name, out)
    }
    return out
  }

  private suspend fun collectCreationRecursive(
    entry: BrowseEntry,
    archiveRelativePath: String,
    out: MutableList<CreationSourceItem>,
  ) {
    currentCoroutineContext().ensureActive()
    if (!entry.isDirectory) {
      out.add(
        CreationSourceItem(
          archivePath = archiveRelativePath,
          isDirectory = false,
          sizeBytes = entry.sizeBytes,
          lastModifiedMillis = entry.lastModifiedMillis,
          sourceEntry = entry,
        ),
      )
      return
    }
    val children = if (entry.isSafDocument) {
      val tree = entry.treeUri ?: entry.uri
      safManager.listChildren(tree, entry.uri, showHidden = true).getOrDefault(emptyList())
    } else {
      val path = entry.localPath ?: emptyList<BrowseEntry>().let { return }
      localManager.listDirectory(path, showHidden = true).getOrDefault(emptyList())
    }
    if (children.isEmpty()) {
      out.add(
        CreationSourceItem(
          archivePath = archiveRelativePath,
          isDirectory = true,
          sizeBytes = 0L,
          lastModifiedMillis = entry.lastModifiedMillis,
          sourceEntry = entry,
        ),
      )
    } else {
      for (child in children) {
        collectCreationRecursive(child, "$archiveRelativePath/${child.name}", out)
      }
    }
  }

  private fun resolveUniqueArchiveName(destination: BrowseLocation, desiredName: String): String {
    val existing = when (destination) {
      BrowseLocation.Root -> emptySet()
      is BrowseLocation.LocalFolder -> File(destination.path).listFiles()?.map { it.name }?.toSet() ?: emptySet()
      is BrowseLocation.SafFolder -> {
        safManager.resolveFolder(destination.treeUri, destination.folderUri)
          ?.listFiles()?.mapNotNull { it.name }?.toSet() ?: emptySet()
      }
    }
    return FileNameValidator.resolveUniqueName(desiredName, existing, isDirectory = false)
  }

  private fun commitStagedFileToDestination(
    stagedFile: File,
    destination: BrowseLocation,
    finalName: String,
    mimeType: String,
  ) {
    when (destination) {
      BrowseLocation.Root -> throw ArchiveException.CorruptedOrUnsupported("Select a destination folder.")
      is BrowseLocation.LocalFolder -> {
        val target = File(destination.path, finalName)
        if (!stagedFile.renameTo(target)) {
          stagedFile.inputStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output, STREAM_BUFFER_SIZE) }
          }
        }
      }
      is BrowseLocation.SafFolder -> {
        val parentDoc = safManager.resolveFolder(destination.treeUri, destination.folderUri)
          ?: throw ArchiveException.CorruptedOrUnsupported("Destination SAF folder is no longer accessible.")
        val destDoc = parentDoc.createFile(mimeType, finalName)
          ?: throw ArchiveException.CorruptedOrUnsupported("Provider refused to create $finalName.")
        val out = context.contentResolver.openOutputStream(destDoc.uri)
          ?: throw ArchiveException.CorruptedOrUnsupported("Unable to write to $finalName.")
        stagedFile.inputStream().use { input ->
          out.use { output -> input.copyTo(output, STREAM_BUFFER_SIZE) }
        }
      }
    }
  }

  private fun createOrResolveSubfolder(destination: BrowseLocation, folderBaseName: String): BrowseLocation {
    val safeFolderName = when (val v = FileNameValidator.validate(folderBaseName)) {
      is FileNameValidator.ValidationResult.Valid -> v.sanitized
      is FileNameValidator.ValidationResult.Invalid -> "Extracted"
    }
    return when (destination) {
      BrowseLocation.Root -> throw ArchiveException.CorruptedOrUnsupported("Select a valid destination folder.")
      is BrowseLocation.LocalFolder -> {
        val sub = File(destination.path, safeFolderName).apply { mkdirs() }
        destination.copy(path = sub.absolutePath, title = safeFolderName)
      }
      is BrowseLocation.SafFolder -> {
        val parentDoc = safManager.resolveFolder(destination.treeUri, destination.folderUri)
          ?: throw ArchiveException.CorruptedOrUnsupported("Destination SAF folder unavailable.")
        val existing = parentDoc.listFiles().firstOrNull { it.isDirectory && it.name.equals(safeFolderName, true) }
        val subDoc = existing ?: parentDoc.createDirectory(safeFolderName)
          ?: throw ArchiveException.CorruptedOrUnsupported("Could not create folder $safeFolderName.")
        destination.copy(folderUri = subDoc.uri, title = safeFolderName)
      }
    }
  }

  private fun ensureTargetDirectory(
    destination: BrowseLocation,
    segments: List<String>,
    dirCache: MutableMap<String, DocumentFile?>,
  ) {
    when (destination) {
      BrowseLocation.Root -> throw ArchiveException.CorruptedOrUnsupported("Invalid destination.")
      is BrowseLocation.LocalFolder -> {
        val targetDir = ArchiveSecurityValidator.resolveSafeLocalTarget(File(destination.path), segments)
        targetDir.mkdirs()
      }
      is BrowseLocation.SafFolder -> {
        resolveOrCreateSafDir(destination, segments, dirCache)
      }
    }
  }

  private fun prepareTargetFileOutput(
    destination: BrowseLocation,
    segments: List<String>,
    conflictPolicy: ArchiveConflictPolicy,
    dirCache: MutableMap<String, DocumentFile?>,
  ): TargetOutput? {
    val parentSegments = segments.dropLast(1)
    val fileName = segments.last()

    return when (destination) {
      BrowseLocation.Root -> throw ArchiveException.CorruptedOrUnsupported("Invalid destination.")
      is BrowseLocation.LocalFolder -> {
        val rootDir = File(destination.path)
        val parentDir = if (parentSegments.isEmpty()) {
          rootDir.apply { mkdirs() }
        } else {
          ArchiveSecurityValidator.resolveSafeLocalTarget(rootDir, parentSegments).apply { mkdirs() }
        }
        val candidate = ArchiveSecurityValidator.resolveSafeLocalTarget(rootDir, segments)
        val finalFile = if (candidate.exists()) {
          when (conflictPolicy) {
            ArchiveConflictPolicy.SKIP -> return null
            ArchiveConflictPolicy.REPLACE -> {
              if (candidate.isDirectory) candidate.deleteRecursively() else candidate.delete()
              candidate
            }
            ArchiveConflictPolicy.RENAME -> {
              val existing = parentDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()
              val unique = FileNameValidator.resolveUniqueName(fileName, existing, isDirectory = false)
              ArchiveSecurityValidator.resolveSafeLocalTarget(rootDir, parentSegments + unique)
            }
          }
        } else {
          candidate
        }
        TargetOutput { finalFile.outputStream() }
      }
      is BrowseLocation.SafFolder -> {
        val parentDoc = resolveOrCreateSafDir(destination, parentSegments, dirCache)
        val children = parentDoc.listFiles()
        val existingDoc = children.firstOrNull { !it.isDirectory && it.name.equals(fileName, ignoreCase = true) }
        val finalName = if (existingDoc != null) {
          when (conflictPolicy) {
            ArchiveConflictPolicy.SKIP -> return null
            ArchiveConflictPolicy.REPLACE -> {
              existingDoc.delete()
              fileName
            }
            ArchiveConflictPolicy.RENAME -> {
              val names = children.mapNotNull { it.name }.toSet()
              FileNameValidator.resolveUniqueName(fileName, names, isDirectory = false)
            }
          }
        } else {
          fileName
        }
        val created = parentDoc.createFile("application/octet-stream", finalName)
          ?: throw ArchiveException.CorruptedOrUnsupported("Could not create $finalName in SAF folder.")
        TargetOutput {
          context.contentResolver.openOutputStream(created.uri)
            ?: throw IOException("Unable to open output stream for $finalName.")
        }
      }
    }
  }

  private fun resolveOrCreateSafDir(
    destination: BrowseLocation.SafFolder,
    segments: List<String>,
    dirCache: MutableMap<String, DocumentFile?>,
  ): DocumentFile {
    val rootKey = ""
    var current = dirCache[rootKey] ?: safManager.resolveFolder(destination.treeUri, destination.folderUri)?.also {
      dirCache[rootKey] = it
    } ?: throw ArchiveException.CorruptedOrUnsupported("Destination SAF folder unavailable.")

    var keyPrefix = ""
    for (segment in segments) {
      keyPrefix = if (keyPrefix.isEmpty()) segment else "$keyPrefix/$segment"
      val cached = dirCache[keyPrefix]
      current = if (cached != null) {
        cached
      } else {
        val existing = current.listFiles().firstOrNull { it.isDirectory && it.name.equals(segment, ignoreCase = true) }
        val resolved = existing ?: current.createDirectory(segment)
          ?: throw ArchiveException.CorruptedOrUnsupported("Could not create folder $segment.")
        dirCache[keyPrefix] = resolved
        resolved
      }
    }
    return current
  }

  private fun ensureAvailableSpace(destination: BrowseLocation, requiredBytes: Long) {
    if (requiredBytes <= 0L) return
    val dir = when (destination) {
      BrowseLocation.Root -> Environment.getDataDirectory()
      is BrowseLocation.LocalFolder -> File(destination.path)
      is BrowseLocation.SafFolder -> Environment.getDataDirectory()
    }
    val available = runCatching { StatFs(dir.path).availableBytes }.getOrDefault(Long.MAX_VALUE)
    if (available < requiredBytes) {
      throw ArchiveException.CorruptedOrUnsupported("Insufficient storage space for this operation.")
    }
  }

  private fun stripArchiveExtension(name: String): String {
    val lower = name.lowercase()
    return when {
      lower.endsWith(".tar.gz") -> name.dropLast(7)
      name.contains('.') -> name.substringBeforeLast('.')
      else -> "${name}_extracted"
    }.ifBlank { "Extracted" }
  }

  private fun interface TargetOutput {
    fun openOutput(): OutputStream
  }

  private data class CreationSourceItem(
    val archivePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val sourceEntry: BrowseEntry,
  ) {
    fun openStream(context: Context): InputStream {
      return if (sourceEntry.isSafDocument) {
        context.contentResolver.openInputStream(sourceEntry.uri)
          ?: throw IOException("Unable to read ${sourceEntry.name}.")
      } else {
        val path = sourceEntry.localPath ?: throw IOException("Missing file path for ${sourceEntry.name}.")
        File(path).inputStream()
      }
    }
  }
}
