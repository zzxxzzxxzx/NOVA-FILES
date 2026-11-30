package com.example.core.viewer

import android.net.Uri
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation

enum class ViewerKind(val label: String) {
  IMAGE("Image Viewer"),
  VIDEO("Video Player"),
  PDF("PDF Document"),
  AUDIO("Audio Player"),
  TEXT("Text & Code Viewer"),
  UNSUPPORTED("File Preview"),
}

data class ViewerSession(
  val entry: BrowseEntry,
  val viewerKind: ViewerKind,
  val adjacentImages: List<BrowseEntry> = emptyList(),
  val audioPlaylist: List<BrowseEntry> = emptyList(),
  val sourceLocation: BrowseLocation? = null,
)

sealed interface StorageModificationEvent {
  data class Renamed(val oldUri: Uri, val newName: String, val location: BrowseLocation?) : StorageModificationEvent
  data class Deleted(val deletedUri: Uri, val location: BrowseLocation?) : StorageModificationEvent
}

data class ImageMetadata(
  val width: Int = 0,
  val height: Int = 0,
  val mimeType: String? = null,
)

data class PdfDocumentMetadata(
  val pageCount: Int = 0,
  val isLinearized: Boolean? = null,
  val formTypeLabel: String? = null,
)

data class AudioTrackMetadata(
  val title: String,
  val artist: String? = null,
  val album: String? = null,
  val durationMs: Long = 0L,
  val bitrateBps: Long? = null,
)

data class TextDocumentContent(
  val lines: List<String>,
  val encodingName: String,
  val bytesLoaded: Long,
  val isTruncated: Boolean,
  val hasNextChunk: Boolean,
  val nextByteOffset: Long,
  val isBinary: Boolean,
  val isJson: Boolean,
)
