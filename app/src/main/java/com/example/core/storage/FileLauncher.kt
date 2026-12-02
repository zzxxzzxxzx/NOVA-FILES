package com.example.core.storage

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.activity.result.ActivityResultLauncher
import androidx.core.content.FileProvider
import com.example.core.error.ErrorHandler
import com.example.core.error.NovaError
import java.io.File
import java.io.FileNotFoundException
import java.lang.ref.WeakReference
import java.util.zip.ZipFile
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Safely opens, installs, and shares files using Android Intents and FileProvider / SAF content URIs.
 */
object FileLauncher {

  const val APK_MIME_TYPE = "application/vnd.android.package-archive"

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private var attachedHostId: Int = 0
  private var unknownSourcesLauncherRef: WeakReference<ActivityResultLauncher<Intent>>? = null
  private var apkInstallerLauncherRef: WeakReference<ActivityResultLauncher<Intent>>? = null

  private var pendingApkEntry: BrowseEntry? = null
  private var awaitingUnknownSourcesSettings: Boolean = false
  private var pendingInstallName: String? = null
  private var lastInstallLaunchElapsedMs: Long = 0L

  fun attachInstallHost(
    hostId: Int,
    unknownSourcesLauncher: ActivityResultLauncher<Intent>,
    apkInstallerLauncher: ActivityResultLauncher<Intent>,
  ) {
    attachedHostId = hostId
    unknownSourcesLauncherRef = WeakReference(unknownSourcesLauncher)
    apkInstallerLauncherRef = WeakReference(apkInstallerLauncher)
  }

  fun detachInstallHost(hostId: Int) {
    if (attachedHostId == hostId) {
      attachedHostId = 0
      unknownSourcesLauncherRef = null
      apkInstallerLauncherRef = null
    }
  }

  fun isApkEntry(entry: BrowseEntry): Boolean {
    if (entry.isDirectory) return false
    val mime = entry.mimeType?.lowercase()?.substringBefore(';')?.trim()
    return entry.kind == BrowseEntryKind.APK ||
      entry.extensionLabel.equals("apk", ignoreCase = true) ||
      mime == APK_MIME_TYPE
  }

