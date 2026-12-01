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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.favoritesDataStore by preferencesDataStore(
  name = "nova_favorites",
  corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

interface FavoritesRepository {
  val favorites: StateFlow<List<FavoriteItem>>
  val favoriteKeys: StateFlow<Set<String>>
  val isLoading: StateFlow<Boolean>
  val errorMessage: StateFlow<String?>

  fun isFavorite(entry: BrowseEntry): Boolean
  suspend fun awaitLoaded()
  suspend fun addFavorite(entry: BrowseEntry): Boolean
  suspend fun addFavorites(entries: List<BrowseEntry>): Int
  suspend fun removeFavorite(entry: BrowseEntry)
  suspend fun removeFavoriteByKeyOrUri(keyOrUri: String)
  suspend fun toggleFavorite(entry: BrowseEntry): Boolean
  suspend fun toggleFavorites(entries: List<BrowseEntry>): Boolean
  suspend fun refreshAvailability()
  suspend fun checkEntryAvailability(entry: BrowseEntry): ResolvedEntryState
  suspend fun removeUnavailableFavorites(): Int
  suspend fun onEntryRenamed(oldEntry: BrowseEntry, newName: String)
  suspend fun onEntriesMoved(entries: List<BrowseEntry>, destination: BrowseLocation)
  suspend fun onEntriesDeleted(entries: List<BrowseEntry>)
  fun resolveExplorerBreadcrumbs(entry: BrowseEntry, openDirectoryTarget: Boolean = false): List<BrowseLocation>?
}

class DataStoreFavoritesRepository(
  private val context: Context,
  private val availabilityResolver: EntryAvailabilityResolver,
  private val dispatchers: DispatcherProvider,
) : FavoritesRepository {

  private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
  private val mutex = Mutex()
  private val json = Json { ignoreUnknownKeys = true }
  private val favoritesKey = stringPreferencesKey("favorites_records_json")

  @Volatile
  private var loadedFromStore = false

  private val _favorites = MutableStateFlow<List<FavoriteItem>>(emptyList())
  override val favorites: StateFlow<List<FavoriteItem>> = _favorites.asStateFlow()

  private val _isLoading = MutableStateFlow(true)
  override val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

  private val _errorMessage = MutableStateFlow<String?>(null)
  override val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

  override val favoriteKeys: StateFlow<Set<String>> =
    _favorites
      .map { list ->
        list.flatMap { entryKeySet(it.entry) + it.canonicalKey }.toSet()
      }
      .stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = emptySet(),
      )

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

  override fun isFavorite(entry: BrowseEntry): Boolean {
    val keys = favoriteKeys.value
    return entryKeySet(entry).any { it in keys }
  }

  override suspend fun awaitLoaded() {
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
      }
      _isLoading.value = false
    }
  }

  override suspend fun addFavorite(entry: BrowseEntry): Boolean = withContext(dispatchers.io) {
    mutex.withLock {
      ensureLoadedLocked()
      val targetKeys = entryKeySet(entry)
      val current = _favorites.value.toMutableList()
      if (current.any { item -> entryKeySet(item.entry).any { it in targetKeys } || item.canonicalKey in targetKeys }) {
        return@withLock false
      }
      val now = System.currentTimeMillis()
      val resolved = availabilityResolver.checkAndRefresh(entry)
      current.add(
        0,
        FavoriteItem(
          entry = resolved.entry,
          addedAtMillis = now,
          isAvailable = resolved.isAvailable,
          canonicalKey = canonicalEntryKey(resolved.entry),
        ),
      )
      persistItemsLocked(current)
      true
    }
  }

  override suspend fun addFavorites(entries: List<BrowseEntry>): Int = withContext(dispatchers.io) {
    if (entries.isEmpty()) return@withContext 0
    mutex.withLock {
      ensureLoadedLocked()
      val current = _favorites.value.toMutableList()
      val existingKeys = current.flatMapTo(HashSet()) { entryKeySet(it.entry) + it.canonicalKey }
      var added = 0
      val baseTime = System.currentTimeMillis()
      entries.forEachIndexed { index, entry ->
        val keys = entryKeySet(entry)
        if (keys.none { it in existingKeys }) {
          val resolved = availabilityResolver.checkAndRefresh(entry)
          val item = FavoriteItem(
            entry = resolved.entry,
            addedAtMillis = baseTime + index,
            isAvailable = resolved.isAvailable,
            canonicalKey = canonicalEntryKey(resolved.entry),
          )
          current.add(0, item)
          existingKeys.addAll(entryKeySet(resolved.entry))
          existingKeys.add(item.canonicalKey)
          added++
        }
      }
      if (added > 0) {
        persistItemsLocked(current)
      }
      added
    }
  }

  override suspend fun removeFavorite(entry: BrowseEntry) {
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
        val targetKeys = entryKeySet(entry)
        val filtered = _favorites.value.filterNot { item ->
          item.canonicalKey in targetKeys || entryKeySet(item.entry).any { it in targetKeys }
        }
        if (filtered.size != _favorites.value.size) {
          persistItemsLocked(filtered)
        }
      }
    }
  }

  override suspend fun removeFavoriteByKeyOrUri(keyOrUri: String) {
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
        val filtered = _favorites.value.filterNot { item ->
          item.canonicalKey == keyOrUri ||
            item.entry.uri.toString() == keyOrUri ||
            item.entry.localPath == keyOrUri
        }
        if (filtered.size != _favorites.value.size) {
          persistItemsLocked(filtered)
        }
      }
    }
  }

  override suspend fun toggleFavorite(entry: BrowseEntry): Boolean = withContext(dispatchers.io) {
    mutex.withLock {
      ensureLoadedLocked()
      val targetKeys = entryKeySet(entry)
      val current = _favorites.value.toMutableList()
      val existingIndex = current.indexOfFirst { item ->
        item.canonicalKey in targetKeys || entryKeySet(item.entry).any { it in targetKeys }
      }
      if (existingIndex >= 0) {
        current.removeAt(existingIndex)
        persistItemsLocked(current)
        false
      } else {
        val resolved = availabilityResolver.checkAndRefresh(entry)
        current.add(
          0,
          FavoriteItem(
            entry = resolved.entry,
            addedAtMillis = System.currentTimeMillis(),
            isAvailable = resolved.isAvailable,
            canonicalKey = canonicalEntryKey(resolved.entry),
          ),
        )
        persistItemsLocked(current)
        true
      }
    }
  }

  override suspend fun toggleFavorites(entries: List<BrowseEntry>): Boolean = withContext(dispatchers.io) {
    if (entries.isEmpty()) return@withContext false
    mutex.withLock {
      ensureLoadedLocked()
      val current = _favorites.value.toMutableList()
      val existingKeys = current.flatMapTo(HashSet()) { entryKeySet(it.entry) + it.canonicalKey }
      val allFavorited = entries.all { entry -> entryKeySet(entry).any { it in existingKeys } }

      if (allFavorited) {
        val removeKeys = entries.flatMapTo(HashSet()) { entryKeySet(it) }
        val filtered = current.filterNot { item ->
          item.canonicalKey in removeKeys || entryKeySet(item.entry).any { it in removeKeys }
        }
        persistItemsLocked(filtered)
        false
      } else {
        val now = System.currentTimeMillis()
        entries.forEachIndexed { index, entry ->
          val keys = entryKeySet(entry)
          if (keys.none { it in existingKeys }) {
            val resolved = availabilityResolver.checkAndRefresh(entry)
            val item = FavoriteItem(
              entry = resolved.entry,
              addedAtMillis = now + index,
              isAvailable = resolved.isAvailable,
              canonicalKey = canonicalEntryKey(resolved.entry),
            )
            current.add(0, item)
            existingKeys.addAll(entryKeySet(resolved.entry))
            existingKeys.add(item.canonicalKey)
          }
        }
        persistItemsLocked(current)
        true
      }
    }
  }

  override suspend fun refreshAvailability() {
    withContext(dispatchers.io) {
      mutex.withLock {
        loadedFromStore = false
        ensureLoadedLocked()
        if (_favorites.value.isEmpty()) return@withLock
        var metadataChanged = false
        val refreshed = _favorites.value.map { item ->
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
          _favorites.value = refreshed
        }
      }
    }
  }

  override suspend fun checkEntryAvailability(entry: BrowseEntry): ResolvedEntryState =
    withContext(dispatchers.io) {
      availabilityResolver.checkAndRefresh(entry)
    }

  override suspend fun removeUnavailableFavorites(): Int = withContext(dispatchers.io) {
    mutex.withLock {
      ensureLoadedLocked()
      val current = _favorites.value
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

  override suspend fun onEntryRenamed(oldEntry: BrowseEntry, newName: String) {
    withContext(dispatchers.io) {
      mutex.withLock {
        ensureLoadedLocked()
        val oldKeys = entryKeySet(oldEntry)
        val oldLocalPath = oldEntry.localPath?.let { File(it).absolutePath }
        var changed = false
        val updated = _favorites.value.map { item ->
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
        val current = _favorites.value.map { item ->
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
          _favorites.value = current
        }
      }
    }
  }

  override suspend fun onEntriesDeleted(entries: List<BrowseEntry>) {
    refreshAvailability()
  }

  override fun resolveExplorerBreadcrumbs(
    entry: BrowseEntry,
    openDirectoryTarget: Boolean,
  ): List<BrowseLocation>? =
    availabilityResolver.resolveExplorerBreadcrumbs(entry, openDirectoryTarget)

  private suspend fun ensureLoadedLocked() {
    if (loadedFromStore) return
    val readResult = runCatching { context.favoritesDataStore.data.first()[favoritesKey] }
    if (readResult.isFailure) {
      _errorMessage.value = readResult.exceptionOrNull()?.message ?: "Failed to load saved favorites."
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
        _errorMessage.value = "Saved favorites data could not be read cleanly and was reset."
        emptyList()
      } else {
        _errorMessage.value = null
        decodeResult.getOrDefault(emptyList())
      }
    }
    _favorites.value = records
      .sortedByDescending { it.timestampMillis }
      .map { rec ->
        val entry = rec.toBrowseEntry()
        FavoriteItem(
          entry = entry,
          addedAtMillis = rec.timestampMillis,
          isAvailable = true,
          canonicalKey = rec.canonicalKey,
        )
      }
    loadedFromStore = true
  }

  private suspend fun persistItemsLocked(items: List<FavoriteItem>) {
    val sorted = items
      .distinctBy { it.canonicalKey }
      .sortedByDescending { it.addedAtMillis }
    _favorites.value = sorted
    val records = sorted.map { it.entry.toPersistedRecord(it.addedAtMillis) }
    val encoded = json.encodeToString(records)
    val writeResult = runCatching {
      context.favoritesDataStore.edit { prefs ->
        prefs[favoritesKey] = encoded
      }
    }
    if (writeResult.isFailure) {
      _errorMessage.value = writeResult.exceptionOrNull()?.message ?: "Failed to save favorites."
    } else {
      _errorMessage.value = null
    }
  }
}
