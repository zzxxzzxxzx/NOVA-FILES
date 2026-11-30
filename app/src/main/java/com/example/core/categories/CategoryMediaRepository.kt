package com.example.core.categories

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.documentfile.provider.DocumentFile
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseEntryKind
import com.example.core.storage.BrowseLocation
import com.example.core.storage.LocalPermittedStorageManager
import com.example.core.storage.MediaCategory
import com.example.core.storage.MediaStoreAccessContract
import com.example.core.storage.SafTreeAccessManager
import com.example.core.storage.StorageFoundationRepository
import com.example.core.storage.StoragePermissionManager
import com.example.core.theme.ThemePreferencesRepository
import com.example.core.viewer.ViewerManager
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@OptIn(FlowPreview::class)
class CategoryMediaRepository(
  private val context: Context,
  private val storageRepository: StorageFoundationRepository,
  private val safManager: SafTreeAccessManager,
  private val localManager: LocalPermittedStorageManager,
  private val permissionManager: StoragePermissionManager,
  private val themePreferencesRepository: ThemePreferencesRepository,
  private val viewerManager: ViewerManager,
  private val dispatchers: DispatcherProvider,
) {

  private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
  private val scanMutex = Mutex()

  private val _snapshot = MutableStateFlow(CategoryIndexSnapshot())
  val snapshot: StateFlow<CategoryIndexSnapshot> = _snapshot.asStateFlow()

  private val _isScanning = MutableStateFlow(false)
  val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

  private val invalidationSignals = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
  @Volatile
  private var cacheDirty = true

  private val thumbnailCache = object : LruCache<String, ImageBitmap>(120) {}
  private val apkCache = object : LruCache<String, ApkMetadata>(64) {}

  private val mediaContentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
    override fun onChange(selfChange: Boolean) {
      markDirtyAndScheduleRefresh()
    }

    override fun onChange(selfChange: Boolean, uri: Uri?) {
      markDirtyAndScheduleRefresh()
    }
  }

  init {
    registerMediaObservers()
    scope.launch {
      invalidationSignals.debounce(350).collect {
        refreshIfNeeded(force = true)
      }
    }
    scope.launch {
      storageRepository.persistedTrees.collect {
        markDirtyAndScheduleRefresh()
      }
    }
    scope.launch {
      permissionManager.events.collect {
        markDirtyAndScheduleRefresh()
      }
    }
    scope.launch {
      viewerManager.modifications.collect {
        apkCache.evictAll()
        thumbnailCache.evictAll()
        markDirtyAndScheduleRefresh()
      }
    }
    scope.launch {
      themePreferencesRepository.themeSettings
        .map { it.showHiddenFiles }
        .distinctUntilChanged()
        .drop(1)
        .collect {
          markDirtyAndScheduleRefresh()
        }
    }
  }

  private fun registerMediaObservers() {
    val resolver = context.contentResolver
    val uris = listOfNotNull(
      MediaStoreAccessContract.collectionFor(MediaCategory.IMAGES).contentUri,
      MediaStoreAccessContract.collectionFor(MediaCategory.VIDEO).contentUri,
      MediaStoreAccessContract.collectionFor(MediaCategory.AUDIO).contentUri,
      MediaStoreAccessContract.collectionFor(MediaCategory.DOCUMENTS).contentUri,
    ).distinct()
    uris.forEach { uri ->
      runCatching {
        resolver.registerContentObserver(uri, true, mediaContentObserver)
      }
    }
  }

  fun markDirtyAndScheduleRefresh() {
    cacheDirty = true
    invalidationSignals.tryEmit(Unit)
  }

  suspend fun ensureLoaded(force: Boolean = false): CategoryIndexSnapshot {
    if (!force && !cacheDirty && _snapshot.value.lastUpdatedMillis > 0L) {
      return _snapshot.value
    }
    return refreshIfNeeded(force = force)
  }

  suspend fun refreshIfNeeded(force: Boolean = false): CategoryIndexSnapshot =
    withContext(dispatchers.io) {
      scanMutex.withLock {
        if (!force && !cacheDirty && _snapshot.value.lastUpdatedMillis > 0L) {
          return@withLock _snapshot.value
        }
        _isScanning.value = true
        try {
          val built = buildSnapshot()
          _snapshot.value = built
          cacheDirty = false
          built
        } finally {
          _isScanning.value = false
        }
      }
    }

  private suspend fun buildSnapshot(): CategoryIndexSnapshot {
    val showHidden = themePreferencesRepository.themeSettings.first().showHiddenFiles

    val mediaItems = mutableListOf<CategoryItem>()
    mediaItems.addAll(queryImagesMediaStore())
    mediaItems.addAll(queryVideosMediaStore())
    mediaItems.addAll(queryAudioMediaStore())
    mediaItems.addAll(queryFilesMediaStore(existingUris = mediaItems.mapTo(HashSet()) { it.entry.uri }))

    val accessibleItems = mutableListOf<CategoryItem>()
    if (permissionManager.hasLiveFullStorageAccess()) {
      accessibleItems.addAll(scanSharedExternalRoots(showHidden))
    }
    accessibleItems.addAll(scanWorkspaceFiles(showHidden))
    accessibleItems.addAll(scanSafTrees(showHidden))

    val merged = mergeAndDeduplicate(
      accessibleItems = accessibleItems,
      mediaStoreItems = mediaItems,
    )

    val counts = MediaCategory.entries.associateWith { category ->
      val count = merged.count { CategoryCatalogHelper.matchesCategory(it, category) }
      if (category == MediaCategory.RECENTLY_ADDED) {
        count.coerceAtMost(CategoryCatalogHelper.RECENT_FILES_LIMIT)
      } else {
        count
      }
    }

    return CategoryIndexSnapshot(
      items = merged,
      mediaStoreCount = mediaItems.size,
      safAndWorkspaceCount = accessibleItems.size,
      countsByCategory = counts,
      lastUpdatedMillis = System.currentTimeMillis(),
    )
  }

  private fun queryImagesMediaStore(): List<CategoryItem> {
    val collectionUri = MediaStoreAccessContract.collectionFor(MediaCategory.IMAGES).contentUri ?: return emptyList()
    val projection = buildList {
      add(MediaStore.Images.Media._ID)
      add(MediaStore.Images.Media.DISPLAY_NAME)
      add(MediaStore.Images.Media.SIZE)
      add(MediaStore.Images.Media.DATE_MODIFIED)
      add(MediaStore.Images.Media.DATE_ADDED)
      add(MediaStore.Images.Media.MIME_TYPE)
      add(MediaStore.Images.Media.WIDTH)
      add(MediaStore.Images.Media.HEIGHT)
      add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        add(MediaStore.Images.Media.RELATIVE_PATH)
      }
    }.toTypedArray()

    return queryCursorSafely(
      uri = collectionUri,
      projection = projection,
      sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC",
    ) { cursor ->
      val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID))
      val name = cursor.getStringOrNull(MediaStore.Images.Media.DISPLAY_NAME) ?: "Image_$id"
      val size = cursor.getLongOrDefault(MediaStore.Images.Media.SIZE, 0L)
      val modifiedSec = cursor.getLongOrDefault(MediaStore.Images.Media.DATE_MODIFIED, 0L)
      val addedSec = cursor.getLongOrDefault(MediaStore.Images.Media.DATE_ADDED, 0L)
      val mime = cursor.getStringOrNull(MediaStore.Images.Media.MIME_TYPE) ?: "image/*"
      val width = cursor.getIntOrNull(MediaStore.Images.Media.WIDTH)
      val height = cursor.getIntOrNull(MediaStore.Images.Media.HEIGHT)
      val bucket = cursor.getStringOrNull(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
      val relPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        cursor.getStringOrNull(MediaStore.Images.Media.RELATIVE_PATH)
      } else {
        null
      }
      val itemUri = ContentUris.withAppendedId(collectionUri, id)
      CategoryItem(
        entry = BrowseEntry(
          uri = itemUri,
          name = name,
          isDirectory = false,
          sizeBytes = size,
          lastModifiedMillis = modifiedSec * 1000L,
          mimeType = mime,
          locationLabel = relPath?.trimEnd('/') ?: bucket ?: "Device Media",
          isSafDocument = true,
          canRead = true,
          canWrite = true,
        ),
        sourceKind = CategorySourceKind.MEDIA_STORE,
        dateAddedMillis = addedSec * 1000L,
        hasExplicitAddedDate = addedSec > 0L,
        width = width,
        height = height,
        relativePath = relPath,
        bucketName = bucket,
      )
    }
  }

  private fun queryVideosMediaStore(): List<CategoryItem> {
    val collectionUri = MediaStoreAccessContract.collectionFor(MediaCategory.VIDEO).contentUri ?: return emptyList()
    val projection = buildList {
      add(MediaStore.Video.Media._ID)
      add(MediaStore.Video.Media.DISPLAY_NAME)
      add(MediaStore.Video.Media.SIZE)
      add(MediaStore.Video.Media.DATE_MODIFIED)
      add(MediaStore.Video.Media.DATE_ADDED)
      add(MediaStore.Video.Media.MIME_TYPE)
      add(MediaStore.Video.Media.DURATION)
      add(MediaStore.Video.Media.WIDTH)
      add(MediaStore.Video.Media.HEIGHT)
      add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        add(MediaStore.Video.Media.RELATIVE_PATH)
      }
    }.toTypedArray()

    return queryCursorSafely(
      uri = collectionUri,
      projection = projection,
      sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC",
    ) { cursor ->
      val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID))
      val name = cursor.getStringOrNull(MediaStore.Video.Media.DISPLAY_NAME) ?: "Video_$id"
      val size = cursor.getLongOrDefault(MediaStore.Video.Media.SIZE, 0L)
      val modifiedSec = cursor.getLongOrDefault(MediaStore.Video.Media.DATE_MODIFIED, 0L)
      val addedSec = cursor.getLongOrDefault(MediaStore.Video.Media.DATE_ADDED, 0L)
      val mime = cursor.getStringOrNull(MediaStore.Video.Media.MIME_TYPE) ?: "video/*"
      val duration = cursor.getLongOrDefault(MediaStore.Video.Media.DURATION, 0L).takeIf { it > 0L }
      val width = cursor.getIntOrNull(MediaStore.Video.Media.WIDTH)
      val height = cursor.getIntOrNull(MediaStore.Video.Media.HEIGHT)
      val bucket = cursor.getStringOrNull(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
      val relPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        cursor.getStringOrNull(MediaStore.Video.Media.RELATIVE_PATH)
      } else {
        null
      }
      val itemUri = ContentUris.withAppendedId(collectionUri, id)
      CategoryItem(
        entry = BrowseEntry(
          uri = itemUri,
          name = name,
          isDirectory = false,
          sizeBytes = size,
          lastModifiedMillis = modifiedSec * 1000L,
          mimeType = mime,
          locationLabel = relPath?.trimEnd('/') ?: bucket ?: "Device Videos",
          isSafDocument = true,
          canRead = true,
          canWrite = true,
        ),
        sourceKind = CategorySourceKind.MEDIA_STORE,
        dateAddedMillis = addedSec * 1000L,
        hasExplicitAddedDate = addedSec > 0L,
        width = width,
        height = height,
        durationMs = duration,
        relativePath = relPath,
        bucketName = bucket,
      )
    }
  }

  private fun queryAudioMediaStore(): List<CategoryItem> {
    val collectionUri = MediaStoreAccessContract.collectionFor(MediaCategory.AUDIO).contentUri ?: return emptyList()
    val projection = buildList {
      add(MediaStore.Audio.Media._ID)
      add(MediaStore.Audio.Media.DISPLAY_NAME)
      add(MediaStore.Audio.Media.TITLE)
      add(MediaStore.Audio.Media.ARTIST)
      add(MediaStore.Audio.Media.ALBUM)
      add(MediaStore.Audio.Media.ALBUM_ID)
      add(MediaStore.Audio.Media.DURATION)
      add(MediaStore.Audio.Media.SIZE)
      add(MediaStore.Audio.Media.DATE_MODIFIED)
      add(MediaStore.Audio.Media.DATE_ADDED)
      add(MediaStore.Audio.Media.MIME_TYPE)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        add(MediaStore.Audio.Media.RELATIVE_PATH)
      }
    }.toTypedArray()

    return queryCursorSafely(
      uri = collectionUri,
      projection = projection,
      sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC",
    ) { cursor ->
      val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
      val name = cursor.getStringOrNull(MediaStore.Audio.Media.DISPLAY_NAME) ?: "Audio_$id"
      val title = cursor.getStringOrNull(MediaStore.Audio.Media.TITLE)
      val artist = cursor.getStringOrNull(MediaStore.Audio.Media.ARTIST)
      val album = cursor.getStringOrNull(MediaStore.Audio.Media.ALBUM)
      val albumId = cursor.getLongOrDefault(MediaStore.Audio.Media.ALBUM_ID, 0L).takeIf { it > 0L }
      val duration = cursor.getLongOrDefault(MediaStore.Audio.Media.DURATION, 0L).takeIf { it > 0L }
      val size = cursor.getLongOrDefault(MediaStore.Audio.Media.SIZE, 0L)
      val modifiedSec = cursor.getLongOrDefault(MediaStore.Audio.Media.DATE_MODIFIED, 0L)
      val addedSec = cursor.getLongOrDefault(MediaStore.Audio.Media.DATE_ADDED, 0L)
      val mime = cursor.getStringOrNull(MediaStore.Audio.Media.MIME_TYPE) ?: "audio/*"
      val relPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        cursor.getStringOrNull(MediaStore.Audio.Media.RELATIVE_PATH)
      } else {
        null
      }
      val itemUri = ContentUris.withAppendedId(collectionUri, id)
      CategoryItem(
        entry = BrowseEntry(
          uri = itemUri,
          name = name,
          isDirectory = false,
          sizeBytes = size,
          lastModifiedMillis = modifiedSec * 1000L,
          mimeType = mime,
          locationLabel = relPath?.trimEnd('/') ?: "Device Audio",
          isSafDocument = true,
          canRead = true,
          canWrite = true,
        ),
        sourceKind = CategorySourceKind.MEDIA_STORE,
        dateAddedMillis = addedSec * 1000L,
        hasExplicitAddedDate = addedSec > 0L,
        durationMs = duration,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        relativePath = relPath,
      )
    }
  }

  private fun queryFilesMediaStore(existingUris: Set<Uri>): List<CategoryItem> {
    val collectionUri = MediaStoreAccessContract.collectionFor(MediaCategory.DOCUMENTS).contentUri ?: return emptyList()
    val projection = buildList {
      add(MediaStore.Files.FileColumns._ID)
      add(MediaStore.Files.FileColumns.DISPLAY_NAME)
      add(MediaStore.Files.FileColumns.SIZE)
      add(MediaStore.Files.FileColumns.DATE_MODIFIED)
      add(MediaStore.Files.FileColumns.DATE_ADDED)
      add(MediaStore.Files.FileColumns.MIME_TYPE)
      add(MediaStore.Files.FileColumns.MEDIA_TYPE)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        add(MediaStore.Files.FileColumns.RELATIVE_PATH)
      }
    }.toTypedArray()

    val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} NOT IN (?,?,?,?)"
    val selectionArgs = arrayOf(
      MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
      MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
      MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString(),
      MediaStore.Files.FileColumns.MEDIA_TYPE_PLAYLIST.toString(),
    )

    return queryCursorSafely(
      uri = collectionUri,
      projection = projection,
      selection = selection,
      selectionArgs = selectionArgs,
      sortOrder = "${MediaStore.Files.FileColumns.DATE_ADDED} DESC",
    ) { cursor ->
      val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID))
      val name = cursor.getStringOrNull(MediaStore.Files.FileColumns.DISPLAY_NAME) ?: return@queryCursorSafely null
      val size = cursor.getLongOrDefault(MediaStore.Files.FileColumns.SIZE, 0L)
      if (size <= 0L && !name.contains('.')) return@queryCursorSafely null
      val modifiedSec = cursor.getLongOrDefault(MediaStore.Files.FileColumns.DATE_MODIFIED, 0L)
      val addedSec = cursor.getLongOrDefault(MediaStore.Files.FileColumns.DATE_ADDED, 0L)
      val mime = cursor.getStringOrNull(MediaStore.Files.FileColumns.MIME_TYPE)
      val relPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        cursor.getStringOrNull(MediaStore.Files.FileColumns.RELATIVE_PATH)
      } else {
        null
      }
      val itemUri = ContentUris.withAppendedId(collectionUri, id)
      if (itemUri in existingUris) return@queryCursorSafely null
      CategoryItem(
        entry = BrowseEntry(
          uri = itemUri,
          name = name,
          isDirectory = false,
          sizeBytes = size,
          lastModifiedMillis = modifiedSec * 1000L,
          mimeType = mime,
          locationLabel = relPath?.trimEnd('/') ?: "Shared MediaStore",
          isSafDocument = true,
          canRead = true,
          canWrite = true,
        ),
        sourceKind = CategorySourceKind.MEDIA_STORE,
        dateAddedMillis = addedSec * 1000L,
        hasExplicitAddedDate = addedSec > 0L,
        relativePath = relPath,
      )
    }
  }

  private fun <T> queryCursorSafely(
    uri: Uri,
    projection: Array<String>,
    selection: String? = null,
    selectionArgs: Array<String>? = null,
    sortOrder: String? = null,
    mapper: (android.database.Cursor) -> T?,
  ): List<T> {
    val out = mutableListOf<T>()
    runCatching {
      context.contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
        while (cursor.moveToNext() && out.size < MAX_MEDIASTORE_ITEMS) {
          runCatching { mapper(cursor) }.getOrNull()?.let(out::add)
        }
      }
    }
    return out
  }

  private suspend fun scanSharedExternalRoots(showHidden: Boolean): List<CategoryItem> {
    val out = mutableListOf<CategoryItem>()
    for (sharedRoot in localManager.getAccessibleExternalStorageRoots()) {
      currentCoroutineContext().ensureActive()
      val root = sharedRoot.directory
      val queue = ArrayDeque<File>()
      queue.add(root)
      var visited = 0
      while (queue.isNotEmpty() && out.size < MAX_TRAVERSAL_ITEMS && visited < MAX_TRAVERSAL_DIRS) {
        currentCoroutineContext().ensureActive()
        val dir = queue.removeFirst()
        if (localManager.isRestrictedAndroidPath(dir)) continue
        visited++
        val children = dir.listFiles() ?: continue
        for (child in children) {
          val hidden = child.isHidden || child.name.startsWith(".")
          if (!showHidden && hidden) continue
          if (child.isDirectory) {
            if (!localManager.isRestrictedAndroidPath(child) && queue.size < MAX_TRAVERSAL_DIRS) {
              queue.add(child)
            }
          } else {
            val entry = localManager.fileToBrowseEntry(child)
            out.add(
              CategoryItem(
                entry = entry,
                sourceKind = CategorySourceKind.APP_WORKSPACE,
                dateAddedMillis = entry.lastModifiedMillis,
                hasExplicitAddedDate = false,
                relativePath = child.parentFile?.let { parent ->
                  val rel = parent.absolutePath.removePrefix(root.absolutePath).trimStart(File.separatorChar)
                  if (rel.isEmpty()) sharedRoot.title else "${sharedRoot.title}/$rel"
                },
              ),
            )
            if (out.size >= MAX_TRAVERSAL_ITEMS) break
          }
        }
      }
    }
    return out
  }

  private suspend fun scanWorkspaceFiles(showHidden: Boolean): List<CategoryItem> {
    val root = localManager.getWorkspaceRoot()
    val out = mutableListOf<CategoryItem>()
    val queue = ArrayDeque<File>()
    queue.add(root)
    var visited = 0
    while (queue.isNotEmpty() && out.size < MAX_TRAVERSAL_ITEMS && visited < MAX_TRAVERSAL_DIRS) {
      currentCoroutineContext().ensureActive()
      val dir = queue.removeFirst()
      visited++
      val children = dir.listFiles() ?: continue
      for (child in children) {
        val hidden = child.isHidden || child.name.startsWith(".")
        if (!showHidden && hidden) continue
        if (child.isDirectory) {
          if (queue.size < MAX_TRAVERSAL_DIRS) queue.add(child)
        } else {
          val entry = localManager.fileToBrowseEntry(child)
          out.add(
            CategoryItem(
              entry = entry,
              sourceKind = CategorySourceKind.APP_WORKSPACE,
              dateAddedMillis = entry.lastModifiedMillis,
              hasExplicitAddedDate = false,
              relativePath = child.parentFile?.let { parent ->
                val rel = parent.absolutePath.removePrefix(root.absolutePath).trimStart(File.separatorChar)
                if (rel.isEmpty()) "App Workspace" else "App Workspace/$rel"
              },
            ),
          )
          if (out.size >= MAX_TRAVERSAL_ITEMS) break
        }
      }
    }
    return out
  }

  private suspend fun scanSafTrees(showHidden: Boolean): List<CategoryItem> {
    val out = mutableListOf<CategoryItem>()
    for (tree in safManager.getPersistedTrees()) {
      currentCoroutineContext().ensureActive()
      val rootDoc = DocumentFile.fromTreeUri(context, tree.uri) ?: continue
      val queue = ArrayDeque<Pair<DocumentFile, String>>()
      queue.add(rootDoc to tree.displayName)
      var visited = 0
      while (queue.isNotEmpty() && out.size < MAX_TRAVERSAL_ITEMS && visited < MAX_TRAVERSAL_DIRS) {
        currentCoroutineContext().ensureActive()
        val (currentDir, pathLabel) = queue.removeFirst()
        visited++
        val children = runCatching { currentDir.listFiles() }.getOrNull() ?: continue
        for (child in children) {
          val name = child.name ?: continue
          val hidden = name.startsWith(".")
          if (!showHidden && hidden) continue
          if (child.isDirectory) {
            if (queue.size < MAX_TRAVERSAL_DIRS) {
              queue.add(child to "$pathLabel/$name")
            }
          } else {
            val entry = BrowseEntry(
              uri = child.uri,
              name = name,
              isDirectory = false,
              sizeBytes = child.length().coerceAtLeast(0L),
              lastModifiedMillis = child.lastModified().coerceAtLeast(0L),
              mimeType = child.type,
              locationLabel = pathLabel,
              isSafDocument = true,
              treeUri = tree.uri,
              parentUri = currentDir.uri,
              isHidden = hidden,
              canRead = child.canRead(),
              canWrite = child.canWrite(),
            )
            out.add(
              CategoryItem(
                entry = entry,
                sourceKind = CategorySourceKind.SAF_TREE,
                dateAddedMillis = entry.lastModifiedMillis,
                hasExplicitAddedDate = false,
                relativePath = pathLabel,
              ),
            )
            if (out.size >= MAX_TRAVERSAL_ITEMS) break
          }
        }
      }
    }
    return out
  }

  private fun mergeAndDeduplicate(
    accessibleItems: List<CategoryItem>,
    mediaStoreItems: List<CategoryItem>,
  ): List<CategoryItem> {
    val bySignature = LinkedHashMap<String, CategoryItem>()
    val seenUris = HashSet<String>()

    fun signatureFor(item: CategoryItem): String =
      "${item.entry.name.lowercase()}|${item.entry.sizeBytes}"

    // Index MediaStore items first so SAF/Workspace items can enrich & take priority when overlapping.
    for (ms in mediaStoreItems) {
      val uriKey = ms.entry.uri.toString()
      if (seenUris.add(uriKey)) {
        bySignature[signatureFor(ms)] = ms
      }
    }

    val extraAccessible = mutableListOf<CategoryItem>()
    for (acc in accessibleItems) {
      val uriKey = acc.entry.uri.toString()
      if (!seenUris.add(uriKey)) continue
      val sig = signatureFor(acc)
      val existingMs = bySignature[sig]
      if (existingMs != null) {
        // Merge rich MediaStore metadata onto the directly-navigable SAF/Workspace entry.
        bySignature[sig] = acc.copy(
          dateAddedMillis = existingMs.dateAddedMillis,
          hasExplicitAddedDate = existingMs.hasExplicitAddedDate,
          width = existingMs.width,
          height = existingMs.height,
          durationMs = existingMs.durationMs,
          title = existingMs.title,
          artist = existingMs.artist,
          album = existingMs.album,
          albumId = existingMs.albumId,
          bucketName = existingMs.bucketName,
        )
      } else {
        extraAccessible.add(acc)
      }
    }

    return buildList(bySignature.size + extraAccessible.size) {
      addAll(bySignature.values)
      addAll(extraAccessible)
    }
  }

  suspend fun loadVideoThumbnail(uri: Uri, targetWidth: Int = 400, targetHeight: Int = 260): ImageBitmap? =
    withContext(dispatchers.io) {
      val key = "vid:${uri}:${targetWidth}x${targetHeight}"
      thumbnailCache.get(key)?.let { return@withContext it }

      val bitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching {
          context.contentResolver.loadThumbnail(uri, Size(targetWidth, targetHeight), null)
        }.getOrNull()
      } else {
        null
      } ?: runCatching {
        val retriever = MediaMetadataRetriever()
        try {
          retriever.setDataSource(context, uri)
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
              0L,
              MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
              targetWidth,
              targetHeight,
            )
          } else {
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
          }
        } finally {
          runCatching { retriever.release() }
        }
      }.getOrNull()

      bitmap?.asImageBitmap()?.also { thumbnailCache.put(key, it) }
    }

  suspend fun loadAudioArtwork(item: CategoryItem, sizePx: Int = 180): ImageBitmap? =
    withContext(dispatchers.io) {
      val key = "art:${item.albumId ?: item.entry.uri}"
      thumbnailCache.get(key)?.let { return@withContext it }

      val albumArtUri = CategoryCatalogHelper.albumArtUri(item.albumId)
      val bitmap: Bitmap? = if (albumArtUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching {
          context.contentResolver.loadThumbnail(albumArtUri, Size(sizePx, sizePx), null)
        }.getOrNull()
      } else if (albumArtUri != null) {
        runCatching {
          context.contentResolver.openInputStream(albumArtUri)?.use { stream ->
            decodeSampledBitmap(stream.readBytes(), sizePx, sizePx)
          }
        }.getOrNull()
      } else {
        null
      } ?: runCatching {
        val retriever = MediaMetadataRetriever()
        try {
          retriever.setDataSource(context, item.entry.uri)
          retriever.embeddedPicture?.let { bytes -> decodeSampledBitmap(bytes, sizePx, sizePx) }
        } finally {
          runCatching { retriever.release() }
        }
      }.getOrNull()

      bitmap?.asImageBitmap()?.also { thumbnailCache.put(key, it) }
    }

  suspend fun loadApkMetadata(item: CategoryItem): ApkMetadata =
    withContext(dispatchers.io) {
      val uriStr = item.entry.uri.toString()
      apkCache.get(uriStr)?.let { return@withContext it }

      val pm = context.packageManager
      var tempFile: File? = null
      val metadata = try {
        val apkPath = if (!item.entry.isSafDocument && !item.entry.localPath.isNullOrBlank()) {
          item.entry.localPath
        } else {
          val dir = File(context.cacheDir, "apk_inspect").apply { mkdirs() }
          val copied = File(dir, "inspect_${System.nanoTime()}.apk")
          tempFile = copied
          context.contentResolver.openInputStream(item.entry.uri)?.use { input ->
            copied.outputStream().use { output ->
              input.copyTo(output, bufferSize = 32 * 1024)
            }
          } ?: return@withContext invalidApkMetadata(uriStr, "Unable to read APK stream.")
          copied.absolutePath
        }

        val info: PackageInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(0L))
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageArchiveInfo(apkPath, 0)
        }

        if (info == null) {
          invalidApkMetadata(uriStr, "Invalid or corrupted APK package.")
        } else {
          val appInfo = info.applicationInfo
          if (appInfo != null) {
            appInfo.sourceDir = apkPath
            appInfo.publicSourceDir = apkPath
          }
          val appLabel = appInfo?.let {
            runCatching { it.loadLabel(pm).toString() }.getOrNull()
          }?.takeIf { it.isNotBlank() } ?: item.entry.name.removeSuffix(".apk")
          val iconBitmap = appInfo?.let {
            runCatching { it.loadIcon(pm).toBitmap(width = 96, height = 96).asImageBitmap() }.getOrNull()
          }
          val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
          } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
          }
          ApkMetadata(
            uriString = uriStr,
            packageName = info.packageName,
            appName = appLabel,
            versionName = info.versionName ?: "Unknown",
            versionCode = versionCode,
            minSdk = appInfo?.minSdkVersion,
            targetSdk = appInfo?.targetSdkVersion,
            isValid = true,
            icon = iconBitmap,
          )
        }
      } catch (t: Throwable) {
        invalidApkMetadata(uriStr, t.message ?: "Unable to parse APK metadata.")
      } finally {
        tempFile?.delete()
      }

      apkCache.put(uriStr, metadata)
      metadata
    }

  fun resolveExplorerBreadcrumbs(entry: BrowseEntry): List<BrowseLocation>? {
    if (!entry.isSafDocument && !entry.localPath.isNullOrBlank()) {
      val parentDir = File(entry.localPath).parentFile ?: return null
      val sharedMatch = localManager.getAccessibleExternalStorageRoots()
        .firstOrNull { parentDir.absolutePath.startsWith(it.directory.absolutePath) }
      if (sharedMatch != null) {
        val rootPath = sharedMatch.directory.absolutePath
        val rootLoc = BrowseLocation.LocalFolder(
          path = rootPath,
          rootPath = rootPath,
          title = sharedMatch.title,
        )
        return buildLocalBreadcrumbs(rootLoc, rootPath, parentDir)
      }

      val workspaceRoot = localManager.getWorkspaceRoot()
      val rootPath = workspaceRoot.absolutePath
      if (!parentDir.absolutePath.startsWith(rootPath)) return null

      val workspaceLoc = storageRepository.getLocalWorkspaceLocation()
      return buildLocalBreadcrumbs(workspaceLoc, rootPath, parentDir)
    }

    if (entry.treeUri != null) {
      val tree = safManager.getPersistedTrees().firstOrNull { it.uri == entry.treeUri }
      val rootTitle = tree?.displayName ?: "Authorized Folder"
      val rootLoc = BrowseLocation.SafFolder(
        treeUri = entry.treeUri,
        folderUri = entry.treeUri,
        title = rootTitle,
      )
      val crumbs = mutableListOf<BrowseLocation>(BrowseLocation.Root, rootLoc)
      val parentUri = entry.parentUri
      if (parentUri != null && parentUri != entry.treeUri) {
        val parentTitle = safManager.resolveFolder(entry.treeUri, parentUri)?.name
          ?: entry.locationLabel.substringAfterLast('/').ifBlank { "Folder" }
        crumbs.add(
          BrowseLocation.SafFolder(
            treeUri = entry.treeUri,
            folderUri = parentUri,
            title = parentTitle,
          ),
        )
      }
      return crumbs
    }
    return null
  }

  private fun buildLocalBreadcrumbs(
    rootLoc: BrowseLocation.LocalFolder,
    rootPath: String,
    parentDir: File,
  ): List<BrowseLocation> {
    val crumbs = mutableListOf<BrowseLocation>(BrowseLocation.Root, rootLoc)
    val rel = parentDir.absolutePath.removePrefix(rootPath).trim(File.separatorChar)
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

  private fun invalidApkMetadata(uriStr: String, reason: String) =
    ApkMetadata(
      uriString = uriStr,
      packageName = null,
      appName = null,
      versionName = null,
      versionCode = null,
      minSdk = null,
      targetSdk = null,
      isValid = false,
      errorMessage = reason,
      icon = null,
    )

  private fun decodeSampledBitmap(bytes: ByteArray, reqWidth: Int, reqHeight: Int): Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    var inSample = 1
    while ((opts.outHeight / inSample) > reqHeight * 2 || (opts.outWidth / inSample) > reqWidth * 2) {
      inSample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
  }

  private fun android.database.Cursor.getStringOrNull(column: String): String? {
    val idx = getColumnIndex(column)
    if (idx < 0 || isNull(idx)) return null
    return getString(idx)
  }

  private fun android.database.Cursor.getLongOrDefault(column: String, default: Long): Long {
    val idx = getColumnIndex(column)
    if (idx < 0 || isNull(idx)) return default
    return getLong(idx)
  }

  private fun android.database.Cursor.getIntOrNull(column: String): Int? {
    val idx = getColumnIndex(column)
    if (idx < 0 || isNull(idx)) return null
    return getInt(idx)
  }

  companion object {
    private const val MAX_MEDIASTORE_ITEMS = 1500
    private const val MAX_TRAVERSAL_DIRS = 400
    private const val MAX_TRAVERSAL_ITEMS = 1500
  }
}