  fun openFile(
    context: Context,
    entry: BrowseEntry,
    errorHandler: ErrorHandler,
  ) {
    if (entry.isDirectory) return
    if (isApkEntry(entry)) {
      installApk(context, entry, errorHandler)
      return
    }
    val contentUri = resolveShareableUri(context, entry) ?: run {
      errorHandler.tryReport(NovaError.InvalidUri("The selected file URI could not be resolved or no longer exists."))
      return
    }
    val mimeType = resolveMimeType(context, entry, contentUri)
    val intent = Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(contentUri, mimeType)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      clipData = ClipData.newUri(context.contentResolver, entry.name, contentUri)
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

    when (val resolution = resolveAndValidateApkUri(context, entry)) {
      is ApkUriResolution.Failure -> {
        clearPendingUnknownSources()
        errorHandler.tryReport(resolution.error)
        return
      }
      is ApkUriResolution.Ready -> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
          requestUnknownAppSourcesPermission(context, entry, errorHandler)
          return
        }
        launchPackageInstaller(context, entry, resolution.contentUri, errorHandler)
      }
    }
  }

  fun onUnknownSourcesSettingsReturned(
    activity: Activity,
    errorHandler: ErrorHandler,
  ) {
    resumePendingApkInstallIfNeeded(activity, errorHandler)
  }

  fun onAppResumed(
    activity: Activity,
    errorHandler: ErrorHandler,
  ) {
    resumePendingApkInstallIfNeeded(activity, errorHandler)
  }

  fun onPackageInstallerResult(
    resultCode: Int,
    errorHandler: ErrorHandler,
  ) {
    val apkName = pendingInstallName
    pendingInstallName = null
    val elapsedMs = SystemClock.elapsedRealtime() - lastInstallLaunchElapsedMs
    when {
      resultCode == Activity.RESULT_OK -> Unit
      resultCode == Activity.RESULT_CANCELED -> {
        if (elapsedMs >= 350L) {
          val suffix = apkName?.let { " ($it)" }.orEmpty()
          _messages.tryEmit("APK installation cancelled$suffix.")
        }
      }
      else -> {
        val target = apkName ?: "this APK"
        errorHandler.tryReport(
          NovaError.OperationFailed(
            title = "Installation Failed",
            message = "Android Package Installer could not install $target.",
          ),
        )
      }
    }
  }

  private fun resumePendingApkInstallIfNeeded(
    activity: Activity,
    errorHandler: ErrorHandler,
  ) {
    if (!awaitingUnknownSourcesSettings) return
    awaitingUnknownSourcesSettings = false
    val entry = pendingApkEntry
    pendingApkEntry = null
    if (entry == null) return

    val canInstall = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
      activity.packageManager.canRequestPackageInstalls()
    if (canInstall) {
      installApk(activity, entry, errorHandler)
    } else {
      errorHandler.tryReport(
        NovaError.StorageAccessDenied(
          "Install unknown apps permission was not granted. Allow NOVA Files in Settings to install ${entry.name}.",
        ),
      )
    }
  }

  private fun requestUnknownAppSourcesPermission(
    context: Context,
    entry: BrowseEntry,
    errorHandler: ErrorHandler,
  ) {
    pendingApkEntry = entry
    awaitingUnknownSourcesSettings = true

    val pkgUri = Uri.fromParts("package", context.packageName, null)
    val candidates = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        add(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri))
      }
      add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri))
      add(Intent(Settings.ACTION_SECURITY_SETTINGS))
      add(Intent(Settings.ACTION_SETTINGS))
    }

    val launcher = unknownSourcesLauncherRef?.get()
    for (candidate in candidates) {
      val launched = runCatching {
        if (launcher != null) {
          launcher.launch(candidate)
        } else {
          candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          context.startActivity(candidate)
        }
        true
      }.getOrDefault(false)

      if (launched) {
        _messages.tryEmit("Allow \"Install unknown apps\" for NOVA Files to continue installing ${entry.name}.")
        return
      }
    }

    clearPendingUnknownSources()
    errorHandler.tryReport(
      NovaError.OperationFailed(
        title = "Permission Settings Unavailable",
        message = "Unable to open Android Settings. Enable \"Install unknown apps\" for NOVA Files manually.",
      ),
    )
  }

  private fun launchPackageInstaller(
    context: Context,
    entry: BrowseEntry,
    contentUri: Uri,
    errorHandler: ErrorHandler,
  ) {
    val label = entry.name.ifBlank { "APK Installation" }
    val installIntent = Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(contentUri, APK_MIME_TYPE)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      clipData = ClipData.newUri(context.contentResolver, label, contentUri)
    }

    val launcher = apkInstallerLauncherRef?.get()
    try {
      if (launcher != null) {
        pendingInstallName = entry.name
        lastInstallLaunchElapsedMs = SystemClock.elapsedRealtime()
        installIntent.putExtra(Intent.EXTRA_RETURN_RESULT, true)
        launcher.launch(installIntent)
      } else {
        installIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(installIntent)
      }
    } catch (_: ActivityNotFoundException) {
      pendingInstallName = null
      errorHandler.tryReport(
        NovaError.NoAppToOpenFile("No Android package installer is available on this device."),
      )
    } catch (se: SecurityException) {
      pendingInstallName = null
      errorHandler.tryReport(
        NovaError.StorageAccessDenied(
          se.message ?: "Android denied read permission for ${entry.name}.",
        ),
      )
    } catch (t: Throwable) {
      pendingInstallName = null
      errorHandler.tryReport(
        NovaError.OperationFailed(
          title = "Installation Failed",
          message = t.message ?: "Unable to launch Android Package Installer.",
        ),
      )
    }
  }

  private fun resolveAndValidateApkUri(
    context: Context,
    entry: BrowseEntry,
  ): ApkUriResolution {
    // 1. Preserve valid content:// URIs (SAF, MediaStore, or existing FileProvider URIs).
    if (entry.uri.scheme == "content") {
      return validateContentUriApk(context, entry.uri, entry.name)
    }

    // 2. Resolve direct filesystem paths via FileProvider (never pass raw file:// URIs).
    val localPath = entry.localPath ?: if (entry.uri.scheme == "file") entry.uri.path else null
    if (localPath.isNullOrBlank()) {
      return ApkUriResolution.Failure(
        NovaError.InvalidUri("The selected APK location cannot be shared with the Android Package Installer."),
      )
    }

    val file = File(localPath)
    if (!file.exists() || !file.isFile) {
      return ApkUriResolution.Failure(
        NovaError.OperationFailed("APK Not Found", "\"${entry.name}\" no longer exists or was deleted."),
      )
    }
    if (!file.canRead()) {
      return ApkUriResolution.Failure(
        NovaError.StorageAccessDenied("Read permission denied for \"${entry.name}\"."),
      )
    }
    if (file.length() <= 0L) {
      return ApkUriResolution.Failure(
        NovaError.OperationFailed("Invalid APK", "\"${entry.name}\" is empty or corrupted."),
      )
    }

    val hasValidApkStructure = runCatching {
      ZipFile(file).use { zip ->
        zip.getEntry("AndroidManifest.xml") != null
      }
    }.getOrDefault(false)
    if (!hasValidApkStructure) {
      return ApkUriResolution.Failure(
        NovaError.OperationFailed("Invalid APK", "\"${entry.name}\" is invalid or corrupted and cannot be installed."),
      )
    }

    val authority = "${context.packageName}.fileprovider"
    val contentUri = try {
      FileProvider.getUriForFile(context, authority, file)
    } catch (iae: IllegalArgumentException) {
      return ApkUriResolution.Failure(
        NovaError.OperationFailed(
          title = "FileProvider Configuration Error",
          message = iae.message ?: "Unable to generate a shareable content URI for ${entry.name}.",
        ),
      )
    } catch (t: Throwable) {
      return ApkUriResolution.Failure(
        NovaError.OperationFailed(
          title = "APK Share Error",
          message = t.message ?: "Unable to prepare ${entry.name} for installation.",
        ),
      )
    }

    return ApkUriResolution.Ready(contentUri)
  }

  private fun validateContentUriApk(
    context: Context,
    uri: Uri,
    displayName: String,
  ): ApkUriResolution {
    return try {
      context.contentResolver.openInputStream(uri)?.use { stream ->
        val header = ByteArray(4)
        var total = 0
        while (total < 4) {
          val read = stream.read(header, total, 4 - total)
          if (read <= 0) break
          total += read
        }
        if (total == 0) {
          return ApkUriResolution.Failure(
            NovaError.OperationFailed("Invalid APK", "\"$displayName\" is empty or cannot be read."),
          )
        }
        val isZipHeader = total == 4 &&
          header[0] == 0x50.toByte() &&
          header[1] == 0x4B.toByte() &&
          header[2] == 0x03.toByte() &&
          header[3] == 0x04.toByte()
        if (!isZipHeader) {
          return ApkUriResolution.Failure(
            NovaError.OperationFailed("Invalid APK", "\"$displayName\" is not a valid or intact APK file."),
          )
        }
        ApkUriResolution.Ready(uri)
      } ?: ApkUriResolution.Failure(
        NovaError.OperationFailed("APK Unavailable", "Unable to open \"$displayName\" for installation."),
      )
    } catch (_: FileNotFoundException) {
      ApkUriResolution.Failure(
        NovaError.OperationFailed("APK Not Found", "\"$displayName\" could not be found. It may have been moved or deleted."),
      )
    } catch (_: SecurityException) {
      ApkUriResolution.Failure(
        NovaError.StorageAccessDenied("URI permission denied for \"$displayName\". Re-authorize its folder in Browse."),
      )
    } catch (t: Throwable) {
      ApkUriResolution.Failure(
        NovaError.OperationFailed("Cannot Read APK", t.message ?: "Unable to read \"$displayName\"."),
      )
    }
  }

  private fun clearPendingUnknownSources() {
    awaitingUnknownSourcesSettings = false
    pendingApkEntry = null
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
      errorHandler.tryReport(NovaError.InvalidUri("Selected files could not be resolved for sharing."))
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
    if (entry.uri.scheme == "content") return entry.uri
    val path = entry.localPath ?: if (entry.uri.scheme == "file") entry.uri.path else null
    if (!path.isNullOrBlank()) {
      val file = File(path)
      if (file.exists() && file.isFile) {
        return runCatching {
          FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
      }
    }
    return null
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

  private sealed interface ApkUriResolution {
    data class Ready(val contentUri: Uri) : ApkUriResolution
    data class Failure(val error: NovaError) : ApkUriResolution
  }
}
