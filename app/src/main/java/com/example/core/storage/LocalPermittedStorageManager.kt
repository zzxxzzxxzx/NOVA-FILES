package com.example.core.storage

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File

/**
 * Manages app-permitted filesystem workspace (external app files / internal files fallback).
 * Works cleanly on Android 8.0+ with zero broad permissions and supports real dot-prefixed hidden files.
 */
class LocalPermittedStorageManager(private val context: Context) {

  fun getWorkspaceRoot(): File {
    val dir = context.getExternalFilesDir(null) ?: context.filesDir
    if (!dir.exists()) {
      dir.mkdirs()
    }
    return dir
  }

  fun listDirectory(path: String, showHidden: Boolean): Result<List<BrowseEntry>> = runCatching {
    val dir = File(path)
    if (!dir.exists() || !dir.isDirectory) {
      throw IllegalArgumentException("Directory does not exist: $path")
    }
    if (!dir.canRead()) {
      throw SecurityException("Read access denied for ${dir.name}")
    }
    val files = dir.listFiles() ?: emptyArray()
    files
      .asSequence()
      .filter { file ->
        val hidden = file.isHidden || file.name.startsWith(".")
        showHidden || !hidden
      }
      .map { file -> fileToBrowseEntry(file) }
      .toList()
  }

  fun fileToBrowseEntry(file: File): BrowseEntry {
    val ext = file.extension.lowercase()
    val mime = if (file.isDirectory) {
      null
    } else if (ext.isNotEmpty()) {
      MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    } else {
      null
    }
    val hidden = file.isHidden || file.name.startsWith(".")
    return BrowseEntry(
      uri = Uri.fromFile(file),
      name = file.name,
      isDirectory = file.isDirectory,
      sizeBytes = if (file.isDirectory) 0L else file.length().coerceAtLeast(0L),
      lastModifiedMillis = file.lastModified().coerceAtLeast(0L),
      mimeType = mime,
      locationLabel = file.parentFile?.absolutePath ?: file.absolutePath,
      isSafDocument = false,
      treeUri = null,
      localPath = file.absolutePath,
      isHidden = hidden,
      canRead = file.canRead(),
      canWrite = file.canWrite(),
    )
  }
}
