package com.example

import android.net.Uri
import com.example.core.analyzer.AnalyzerCategory
import com.example.core.analyzer.AnalyzerCatalogHelper
import com.example.core.analyzer.CleanupCandidateItem
import com.example.core.analyzer.CleanupCategoryKind
import com.example.core.analyzer.CleanupSectionSummary
import com.example.core.analyzer.DuplicateDetector
import com.example.core.categories.CategoryItem
import com.example.core.categories.CategorySourceKind
import com.example.core.storage.BrowseEntry
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StorageAnalyzerTest {

  private fun fakeItem(
    name: String,
    sizeBytes: Long,
    modifiedMillis: Long = System.currentTimeMillis(),
    file: File? = null,
    isDirectory: Boolean = false,
  ): CategoryItem {
    val uri = if (file != null) Uri.fromFile(file) else Uri.parse("content://nova.test/$name")
    val entry = BrowseEntry(
      uri = uri,
      name = name,
      isDirectory = isDirectory,
      sizeBytes = sizeBytes,
      lastModifiedMillis = modifiedMillis,
      mimeType = null,
      locationLabel = "Test Folder",
      localPath = file?.absolutePath,
    )
    return CategoryItem(
      entry = entry,
      sourceKind = CategorySourceKind.APP_WORKSPACE,
      dateAddedMillis = modifiedMillis,
      hasExplicitAddedDate = modifiedMillis > 0L,
    )
  }

  @Test
  fun `category breakdown computes accurate totals, counts, and fractions`() {
    val items = listOf(
      fakeItem("photo.jpg", 500L),
      fakeItem("clip.mp4", 300L),
      fakeItem("note.pdf", 200L),
    )

    val breakdowns = AnalyzerCatalogHelper.computeCategoryBreakdowns(items)
    assertEquals(7, breakdowns.size)

    val images = breakdowns.first { it.category == AnalyzerCategory.IMAGES }
    assertEquals(500L, images.totalBytes)
    assertEquals(1, images.fileCount)
    assertEquals(50, images.percentage)

    val videos = breakdowns.first { it.category == AnalyzerCategory.VIDEOS }
    assertEquals(30, videos.percentage)

    val other = breakdowns.first { it.category == AnalyzerCategory.OTHER }
    assertEquals(0L, other.totalBytes)
    assertEquals(0, other.fileCount)
  }

  @Test
  fun `large and old file filters apply thresholds, categories, and date ranges`() {
    val now = 1_750_000_000_000L
    val day = AnalyzerCatalogHelper.DAY_MILLIS
    val items = listOf(
      fakeItem("huge.mp4", 600_000_000L, modifiedMillis = now - 5 * day),
      fakeItem("mid.zip", 150_000_000L, modifiedMillis = now - 100 * day),
      fakeItem("small.txt", 1_000L, modifiedMillis = now - 200 * day),
      fakeItem("unknown_date.bin", 200_000_000L, modifiedMillis = 0L),
    )

    val largeAll = AnalyzerCatalogHelper.filterLargeFiles(items, minBytes = 100_000_000L)
    assertEquals(listOf("huge.mp4", "unknown_date.bin", "mid.zip"), largeAll.map { it.entry.name })

    val largeArchives = AnalyzerCatalogHelper.filterLargeFiles(
      items = items,
      minBytes = 100_000_000L,
      categoryFilter = AnalyzerCategory.ARCHIVES,
    )
    assertEquals(listOf("mid.zip"), largeArchives.map { it.entry.name })

    val old90 = AnalyzerCatalogHelper.filterOldFiles(items, olderThanDays = 90, nowMillis = now)
    assertEquals(listOf("small.txt", "mid.zip"), old90.map { it.entry.name })
    assertFalse(old90.any { it.entry.name == "unknown_date.bin" })

    val customRange = AnalyzerCatalogHelper.filterOldFiles(
      items = items,
      olderThanDays = 1,
      nowMillis = now,
      customFromMillis = now - 120 * day,
      customToMillis = now - 80 * day,
    )
    assertEquals(listOf("mid.zip"), customRange.map { it.entry.name })
  }

  @Test
  fun `cleanup reclaimable space deduplicates overlapping items across sections`() {
    val shared = fakeItem("shared_large_old.zip", 250_000_000L).entry
    val uniqueDup = fakeItem("copy.jpg", 10_000_000L).entry

    val sections = listOf(
      CleanupSectionSummary(
        kind = CleanupCategoryKind.LARGE_FILES,
        description = "Large",
        items = listOf(
          CleanupCandidateItem("1", CleanupCategoryKind.LARGE_FILES, shared, "Large", shared.sizeBytes),
        ),
      ),
      CleanupSectionSummary(
        kind = CleanupCategoryKind.ARCHIVES,
        description = "Archives",
        items = listOf(
          CleanupCandidateItem("2", CleanupCategoryKind.ARCHIVES, shared, "Archive", shared.sizeBytes),
        ),
      ),
      CleanupSectionSummary(
        kind = CleanupCategoryKind.DUPLICATES,
        description = "Dups",
        items = listOf(
          CleanupCandidateItem("3", CleanupCategoryKind.DUPLICATES, uniqueDup, "Dup", uniqueDup.sizeBytes),
        ),
      ),
    )

    val total = AnalyzerCatalogHelper.computeEstimatedReclaimableBytes(sections)
    assertEquals(260_000_000L, total)
  }

  @Test
  fun `staged duplicate detector verifies sha256 and byte equality while skipping unreadable and unique files`() = runTest {
    val dir = Files.createTempDirectory("nova_dup_test").toFile()
    try {
      val payload = ByteArray(128 * 1024) { idx -> (idx % 251).toByte() }
      val dupA = File(dir, "a_copy.bin").apply { writeBytes(payload) }
      val dupB = File(dir, "b_copy.bin").apply { writeBytes(payload) }

      // Same size as payload, but 1 byte different — must NOT match!
      val sameSizeDiffContent = File(dir, "diff.bin").apply {
        val modified = payload.copyOf()
        modified[modified.lastIndex] = (modified[modified.lastIndex].toInt() xor 0xFF).toByte()
        writeBytes(modified)
      }

      val uniqueFile = File(dir, "unique.bin").apply { writeBytes("unique".toByteArray()) }
      val emptyA = File(dir, "empty1.txt").apply { writeBytes(ByteArray(0)) }
      val emptyB = File(dir, "empty2.txt").apply { writeBytes(ByteArray(0)) }
      val missing = File(dir, "missing.bin") // never created -> unreadable

      val items = listOf(
        fakeItem("a_copy.bin", dupA.length(), 1000L, dupA),
        fakeItem("b_copy.bin", dupB.length(), 2000L, dupB),
        fakeItem("diff.bin", sameSizeDiffContent.length(), 3000L, sameSizeDiffContent),
        fakeItem("unique.bin", uniqueFile.length(), 4000L, uniqueFile),
        fakeItem("empty1.txt", 0L, 5000L, emptyA),
        fakeItem("empty2.txt", 0L, 6000L, emptyB),
        fakeItem("missing.bin", payload.size.toLong(), 7000L, missing),
      )

      val detector = DuplicateDetector()
      val result = detector.detectDuplicates(
        items = items,
        openStream = { item ->
          val path = item.entry.localPath
          if (path != null && File(path).exists()) File(path).inputStream() else null
        },
      )

      assertEquals(1, result.groups.size)
      val group = result.groups.single()
      assertTrue(group.byteVerified)
      assertEquals(payload.size.toLong(), group.sizeBytes)
      assertEquals(setOf("a_copy.bin", "b_copy.bin"), group.items.map { it.entry.name }.toSet())
      assertEquals(payload.size.toLong(), group.reclaimableBytes)
      assertEquals(1, result.skippedFilesCount)

      // Second run should hit cache and produce zero additional hashes.
      val second = detector.detectDuplicates(
        items = items,
        openStream = { item ->
          val path = item.entry.localPath
          if (path != null && File(path).exists()) File(path).inputStream() else null
        },
      )
      assertEquals(0, second.candidateFilesHashed)
      assertEquals(1, second.groups.size)
    } finally {
      dir.deleteRecursively()
    }
  }
}
