package com.example.core.trash

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.documentfile.provider.DocumentFile
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.favorites.PersistedEntryRecord
import com.example.core.favorites.toPersistedRecord
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseEntryKind
import com.example.core.storage.LocalPermittedStorageManager
import com.example.core.storage.SafTreeAccessManager
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.trashDataStore by preferencesDataStore(
  name = "nova_trash",
  corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

interface TrashRepository {
  val trashItems: StateFlow<List<TrashItem>>
  val isLoading: StateFlow<Boolean>
  val errorMessage: StateFlow<String?>

  suspend fun awaitLoaded()
  suspend fun refresh()
  suspend fun moveToTrash(entries: List<BrowseEntry>): MoveToTrashOutcome
  suspend fun completeMediaStoreTrashConsent(entries: List<BrowseEntry>, confirmed: Boolean): Int
  suspend fun restoreItems(
    items: List<TrashItem>,
    conflictResolution: RestoreConflictResolution? = null,
    recreateMissingParents: Boolean = false,
  ): RestoreOutcome

  suspend fun completeMediaStoreRestoreConsent(items: List<TrashItem>, confirmed: Boolean): Int
  suspend fun permanentlyDelete(items: List<TrashItem>): PermanentDeleteOutcome
  suspend fun emptyTrash(): PermanentDeleteOutcome
  suspend fun completeMediaStorePermanentDeleteConsent(items: List<TrashItem>, confirmed: Boolean): Int
  fun vaultRootPath(): String
}

class DataStoreTrashRepository(
  private val context: Context,
  private val safManager: SafTreeAccessManager,
  private val localManager: LocalPermittedStorageManager,
  private val dispatchers: DispatcherProvider,
) : TrashRepository {

  private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
  private val mutex = Mutex()
  private val json = Json { ignoreUnknownKeys = true }
  private val recordsKey = stringPreferencesKey("trash_records_json")

  @Volatile
  private var loadedFromStore = false
  private var cachedRecords: List<TrashRecord> = emptyList()

  private val _trashItems = MutableStateFlow<List<TrashItem>>(emptyList())
  override val trashItems: StateFlow<List<TrashItem>> = _trashItems.asStateFlow()

  private val _isLoading = MutableStateFlow(true)
  override val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

  private val _errorMessage = MutableStateFlow<String?>(null)
  override val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

  private val vaultRoot: File
    get() = File(context.filesDir, VAULT_DIR_NAME).apply {
      if (!exists()) mkdirs()
    }

  init {
    scope.launch {
      try {
        awaitLoaded()
        refresh()
      } finally {
        _isLoading.value = false
      }
    }
  }

  override fun vaultRootPath(): String = vaultRoot.absolutePath

  override suspend fun awaitLoaded() {
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
      }
      _isLoading.value = false
    }
  }

  override suspend fun refresh() {
    withContext(dispatchers.io) {
      _isLoading.value = true
      try {
        mutex.withLock {
          ensureLoadedLocked()
          reconcileAndPublishLocked()
        }
        _errorMessage.value = null
      } catch (t: Throwable) {
        _errorMessage.value = t.message ?: "Unable to load Trash items."
      } finally {
        _isLoading.value = false
      }
    }
  }

  override suspend fun moveToTrash(entries: List<BrowseEntry>): MoveToTrashOutcome =
    withContext(dispatchers.io) {
      if (entries.isEmpty()) return@withContext MoveToTrashOutcome()

      val trashedEntries = mutableListOf<BrowseEntry>()
      val mediaEntriesNeedingConsent = mutableListOf<BrowseEntry>()
      val unsupportedCandidates = mutableListOf<UnsupportedTrashCandidate>()
      val failedMessages = mutableListOf<String>()

      mutex.withLock {
        ensureLoadedLocked()
        val updatedRecords = cachedRecords.toMutableList()
        val now = System.currentTimeMillis()

        for (entry in entries) {
          when {
            entry.uri.authority == MediaStore.AUTHORITY -> {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                mediaEntriesNeedingConsent += entry
              } else {
                val localFile = entry.localPath?.let { File(it) }
                if (localFile != null &&
                  localFile.exists() &&
                  !localManager.isRestrictedAndroidPath(localFile) &&
                  isLocalWritable(localFile)
                ) {
                  when (val outcome = moveLocalToVaultLocked(entry, localFile, now)) {
                    is LocalTrashStep.Success -> {
                      runCatching { context.contentResolver.delete(entry.uri, null, null) }
                      updatedRecords.add(0, outcome.record)
                      trashedEntries += entry
                    }
                    is LocalTrashStep.Unsupported -> {
                      unsupportedCandidates += UnsupportedTrashCandidate(entry, outcome.reason)
                    }
                    is LocalTrashStep.Failed -> {
                      failedMessages += outcome.reason
                    }
                  }
                } else {
                  unsupportedCandidates += UnsupportedTrashCandidate(
                    entry = entry,
                    reason = "Android ${Build.VERSION.RELEASE} scoped MediaStore does not support reversible Trash for \"${entry.name}\".",
                  )
                }
              }
            }

            entry.isSafDocument -> {
              when (val outcome = moveSafToVaultLocked(entry, now)) {
                is SafTrashStep.Success -> {
                  updatedRecords.add(0, outcome.record)
                  trashedEntries += entry
                }
                is SafTrashStep.Unsupported -> {
                  unsupportedCandidates += UnsupportedTrashCandidate(entry, outcome.reason)
                }
                is SafTrashStep.Failed -> {
                  failedMessages += outcome.reason
                }
              }
            }

            else -> {
              val sourceFile = entry.localPath?.let { File(it) }
                ?: entry.uri.path?.takeIf { entry.uri.scheme == "file" }?.let { File(it) }
              if (sourceFile == null) {
                unsupportedCandidates += UnsupportedTrashCandidate(
                  entry = entry,
                  reason = "\"${entry.name}\" has no local filesystem path or SAF tree permission.",
                )
              } else {
                when (val outcome = moveLocalToVaultLocked(entry, sourceFile, now)) {
                  is LocalTrashStep.Success -> {
                    updatedRecords.add(0, outcome.record)
                    trashedEntries += entry
                    scanMediaPathIfShared(sourceFile.absolutePath)
                  }
                  is LocalTrashStep.Unsupported -> {
                    unsupportedCandidates += UnsupportedTrashCandidate(entry, outcome.reason)
                  }
                  is LocalTrashStep.Failed -> {
                    failedMessages += outcome.reason
                  }
                }
              }
            }
          }
        }

        if (trashedEntries.isNotEmpty()) {
          saveRecordsLocked(updatedRecords)
          reconcileAndPublishLocked()
        }
      }

      var consentIntent: IntentSender? = null
      val pendingMediaEntries = if (mediaEntriesNeedingConsent.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
          MediaStore.createTrashRequest(
            context.contentResolver,
            mediaEntriesNeedingConsent.map { it.uri },
            true,
          ).intentSender
        }.onFailure { err ->
          mediaEntriesNeedingConsent.forEach { e ->
            unsupportedCandidates += UnsupportedTrashCandidate(
              entry = e,
              reason = err.message ?: "System MediaStore Trash request could not be created.",
            )
          }
        }.getOrNull()
      } else {
        null
      }
      consentIntent = pendingMediaEntries

      MoveToTrashOutcome(
        trashedEntries = trashedEntries,
        mediaStoreConsentIntent = consentIntent,
        mediaStorePendingEntries = if (consentIntent != null) mediaEntriesNeedingConsent else emptyList(),
        unsupportedCandidates = unsupportedCandidates,
        failedMessages = failedMessages,
      )
    }

  override suspend fun completeMediaStoreTrashConsent(entries: List<BrowseEntry>, confirmed: Boolean): Int =
    withContext(dispatchers.io) {
      if (!confirmed || entries.isEmpty()) return@withContext 0
      val now = System.currentTimeMillis()
      mutex.withLock {
        ensureLoadedLocked()
        val updated = cachedRecords.toMutableList()
        val existingUris = updated.mapNotNull { it.mediaStoreUriString }.toMutableSet()
        var added = 0
        for (entry in entries) {
          val uriStr = entry.uri.toString()
          if (existingUris.add(uriStr)) {
            updated.add(
              0,
              TrashRecord(
                id = UUID.randomUUID().toString(),
                backend = TrashBackend.MEDIA_STORE_NATIVE,
                originalEntry = entry.toPersistedRecord(now),
                mediaStoreUriString = uriStr,
                originalParentPath = entry.localPath?.let { File(it).parent },
                originalLocationLabel = entry.locationLabel.ifBlank { "Device Media" },
                trashedAtMillis = now,
                totalSizeBytes = entry.sizeBytes.coerceAtLeast(0L),
                itemCount = 1,
                supportsSafMove = false,
              ),
            )
            added++
          }
        }
        saveRecordsLocked(updated)
        reconcileAndPublishLocked()
        added
      }
    }

  override suspend fun restoreItems(
    items: List<TrashItem>,
    conflictResolution: RestoreConflictResolution?,
    recreateMissingParents: Boolean,
  ): RestoreOutcome = withContext(dispatchers.io) {
    if (items.isEmpty()) return@withContext RestoreOutcome()

    val restoredItems = mutableListOf<TrashItem>()
    val restoredEntries = mutableListOf<BrowseEntry>()
    val conflicts = mutableListOf<RestoreConflict>()
    val missingParents = mutableListOf<MissingRestoreParent>()
    val mediaPending = mutableListOf<TrashItem>()
    val failedReasons = mutableListOf<String>()

    mutex.withLock {
      ensureLoadedLocked()
      val remainingRecords = cachedRecords.toMutableList()
      val pathsToMediaScan = mutableListOf<String>()

      for (item in items) {
        when (item.backend) {
          TrashBackend.MEDIA_STORE_NATIVE -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
              mediaPending += item
            } else {
              failedReasons += "MediaStore Trash restore requires Android 11 or newer."
            }
          }

          TrashBackend.LOCAL_VAULT -> {
            when (val res = restoreLocalVaultItem(item, conflictResolution, recreateMissingParents)) {
              is SingleRestoreStep.Restored -> {
                restoredItems += item
                restoredEntries += res.restoredEntry
                remainingRecords.removeAll { it.id == item.id }
                deleteVaultDirectory(item.record)
                res.restoredEntry.localPath?.let { pathsToMediaScan += it }
              }
              is SingleRestoreStep.Conflict -> conflicts += res.conflict
              is SingleRestoreStep.MissingParent -> missingParents += res.missing
              is SingleRestoreStep.Cancelled -> Unit
              is SingleRestoreStep.Failed -> failedReasons += res.reason
            }
          }

          TrashBackend.SAF_VAULT -> {
            when (val res = restoreSafVaultItem(item, conflictResolution, recreateMissingParents)) {
              is SingleRestoreStep.Restored -> {
                restoredItems += item
                restoredEntries += res.restoredEntry
                remainingRecords.removeAll { it.id == item.id }
                deleteVaultDirectory(item.record)
              }
              is SingleRestoreStep.Conflict -> conflicts += res.conflict
              is SingleRestoreStep.MissingParent -> missingParents += res.missing
              is SingleRestoreStep.Cancelled -> Unit
              is SingleRestoreStep.Failed -> failedReasons += res.reason
            }
          }
        }
      }

      if (restoredItems.isNotEmpty()) {
        saveRecordsLocked(remainingRecords)
        reconcileAndPublishLocked()
      }

      if (pathsToMediaScan.isNotEmpty()) {
        MediaScannerConnection.scanFile(context, pathsToMediaScan.toTypedArray(), null, null)
      }
    }

    val mediaConsent = if (mediaPending.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      runCatching {
        MediaStore.createTrashRequest(
          context.contentResolver,
          mediaPending.mapNotNull { item ->
            item.record.mediaStoreUriString?.let { Uri.parse(it) } ?: item.entry.uri
          },
          false,
        ).intentSender
      }.onFailure { err ->
        failedReasons += err.message ?: "Unable to launch MediaStore restore confirmation."
      }.getOrNull()
    } else {
      null
    }

    RestoreOutcome(
      restoredItems = restoredItems,
      restoredEntries = restoredEntries,
      conflicts = conflicts,
      missingParents = missingParents,
      mediaStoreConsentIntent = mediaConsent,
      mediaStorePendingItems = if (mediaConsent != null) mediaPending else emptyList(),
      failedReasons = failedReasons,
    )
  }

  override suspend fun completeMediaStoreRestoreConsent(items: List<TrashItem>, confirmed: Boolean): Int =
    withContext(dispatchers.io) {
      if (!confirmed || items.isEmpty()) return@withContext 0
      val ids = items.map { it.id }.toSet()
      val uris = items.mapNotNull { it.record.mediaStoreUriString }.toSet()
      mutex.withLock {
        ensureLoadedLocked()
        val updated = cachedRecords.filterNot { it.id in ids || it.mediaStoreUriString in uris }
        saveRecordsLocked(updated)
        reconcileAndPublishLocked()
      }
      items.size
    }

  override suspend fun permanentlyDelete(items: List<TrashItem>): PermanentDeleteOutcome =
    withContext(dispatchers.io) {
      if (items.isEmpty()) return@withContext PermanentDeleteOutcome()

      val deletedItems = mutableListOf<TrashItem>()
      val mediaPending = mutableListOf<TrashItem>()
      val failedReasons = mutableListOf<String>()

      mutex.withLock {
        ensureLoadedLocked()
        val remaining = cachedRecords.toMutableList()
        for (item in items) {
          when (item.backend) {
            TrashBackend.MEDIA_STORE_NATIVE -> {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                mediaPending += item
              } else {
                val uri = item.record.mediaStoreUriString?.let { Uri.parse(it) } ?: item.entry.uri
                val rows = runCatching { context.contentResolver.delete(uri, null, null) }.getOrDefault(0)
                if (rows > 0) {
                  deletedItems += item
                  remaining.removeAll { it.id == item.id }
                } else {
                  failedReasons += "Unable to permanently delete \"${item.entry.name}\"."
                }
              }
            }
            TrashBackend.LOCAL_VAULT,
            TrashBackend.SAF_VAULT -> {
              deleteVaultDirectory(item.record)
              remaining.removeAll { it.id == item.id }
              deletedItems += item
            }
          }
        }
        if (deletedItems.isNotEmpty()) {
          saveRecordsLocked(remaining)
          reconcileAndPublishLocked()
        }
      }

      val deleteSender = if (mediaPending.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
          MediaStore.createDeleteRequest(
            context.contentResolver,
            mediaPending.mapNotNull { item ->
              item.record.mediaStoreUriString?.let { Uri.parse(it) } ?: item.entry.uri
            },
          ).intentSender
        }.onFailure { err ->
          failedReasons += err.message ?: "Unable to launch MediaStore delete request."
        }.getOrNull()
      } else {
        null
      }

      PermanentDeleteOutcome(
        deletedItems = deletedItems,
        mediaStoreConsentIntent = deleteSender,
        mediaStorePendingItems = if (deleteSender != null) mediaPending else emptyList(),
        failedReasons = failedReasons,
      )
    }

  override suspend fun emptyTrash(): PermanentDeleteOutcome {
    awaitLoaded()
    return permanentlyDelete(_trashItems.value)
  }

  override suspend fun completeMediaStorePermanentDeleteConsent(items: List<TrashItem>, confirmed: Boolean): Int =
    withContext(dispatchers.io) {
      if (!confirmed || items.isEmpty()) return@withContext 0
      val ids = items.map { it.id }.toSet()
      val uris = items.mapNotNull { it.record.mediaStoreUriString }.toSet()
      mutex.withLock {
        ensureLoadedLocked()
        val updated = cachedRecords.filterNot { it.id in ids || it.mediaStoreUriString in uris }
        saveRecordsLocked(updated)
        reconcileAndPublishLocked()
      }
      items.size
    }

  // --- Internal Local Vault Operations ---

  private fun moveLocalToVaultLocked(
    entry: BrowseEntry,
    sourceFile: File,
    now: Long,
  ): LocalTrashStep {
    if (!sourceFile.exists()) {
      return LocalTrashStep.Failed("\"${entry.name}\" no longer exists.")
    }
    if (localManager.isRestrictedAndroidPath(sourceFile)) {
      return LocalTrashStep.Unsupported("Protected Android OS directory cannot be moved to Trash.")
    }
    val vaultPath = vaultRoot.absolutePath
    val sourceAbs = sourceFile.absolutePath
    if (sourceAbs == vaultPath || sourceAbs.startsWith("$vaultPath/")) {
      return LocalTrashStep.Unsupported("Item is already inside NOVA Trash storage.")
    }
    if (!isLocalWritable(sourceFile)) {
      return LocalTrashStep.Unsupported("\"${entry.name}\" is read-only and cannot be moved safely to Trash.")
    }

    val (totalBytes, itemCount) = measureLocalTree(sourceFile)
    val id = UUID.randomUUID().toString()
    val itemVaultDir = File(vaultRoot, id)
    if (!itemVaultDir.mkdirs()) {
      return LocalTrashStep.Failed("Unable to prepare Trash storage for \"${entry.name}\".")
    }
    val payloadTarget = File(itemVaultDir, sourceFile.name)

    // Attempt atomic rename first (succeeds when source and vault share filesystem mount)
    val renamedDirectly = runCatching { sourceFile.renameTo(payloadTarget) }.getOrDefault(false)
    if (!renamedDirectly) {
      val usable = vaultRoot.usableSpace
      if (usable in 1L until (totalBytes + SPACE_SAFETY_BUFFER_BYTES)) {
        itemVaultDir.deleteRecursively()
        return LocalTrashStep.Unsupported(
          "Not enough internal free space to safely move \"${entry.name}\" to Trash.",
        )
      }
      val copied = copyLocalTreeVerified(sourceFile, payloadTarget)
      if (!copied) {
        itemVaultDir.deleteRecursively()
        return LocalTrashStep.Failed("Failed to preserve \"${entry.name}\" safely in Trash; original was left untouched.")
      }
      val deleted = sourceFile.deleteRecursively()
      if (!deleted || sourceFile.exists()) {
        // Never leave partial/uncertain trash copy if original couldn't be removed
        itemVaultDir.deleteRecursively()
        return LocalTrashStep.Unsupported(
          "Could not remove original \"${entry.name}\" after backup; check folder permissions.",
        )
      }
    }

    val parentPath = sourceFile.parentFile?.absolutePath ?: entry.locationLabel
    val record = TrashRecord(
      id = id,
      backend = TrashBackend.LOCAL_VAULT,
      originalEntry = entry.toPersistedRecord(now),
      vaultDirName = id,
      payloadName = sourceFile.name,
      originalParentPath = parentPath,
      originalLocationLabel = entry.locationLabel.ifBlank { parentPath },
      trashedAtMillis = now,
      totalSizeBytes = totalBytes,
      itemCount = itemCount,
    )
    return LocalTrashStep.Success(record)
  }

  private fun restoreLocalVaultItem(
    item: TrashItem,
    conflictResolution: RestoreConflictResolution?,
    recreateMissingParents: Boolean,
  ): SingleRestoreStep {
    val payload = resolveVaultPayload(item.record)
      ?: return SingleRestoreStep.Failed("Trash backup for \"${item.entry.name}\" is missing or corrupted.")

    val parentPath = item.record.originalParentPath?.takeIf { it.isNotBlank() }
      ?: item.entry.localPath?.let { File(it).parent }
      ?: localManager.getWorkspaceRoot().absolutePath

    val parentDir = File(parentPath)
    if (localManager.isRestrictedAndroidPath(parentDir)) {
      return SingleRestoreStep.Failed("Original directory \"$parentPath\" is protected by Android OS.")
    }

    if (!parentDir.exists()) {
      if (!recreateMissingParents) {
        return SingleRestoreStep.MissingParent(MissingRestoreParent(item, parentPath))
      }
      if (!parentDir.mkdirs() && !parentDir.exists()) {
        return SingleRestoreStep.Failed("Unable to recreate original folder \"$parentPath\".")
      }
    }

    if (!parentDir.isDirectory || !parentDir.canWrite()) {
      return SingleRestoreStep.Failed("Original folder \"$parentPath\" is not writable.")
    }

    val desiredName = item.record.payloadName ?: item.entry.name
    var targetFile = File(parentDir, desiredName)
    var stagingReplaceBackup: File? = null

    if (targetFile.exists()) {
      when (conflictResolution) {
        null -> {
          return SingleRestoreStep.Conflict(
            RestoreConflict(
              item = item,
              targetName = desiredName,
              destinationLabel = parentDir.absolutePath,
            ),
          )
        }
        RestoreConflictResolution.CANCEL -> return SingleRestoreStep.Cancelled
        RestoreConflictResolution.RENAME -> {
          targetFile = uniqueLocalTarget(parentDir, desiredName, payload.isDirectory)
        }
        RestoreConflictResolution.REPLACE -> {
          val backup = File(parentDir, ".nova_restore_backup_${UUID.randomUUID().toString().take(8)}")
          val movedAside = runCatching { targetFile.renameTo(backup) }.getOrDefault(false)
          if (movedAside) {
            stagingReplaceBackup = backup
          } else {
            val removedExisting = targetFile.deleteRecursively()
            if (!removedExisting && targetFile.exists()) {
              return SingleRestoreStep.Failed("Could not replace existing \"${targetFile.name}\".")
            }
          }
        }
      }
    }

    val restoredOk = copyLocalTreeVerified(payload, targetFile)
    if (!restoredOk) {
      targetFile.deleteRecursively()
      stagingReplaceBackup?.let { backup ->
        runCatching { backup.renameTo(targetFile) }
      }
      return SingleRestoreStep.Failed("Failed to restore \"${item.entry.name}\" to \"$parentPath\". Trash copy kept safe.")
    }

    stagingReplaceBackup?.deleteRecursively()
    val restoredEntry = localManager.fileToBrowseEntry(targetFile)
    return SingleRestoreStep.Restored(restoredEntry)
  }

  // --- Internal SAF Vault Operations ---

  private fun moveSafToVaultLocked(
    entry: BrowseEntry,
    now: Long,
  ): SafTrashStep {
    val treeUri = entry.treeUri
      ?: return SafTrashStep.Unsupported("\"${entry.name}\" has no persisted SAF tree reference.")
    if (!isTreePersisted(treeUri)) {
      return SafTrashStep.Unsupported("SAF permission for \"${entry.name}\" is no longer active.")
    }

    val doc = resolveSafDocument(entry.uri, treeUri, entry.isDirectory)
      ?: return SafTrashStep.Failed("\"${entry.name}\" could not be located in its SAF folder.")
    if (!doc.canRead()) {
      return SafTrashStep.Unsupported("\"${entry.name}\" is not readable.")
    }
    if (!doc.canWrite()) {
      return SafTrashStep.Unsupported("SAF provider marks \"${entry.name}\" as read-only.")
    }

    val flags = queryDocumentFlags(entry.uri)
    val supportsDeleteFlag = flags == null ||
      (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0 ||
      (flags and DocumentsContract.Document.FLAG_SUPPORTS_REMOVE) != 0
    if (!supportsDeleteFlag) {
      return SafTrashStep.Unsupported("This SAF document provider does not allow deleting \"${entry.name}\".")
    }
    val supportsMoveFlag = flags != null && (flags and DocumentsContract.Document.FLAG_SUPPORTS_MOVE) != 0

    val (totalBytes, itemCount) = measureSafTree(doc)
    val usable = vaultRoot.usableSpace
    if (usable in 1L until (totalBytes + SPACE_SAFETY_BUFFER_BYTES)) {
      return SafTrashStep.Unsupported(
        "Insufficient internal space to safely back up SAF item \"${entry.name}\" into Trash.",
      )
    }

    val id = UUID.randomUUID().toString()
    val itemVaultDir = File(vaultRoot, id)
    if (!itemVaultDir.mkdirs()) {
      return SafTrashStep.Failed("Unable to create Trash directory for \"${entry.name}\".")
    }

    val safeName = doc.name?.takeIf { it.isNotBlank() } ?: entry.name
    val payloadTarget = File(itemVaultDir, safeName)
    val copied = copySafToLocalVerified(doc, payloadTarget)
    if (!copied) {
      itemVaultDir.deleteRecursively()
      return SafTrashStep.Failed("Could not back up SAF item \"${entry.name}\" into Trash; original left intact.")
    }

    val deleted = deleteDocumentRecursively(doc)
    if (!deleted || doc.exists()) {
      itemVaultDir.deleteRecursively()
      return SafTrashStep.Unsupported("SAF provider refused deletion of \"${entry.name}\" after backup.")
    }

    val record = TrashRecord(
      id = id,
      backend = TrashBackend.SAF_VAULT,
      originalEntry = entry.toPersistedRecord(now),
      vaultDirName = id,
      payloadName = safeName,
      originalParentUriString = entry.parentUri?.toString(),
      originalTreeUriString = treeUri.toString(),
      originalLocationLabel = entry.locationLabel.ifBlank { "SAF Folder" },
      trashedAtMillis = now,
      totalSizeBytes = totalBytes,
      itemCount = itemCount,
      supportsSafMove = supportsMoveFlag,
    )
    return SafTrashStep.Success(record)
  }

  private fun restoreSafVaultItem(
    item: TrashItem,
    conflictResolution: RestoreConflictResolution?,
    recreateMissingParents: Boolean,
  ): SingleRestoreStep {
    val payload = resolveVaultPayload(item.record)
      ?: return SingleRestoreStep.Failed("Trash backup for \"${item.entry.name}\" is missing or corrupted.")

    val treeUriStr = item.record.originalTreeUriString
      ?: return SingleRestoreStep.Failed("Missing SAF tree reference for \"${item.entry.name}\".")
    val treeUri = Uri.parse(treeUriStr)
    if (!isTreePersisted(treeUri)) {
      return SingleRestoreStep.Failed(
        "SAF permission for \"${item.originalLocation}\" was revoked. Re-authorize the folder in Browse first.",
      )
    }

    val treeRoot: DocumentFile = DocumentFile.fromTreeUri(context, treeUri)
      ?: return SingleRestoreStep.Failed("Authorized SAF root is currently unavailable.")

    val parentUri = item.record.originalParentUriString?.let { Uri.parse(it) }
    val resolvedParent: DocumentFile? = parentUri?.let { resolveSafDocument(it, treeUri, isDirectory = true) }?.takeIf { it.exists() && it.isDirectory }
    val targetParent: DocumentFile = when {
      resolvedParent != null -> resolvedParent
      !recreateMissingParents -> {
        return SingleRestoreStep.MissingParent(
          MissingRestoreParent(item, "${item.originalLocation} (will restore to authorized SAF root)"),
        )
      }
      else -> treeRoot
    }

    if (!targetParent.canWrite()) {
      return SingleRestoreStep.Failed("Target SAF folder \"${targetParent.name ?: item.originalLocation}\" is read-only.")
    }

    val desiredName = item.record.payloadName ?: item.entry.name
    val existing = targetParent.findFile(desiredName)
    var effectiveName = desiredName

    if (existing != null && existing.exists()) {
      when (conflictResolution) {
        null -> {
          return SingleRestoreStep.Conflict(
            RestoreConflict(
              item = item,
              targetName = desiredName,
              destinationLabel = targetParent.name ?: item.originalLocation,
            ),
          )
        }
        RestoreConflictResolution.CANCEL -> return SingleRestoreStep.Cancelled
        RestoreConflictResolution.RENAME -> {
          effectiveName = uniqueSafName(targetParent, desiredName, payload.isDirectory)
        }
        RestoreConflictResolution.REPLACE -> {
          val deletedExisting = deleteDocumentRecursively(existing)
          if (!deletedExisting) {
            return SingleRestoreStep.Failed("Unable to replace existing \"$desiredName\" in SAF folder.")
          }
        }
      }
    }

    val restoredDoc = copyLocalToSafVerified(
      localSource = payload,
      targetParent = targetParent,
      targetName = effectiveName,
      mimeHint = item.entry.mimeType,
    ) ?: return SingleRestoreStep.Failed(
      "Failed while writing \"${item.entry.name}\" back to SAF storage. Trash copy remains safe.",
    )

    val restoredEntry = BrowseEntry(
      uri = restoredDoc.uri,
      name = restoredDoc.name ?: effectiveName,
      isDirectory = restoredDoc.isDirectory,
      sizeBytes = if (restoredDoc.isDirectory) 0L else restoredDoc.length().coerceAtLeast(payload.length()),
      lastModifiedMillis = restoredDoc.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
      mimeType = restoredDoc.type ?: item.entry.mimeType,
      locationLabel = item.originalLocation,
      isSafDocument = true,
      treeUri = treeUri,
      parentUri = targetParent.uri,
      localPath = null,
      isHidden = effectiveName.startsWith("."),
      canRead = restoredDoc.canRead(),
      canWrite = restoredDoc.canWrite(),
    )
    return SingleRestoreStep.Restored(restoredEntry)
  }

  // --- DataStore & MediaStore Reconciliation ---

  private suspend fun ensureLoadedLocked() {
    if (loadedFromStore) return
    val prefs = runCatching { context.trashDataStore.data.first() }
      .onFailure {
        _errorMessage.value = "Unable to read Trash records from storage."
      }
      .getOrNull()
    val raw = prefs?.get(recordsKey).orEmpty()
    cachedRecords = if (raw.isBlank()) {
      emptyList()
    } else {
      runCatching { json.decodeFromString<List<TrashRecord>>(raw) }.getOrDefault(emptyList())
    }
    loadedFromStore = true
  }

  private suspend fun saveRecordsLocked(records: List<TrashRecord>) {
    cachedRecords = records
    val encoded = json.encodeToString(records)
    context.trashDataStore.edit { prefs ->
      prefs[recordsKey] = encoded
    }
  }

  private suspend fun reconcileAndPublishLocked() {
    val mediaTrashed = querySystemMediaStoreTrashed()
    val mediaMap = mediaTrashed.associateBy { it.uri.toString() }

    val keptRecords = mutableListOf<TrashRecord>()
    val uiItems = mutableListOf<TrashItem>()
    val seenMediaUris = HashSet<String>()
    var recordsChanged = false

    for (rec in cachedRecords) {
      when (rec.backend) {
        TrashBackend.LOCAL_VAULT,
        TrashBackend.SAF_VAULT -> {
          val payload = resolveVaultPayload(rec)
          if (payload != null && payload.exists()) {
            val baseEntry = rec.originalEntry.toBrowseEntry()
            uiItems += TrashItem(
              id = rec.id,
              record = rec,
              entry = baseEntry.copy(
                sizeBytes = if (baseEntry.isDirectory) rec.totalSizeBytes else payload.length().coerceAtLeast(baseEntry.sizeBytes),
              ),
              backend = rec.backend,
              originalLocation = rec.originalLocationLabel.ifBlank {
                rec.originalParentPath ?: "Device Storage"
              },
              trashedAtMillis = rec.trashedAtMillis,
              totalSizeBytes = rec.totalSizeBytes,
              itemCount = rec.itemCount,
              isMediaStoreNative = false,
            )
            keptRecords += rec
          } else {
            recordsChanged = true
          }
        }

        TrashBackend.MEDIA_STORE_NATIVE -> {
          val uriStr = rec.mediaStoreUriString ?: rec.originalEntry.uriString
          val liveMedia = mediaMap[uriStr]
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (liveMedia != null) {
              seenMediaUris += uriStr
              keptRecords += rec
              uiItems += TrashItem(
                id = rec.id,
                record = rec,
                entry = liveMedia.entry.copy(
                  locationLabel = rec.originalLocationLabel.ifBlank { liveMedia.entry.locationLabel },
                ),
                backend = TrashBackend.MEDIA_STORE_NATIVE,
                originalLocation = rec.originalLocationLabel.ifBlank { liveMedia.entry.locationLabel },
                trashedAtMillis = rec.trashedAtMillis,
                totalSizeBytes = liveMedia.entry.sizeBytes.coerceAtLeast(rec.totalSizeBytes),
                itemCount = 1,
                isMediaStoreNative = true,
              )
            } else {
              // System Trash entry was restored or permanently deleted externally
              recordsChanged = true
            }
          } else {
            keptRecords += rec
            uiItems += TrashItem(
              id = rec.id,
              record = rec,
              entry = rec.originalEntry.toBrowseEntry(),
              backend = TrashBackend.MEDIA_STORE_NATIVE,
              originalLocation = rec.originalLocationLabel,
              trashedAtMillis = rec.trashedAtMillis,
              totalSizeBytes = rec.totalSizeBytes,
              itemCount = 1,
              isMediaStoreNative = true,
            )
          }
        }
      }
    }

    // Also surface any device MediaStore trashed items not already tracked by NOVA Files
    mediaTrashed.forEach { sys ->
      val uriStr = sys.uri.toString()
      if (uriStr !in seenMediaUris) {
        val trashedAt = sys.trashedAtMillis
        val syntheticRecord = TrashRecord(
          id = "ms_${uriStr.hashCode()}",
          backend = TrashBackend.MEDIA_STORE_NATIVE,
          originalEntry = sys.entry.toPersistedRecord(trashedAt),
          mediaStoreUriString = uriStr,
          originalParentPath = sys.entry.localPath?.let { File(it).parent },
          originalLocationLabel = sys.entry.locationLabel,
          trashedAtMillis = trashedAt,
          totalSizeBytes = sys.entry.sizeBytes,
          itemCount = 1,
        )
        uiItems += TrashItem(
          id = syntheticRecord.id,
          record = syntheticRecord,
          entry = sys.entry,
          backend = TrashBackend.MEDIA_STORE_NATIVE,
          originalLocation = sys.entry.locationLabel.ifBlank { "Device Media" },
          trashedAtMillis = trashedAt,
          totalSizeBytes = sys.entry.sizeBytes,
          itemCount = 1,
          isMediaStoreNative = true,
        )
      }
    }

    if (recordsChanged) {
      saveRecordsLocked(keptRecords)
    }

    _trashItems.value = uiItems.sortedByDescending { it.trashedAtMillis }
  }

  private fun querySystemMediaStoreTrashed(): List<SystemMediaTrashedRow> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
    val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
    val projection = arrayOf(
      MediaStore.Files.FileColumns._ID,
      MediaStore.Files.FileColumns.DISPLAY_NAME,
      MediaStore.Files.FileColumns.SIZE,
      MediaStore.Files.FileColumns.DATE_MODIFIED,
      MediaStore.Files.FileColumns.MIME_TYPE,
      MediaStore.Files.FileColumns.RELATIVE_PATH,
      MediaStore.Files.FileColumns.MEDIA_TYPE,
      MediaStore.MediaColumns.IS_TRASHED,
      MediaStore.MediaColumns.DATE_EXPIRES,
    )
    val queryArgs = Bundle().apply {
      putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
      putString(
        android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
        "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC",
      )
    }
    val rows = mutableListOf<SystemMediaTrashedRow>()
    runCatching {
      context.contentResolver.query(collection, projection, queryArgs, null)?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
        val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
        val modCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
        val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
        val relCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
        val mediaTypeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
        val trashedCol = cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)

        while (cursor.moveToNext()) {
          if (trashedCol >= 0 && cursor.getInt(trashedCol) != 1) continue
          val id = cursor.getLong(idCol)
          val mediaType = if (mediaTypeCol >= 0) cursor.getInt(mediaTypeCol) else MediaStore.Files.FileColumns.MEDIA_TYPE_NONE
          val itemUri = when (mediaType) {
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE ->
              ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), id)
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO ->
              ContentUris.withAppendedId(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), id)
            MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO ->
              ContentUris.withAppendedId(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), id)
            else -> ContentUris.withAppendedId(collection, id)
          }
          val name = cursor.getString(nameCol) ?: "Media item $id"
          val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
          val modMillis = cursor.getLong(modCol).coerceAtLeast(0L) * 1000L
          val mime = cursor.getString(mimeCol)
          val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty().trimEnd('/') else ""
          val entry = BrowseEntry(
            uri = itemUri,
            name = name,
            isDirectory = false,
            sizeBytes = size,
            lastModifiedMillis = modMillis,
            mimeType = mime,
            locationLabel = rel.ifBlank { "Device Media" },
            isSafDocument = false,
            canRead = true,
            canWrite = true,
          )
          rows += SystemMediaTrashedRow(
            uri = itemUri,
            entry = entry,
            trashedAtMillis = modMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
          )
        }
      }
    }
    return rows
  }

  // --- Filesystem & SAF Low-Level Helpers ---

  private fun resolveVaultPayload(record: TrashRecord): File? {
    val dirName = record.vaultDirName ?: return null
    val dir = File(vaultRoot, dirName)
    if (!dir.exists() || !dir.isDirectory) return null
    val payloadName = record.payloadName
    if (!payloadName.isNullOrBlank()) {
      val exact = File(dir, payloadName)
      if (exact.exists()) return exact
    }
    return dir.listFiles()?.firstOrNull()
  }

  private fun deleteVaultDirectory(record: TrashRecord) {
    val dirName = record.vaultDirName ?: return
    val dir = File(vaultRoot, dirName)
    if (dir.exists()) {
      runCatching { dir.deleteRecursively() }
    }
  }

  private fun isLocalWritable(file: File): Boolean {
    return runCatching {
      val parentWritable = file.parentFile?.canWrite() ?: false
      file.canWrite() || parentWritable
    }.getOrDefault(false)
  }

  private fun measureLocalTree(file: File): Pair<Long, Int> {
    if (!file.exists()) return 0L to 0
    if (file.isFile) return file.length().coerceAtLeast(0L) to 1
    var bytes = 0L
    var count = 0
    file.walkTopDown().forEach { node ->
      count++
      if (node.isFile) {
        bytes += node.length().coerceAtLeast(0L)
      }
    }
    return bytes to count.coerceAtLeast(1)
  }

  private fun copyLocalTreeVerified(source: File, target: File): Boolean {
    return runCatching {
      if (source.isDirectory) {
        if (!target.exists() && !target.mkdirs()) return false
        source.listFiles().orEmpty().forEach { child ->
          if (!copyLocalTreeVerified(child, File(target, child.name))) return false
        }
        if (source.lastModified() > 0L) {
          target.setLastModified(source.lastModified())
        }
        true
      } else {
        target.parentFile?.let { if (!it.exists()) it.mkdirs() }
        val expectedLength = source.length().coerceAtLeast(0L)
        BufferedInputStream(FileInputStream(source)).use { input ->
          FileOutputStream(target).use { fos ->
            BufferedOutputStream(fos).use { output ->
              input.copyTo(output, bufferSize = COPY_BUFFER_SIZE)
              output.flush()
            }
            runCatching { fos.fd.sync() }
          }
        }
        if (source.lastModified() > 0L) {
          target.setLastModified(source.lastModified())
        }
        target.exists() && target.isFile && target.length() == expectedLength
      }
    }.getOrDefault(false)
  }

  private fun measureSafTree(doc: DocumentFile): Pair<Long, Int> {
    if (!doc.isDirectory) {
      return doc.length().coerceAtLeast(0L) to 1
    }
    var bytes = 0L
    var count = 1
    doc.listFiles().forEach { child ->
      val (cBytes, cCount) = measureSafTree(child)
      bytes += cBytes
      count += cCount
    }
    return bytes to count
  }

  private fun copySafToLocalVerified(source: DocumentFile, target: File): Boolean {
    return runCatching {
      if (source.isDirectory) {
        if (!target.exists() && !target.mkdirs()) return false
        source.listFiles().forEach { child ->
          val childName = child.name?.takeIf { it.isNotBlank() } ?: return false
          if (!copySafToLocalVerified(child, File(target, childName))) return false
        }
        if (source.lastModified() > 0L) {
          target.setLastModified(source.lastModified())
        }
        true
      } else {
        target.parentFile?.let { if (!it.exists()) it.mkdirs() }
        val expectedLength = source.length()
        val copiedBytes = context.contentResolver.openInputStream(source.uri)?.use { rawIn ->
          BufferedInputStream(rawIn).use { input ->
            FileOutputStream(target).use { fos ->
              BufferedOutputStream(fos).use { output ->
                val count = input.copyTo(output, bufferSize = COPY_BUFFER_SIZE)
                output.flush()
                count
              }.also {
                runCatching { fos.fd.sync() }
              }
            }
          }
        } ?: return false
        if (source.lastModified() > 0L) {
          target.setLastModified(source.lastModified())
        }
        target.exists() && (expectedLength <= 0L || target.length() == expectedLength) && copiedBytes >= 0L
      }
    }.getOrDefault(false)
  }

  private fun copyLocalToSafVerified(
    localSource: File,
    targetParent: DocumentFile,
    targetName: String,
    mimeHint: String?,
  ): DocumentFile? {
    return runCatching {
      if (localSource.isDirectory) {
        val createdDir = targetParent.createDirectory(targetName) ?: return null
        localSource.listFiles().orEmpty().forEach { child ->
          val childDoc = copyLocalToSafVerified(child, createdDir, child.name, null)
          if (childDoc == null) {
            deleteDocumentRecursively(createdDir)
            return null
          }
        }
        createdDir
      } else {
        val resolvedMime = mimeHint?.takeIf { it.isNotBlank() }
          ?: android.webkit.MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(localSource.extension.lowercase())
          ?: "application/octet-stream"
        val createdFile = targetParent.createFile(resolvedMime, targetName) ?: return null
        val expectedLength = localSource.length().coerceAtLeast(0L)
        val copied = BufferedInputStream(FileInputStream(localSource)).use { input ->
          context.contentResolver.openOutputStream(createdFile.uri, "wt")?.use { rawOut ->
            BufferedOutputStream(rawOut).use { output ->
              val n = input.copyTo(output, bufferSize = COPY_BUFFER_SIZE)
              output.flush()
              n
            }
          }
        } ?: return null
        if (expectedLength > 0L && copied != expectedLength) {
          deleteDocumentRecursively(createdFile)
          return null
        }
        createdFile
      }
    }.getOrNull()
  }

  private fun isTreePersisted(treeUri: Uri): Boolean =
    safManager.getPersistedTrees().any { it.uri == treeUri }

  private fun resolveSafDocument(uri: Uri, treeUri: Uri?, isDirectory: Boolean): DocumentFile? {
    if (treeUri != null) {
      if (uri == treeUri) {
        return DocumentFile.fromTreeUri(context, treeUri)
      }
      if (DocumentsContract.isDocumentUri(context, uri)) {
        val treeDocUri = runCatching {
          DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getDocumentId(uri))
        }.getOrDefault(uri)
        val byTree = if (isDirectory) {
          DocumentFile.fromTreeUri(context, treeDocUri)
        } else {
          DocumentFile.fromSingleUri(context, treeDocUri)
        }
        if (byTree != null && byTree.exists()) return byTree
      }
      val fromTree = DocumentFile.fromTreeUri(context, uri)
      if (fromTree != null && fromTree.exists()) return fromTree
    }
    return DocumentFile.fromSingleUri(context, uri)
  }

  private fun deleteDocumentRecursively(doc: DocumentFile): Boolean {
    if (doc.isDirectory) {
      for (child in doc.listFiles()) {
        if (!deleteDocumentRecursively(child)) return false
      }
    }
    return doc.delete()
  }

  private fun queryDocumentFlags(uri: Uri): Int? {
    return runCatching {
      context.contentResolver.query(
        uri,
        arrayOf(DocumentsContract.Document.COLUMN_FLAGS),
        null,
        null,
        null,
      )?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getInt(0) else null
      }
    }.getOrNull()
  }

  private fun uniqueLocalTarget(parent: File, baseName: String, isDirectory: Boolean): File {
    val dotIndex = if (!isDirectory) baseName.lastIndexOf('.') else -1
    val stem = if (dotIndex > 0) baseName.substring(0, dotIndex) else baseName
    val ext = if (dotIndex > 0) baseName.substring(dotIndex) else ""
    var counter = 1
    while (counter < 10_000) {
      val candidate = File(parent, "$stem ($counter)$ext")
      if (!candidate.exists()) return candidate
      counter++
    }
    return File(parent, "${stem}_${System.currentTimeMillis()}$ext")
  }

  private fun uniqueSafName(parent: DocumentFile, baseName: String, isDirectory: Boolean): String {
    val existingNames = parent.listFiles().mapNotNull { it.name }.toSet()
    val dotIndex = if (!isDirectory) baseName.lastIndexOf('.') else -1
    val stem = if (dotIndex > 0) baseName.substring(0, dotIndex) else baseName
    val ext = if (dotIndex > 0) baseName.substring(dotIndex) else ""
    var counter = 1
    while (counter < 10_000) {
      val candidate = "$stem ($counter)$ext"
      if (candidate !in existingNames) return candidate
      counter++
    }
    return "${stem}_${System.currentTimeMillis()}$ext"
  }

  private fun scanMediaPathIfShared(path: String) {
    val privateRoot = context.filesDir.absolutePath
    if (!path.startsWith(privateRoot)) {
      MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
    }
  }

  private sealed interface LocalTrashStep {
    data class Success(val record: TrashRecord) : LocalTrashStep
    data class Unsupported(val reason: String) : LocalTrashStep
    data class Failed(val reason: String) : LocalTrashStep
  }

  private sealed interface SafTrashStep {
    data class Success(val record: TrashRecord) : SafTrashStep
    data class Unsupported(val reason: String) : SafTrashStep
    data class Failed(val reason: String) : SafTrashStep
  }

  private sealed interface SingleRestoreStep {
    data class Restored(val restoredEntry: BrowseEntry) : SingleRestoreStep
    data class Conflict(val conflict: RestoreConflict) : SingleRestoreStep
    data class MissingParent(val missing: MissingRestoreParent) : SingleRestoreStep
    data object Cancelled : SingleRestoreStep
    data class Failed(val reason: String) : SingleRestoreStep
  }

  private data class SystemMediaTrashedRow(
    val uri: Uri,
    val entry: BrowseEntry,
    val trashedAtMillis: Long,
  )

  companion object {
    private const val VAULT_DIR_NAME = "nova_trash_vault"
    private const val COPY_BUFFER_SIZE = 32 * 1024
    private const val SPACE_SAFETY_BUFFER_BYTES = 16L * 1024L
  }
}
