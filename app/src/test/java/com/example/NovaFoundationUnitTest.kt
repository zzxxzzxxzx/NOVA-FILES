package com.example

import com.example.core.archive.ArchiveException
import com.example.core.archive.ArchiveFormat
import com.example.core.archive.ArchiveFormatDetector
import com.example.core.archive.ArchiveSecurityConfig
import com.example.core.archive.ArchiveSecurityValidator
import com.example.core.categories.CategoryCatalogHelper
import com.example.core.categories.CategorySortOption
import com.example.core.categories.DateRangeFilter
import com.example.core.categories.DocumentExtensionFilter
import com.example.core.categories.SizeThresholdPreset
import com.example.core.error.DefaultErrorHandler
import com.example.core.error.NovaError
import com.example.core.storage.ByteFormatter
import com.example.core.storage.FileNameValidator
import com.example.core.storage.FileViewMode
import com.example.core.storage.MediaCategory
import com.example.core.storage.SortOrder
import androidx.compose.ui.graphics.Color
import com.example.core.theme.AccentColorUtils
import com.example.core.theme.AccentPreset
import com.example.core.theme.ThemeMode
import com.example.core.viewer.ViewerKind
import com.example.core.viewer.ViewerManager
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class NovaFoundationUnitTest {

  @Test
  fun `byte formatter formats common storage sizes`() {
    assertEquals("0 B", ByteFormatter.format(0L))
    assertEquals("512 B", ByteFormatter.format(512L))
    assertEquals("1.5 KB", ByteFormatter.format(1500L))
    assertEquals("64.0 GB", ByteFormatter.format(64_000_000_000L))
  }

  @Test
  fun `theme mode, 16 accent presets, and custom hex utilities maintain contracts`() {
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("unknown"))
    assertEquals(ThemeMode.DARK, ThemeMode.fromKey("dark"))
    assertEquals(16, AccentPreset.builtInPresets.size)
    assertEquals(AccentPreset.OCEAN_BLUE, AccentPreset.fromKey("invalid"))
    assertEquals(AccentPreset.OCEAN_BLUE, AccentPreset.fromKey("oceanic_cyan"))
    assertEquals(AccentPreset.TEAL, AccentPreset.fromKey("arctic_teal"))
    assertEquals(AccentPreset.CUSTOM, AccentPreset.fromKey("custom"))

    assertEquals("#FF5722", AccentColorUtils.normalizeHexOrNull("ff5722"))
    assertEquals("#0066CC", AccentColorUtils.normalizeHexOrNull("#FF0066cc"))
    assertEquals(null, AccentColorUtils.normalizeHexOrNull("#12345"))
    assertEquals(Color(0xFF059669), AccentColorUtils.parseHexColor("#059669"))
  }

  @Test
  fun `view mode, sort order, and categories preserve expected contracts`() {
    assertEquals(FileViewMode.LIST, FileViewMode.fromKey(null))
    assertEquals(FileViewMode.GRID, FileViewMode.fromKey("grid"))
    assertEquals(SortOrder.NAME_ASC, SortOrder.fromKey("invalid"))
    assertEquals(SortOrder.TYPE_DESC, SortOrder.fromKey("type_desc"))
    assertEquals(8, MediaCategory.entries.size)
    assertTrue(MediaCategory.entries.contains(MediaCategory.APK_FILES))
    assertTrue(MediaCategory.entries.contains(MediaCategory.LARGE_FILES))
    assertTrue(MediaCategory.entries.contains(MediaCategory.RECENTLY_ADDED))
  }

  @Test
  fun `file name validator rejects illegal names and resolves conflicts`() {
    assertTrue(FileNameValidator.validate("") is FileNameValidator.ValidationResult.Invalid)
    assertTrue(FileNameValidator.validate("..") is FileNameValidator.ValidationResult.Invalid)
    assertTrue(FileNameValidator.validate("bad/name") is FileNameValidator.ValidationResult.Invalid)
    val valid = FileNameValidator.validate("  report.pdf ")
    assertEquals(FileNameValidator.ValidationResult.Valid("report.pdf"), valid)

    val uniqueFile = FileNameValidator.resolveUniqueName(
      desiredName = "report.pdf",
      existingNames = setOf("report.pdf", "report (1).pdf"),
      isDirectory = false,
    )
    assertEquals("report (2).pdf", uniqueFile)

    val uniqueDir = FileNameValidator.resolveUniqueName(
      desiredName = "Docs",
      existingNames = setOf("docs"),
      isDirectory = true,
    )
    assertEquals("Docs (1)", uniqueDir)
  }

  @Test
  fun `error handler emits reported errors`() = runTest {
    val handler = DefaultErrorHandler()
    val deferred = async(start = CoroutineStart.UNDISPATCHED) {
      handler.errors.first()
    }
    handler.report(NovaError.SafTreeNotGranted())
    val emitted = deferred.await()
    assertEquals("Folder Not Authorized", emitted.title)
  }

  @Test
  fun `viewer manager classifies media, pdf, text, and unsupported types accurately`() {
    assertEquals(ViewerKind.IMAGE, ViewerManager.classify("image/jpeg", "jpg"))
    assertEquals(ViewerKind.IMAGE, ViewerManager.classify(null, "heic"))
    assertEquals(ViewerKind.IMAGE, ViewerManager.classify("image/webp", "webp"))
    assertEquals(ViewerKind.VIDEO, ViewerManager.classify("video/mp4", "mp4"))
    assertEquals(ViewerKind.VIDEO, ViewerManager.classify(null, "mkv"))
    assertEquals(ViewerKind.PDF, ViewerManager.classify("application/pdf", "pdf"))
    assertEquals(ViewerKind.AUDIO, ViewerManager.classify("audio/mpeg", "mp3"))
    assertEquals(ViewerKind.AUDIO, ViewerManager.classify(null, "flac"))
    assertEquals(ViewerKind.TEXT, ViewerManager.classify("application/json", "json"))
    assertEquals(ViewerKind.TEXT, ViewerManager.classify("text/plain", "log"))
    assertEquals(ViewerKind.TEXT, ViewerManager.classify(null, "kt"))
    assertEquals(ViewerKind.UNSUPPORTED, ViewerManager.classify("application/vnd.android.package-archive", "apk"))
    assertEquals(ViewerKind.UNSUPPORTED, ViewerManager.classify("application/zip", "zip"))
    assertEquals(
      ViewerKind.UNSUPPORTED,
      ViewerManager.classify("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    )
  }

  @Test
  fun `category catalog helper formats durations and validates filter presets`() {
    assertEquals("0:00", CategoryCatalogHelper.formatDuration(null))
    assertEquals("0:45", CategoryCatalogHelper.formatDuration(45_000L))
    assertEquals("3:05", CategoryCatalogHelper.formatDuration(185_000L))
    assertEquals("1:02:03", CategoryCatalogHelper.formatDuration(3_723_000L))

    assertTrue(DocumentExtensionFilter.WORD.extensions.contains("docx"))
    assertTrue(DocumentExtensionFilter.SPREADSHEET.extensions.contains("xlsx"))
    assertTrue(DocumentExtensionFilter.SLIDES.extensions.contains("pptx"))
    assertTrue(SizeThresholdPreset.MB_100.minBytes == 100_000_000L)
    assertEquals(4, DateRangeFilter.entries.size)
    assertTrue(CategorySortOption.entries.contains(CategorySortOption.DURATION_DESC))
  }

  @Test
  fun `archive format detector distinguishes supported capabilities accurately`() {
    val zip = ArchiveFormatDetector.detect("backup.zip", "application/zip")
    assertEquals(ArchiveFormat.ZIP, zip)
    assertTrue(zip.canBrowse && zip.canExtract && zip.canCreate && zip.supportsPassword)

    val tarGz = ArchiveFormatDetector.detect("release.tar.gz", null)
    assertEquals(ArchiveFormat.TAR_GZ, tarGz)
    assertTrue(tarGz.canBrowse && tarGz.canExtract && !tarGz.canCreate)

    assertEquals(ArchiveFormat.TAR_GZ, ArchiveFormatDetector.detect("release.tgz", null))
    assertEquals(ArchiveFormat.TAR, ArchiveFormatDetector.detect("bundle.tar", null))
    assertEquals(ArchiveFormat.GZIP, ArchiveFormatDetector.detect("log.txt.gz", "application/gzip"))
    assertEquals(ArchiveFormat.SEVEN_Z, ArchiveFormatDetector.detect("docs.7z", "application/x-7z-compressed"))

    val rar = ArchiveFormatDetector.detect("old.rar", "application/vnd.rar")
    assertEquals(ArchiveFormat.RAR, rar)
    assertFalse(rar.canBrowse || rar.canExtract || rar.canCreate)

    assertEquals(ArchiveFormat.UNSUPPORTED, ArchiveFormatDetector.detect("notes.txt", "text/plain"))
  }

  @Test
  fun `archive security validator blocks zip slip, symlinks, excessive depth, and decompression bombs`() {
    val config = ArchiveSecurityConfig(
      maxTotalExtractedBytes = 1024L,
      maxSingleFileBytes = 512L,
      maxEntryCount = 5,
      maxNestingDepth = 3,
      maxCompressionRatio = 50.0,
    )

    assertEquals(
      listOf("docs", "readme.txt"),
      ArchiveSecurityValidator.validateAndNormalizeSegments("docs/readme.txt", isSymlink = false, config),
    )

    listOf(
      "../evil.txt" to false,
      "sub/../../escape.txt" to false,
      "/etc/passwd" to false,
      "C:\\Windows\\system32.dll" to false,
      "null\u0000byte.txt" to false,
      "a/b/c/d.txt" to false,
      "link.txt" to true,
    ).forEach { (path, symlink) ->
      try {
        ArchiveSecurityValidator.validateAndNormalizeSegments(path, symlink, config)
        fail("Expected SecurityViolation for path=$path symlink=$symlink")
      } catch (_: ArchiveException.SecurityViolation) {
        // expected
      }
    }

    val tempRoot = Files.createTempDirectory("nova_sec_test").toFile()
    try {
      val safeFile = ArchiveSecurityValidator.resolveSafeLocalTarget(tempRoot, listOf("folder", "ok.txt"))
      assertTrue(safeFile.canonicalPath.startsWith(tempRoot.canonicalPath))
    } finally {
      tempRoot.deleteRecursively()
    }

    try {
      ArchiveSecurityValidator.checkDecompressionLimits("bomb.bin", 600L, 600L, 100L, config)
      fail("Expected single-file limit SecurityViolation")
    } catch (_: ArchiveException.SecurityViolation) {
      // expected
    }

    try {
      ArchiveSecurityValidator.checkDecompressionLimits(
        entryName = "ratio_bomb.bin",
        entryBytesWritten = 12L * 1024L * 1024L,
        totalBytesWritten = 12L * 1024L * 1024L,
        compressedSizeHint = 1024L,
        config = ArchiveSecurityConfig(maxSingleFileBytes = 100L * 1024L * 1024L, maxTotalExtractedBytes = 100L * 1024L * 1024L),
      )
      fail("Expected ratio bomb SecurityViolation")
    } catch (_: ArchiveException.SecurityViolation) {
      // expected
    }
  }

  @Test
  fun `zip4j AES encryption and tar gzip streams work reliably in JVM`() {
    val work = Files.createTempDirectory("nova_archive_roundtrip").toFile()
    try {
      val zipFileOut = File(work, "secret.zip")
      val pwd = "nova-secret".toCharArray()
      ZipOutputStream(zipFileOut.outputStream().buffered(), pwd).use { zos ->
        val params = ZipParameters().apply {
          isEncryptFiles = true
          encryptionMethod = EncryptionMethod.AES
          aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
          compressionMethod = CompressionMethod.DEFLATE
          fileNameInZip = "nested/hello.txt"
        }
        zos.putNextEntry(params)
        zos.write("NOVA Phase 6 payload".toByteArray())
        zos.closeEntry()
      }

      val wrongZip = ZipFile(zipFileOut, "wrong".toCharArray())
      val header = wrongZip.fileHeaders.single()
      assertEquals("nested/hello.txt", header.fileName)
      assertTrue(header.isEncrypted)
      try {
        wrongZip.getInputStream(header).use { it.readBytes() }
        fail("Expected WrongPassword exception")
      } catch (ze: ZipException) {
        assertEquals(ZipException.Type.WRONG_PASSWORD, ze.type)
      }

      val rightZip = ZipFile(zipFileOut, "nova-secret".toCharArray())
      val decoded = rightZip.getInputStream(rightZip.fileHeaders.single()).use { it.readBytes().decodeToString() }
      assertEquals("NOVA Phase 6 payload", decoded)

      val tarGzFile = File(work, "bundle.tar.gz")
      TarArchiveOutputStream(GzipCompressorOutputStream(tarGzFile.outputStream().buffered())).use { tos ->
        val data = "tar content".toByteArray()
        val entry = TarArchiveEntry("folder/sample.txt").apply { size = data.size.toLong() }
        tos.putArchiveEntry(entry)
        tos.write(data)
        tos.closeArchiveEntry()
      }
      TarArchiveInputStream(GzipCompressorInputStream(tarGzFile.inputStream().buffered())).use { tis ->
        val entry = tis.nextEntry
        assertEquals("folder/sample.txt", entry?.name)
        assertEquals("tar content", tis.readBytes().decodeToString())
      }
    } finally {
      work.deleteRecursively()
    }
  }
}
