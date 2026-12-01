package com.example.core.favorites

import android.content.Context
import android.net.Uri
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import java.io.File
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

private val Context.recentFilesDataStore by preferencesDataStore(
  name = "nova_recent_files",
  corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

interface RecentFilesRepository {
  val recentFiles: StateFlow<List<RecentFileItem>>
  val isLoading: StateFlow<Boolean>
  val errorMessage: StateFlow<String?>

  suspend fun awaitLoaded()
  suspend fun recordOpened(entry: BrowseEntry, openedAtMillis: Long = System.currentTimeMillis())
  suspend fun removeRecent(entry: BrowseEntry)
  suspend fun removeRecentByKeyOrUri(keyOrUri: String)
  suspend fun clearHistory()
  suspend fun removeUnavailableEntries(): Int
  suspend fun refreshAvailability()
  suspend fun checkEntryAvailability(entry: BrowseEntry): ResolvedEntryState
  suspend fun onEntryRenamed(oldEntry: BrowseEntry, newName: String)
  suspend fun onEntriesMoved(entries: List<BrowseEntry>, destination: BrowseLocation)
  suspend fun onEntriesDeleted(entries: List<BrowseEntry>)
  fun resolveExplorerBreadcrumbs(entry: BrowseEntry): List<BrowseLocation>?
}

class DataStoreRecentFilesRepository(
  private val context: Context,
  private val availabilityResolver: EntryAvailabilityResolver,
  private val dispatchers: DispatcherProvider,
) : RecentFilesRepository {

  private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
  private val mutex = Mutex()
  private val json = Json { ignoreUnknownKeys = true }
  private val recentKey = stringPreferencesKey("recent_files_records_json")

  @Volatile
  private var loadedFromStore = false

  private val _recentFiles = MutableStateFlow<List<RecentFileItem>>(emptyList())
  override val recentFiles: StateFlow<List<RecentFileItem>> = _recentFiles.asStateFlow()

  private val _isLoading = MutableStateFlow(true)
  override val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

  private val _errorMessage = MutableStateFlow<String?>(null)
  override val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

  init {
    scope.launch {
      try {
        awaitLoaded()
        refreshAvailability()
      } finally {
        _isLoading.value = false
      }
    }
  }

  override suspend fun awaitLoaded() {
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
      }
      _isLoading.value = false
    }
  }

  override suspend fun recordOpened(entry: BrowseEntry, openedAtMillis: Long) {
    if (entry.isDirectory) return
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
        val resolved = availabilityResolver.checkAndRefresh(entry)
        val effectiveEntry = resolved.entry
        val targetKeys = entryKeySet(effectiveEntry) + entryKeySet(entry)

        val remaining = _recentFiles.value.filterNot { item ->
          item.canonicalKey in targetKeys || entryKeySet(item.entry).any { it in targetKeys }
        }
        val updatedEntry = RecentFileItem(
          entry = effectiveEntry,
          lastOpenedAtMillis = openedAtMillis,
          isAvailable = resolved.isAvailable,
          canonicalKey = canonicalEntryKey(effectiveEntry),
        )
        val next = (listOf(updatedEntry) + remaining)
          .sortedByDescending { it.lastOpenedAtMillis }
          .take(MAX_RECENT_FILES)
        persistItemsLocked(next)
      }
    }
  }

  override suspend fun removeRecent(entry: BrowseEntry) {
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
        val targetKeys = entryKeySet(entry)
        val filtered = _recentFiles.value.filterNot { item ->
          item.canonicalKey in targetKeys || entryKeySet(item.entry).any { it in targetKeys }
        }
        if (filtered.size != _recentFiles.value.size) {
          persistItemsLocked(filtered)
        }
      }
    }
  }

  override suspend fun removeRecentByKeyOrUri(keyOrUri: String) {
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
        val filtered = _recentFiles.value.filterNot { item ->
          item.canonicalKey == keyOrUri ||
            item.entry.uri.toString() == keyOrUri ||
            item.entry.localPath == keyOrUri
        }
        if (filtered.size != _recentFiles.value.size) {
          persistItemsLocked(filtered)
        }
      }
    }
  }

  override suspend fun clearHistory() {
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
        persistItemsLocked(emptyList())
      }
    }
  }

  override suspend fun removeUnavailableEntries(): Int = withContext(dispatchers.io) {
    mutex.withLock {
      ensureLoadedLocked()
      val current = _recentFiles.value
      val available = current.filter { item ->
        availabilityResolver.checkAndRefresh(item.entry).isAvailable
      }
      val removedCount = current.size - available.size
      if (removedCount > 0) {
        persistItemsLocked(available)
      }
      removedCount
    }
  }

  override suspend fun refreshAvailability() {
    withContext(dispatchers.io) {
      mutex.withLock {
        loadedFromStore = false
        ensureLoadedLocked()
        if (_recentFiles.value.isEmpty()) return@withLock
        var metadataChanged = false
        val refreshed = _recentFiles.value.map { item ->
          val resolved = availabilityResolver.checkAndRefresh(item.entry)
          if (resolved.isAvailable && resolved.entry != item.entry) {
            metadataChanged = true
          }
          item.copy(
            entry = resolved.entry,
            isAvailable = resolved.isAvailable,
            canonicalKey = canonicalEntryKey(resolved.entry),
          )
        }
        if (metadataChanged) {
          persistItemsLocked(refreshed)
        } else {
          _recentFiles.value = refreshed
        }
      }
    }
  }

  override suspend fun checkEntryAvailability(entry: BrowseEntry): ResolvedEntryState =
    withContext(dispatchers.io) {
      availabilityResolver.checkAndRefresh(entry)
    }

  override suspend fun onEntryRenamed(oldEntry: BrowseEntry, newName: String) {
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
        val oldKeys = entryKeySet(oldEntry)
        val oldLocalPath = oldEntry.localPath?.let { File(it).absolutePath }
        var changed = false
        val updated = _recentFiles.value.map { item ->
          val matchesExact = item.canonicalKey in oldKeys || entryKeySet(item.entry).any { it in oldKeys }
          val childLocalPath = item.entry.localPath?.let { File(it).absolutePath }
          val isDescendantLocal = oldEntry.isDirectory &&
            oldLocalPath != null &&
            childLocalPath != null &&
            childLocalPath.startsWith("$oldLocalPath${File.separator}")

          when {
            matchesExact -> {
              changed = true
              val newLocalPath = oldEntry.localPath?.let { path ->
                File(path).parentFile?.let { File(it, newName).absolutePath }
              }
              val newUri = newLocalPath?.let { Uri.fromFile(File(it)) } ?: item.entry.uri
              val newEntry = item.entry.copy(
                uri = newUri,
                name = newName,
                localPath = newLocalPath,
                isHidden = newName.startsWith("."),
              )
              val resolved = availabilityResolver.checkAndRefresh(newEntry)
              item.copy(
                entry = resolved.entry,
                isAvailable = resolved.isAvailable,
                canonicalKey = canonicalEntryKey(resolved.entry),
              )
            }
            isDescendantLocal -> {
              changed = true
              val newParentPath = File(oldLocalPath!!).parentFile?.let { File(it, newName).absolutePath }
              val suffix = childLocalPath!!.removePrefix(oldLocalPath)
              val newChildPath = newParentPath?.let { "$it$suffix" } ?: childLocalPath
              val newChildFile = File(newChildPath)
              val newEntry = item.entry.copy(
                uri = Uri.fromFile(newChildFile),
                localPath = newChildFile.absolutePath,
                locationLabel = newChildFile.parentFile?.absolutePath ?: item.entry.locationLabel,
              )
              val resolved = availabilityResolver.checkAndRefresh(newEntry)
              item.copy(
                entry = resolved.entry,
                isAvailable = resolved.isAvailable,
                canonicalKey = canonicalEntryKey(resolved.entry),
              )
            }
            else -> item
          }
        }
        if (changed) {
          persistItemsLocked(updated)
        }
      }
    }
  }

  override suspend fun onEntriesMoved(entries: List<BrowseEntry>, destination: BrowseLocation) {
    if (entries.isEmpty()) return
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
        var changed = false
        val current = _recentFiles.value.map { item ->
          val matchedSource = entries.firstOrNull { src ->
            val srcKeys = entryKeySet(src)
            item.canonicalKey in srcKeys || entryKeySet(item.entry).any { it in srcKeys }
          }
          val descendantSource = if (matchedSource == null && destination is BrowseLocation.LocalFolder) {
            entries.firstOrNull { src ->
              src.isDirectory &&
                !src.isSafDocument &&
                src.localPath != null &&
                item.entry.localPath != null &&
                File(item.entry.localPath).absolutePath.startsWith("${File(src.localPath).absolutePath}${File.separator}")
            }
          } else {
            null
          }

          when {
            matchedSource != null && destination is BrowseLocation.LocalFolder -> {
              val destFile = File(destination.path, matchedSource.name)
              if (destFile.exists()) {
                changed = true
                val newEntry = item.entry.copy(
                  uri = Uri.fromFile(destFile),
                  name = destFile.name,
                  isSafDocument = false,
                  treeUri = null,
                  parentUri = null,
                  localPath = destFile.absolutePath,
                  locationLabel = destination.path,
                )
                val resolved = availabilityResolver.checkAndRefresh(newEntry)
                item.copy(
                  entry = resolved.entry,
                  isAvailable = resolved.isAvailable,
                  canonicalKey = canonicalEntryKey(resolved.entry),
                )
              } else {
                val resolved = availabilityResolver.checkAndRefresh(item.entry)
                item.copy(entry = resolved.entry, isAvailable = resolved.isAvailable)
              }
            }
            descendantSource != null && destination is BrowseLocation.LocalFolder -> {
              val srcAbs = File(descendantSource.localPath!!).absolutePath
              val itemAbs = File(item.entry.localPath!!).absolutePath
              val rel = itemAbs.removePrefix(srcAbs)
              val newChildFile = File(File(destination.path, descendantSource.name).absolutePath + rel)
              if (newChildFile.exists()) {
                changed = true
                val newEntry = item.entry.copy(
                  uri = Uri.fromFile(newChildFile),
                  localPath = newChildFile.absolutePath,
                  locationLabel = newChildFile.parentFile?.absolutePath ?: item.entry.locationLabel,
                )
                val resolved = availabilityResolver.checkAndRefresh(newEntry)
                item.copy(
                  entry = resolved.entry,
                  isAvailable = resolved.isAvailable,
                  canonicalKey = canonicalEntryKey(resolved.entry),
                )
              } else {
                val resolved = availabilityResolver.checkAndRefresh(item.entry)
                item.copy(entry = resolved.entry, isAvailable = resolved.isAvailable)
              }
            }
            else -> {
              val resolved = availabilityResolver.checkAndRefresh(item.entry)
              if (resolved.isAvailable != item.isAvailable || resolved.entry != item.entry) {
                changed = true
              }
              item.copy(entry = resolved.entry, isAvailable = resolved.isAvailable)
            }
          }
        }
        if (changed) {
          persistItemsLocked(current)
        } else {
          _recentFiles.value = current
        }
      }
    }
  }

  override suspend fun onEntriesDeleted(entries: List<BrowseEntry>) {
    refreshAvailability()
  }

  override fun resolveExplorerBreadcrumbs(entry: BrowseEntry): List<BrowseLocation>? =
    availabilityResolver.resolveExplorerBreadcrumbs(entry, openDirectoryTarget = false)

  private suspend fun ensureLoadedLocked() {
    if (loadedFromStore) return
    val readResult = runCatching { context.recentFilesDataStore.data.first()[recentKey] }
    if (readResult.isFailure) {
      _errorMessage.value = readResult.exceptionOrNull()?.message ?: "Failed to load recent files history."
      loadedFromStore = true
      return
    }
    val raw = readResult.getOrNull()
    val records = if (raw.isNullOrBlank()) {
      _errorMessage.value = null
      emptyList()
    } else {
      val decodeResult = runCatching { json.decodeFromString<List<PersistedEntryRecord>>(raw) }
      if (decodeResult.isFailure) {
        _errorMessage.value = "Recent files history could not be read cleanly and was reset."
        emptyList()
      } else {
        _errorMessage.value = null
        decodeResult.getOrDefault(emptyList())
      }
    }
    _recentFiles.value = records
      .filterNot { it.isDirectory }
      .sortedByDescending { it.timestampMillis }
      .take(MAX_RECENT_FILES)
      .map { rec ->
        val entry = rec.toBrowseEntry()
        RecentFileItem(
          entry = entry,
          lastOpenedAtMillis = rec.timestampMillis,
          isAvailable = true,
          canonicalKey = rec.canonicalKey,
        )
      }
    loadedFromStore = true
  }

  private suspend fun persistItemsLocked(items: List<RecentFileItem>) {
    val normalized = items
      .distinctBy { it.canonicalKey }
      .sortedByDescending { it.lastOpenedAtMillis }
      .take(MAX_RECENT_FILES)
    _recentFiles.value = normalized
    val records = normalized.map { it.entry.toPersistedRecord(it.lastOpenedAtMillis) }
    val encoded = json.encodeToString(records)
    val writeResult = runCatching {
      context.recentFilesDataStore.edit { prefs ->
        prefs[recentKey] = encoded
      }
    }
    if (writeResult.isFailure) {
      _errorMessage.value = writeResult.exceptionOrNull()?.message ?: "Failed to save recent files history."
    } else {
      _errorMessage.value = null
    }
  }

  companion object {
    const val MAX_RECENT_FILES = 80
  }
}
