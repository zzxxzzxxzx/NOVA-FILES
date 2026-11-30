package com.example.core.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile

/**
 * Manages zero-permission Storage Access Framework (SAF) folder tree grants via [DocumentFile].
 * Persists URI read/write permissions safely without requiring broad storage permissions.
 */
class SafTreeAccessManager(private val context: Context) {

  fun getPersistedTrees(): List<PersistedSafTree> {
    return context.contentResolver.persistedUriPermissions.mapNotNull { permission ->
      val doc = runCatching { DocumentFile.fromTreeUri(context, permission.uri) }.getOrNull()
      val name =
        doc?.name?.takeIf { it.isNotBlank() }
          ?: permission.uri.lastPathSegment?.substringAfterLast(':')
          ?: "Authorized Folder"
      PersistedSafTree(
        uri = permission.uri,
        displayName = name,
        canRead = permission.isReadPermission && (doc?.canRead() ?: false),
        canWrite = permission.isWritePermission && (doc?.canWrite() ?: false),
        persistedAtMillis = permission.persistedTime,
      )
    }
  }

  fun resolveFolder(treeUri: Uri, folderUri: Uri?): DocumentFile? {
    val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return null
    if (folderUri == null || folderUri == treeUri) return rootDoc
    val targetDocUri = if (DocumentsContract.isDocumentUri(context, folderUri)) {
      runCatching {
        DocumentsContract.buildDocumentUriUsingTree(
          treeUri,
          DocumentsContract.getDocumentId(folderUri),
        )
      }.getOrDefault(folderUri)
    } else {
      folderUri
    }
    val direct = DocumentFile.fromTreeUri(context, targetDocUri)
    if (direct != null && direct.exists() && direct.isDirectory) return direct
    return findDocumentByUri(rootDoc, folderUri)
  }

  fun listChildren(
    treeUri: Uri,
    folderUri: Uri? = null,
    showHidden: Boolean = true,
  ): Result<List<BrowseEntry>> = runCatching {
    val targetDoc = resolveFolder(treeUri, folderUri)
      ?: throw SecurityException("Unable to access folder. Permission may have been revoked.")
    if (!targetDoc.canRead()) {
      throw SecurityException("Read access denied for ${targetDoc.name ?: "folder"}.")
    }
    val parentLabel = targetDoc.name ?: "Authorized Folder"
    targetDoc.listFiles().mapNotNull { doc ->
      val name = doc.name ?: "Unnamed"
      val hidden = name.startsWith(".")
      if (!showHidden && hidden) return@mapNotNull null
      BrowseEntry(
        uri = doc.uri,
        name = name,
        isDirectory = doc.isDirectory,
        sizeBytes = if (doc.isDirectory) 0L else doc.length().coerceAtLeast(0L),
        lastModifiedMillis = doc.lastModified().coerceAtLeast(0L),
        mimeType = doc.type,
        locationLabel = parentLabel,
        isSafDocument = true,
        treeUri = treeUri,
        parentUri = targetDoc.uri,
        localPath = null,
        isHidden = hidden,
        canRead = doc.canRead(),
        canWrite = doc.canWrite(),
      )
    }
  }

  private fun findDocumentByUri(current: DocumentFile, targetUri: Uri): DocumentFile? {
    if (current.uri == targetUri) return current
    if (!current.isDirectory) return null
    for (child in current.listFiles()) {
      if (child.uri == targetUri) return child
    }
    return null
  }

  fun persistTreePermission(uri: Uri): Result<PersistedSafTree> = runCatching {
    val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    try {
      context.contentResolver.takePersistableUriPermission(uri, rwFlags)
    } catch (_: SecurityException) {
      context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val doc = DocumentFile.fromTreeUri(context, uri)
    PersistedSafTree(
      uri = uri,
      displayName = doc?.name ?: uri.lastPathSegment ?: "Authorized Folder",
      canRead = doc?.canRead() ?: true,
      canWrite = doc?.canWrite() ?: false,
      persistedAtMillis = System.currentTimeMillis(),
    )
  }

  fun releaseTreePermission(uri: Uri): Result<Unit> = runCatching {
    val persisted = context.contentResolver.persistedUriPermissions.firstOrNull { it.uri == uri }
    var flags = 0
    if (persisted?.isReadPermission != false) flags = flags or Intent.FLAG_GRANT_READ_URI_PERMISSION
    if (persisted?.isWritePermission != false) flags = flags or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching {
      context.contentResolver.releasePersistableUriPermission(uri, flags)
    }.onFailure {
      if (persisted?.isReadPermission == true) {
        context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    }
  }
}
