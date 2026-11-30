package com.example.core.viewer

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Centralized file-opening coordinator (FileOpener / ViewerManager).
 * Resolves viewer types by MIME type and extension using ContentResolver/SAF URIs
 * without loading files into memory or assuming direct filesystem paths.
 */
class ViewerManager(private val context: Context) {

  private val _currentSession = MutableStateFlow<ViewerSession?>(null)
  val currentSession: StateFlow<ViewerSession?> = _currentSession.asStateFlow()

  private val _modifications = MutableSharedFlow<StorageModificationEvent>(extraBufferCapacity = 16)
  val modifications: SharedFlow<StorageModificationEvent> = _modifications.asSharedFlow()

  fun prepareViewer(
    entry: BrowseEntry,
    directoryEntries: List<BrowseEntry> = emptyList(),
    sourceLocation: BrowseLocation? = null,
  ): ViewerSession {
    val kind = resolveViewerKind(entry)
    val adjacentImages = if (kind == ViewerKind.IMAGE) {
      val imgs = directoryEntries.filter { !it.isDirectory && resolveViewerKind(it) == ViewerKind.IMAGE }
      if (imgs.any { it.uri == entry.uri }) imgs else listOf(entry)
    } else {
      emptyList()
    }
    val audioPlaylist = if (kind == ViewerKind.AUDIO) {
      val tracks = directoryEntries.filter { !it.isDirectory && resolveViewerKind(it) == ViewerKind.AUDIO }
      if (tracks.any { it.uri == entry.uri }) tracks else listOf(entry)
    } else {
      emptyList()
    }
    val session = ViewerSession(
      entry = entry,
      viewerKind = kind,
      adjacentImages = adjacentImages,
      audioPlaylist = audioPlaylist,
      sourceLocation = sourceLocation,
    )
    _currentSession.value = session
    return session
  }

  fun updateCurrentEntry(updatedEntry: BrowseEntry) {
    val existing = _currentSession.value ?: return
    val updatedImages = existing.adjacentImages.map {
      if (it.uri == existing.entry.uri) updatedEntry else it
    }
    val updatedAudio = existing.audioPlaylist.map {
      if (it.uri == existing.entry.uri) updatedEntry else it
    }
    _currentSession.value = existing.copy(
      entry = updatedEntry,
      viewerKind = resolveViewerKind(updatedEntry),
      adjacentImages = updatedImages,
      audioPlaylist = updatedAudio,
    )
  }

  fun notifyRenamed(oldUri: Uri, newName: String, location: BrowseLocation?) {
    val existing = _currentSession.value
    if (existing != null && existing.entry.uri == oldUri) {
      val oldEntry = existing.entry
      val updatedLocalPath = oldEntry.localPath?.let { path ->
        File(path).parentFile?.let { File(it, newName).absolutePath }
      }
      val updatedUri = updatedLocalPath?.let { Uri.fromFile(File(it)) } ?: oldEntry.uri
      updateCurrentEntry(
        oldEntry.copy(
          uri = updatedUri,
          name = newName,
          localPath = updatedLocalPath,
        ),
      )
    }
    _modifications.tryEmit(StorageModificationEvent.Renamed(oldUri, newName, location))
  }

  fun notifyDeleted(deletedUri: Uri, location: BrowseLocation?) {
    val existing = _currentSession.value
    if (existing != null && existing.entry.uri == deletedUri) {
      _currentSession.value = null
    }
    _modifications.tryEmit(StorageModificationEvent.Deleted(deletedUri, location))
  }

  fun resolveViewerKind(entry: BrowseEntry): ViewerKind {
    if (entry.isDirectory) return ViewerKind.UNSUPPORTED
    val resolvedMime = (entry.mimeType?.takeIf { it.isNotBlank() }
      ?: runCatching { context.contentResolver.getType(entry.uri) }.getOrNull()
      ?: entry.extensionLabel.takeIf { it.isNotEmpty() }?.let {
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(it)
      })?.lowercase()

    return classify(mimeType = resolvedMime, extension = entry.extensionLabel.lowercase())
  }

  fun isUriReadable(entry: BrowseEntry): Boolean {
    if (!entry.canRead) return false
    return if (entry.isSafDocument) {
      runCatching {
        context.contentResolver.openAssetFileDescriptor(entry.uri, "r")?.use { true } ?: false
      }.getOrElse {
        runCatching {
          context.contentResolver.openInputStream(entry.uri)?.use { true } ?: false
        }.getOrDefault(false)
      }
    } else {
      val path = entry.localPath ?: return false
      val file = File(path)
      file.exists() && file.canRead()
    }
  }

  companion object {
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")
    private val videoExtensions = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v", "ts")
    private val audioExtensions = setOf("mp3", "wav", "aac", "m4a", "flac", "ogg", "opus", "amr", "mid", "midi")
    private val textExtensions = setOf(
      "txt", "log", "json", "xml", "csv", "html", "htm", "md", "markdown",
      "kt", "kts", "java", "py", "js", "mjs", "cjs", "ts", "tsx", "jsx",
      "css", "scss", "yaml", "yml", "toml", "ini", "cfg", "conf", "sh",
      "bash", "zsh", "gradle", "properties", "sql", "c", "cpp", "cc", "h",
      "hpp", "rs", "go", "swift", "rb", "php", "env", "gitignore",
    )
    private val textMimeExact = setOf(
      "application/json",
      "application/xml",
      "application/javascript",
      "application/x-javascript",
      "application/ecmascript",
      "application/yaml",
      "application/x-yaml",
      "application/csv",
      "application/xhtml+xml",
    )

    fun classify(mimeType: String?, extension: String): ViewerKind {
      val ext = extension.lowercase()
      val mime = mimeType?.lowercase()?.substringBefore(';')?.trim()

      return when {
        mime == "application/pdf" || ext == "pdf" -> ViewerKind.PDF
        mime?.startsWith("image/") == true || ext in imageExtensions -> ViewerKind.IMAGE
        mime?.startsWith("video/") == true || ext in videoExtensions -> ViewerKind.VIDEO
        mime?.startsWith("audio/") == true || ext in audioExtensions -> ViewerKind.AUDIO
        mime?.startsWith("text/") == true || mime in textMimeExact || ext in textExtensions -> ViewerKind.TEXT
        else -> ViewerKind.UNSUPPORTED
      }
    }
  }
}
