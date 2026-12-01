package com.example.core.favorites

import android.net.Uri
import com.example.core.storage.BrowseEntry
import java.io.File
import kotlinx.serialization.Serializable

@Serializable
data class PersistedEntryRecord(
  val canonicalKey: String,
  val uriString: String,
  val name: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val lastModifiedMillis: Long,
  val mimeType: String? = null,
  val locationLabel: String = "",
  val isSafDocument: Boolean = true,
  val treeUriString: String? = null,
  val parentUriString: String? = null,
  val localPath: String? = null,
  val isHidden: Boolean = false,
  val timestampMillis: Long = 0L,
) {
  fun toBrowseEntry(): BrowseEntry {
    val resolvedUri = if (!isSafDocument && !localPath.isNullOrBlank()) {
      runCatching { Uri.fromFile(File(localPath)) }.getOrElse { Uri.parse(uriString) }
    } else {
      Uri.parse(uriString)
    }
    return BrowseEntry(
      uri = resolvedUri,
      name = name,
      isDirectory = isDirectory,
      sizeBytes = sizeBytes,
      lastModifiedMillis = lastModifiedMillis,
      mimeType = mimeType,
      locationLabel = locationLabel,
      isSafDocument = isSafDocument,
      treeUri = treeUriString?.let { Uri.parse(it) },
      parentUri = parentUriString?.let { Uri.parse(it) },
      localPath = localPath,
      isHidden = isHidden,
      canRead = true,
      canWrite = true,
    )
  }
}

data class FavoriteItem(
  val entry: BrowseEntry,
  val addedAtMillis: Long,
  val isAvailable: Boolean = true,
  val canonicalKey: String = canonicalEntryKey(entry),
)

data class RecentFileItem(
  val entry: BrowseEntry,
  val lastOpenedAtMillis: Long,
  val isAvailable: Boolean = true,
  val canonicalKey: String = canonicalEntryKey(entry),
)

fun canonicalEntryKey(entry: BrowseEntry): String {
  if (!entry.isSafDocument && !entry.localPath.isNullOrBlank()) {
    val normalized = runCatching { File(entry.localPath).absolutePath }.getOrDefault(entry.localPath)
    return "local:$normalized"
  }
  if (entry.uri.scheme == "file" && !entry.uri.path.isNullOrBlank()) {
    val normalized = runCatching { File(entry.uri.path!!).absolutePath }.getOrDefault(entry.uri.path!!)
    return "local:$normalized"
  }
  return "uri:${entry.uri}"
}

fun entryKeySet(entry: BrowseEntry): Set<String> = buildSet {
  add(canonicalEntryKey(entry))
  add("uri:${entry.uri}")
  add(entry.uri.toString())
  entry.localPath?.takeIf { it.isNotBlank() }?.let { path ->
    val abs = runCatching { File(path).absolutePath }.getOrDefault(path)
    add("local:$abs")
    add(abs)
  }
}

fun BrowseEntry.toPersistedRecord(timestampMillis: Long): PersistedEntryRecord {
  val key = canonicalEntryKey(this)
  return PersistedEntryRecord(
    canonicalKey = key,
    uriString = uri.toString(),
    name = name,
    isDirectory = isDirectory,
    sizeBytes = sizeBytes,
    lastModifiedMillis = lastModifiedMillis,
    mimeType = mimeType,
    locationLabel = locationLabel,
    isSafDocument = isSafDocument,
    treeUriString = treeUri?.toString(),
    parentUriString = parentUri?.toString(),
    localPath = localPath,
    isHidden = isHidden,
    timestampMillis = timestampMillis,
  )
}
