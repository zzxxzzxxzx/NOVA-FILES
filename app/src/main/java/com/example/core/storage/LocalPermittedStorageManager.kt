package com.example.core.storage

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.webkit.MimeTypeMap
import java.io.File

data class SharedStorageRoot(
  val title: String,
  val directory: File,
  val isPrimary: Boolean,
  val isRemovable: Boolean,
)

/**
 * Manages permitted local filesystem access:
 * - App-scoped workspace (always accessible on API 26+)
 * - Shared internal & directly readable external volumes when Full Storage Access
 *   (MANAGE_EXTERNAL_STORAGE on API 30+, READ/WRITE_EXTERNAL_STORAGE on API 26–29) is active.
 */
class LocalPermittedStorageManager(private val context: Context) {

  fun getWorkspaceRoot(): File {
    val dir = context.getExternalFilesDir(null) ?: context.filesDir
    if (!dir.exists()) {
      dir.mkdirs()
    }
    return dir
  }

  fun getPrimarySharedStorageRoot(): File? {
    @Suppress("DEPRECATION")
    val root = runCatching { Environment.getExternalStorageDirectory() }.getOrNull() ?: return null
    return if (isReadableDirectory(root)) root else null
  }

  fun getCommonSharedFolder(environmentDirectoryType: String): File? {
    val primary = getPrimarySharedStorageRoot() ?: return null
    val sub = File(primary, environmentDirectoryType)
    return if (isReadableDirectory(sub)) sub else null
  }

  fun getAccessibleExternalStorageRoots(): List<SharedStorageRoot> {
    val roots = mutableListOf<SharedStorageRoot>()
    val seenPaths = HashSet<String>()

    val primary = getPrimarySharedStorageRoot()
    if (primary != null) {
      val canonical = runCatching { primary.canonicalPath }.getOrDefault(primary.absolutePath)
      if (seenPaths.add(canonical)) {
        roots.add(
          SharedStorageRoot(
            title = "Internal Shared Storage",
            directory = primary,
            isPrimary = true,
            isRemovable = false,
          ),
        )
      }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val storageManager = context.getSystemService(StorageManager::class.java)
      storageManager?.storageVolumes.orEmpty().forEachIndexed { idx, vol ->
        val volDir = vol.directory ?: return@forEachIndexed
        val mounted = vol.state == Environment.MEDIA_MOUNTED ||
          vol.state == Environment.MEDIA_MOUNTED_READ_ONLY
        if (!mounted || !isReadableDirectory(volDir)) return@forEachIndexed
        val canonical = runCatching { volDir.canonicalPath }.getOrDefault(volDir.absolutePath)
        if (seenPaths.add(canonical)) {
          val desc = vol.getDescription(context).takeIf { it.isNotBlank() }
            ?: if (vol.isPrimary) "Internal Shared Storage" else "External Volume ${idx + 1}"
          roots.add(
            SharedStorageRoot(
              title = desc,
              directory = volDir,
              isPrimary = vol.isPrimary,
              isRemovable = vol.isRemovable,
            ),
          )
        }
      }
    }

    return roots
  }

  fun isRestrictedAndroidPath(dir: File): Boolean {
    val workspacePath = getWorkspaceRoot().absolutePath.replace('\\', '/').trimEnd('/')
    val normalized = dir.absolutePath.replace('\\', '/').trimEnd('/')
    if (normalized == workspacePath || normalized.startsWith("$workspacePath/")) {
      return false
    }
    return RESTRICTED_ANDROID_SEGMENTS.any { suffix ->
      normalized.endsWith(suffix, ignoreCase = true) ||
        normalized.contains("$suffix/", ignoreCase = true)
    }
  }

  fun listDirectory(path: String, showHidden: Boolean): Result<List<BrowseEntry>> = runCatching {
    val dir = File(path)
    if (!dir.exists() || !dir.isDirectory) {
      throw IllegalArgumentException("Directory does not exist or was unmounted: ${dir.name}")
    }
    if (isRestrictedAndroidPath(dir)) {
      throw SecurityException(
        "Protected by Android OS: App-private directories (Android/data and Android/obb) cannot be browsed directly even with All files access.",
      )
    }
    if (!dir.canRead()) {
      throw SecurityException("Permission required or access denied for ${dir.name}")
    }
    val files = dir.listFiles()
      ?: throw SecurityException(
        "Unable to list \"${dir.name}\". Android platform restrictions block direct access to this directory.",
      )
    files
      .asSequence()
      .filter { file ->
        if (file.name == "nova_trash_vault" && file.parentFile?.absolutePath == context.filesDir.absolutePath) {
          return@filter false
        }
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

  private fun isReadableDirectory(dir: File): Boolean =
    runCatching {
      dir.exists() && dir.isDirectory && dir.canRead() && dir.listFiles() != null
    }.getOrDefault(false)

  companion object {
    private val RESTRICTED_ANDROID_SEGMENTS = listOf(
      "/Android/data",
      "/Android/obb",
    )
  }
}
