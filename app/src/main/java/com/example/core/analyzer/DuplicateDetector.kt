package com.example.core.analyzer

import com.example.core.categories.CategoryItem
import java.io.InputStream
import java.security.MessageDigest
import java.util.Collections
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class DuplicateDetectionResult(
  val groups: List<DuplicateGroup>,
  val candidateFilesHashed: Int,
  val skippedFilesCount: Int,
)

/**
 * Staged duplicate detector:
 * Stage 1: Group by exact byte size, discarding unique sizes and zero-byte entries.
 * Stage 2: Stream-compute SHA-256 (64 KB chunks) with metadata-keyed caching.
 * Stage 3: Stream byte-by-byte verification within same-(size, hash) groups before confirming duplicates.
 */
class DuplicateDetector(
  maxCachedHashes: Int = 2000,
) {
  private val hashCache: MutableMap<String, String> = Collections.synchronizedMap(
    object : LinkedHashMap<String, String>(128, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
        size > maxCachedHashes
    },
  )

  fun invalidateCache() {
    hashCache.clear()
  }

  suspend fun detectDuplicates(
    items: List<CategoryItem>,
    openStream: (CategoryItem) -> InputStream?,
    onProgress: (phase: String, detail: String, completed: Int, total: Int) -> Unit = { _, _, _, _ -> },
  ): DuplicateDetectionResult {
    // Stage 1: Group by file size (> 0 bytes) and ignore unique sizes.
    val sizeGroups = items
      .asSequence()
      .filter { !it.entry.isDirectory && it.entry.sizeBytes > 0L }
      .groupBy { it.entry.sizeBytes }
      .filterValues { it.size >= 2 }

    val candidates = sizeGroups.values.flatten()
    if (candidates.isEmpty()) {
      return DuplicateDetectionResult(emptyList(), candidateFilesHashed = 0, skippedFilesCount = 0)
    }

    var hashedCount = 0
    var skippedCount = 0

    // Stage 2: Compute streamed SHA-256 for size-matched candidates only.
    val hashBuckets = LinkedHashMap<Pair<Long, String>, MutableList<CategoryItem>>()
    candidates.forEachIndexed { index, item ->
      currentCoroutineContext().ensureActive()
      onProgress(
        "Hashing duplicate candidates (SHA-256)…",
        item.entry.name,
        index,
        candidates.size,
      )
      val cacheKey = cacheKeyFor(item)
      val digest = hashCache[cacheKey] ?: run {
        val computed = computeSha256(item, openStream)
        if (computed != null) {
          hashCache[cacheKey] = computed
          hashedCount++
        }
        computed
      }
      if (digest == null) {
        skippedCount++
      } else {
        hashBuckets.getOrPut(item.entry.sizeBytes to digest) { mutableListOf() }.add(item)
      }
    }

    // Stage 3: Confirm duplicates via streamed byte-for-byte comparison against reference file.
    val confirmedGroups = mutableListOf<DuplicateGroup>()
    val potentialGroups = hashBuckets.entries.filter { it.value.size >= 2 }
    potentialGroups.forEachIndexed { idx, (key, bucket) ->
      currentCoroutineContext().ensureActive()
      val (sizeBytes, sha256) = key
      onProgress(
        "Verifying duplicate contents…",
        bucket.first().entry.name,
        idx,
        potentialGroups.size,
      )
      val verifiedClusters = verifyByteClusters(bucket, openStream)
      for ((clusterIdx, cluster) in verifiedClusters.withIndex()) {
        if (cluster.size >= 2) {
          confirmedGroups.add(
            DuplicateGroup(
              groupId = "${sha256.take(16)}_${sizeBytes}_$clusterIdx",
              sizeBytes = sizeBytes,
              sha256 = sha256,
              byteVerified = true,
              items = cluster.sortedBy { it.entry.locationLabel },
            ),
          )
        }
      }
    }

    val sorted = confirmedGroups.sortedByDescending { it.reclaimableBytes }
    return DuplicateDetectionResult(
      groups = sorted,
      candidateFilesHashed = hashedCount,
      skippedFilesCount = skippedCount,
    )
  }

  private suspend fun computeSha256(
    item: CategoryItem,
    openStream: (CategoryItem) -> InputStream?,
  ): String? {
    return runCatching {
      val stream = openStream(item) ?: return null
      stream.use { input ->
        val md = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        while (true) {
          currentCoroutineContext().ensureActive()
          val read = input.read(buffer)
          if (read == -1) break
          md.update(buffer, 0, read)
        }
        md.digest().joinToString("") { "%02x".format(it) }
      }
    }.getOrNull()
  }

  private suspend fun verifyByteClusters(
    bucket: List<CategoryItem>,
    openStream: (CategoryItem) -> InputStream?,
  ): List<List<CategoryItem>> {
    val clusters = mutableListOf<MutableList<CategoryItem>>()
    for (candidate in bucket) {
      currentCoroutineContext().ensureActive()
      var matchedCluster: MutableList<CategoryItem>? = null
      for (cluster in clusters) {
        val reference = cluster.first()
        if (streamsEqual(reference, candidate, openStream)) {
          matchedCluster = cluster
          break
        }
      }
      if (matchedCluster != null) {
        matchedCluster.add(candidate)
      } else {
        // Ensure candidate itself is readable before creating a cluster.
        val readable = runCatching { openStream(candidate)?.use { true } ?: false }.getOrDefault(false)
        if (readable) {
          clusters.add(mutableListOf(candidate))
        }
      }
    }
    return clusters
  }

  private suspend fun streamsEqual(
    first: CategoryItem,
    second: CategoryItem,
    openStream: (CategoryItem) -> InputStream?,
  ): Boolean {
    return runCatching {
      val s1 = openStream(first) ?: return false
      val s2 = openStream(second) ?: run {
        runCatching { s1.close() }
        return false
      }
      s1.use { in1 ->
        s2.use { in2 ->
          val buf1 = ByteArray(STREAM_BUFFER_SIZE)
          val buf2 = ByteArray(STREAM_BUFFER_SIZE)
          var offset1 = 0
          var len1 = 0
          var offset2 = 0
          var len2 = 0
          while (true) {
            currentCoroutineContext().ensureActive()
            if (offset1 >= len1) {
              len1 = in1.read(buf1)
              offset1 = 0
            }
            if (offset2 >= len2) {
              len2 = in2.read(buf2)
              offset2 = 0
            }
            if (len1 == -1 && len2 == -1) return true
            if (len1 == -1 || len2 == -1) return false
            val compareLen = minOf(len1 - offset1, len2 - offset2)
            for (i in 0 until compareLen) {
              if (buf1[offset1 + i] != buf2[offset2 + i]) return false
            }
            offset1 += compareLen
            offset2 += compareLen
          }
        }
      }
      @Suppress("UNREACHABLE_CODE")
      true
    }.getOrDefault(false)
  }

  private fun cacheKeyFor(item: CategoryItem): String =
    "${item.entry.uri}|${item.entry.sizeBytes}|${item.entry.lastModifiedMillis}"

  companion object {
    private const val STREAM_BUFFER_SIZE = 64 * 1024
  }
}
