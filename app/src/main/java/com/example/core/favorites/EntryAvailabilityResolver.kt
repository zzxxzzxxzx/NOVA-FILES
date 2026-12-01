package com.example.core.favorites

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.LocalPermittedStorageManager
import com.example.core.storage.SafTreeAccessManager
import com.example.core.storage.StorageFoundationRepository
import java.io.File

data class ResolvedEntryState(
  val entry: BrowseEntry,
  val isAvailable: Boolean,
)

class EntryAvailabilityResolver(
  private val context: Context,
  private val safManager: SafTreeAccessManager,
  private val localManager: LocalPermittedStorageManager,
  private val storageRepository: StorageFoundationRepository,
) {

  fun checkAndRefresh(entry: BrowseEntry): ResolvedEntryState {
    if (!entry.isSafDocument && !entry.localPath.isNullOrBlank()) {
      val file = File(entry.localPath)
      if (localManager.isRestrictedAndroidPath(file) || !file.exists() || !file.canRead()) {
        return ResolvedEntryState(
          entry = entry.copy(canRead = false),
          isAvailable = false,
        )
      }
      val refreshed = entry.copy(
        uri = Uri.fromFile(file),
        name = file.name,
        isDirectory = file.isDirectory,
        sizeBytes = if (file.isDirectory) 0L else file.length().coerceAtLeast(0L),
        lastModifiedMillis = file.lastModified().coerceAtLeast(0L),
        locationLabel = file.parentFile?.absolutePath ?: entry.locationLabel,
        localPath = file.absolutePath,
        isHidden = file.isHidden || file.name.startsWith("."),
        canRead = file.canRead(),
        canWrite = file.canWrite(),
      )
      return ResolvedEntryState(entry = refreshed, isAvailable = true)
    }

    if (entry.treeUri != null) {
      val persisted = safManager.getPersistedTrees().any { it.uri == entry.treeUri }
      if (!persisted) {
        return ResolvedEntryState(entry = entry.copy(canRead = false), isAvailable = false)
      }
      val doc = resolveSafDocument(entry)
      if (doc == null || !doc.exists() || !doc.canRead()) {
        return ResolvedEntryState(entry = entry.copy(canRead = false), isAvailable = false)
      }
      val refreshed = entry.copy(
        uri = doc.uri,
        name = doc.name ?: entry.name,
        isDirectory = doc.isDirectory,
        sizeBytes = if (doc.isDirectory) 0L else doc.length().coerceAtLeast(0L),
        lastModifiedMillis = doc.lastModified().takeIf { it > 0L } ?: entry.lastModifiedMillis,
        mimeType = doc.type ?: entry.mimeType,
        canRead = doc.canRead(),
        canWrite = doc.canWrite(),
      )
      return ResolvedEntryState(entry = refreshed, isAvailable = true)
    }

    if (entry.isDirectory) {
      val doc = runCatching { DocumentFile.fromSingleUri(context, entry.uri) }.getOrNull()
      val ok = doc != null && doc.exists() && doc.canRead()
      return ResolvedEntryState(
        entry = entry.copy(
          name = doc?.name ?: entry.name,
          canRead = ok,
        ),
        isAvailable = ok,
      )
    }

    // Scoped MediaStore or single content:// URI
    var queriedName: String? = null
    var queriedSize: Long? = null
    val hasQueryRow = runCatching {
      context.contentResolver.query(
        entry.uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null,
        null,
        null,
      )?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (nameIdx >= 0 && !cursor.isNull(nameIdx)) queriedName = cursor.getString(nameIdx)
          if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) queriedSize = cursor.getLong(sizeIdx)
          true
        } else {
          false
        }
      } ?: false
    }.getOrDefault(false)

    val streamReadable = if (hasQueryRow) {
      true
    } else if (entry.uri.authority == MediaStore.AUTHORITY) {
      false
    } else {
      runCatching {
        context.contentResolver.openAssetFileDescriptor(entry.uri, "r")?.use { true } ?: false
      }.getOrElse {
        runCatching {
          context.contentResolver.openInputStream(entry.uri)?.use { true } ?: false
        }.getOrDefault(false)
      }
    }

    if (!streamReadable) {
      return ResolvedEntryState(entry = entry.copy(canRead = false), isAvailable = false)
    }

    val updated = entry.copy(
      name = queriedName?.takeIf { it.isNotBlank() } ?: entry.name,
      sizeBytes = queriedSize?.takeIf { it >= 0L } ?: entry.sizeBytes,
      canRead = true,
    )
    return ResolvedEntryState(entry = updated, isAvailable = true)
  }

  fun resolveExplorerBreadcrumbs(
    entry: BrowseEntry,
    openDirectoryTarget: Boolean = false,
  ): List<BrowseLocation>? {
    if (!entry.isSafDocument && !entry.localPath.isNullOrBlank()) {
      val file = File(entry.localPath)
      val targetDir = if (openDirectoryTarget && entry.isDirectory) file else (file.parentFile ?: return null)
      if (!targetDir.exists() || !targetDir.isDirectory || !targetDir.canRead()) return null
      if (localManager.isRestrictedAndroidPath(targetDir)) return null

      val sharedMatch = localManager.getAccessibleExternalStorageRoots()
        .firstOrNull { root ->
          val rootAbs = root.directory.absolutePath
          targetDir.absolutePath == rootAbs || targetDir.absolutePath.startsWith("$rootAbs${File.separator}")
        }
      if (sharedMatch != null) {
        val rootPath = sharedMatch.directory.absolutePath
        val rootLoc = BrowseLocation.LocalFolder(
          path = rootPath,
          rootPath = rootPath,
          title = sharedMatch.title,
        )
        return buildLocalBreadcrumbs(rootLoc, rootPath, targetDir)
      }

      val workspaceRoot = localManager.getWorkspaceRoot()
      val rootPath = workspaceRoot.absolutePath
      if (targetDir.absolutePath != rootPath && !targetDir.absolutePath.startsWith("$rootPath${File.separator}")) {
        return null
      }
      val workspaceLoc = storageRepository.getLocalWorkspaceLocation()
      return buildLocalBreadcrumbs(workspaceLoc, rootPath, targetDir)
    }

    val treeUri = entry.treeUri ?: return null
    val tree = safManager.getPersistedTrees().firstOrNull { it.uri == treeUri } ?: return null
    val rootLoc = BrowseLocation.SafFolder(
      treeUri = treeUri,
      folderUri = treeUri,
      title = tree.displayName,
    )
    val crumbs = mutableListOf<BrowseLocation>(BrowseLocation.Root, rootLoc)

    if (openDirectoryTarget && entry.isDirectory) {
      val folderDoc = resolveSafDocument(entry) ?: return null
      if (!folderDoc.exists() || !folderDoc.isDirectory || !folderDoc.canRead()) return null
      if (entry.uri != treeUri) {
        val parentUri = entry.parentUri
        if (parentUri != null && parentUri != treeUri && parentUri != entry.uri) {
          val parentTitle = safManager.resolveFolder(treeUri, parentUri)?.name ?: "Folder"
          crumbs.add(BrowseLocation.SafFolder(treeUri = treeUri, folderUri = parentUri, title = parentTitle))
        }
        crumbs.add(
          BrowseLocation.SafFolder(
            treeUri = treeUri,
            folderUri = entry.uri,
            title = folderDoc.name ?: entry.name,
          ),
        )
      }
      return crumbs
    }

    val parentUri = entry.parentUri
    if (parentUri != null && parentUri != treeUri) {
      val parentDoc = safManager.resolveFolder(treeUri, parentUri) ?: return null
      if (!parentDoc.exists() || !parentDoc.isDirectory) return null
      val parentTitle = parentDoc.name ?: entry.locationLabel.substringAfterLast('/').ifBlank { "Folder" }
      crumbs.add(
        BrowseLocation.SafFolder(
          treeUri = treeUri,
          folderUri = parentUri,
          title = parentTitle,
        ),
      )
    }
    return crumbs
  }

  private fun resolveSafDocument(entry: BrowseEntry): DocumentFile? {
    val treeUri = entry.treeUri ?: return DocumentFile.fromSingleUri(context, entry.uri)
    val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return null
    if (entry.uri == treeUri) return rootDoc

    if (DocumentsContract.isDocumentUri(context, entry.uri)) {
      val treeDocUri = runCatching {
        DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getDocumentId(entry.uri))
      }.getOrDefault(entry.uri)
      val byTree = if (entry.isDirectory) {
        DocumentFile.fromTreeUri(context, treeDocUri)
      } else {
        DocumentFile.fromSingleUri(context, treeDocUri)
      }
      if (byTree != null && byTree.exists()) return byTree
    }

    return DocumentFile.fromSingleUri(context, entry.uri)
  }

  private fun buildLocalBreadcrumbs(
    rootLoc: BrowseLocation.LocalFolder,
    rootPath: String,
    targetDir: File,
  ): List<BrowseLocation> {
    val crumbs = mutableListOf<BrowseLocation>(BrowseLocation.Root, rootLoc)
    val rel = targetDir.absolutePath.removePrefix(rootPath).trim(File.separatorChar)
    if (rel.isNotEmpty()) {
      var accumulated = rootPath
      rel.split(File.separatorChar).filter { it.isNotEmpty() }.forEach { segment ->
        accumulated = "$accumulated${File.separator}$segment"
        crumbs.add(
          BrowseLocation.LocalFolder(
            path = accumulated,
            rootPath = rootPath,
            title = segment,
          ),
        )
      }
    }
    return crumbs
  }
}
