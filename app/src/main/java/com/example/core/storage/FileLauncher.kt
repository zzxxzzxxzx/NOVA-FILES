package com.example.core.storage

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.core.error.ErrorHandler
import com.example.core.error.NovaError
import java.io.File

/**
 * Safely opens and shares files using Android Intents and FileProvider / SAF content URIs.
 */
object FileLauncher {

  fun openFile(
    context: Context,
    entry: BrowseEntry,
    errorHandler: ErrorHandler,
  ) {
    if (entry.isDirectory) return
    val contentUri = resolveShareableUri(context, entry) ?: run {
      errorHandler.tryReport(NovaError.InvalidUri())
      return
    }
    val mimeType = resolveMimeType(context, entry, contentUri)
    val intent = Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(contentUri, mimeType)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
      context.startActivity(Intent.createChooser(intent, "Open ${entry.name}").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
      })
    } catch (_: ActivityNotFoundException) {
      errorHandler.tryReport(NovaError.NoAppToOpenFile())
    } catch (_: SecurityException) {
      errorHandler.tryReport(NovaError.StorageAccessDenied("Permission denied when opening ${entry.name}."))
    }
  }

  fun installApk(
    context: Context,
    entry: BrowseEntry,
    errorHandler: ErrorHandler,
  ) {
    if (entry.isDirectory) return
    val contentUri = resolveShareableUri(context, entry) ?: run {
      errorHandler.tryReport(NovaError.InvalidUri())
      return
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(contentUri, "application/vnd.android.package-archive")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
      context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
      errorHandler.tryReport(NovaError.NoAppToOpenFile("No Android package installer available on this device."))
    } catch (_: SecurityException) {
      errorHandler.tryReport(
        NovaError.StorageAccessDenied(
          "Android blocked direct APK install prompt for this source. Open from your system Downloads/Files app if needed.",
        ),
      )
    }
  }

  fun shareEntries(
    context: Context,
    entries: List<BrowseEntry>,
    errorHandler: ErrorHandler,
  ) {
    val filesOnly = entries.filter { !it.isDirectory }
    if (filesOnly.isEmpty()) {
      errorHandler.tryReport(NovaError.OperationFailed("Share Unavailable", "Folders cannot be shared directly."))
      return
    }
    val uris = ArrayList<Uri>(filesOnly.size)
    for (entry in filesOnly) {
      val uri = resolveShareableUri(context, entry)
      if (uri != null) uris.add(uri)
    }
    if (uris.isEmpty()) {
      errorHandler.tryReport(NovaError.InvalidUri())
      return
    }

    val clipData = ClipData.newRawUri(filesOnly.first().name, uris.first()).apply {
      for (i in 1 until uris.size) {
        addItem(ClipData.Item(uris[i]))
      }
    }

    val intent = if (uris.size == 1) {
      val single = filesOnly.first()
      Intent(Intent.ACTION_SEND).apply {
        type = resolveMimeType(context, single, uris.first())
        putExtra(Intent.EXTRA_STREAM, uris.first())
        this.clipData = clipData
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    } else {
      Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        this.clipData = clipData
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    }

    try {
      context.startActivity(Intent.createChooser(intent, "Share ${uris.size} file(s)").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
      })
    } catch (_: ActivityNotFoundException) {
      errorHandler.tryReport(NovaError.NoAppToOpenFile("No app available to share these files."))
    }
  }

  private fun resolveShareableUri(context: Context, entry: BrowseEntry): Uri? {
    if (entry.isSafDocument) return entry.uri
    val path = entry.localPath ?: return null
    val file = File(path)
    if (!file.exists()) return null
    return runCatching {
      FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
  }

  private fun resolveMimeType(context: Context, entry: BrowseEntry, uri: Uri): String {
    entry.mimeType?.takeIf { it.isNotBlank() }?.let { return it }
    context.contentResolver.getType(uri)?.takeIf { it.isNotBlank() }?.let { return it }
    val ext = entry.extensionLabel
    if (ext.isNotEmpty()) {
      MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
    }
    return "*/*"
  }
}
