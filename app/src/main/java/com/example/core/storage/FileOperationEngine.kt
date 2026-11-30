package com.example.core.storage

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.error.NovaError
import com.example.core.result.NovaResult
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class FileOperationEngine(
  private val context: Context,
  private val safManager: SafTreeAccessManager,
  private val localManager: LocalPermittedStorageManager,
  private val dispatchers: DispatcherProvider,
) {

  companion object {
    private const val STREAM_BUFFER_SIZE = 64 * 1024
    private const val MAX_SEARCH_RESULTS = 300
    private const val MAX_SEARCH_VISITED_DIRS = 500
  }

  private sealed interface TargetParent {
    data class Saf(val treeUri: Uri, val dir: DocumentFile) : TargetParent
    data class Local(val dir: File) : TargetParent
  }

  suspend fun createFolder(
    location: BrowseLocation,
    rawName: String,
  ): NovaResult<String> = withContext(dispatchers.io) {
    val validName = when (val validation = FileNameValidator.validate(rawName)) {
      is FileNameValidator.ValidationResult.Valid -> validation.sanitized
      is FileNameValidator.ValidationResult.Invalid -> {
        return@withContext NovaResult.Error(NovaError.InvalidFileName(validation.reason))
      }
    }

    val parent = resolveParent(location)
      ?: return@withContext NovaResult.Error(NovaError.StorageAccessDenied("Destination folder is not writable."))

    when (parent) {
      is TargetParent.Saf -> {
        if (!parent.dir.canWrite()) {
          return@withContext NovaResult.Error(NovaError.StorageAccessDenied("Write permission denied for ${parent.dir.name ?: "folder"}."))
        }
        val exists = parent.dir.listFiles().any { it.name.equals(validName, ignoreCase = true) }
        if (exists) {
          return@withContext NovaResult.Error(NovaError.DuplicateName(validName))
        }
        val created = parent.dir.createDirectory(validName)
        if (created != null) {
          NovaResult.Success(validName)
        } else {
          NovaResult.Error(NovaError.OperationFailed("Create Folder Failed", "Provider refused to create \"$validName\"."))
        }
      }
      is TargetParent.Local -> {
        if (!parent.dir.canWrite()) {
          return@withContext NovaResult.Error(NovaError.StorageAccessDenied("Write permission denied."))
        }
        val target = File(parent.dir, validName)
        if (target.exists()) {
          return@withContext NovaResult.Error(NovaError.DuplicateName(validName))
        }
        if (target.mkdir()) {
          NovaResult.Success(validName)
        } else {
          NovaResult.Error(NovaError.OperationFailed("Create Folder Failed", "Could not create \"$validName\"."))
        }
      }
    }
  }

  suspend fun rename(
    entry: BrowseEntry,
    rawNewName: String,
  ): NovaResult<String> = withContext(dispatchers.io) {
    val validName = when (val validation = FileNameValidator.validate(rawNewName)) {
      is FileNameValidator.ValidationResult.Valid -> validation.sanitized
      is FileNameValidator.ValidationResult.Invalid -> {
        return@withContext NovaResult.Error(NovaError.InvalidFileName(validation.reason))
      }
    }
    if (validName == entry.name) return@withContext NovaResult.Success(validName)

    if (entry.isSafDocument) {
      val doc = resolveDocumentForEntry(entry)
        ?: return@withContext NovaResult.Error(NovaError.InvalidUri())
      if (!doc.canWrite()) {
        return@withContext NovaResult.Error(NovaError.StorageAccessDenied("Write access denied for ${entry.name}."))
      }
      val parentDoc = doc.parentFile
        ?: entry.parentUri?.let { pUri -> entry.treeUri?.let { tUri -> safManager.resolveFolder(tUri, pUri) } }
      val siblingExists = parentDoc?.listFiles()?.any {
        it.uri != doc.uri && it.name.equals(validName, ignoreCase = true)
      } == true
      if (siblingExists) {
        return@withContext NovaResult.Error(NovaError.DuplicateName(validName))
      }
      val renamed = runCatching { doc.renameTo(validName) }.getOrDefault(false)
      if (renamed) {
        NovaResult.Success(validName)
      } else {
        NovaResult.Error(NovaError.OperationFailed("Rename Failed", "Provider could not rename \"${entry.name}\"."))
      }
    } else {
      val file = entry.localPath?.let(::File)
        ?: return@withContext NovaResult.Error(NovaError.InvalidUri())
      val parent = file.parentFile
      val target = File(parent, validName)
      if (target.exists()) {
        return@withContext NovaResult.Error(NovaError.DuplicateName(validName))
      }
      if (file.renameTo(target)) {
        NovaResult.Success(validName)
      } else {
        NovaResult.Error(NovaError.OperationFailed("Rename Failed", "Could not rename \"${entry.name}\"."))
      }
    }
  }

  suspend fun delete(
    entries: List<BrowseEntry>,
    onProgress: (FileOperationProgress) -> Unit,
  ): NovaResult<Int> = withContext(dispatchers.io) {
    if (entries.isEmpty()) return@withContext NovaResult.Success(0)
    var deletedCount = 0
    val failures = mutableListOf<String>()

    try {
      entries.forEachIndexed { index, entry ->
        currentCoroutineContext().ensureActive()
        onProgress(
          FileOperationProgress(
            operationLabel = "Deleting items…",
            currentItemName = entry.name,
            completedItems = index,
            totalItems = entries.size,
          ),
        )
        val ok =
          if (entry.uri.authority == MediaStore.AUTHORITY) {
            runCatching {
              context.contentResolver.delete(entry.uri, null, null) > 0
            }.getOrDefault(false)
          } else if (entry.isSafDocument) {
            val doc = resolveDocumentForEntry(entry)
            doc != null && doc.canWrite() && deleteDocumentRecursively(doc)
          } else {
            val file = entry.localPath?.let(::File)
            file != null && deleteFileRecursively(file)
          }
        if (ok) {
          deletedCount++
        } else {
          failures.add(entry.name)
        }
      }
      if (failures.isEmpty()) {
        NovaResult.Success(deletedCount)
      } else {
        NovaResult.Error(
          NovaError.OperationFailed(
            title = if (deletedCount > 0) "Partial Delete" else "Delete Failed",
            message = "Deleted $deletedCount item(s). Could not delete: ${failures.take(3).joinToString()}",
          ),
        )
      }
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (t: Throwable) {
      NovaResult.Error(NovaError.OperationFailed("Delete Failed", t.message ?: "Unable to delete selected items."))
    }
  }

  fun createMediaStoreDeleteIntentSender(mediaUris: List<Uri>): IntentSender? {
    if (mediaUris.isEmpty()) return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      return runCatching {
        MediaStore.createDeleteRequest(context.contentResolver, mediaUris).intentSender
      }.getOrNull()
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val first = mediaUris.first()
      try {
        context.contentResolver.delete(first, null, null)
      } catch (rse: RecoverableSecurityException) {
        return rse.userAction.actionIntent.intentSender
      } catch (_: Throwable) {
      }
    }
    return null
  }

  suspend fun copy(
    entries: List<BrowseEntry>,
    destination: BrowseLocation,
    onProgress: (FileOperationProgress) -> Unit,
  ): NovaResult<Int> = withContext(dispatchers.io) {
    val destParent = resolveParent(destination)
      ?: return@withContext NovaResult.Error(NovaError.StorageAccessDenied("Destination is not writable."))

    val totalBytes = estimateTotalBytes(entries)
    if (!hasEnoughSpace(destParent, totalBytes)) {
      return@withContext NovaResult.Error(NovaError.InsufficientStorage())
    }

    var copiedCount = 0
    var bytesProcessed = 0L

    try {
      val existingNames = listSiblingNames(destParent).toMutableSet()
      entries.forEachIndexed { index, entry ->
        currentCoroutineContext().ensureActive()
        if (isSelfOrDescendantTarget(entry, destination)) {
          return@withContext NovaResult.Error(
            NovaError.OperationFailed("Invalid Destination", "Cannot copy \"${entry.name}\" into itself."),
          )
        }

        val targetName = FileNameValidator.resolveUniqueName(entry.name, existingNames, entry.isDirectory)
        existingNames.add(targetName)

        onProgress(
          FileOperationProgress(
            operationLabel = "Copying items…",
            currentItemName = targetName,
            completedItems = index,
            totalItems = entries.size,
            bytesProcessed = bytesProcessed,
            totalBytes = totalBytes,
          ),
        )

        bytesProcessed += copyEntryToDestination(
          source = entry,
          destParent = destParent,
          targetName = targetName,
          onBytesChunk = { delta ->
            bytesProcessed += delta
            onProgress(
              FileOperationProgress(
                operationLabel = "Copying items…",
                currentItemName = targetName,
                completedItems = index,
                totalItems = entries.size,
                bytesProcessed = bytesProcessed,
                totalBytes = totalBytes,
              ),
            )
          },
        )
        copiedCount++
      }
      NovaResult.Success(copiedCount)
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (se: SecurityException) {
      NovaResult.Error(NovaError.StorageAccessDenied(se.message ?: "Storage permission denied during copy."))
    } catch (io: IOException) {
      NovaResult.Error(NovaError.OperationFailed("Copy Failed", io.message ?: "I/O error while copying."))
    } catch (t: Throwable) {
      NovaResult.Error(NovaError.OperationFailed("Copy Failed", t.message ?: "Unable to complete copy."))
    }
  }

  suspend fun move(
    entries: List<BrowseEntry>,
    destination: BrowseLocation,
    onProgress: (FileOperationProgress) -> Unit,
  ): NovaResult<Int> = withContext(dispatchers.io) {
    val destParent = resolveParent(destination)
      ?: return@withContext NovaResult.Error(NovaError.StorageAccessDenied("Destination is not writable."))

    var movedCount = 0
    val totalBytes = estimateTotalBytes(entries)
    var bytesProcessed = 0L

    try {
      val existingNames = listSiblingNames(destParent).toMutableSet()
      entries.forEachIndexed { index, entry ->
        currentCoroutineContext().ensureActive()
        if (isSelfOrDescendantTarget(entry, destination)) {
          return@withContext NovaResult.Error(
            NovaError.OperationFailed("Invalid Destination", "Cannot move \"${entry.name}\" into itself."),
          )
        }

        val targetName = FileNameValidator.resolveUniqueName(entry.name, existingNames, entry.isDirectory)
        existingNames.add(targetName)

        onProgress(
          FileOperationProgress(
            operationLabel = "Moving items…",
            currentItemName = targetName,
            completedItems = index,
            totalItems = entries.size,
            bytesProcessed = bytesProcessed,
            totalBytes = totalBytes,
          ),
        )

        val nativeMoved = tryNativeMove(entry, destParent, targetName)
        if (!nativeMoved) {
          if (!hasEnoughSpace(destParent, estimateEntryBytes(entry))) {
            return@withContext NovaResult.Error(NovaError.InsufficientStorage())
          }
          bytesProcessed += copyEntryToDestination(
            source = entry,
            destParent = destParent,
            targetName = targetName,
            onBytesChunk = { delta ->
              bytesProcessed += delta
              onProgress(
                FileOperationProgress(
                  operationLabel = "Moving items…",
                  currentItemName = targetName,
                  completedItems = index,
                  totalItems = entries.size,
                  bytesProcessed = bytesProcessed,
                  totalBytes = totalBytes,
                ),
              )
            },
          )
          val deletedSource = deleteEntryInternal(entry)
          if (!deletedSource) {
            return@withContext NovaResult.Error(
              NovaError.OperationFailed(
                "Partial Move",
                "Copied \"${entry.name}\" to destination, but could not remove original.",
              ),
            )
          }
        }
        movedCount++
      }
      NovaResult.Success(movedCount)
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (se: SecurityException) {
      NovaResult.Error(NovaError.StorageAccessDenied(se.message ?: "Storage permission denied during move."))
    } catch (io: IOException) {
      NovaResult.Error(NovaError.OperationFailed("Move Failed", io.message ?: "I/O error while moving."))
    } catch (t: Throwable) {
      NovaResult.Error(NovaError.OperationFailed("Move Failed", t.message ?: "Unable to complete move."))
    }
  }

  suspend fun searchInLocation(
    location: BrowseLocation,
    query: String,
    showHidden: Boolean,
  ): NovaResult<List<BrowseEntry>> = withContext(dispatchers.io) {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return@withContext NovaResult.Success(emptyList())

    val results = mutableListOf<BrowseEntry>()

    try {
      when (location) {
        BrowseLocation.Root -> {
          for (sharedRoot in localManager.getAccessibleExternalStorageRoots()) {
            currentCoroutineContext().ensureActive()
            if (results.size >= MAX_SEARCH_RESULTS) break
            results.addAll(
              searchLocalDirectory(
                rootDir = sharedRoot.directory,
                query = trimmed,
                showHidden = showHidden,
                maxResults = MAX_SEARCH_RESULTS - results.size,
              ),
            )
          }

          if (results.size < MAX_SEARCH_RESULTS) {
            val workspaceEntries = searchLocalDirectory(
              rootDir = localManager.getWorkspaceRoot(),
              query = trimmed,
              showHidden = showHidden,
              maxResults = MAX_SEARCH_RESULTS - results.size,
            )
            results.addAll(workspaceEntries)
          }

          for (tree in safManager.getPersistedTrees()) {
            currentCoroutineContext().ensureActive()
            if (results.size >= MAX_SEARCH_RESULTS) break
            val rootDoc = DocumentFile.fromTreeUri(context, tree.uri) ?: continue
            searchSafBfs(tree.uri, rootDoc, trimmed, showHidden, results, MAX_SEARCH_RESULTS, MAX_SEARCH_VISITED_DIRS)
          }
        }
        is BrowseLocation.SafFolder -> {
          val startDoc = safManager.resolveFolder(location.treeUri, location.folderUri)
            ?: return@withContext NovaResult.Error(NovaError.StorageAccessDenied("Folder is no longer accessible."))
          searchSafBfs(location.treeUri, startDoc, trimmed, showHidden, results, MAX_SEARCH_RESULTS, MAX_SEARCH_VISITED_DIRS)
        }
        is BrowseLocation.LocalFolder -> {
          val dir = File(location.path)
          if (!dir.exists() || !dir.canRead()) {
            return@withContext NovaResult.Error(NovaError.StorageAccessDenied("Folder is not readable."))
          }
          results.addAll(
            searchLocalDirectory(dir, trimmed, showHidden, MAX_SEARCH_RESULTS),
          )
        }
      }
      NovaResult.Success(results)
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (t: Throwable) {
      NovaResult.Error(NovaError.OperationFailed("Search Error", t.message ?: "Search failed."))
    }
  }

  suspend fun inspectProperties(entry: BrowseEntry): FilePropertiesInfo = withContext(dispatchers.io) {
    val directCount = if (entry.isDirectory) {
      if (entry.isSafDocument) {
        resolveDocumentForEntry(entry)?.listFiles()?.size
      } else {
        entry.localPath?.let { File(it).listFiles()?.size }
      }
    } else {
      null
    }

    val locationText = when {
      !entry.localPath.isNullOrBlank() -> entry.localPath
      entry.locationLabel.isNotBlank() -> "${entry.locationLabel} (${entry.uri.authority ?: "SAF"})"
      else -> entry.uri.toString()
    }

    FilePropertiesInfo(
      name = entry.name,
      typeLabel = if (entry.isDirectory) "Directory" else entry.kind.label,
      isDirectory = entry.isDirectory,
      sizeBytes = entry.sizeBytes,
      lastModifiedMillis = entry.lastModifiedMillis,
      mimeType = entry.mimeType ?: if (entry.isDirectory) "inode/directory" else null,
      location = locationText,
      directChildrenCount = directCount,
      hiddenFlag = entry.isHidden,
      canRead = entry.canRead,
      canWrite = entry.canWrite,
    )
  }

  private fun resolveParent(location: BrowseLocation): TargetParent? =
    when (location) {
      BrowseLocation.Root -> null
      is BrowseLocation.SafFolder -> {
        val dir = safManager.resolveFolder(location.treeUri, location.folderUri)
        if (dir != null && dir.exists() && dir.isDirectory) TargetParent.Saf(location.treeUri, dir) else null
      }
      is BrowseLocation.LocalFolder -> {
        val dir = File(location.path)
        if (dir.exists() && dir.isDirectory) TargetParent.Local(dir) else null
      }
    }

  private fun resolveDocumentForEntry(entry: BrowseEntry): DocumentFile? {
    if (entry.treeUri != null) {
      if (entry.isDirectory) {
        val treeDoc = safManager.resolveFolder(entry.treeUri, entry.uri)
        if (treeDoc != null) return treeDoc
      }
      if (DocumentsContract.isDocumentUri(context, entry.uri)) {
        val builtUri = runCatching {
          DocumentsContract.buildDocumentUriUsingTree(
            entry.treeUri,
            DocumentsContract.getDocumentId(entry.uri),
          )
        }.getOrNull()
        if (builtUri != null) {
          val treeDoc = DocumentFile.fromTreeUri(context, builtUri)
          if (treeDoc != null && treeDoc.exists()) return treeDoc
        }
      }
      val root = DocumentFile.fromTreeUri(context, entry.treeUri)
      if (root != null) {
        val matched = findDocRecursiveByUri(root, entry.uri, depthLimit = 6)
        if (matched != null) return matched
      }
    }
    return DocumentFile.fromSingleUri(context, entry.uri)
  }

  private fun findDocRecursiveByUri(current: DocumentFile, target: Uri, depthLimit: Int): DocumentFile? {
    if (current.uri == target) return current
    if (!current.isDirectory || depthLimit <= 0) return null
    for (child in current.listFiles()) {
      if (child.uri == target) return child
      if (child.isDirectory) {
        val nested = findDocRecursiveByUri(child, target, depthLimit - 1)
        if (nested != null) return nested
      }
    }
    return null
  }

  private fun listSiblingNames(parent: TargetParent): Set<String> =
    when (parent) {
      is TargetParent.Saf -> parent.dir.listFiles().mapNotNull { it.name }.toSet()
      is TargetParent.Local -> parent.dir.listFiles()?.map { it.name }?.toSet() ?: emptySet()
    }

  private suspend fun copyEntryToDestination(
    source: BrowseEntry,
    destParent: TargetParent,
    targetName: String,
    onBytesChunk: (Long) -> Unit,
  ): Long {
    currentCoroutineContext().ensureActive()
    if (source.isDirectory) {
      val createdDirParent: TargetParent = when (destParent) {
        is TargetParent.Saf -> {
          val newDir = destParent.dir.createDirectory(targetName)
            ?: throw IOException("Could not create directory $targetName")
          TargetParent.Saf(destParent.treeUri, newDir)
        }
        is TargetParent.Local -> {
          val newDir = File(destParent.dir, targetName)
          if (!newDir.mkdirs() && !newDir.isDirectory) {
            throw IOException("Could not create directory $targetName")
          }
          TargetParent.Local(newDir)
        }
      }
      val children = listChildrenForEntry(source)
      var totalCopied = 0L
      for (child in children) {
        totalCopied += copyEntryToDestination(child, createdDirParent, child.name, onBytesChunk)
      }
      return totalCopied
    } else {
      val mime = source.mimeType ?: "application/octet-stream"
      val outStream = when (destParent) {
        is TargetParent.Saf -> {
          val destFile = destParent.dir.createFile(mime, targetName)
            ?: throw IOException("Could not create file $targetName")
          context.contentResolver.openOutputStream(destFile.uri)
            ?: throw IOException("Unable to open output stream for $targetName")
        }
        is TargetParent.Local -> {
          File(destParent.dir, targetName).outputStream()
        }
      }
      val inStream = if (source.isSafDocument) {
        context.contentResolver.openInputStream(source.uri)
      } else {
        source.localPath?.let(::File)?.inputStream()
      } ?: throw IOException("Unable to open input stream for ${source.name}")

      var copiedForFile = 0L
      inStream.use { input ->
        outStream.use { output ->
          val buffer = ByteArray(STREAM_BUFFER_SIZE)
          while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            copiedForFile += read
            onBytesChunk(read.toLong())
          }
          output.flush()
        }
      }
      return copiedForFile
    }
  }

  private fun listChildrenForEntry(entry: BrowseEntry): List<BrowseEntry> {
    if (!entry.isDirectory) return emptyList()
    return if (entry.isSafDocument) {
      val tree = entry.treeUri ?: entry.uri
      safManager.listChildren(tree, entry.uri).getOrDefault(emptyList())
    } else {
      val path = entry.localPath ?: return emptyList()
      localManager.listDirectory(path, showHidden = true).getOrDefault(emptyList())
    }
  }

  private fun tryNativeMove(
    source: BrowseEntry,
    destParent: TargetParent,
    targetName: String,
  ): Boolean {
    if (!source.isSafDocument && destParent is TargetParent.Local) {
      val srcFile = source.localPath?.let(::File) ?: return false
      val dstFile = File(destParent.dir, targetName)
      if (!dstFile.exists() && srcFile.renameTo(dstFile)) {
        return true
      }
    }
    if (source.isSafDocument && destParent is TargetParent.Saf && source.name == targetName) {
      val srcDoc = resolveDocumentForEntry(source) ?: return false
      val srcParentUri = srcDoc.parentFile?.uri ?: source.parentUri ?: return false
      if (srcParentUri == destParent.dir.uri) return false
      if (source.uri.authority != destParent.dir.uri.authority) return false
      return runCatching {
        DocumentsContract.moveDocument(
          context.contentResolver,
          srcDoc.uri,
          srcParentUri,
          destParent.dir.uri,
        ) != null
      }.getOrDefault(false)
    }
    return false
  }

  private fun deleteEntryInternal(entry: BrowseEntry): Boolean =
    if (entry.isSafDocument) {
      val doc = resolveDocumentForEntry(entry)
      doc != null && deleteDocumentRecursively(doc)
    } else {
      val file = entry.localPath?.let(::File)
      file != null && deleteFileRecursively(file)
    }

  private suspend fun searchSafBfs(
    treeUri: Uri,
    startDoc: DocumentFile,
    query: String,
    showHidden: Boolean,
    out: MutableList<BrowseEntry>,
    maxResults: Int,
    maxVisitedDirs: Int,
  ) {
    val queue = ArrayDeque<DocumentFile>()
    queue.add(startDoc)
    var visited = 0
    while (queue.isNotEmpty() && out.size < maxResults && visited < maxVisitedDirs) {
      currentCoroutineContext().ensureActive()
      val current = queue.removeFirst()
      visited++
      val parentName = current.name ?: "Authorized Folder"
      val children = runCatching { current.listFiles() }.getOrNull() ?: continue
      for (child in children) {
        val name = child.name ?: continue
        val hidden = name.startsWith(".")
        if (!showHidden && hidden) continue
        if (name.contains(query, ignoreCase = true)) {
          out.add(
            BrowseEntry(
              uri = child.uri,
              name = name,
              isDirectory = child.isDirectory,
              sizeBytes = if (child.isDirectory) 0L else child.length().coerceAtLeast(0L),
              lastModifiedMillis = child.lastModified().coerceAtLeast(0L),
              mimeType = child.type,
              locationLabel = parentName,
              isSafDocument = true,
              treeUri = treeUri,
              parentUri = current.uri,
              isHidden = hidden,
              canRead = child.canRead(),
              canWrite = child.canWrite(),
            ),
          )
          if (out.size >= maxResults) break
        }
        if (child.isDirectory && queue.size < maxVisitedDirs) {
          queue.add(child)
        }
      }
    }
  }

  private suspend fun searchLocalDirectory(
    rootDir: File,
    query: String,
    showHidden: Boolean,
    maxResults: Int,
  ): List<BrowseEntry> {
    val out = mutableListOf<BrowseEntry>()
    val queue = ArrayDeque<File>()
    queue.add(rootDir)
    var visited = 0
    while (queue.isNotEmpty() && out.size < maxResults && visited < MAX_SEARCH_VISITED_DIRS) {
      currentCoroutineContext().ensureActive()
      val current = queue.removeFirst()
      if (localManager.isRestrictedAndroidPath(current)) continue
      visited++
      val children = current.listFiles() ?: continue
      for (child in children) {
        val hidden = child.isHidden || child.name.startsWith(".")
        if (!showHidden && hidden) continue
        if (child.isDirectory && localManager.isRestrictedAndroidPath(child)) continue
        if (child.name.contains(query, ignoreCase = true)) {
          out.add(localManager.fileToBrowseEntry(child))
          if (out.size >= maxResults) break
        }
        if (child.isDirectory && queue.size < MAX_SEARCH_VISITED_DIRS) {
          queue.add(child)
        }
      }
    }
    return out
  }

  private fun deleteDocumentRecursively(doc: DocumentFile): Boolean {
    if (doc.isDirectory) {
      for (child in doc.listFiles()) {
        if (!deleteDocumentRecursively(child)) return false
      }
    }
    return doc.delete()
  }

  private fun deleteFileRecursively(file: File): Boolean {
    if (file.isDirectory) {
      file.listFiles()?.forEach { child ->
        if (!deleteFileRecursively(child)) return false
      }
    }
    return file.delete()
  }

  private fun estimateTotalBytes(entries: List<BrowseEntry>): Long =
    entries.sumOf { estimateEntryBytes(it) }

  private fun estimateEntryBytes(entry: BrowseEntry): Long {
    if (!entry.isDirectory) return entry.sizeBytes.coerceAtLeast(0L)
    return listChildrenForEntry(entry).sumOf { estimateEntryBytes(it) }
  }

  private fun hasEnoughSpace(destParent: TargetParent, requiredBytes: Long): Boolean {
    if (requiredBytes <= 0L) return true
    val statDir = when (destParent) {
      is TargetParent.Local -> destParent.dir
      is TargetParent.Saf -> Environment.getDataDirectory()
    }
    return runCatching {
      val stat = StatFs(statDir.path)
      stat.availableBytes > requiredBytes
    }.getOrDefault(true)
  }

  private fun isSelfOrDescendantTarget(source: BrowseEntry, destination: BrowseLocation): Boolean {
    if (!source.isDirectory) return false
    return when (destination) {
      BrowseLocation.Root -> false
      is BrowseLocation.SafFolder -> {
        source.isSafDocument && source.uri == destination.folderUri
      }
      is BrowseLocation.LocalFolder -> {
        val srcPath = source.localPath ?: return false
        destination.path == srcPath || destination.path.startsWith("$srcPath${File.separator}")
      }
    }
  }
}
