package com.example.core.analyzer

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import com.example.core.categories.CategoryItem
import com.example.core.categories.CategoryMediaRepository
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.storage.BrowseEntry
import com.example.core.storage.LocalPermittedStorageManager
import com.example.core.storage.SafTreeAccessManager
import com.example.core.storage.StorageFoundationRepository
import com.example.core.storage.StoragePermissionManager
import com.example.core.theme.ThemePreferencesRepository
import com.example.core.viewer.ViewerManager
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class StorageAnalyzerRepository(
  private val context: Context,
  private val storageRepository: StorageFoundationRepository,
  private val categoryRepository: CategoryMediaRepository,
  private val safManager: SafTreeAccessManager,
  private val localManager: LocalPermittedStorageManager,
  private val permissionManager: StoragePermissionManager,
  private val themePreferencesRepository: ThemePreferencesRepository,
  private val viewerManager: ViewerManager,
  private val dispatchers: DispatcherProvider,
  private val duplicateDetector: DuplicateDetector = DuplicateDetector(),
) {
  private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
  private val mutex = Mutex()

  private val _snapshot = MutableStateFlow(StorageAnalysisSnapshot())
  val snapshot: StateFlow<StorageAnalysisSnapshot> = _snapshot.asStateFlow()

  private val _scanProgress = MutableStateFlow<AnalyzerScanProgress?>(null)
  val scanProgress: StateFlow<AnalyzerScanProgress?> = _scanProgress.asStateFlow()

  @Volatile
  private var stale = true

  init {
    scope.launch {
      storageRepository.persistedTrees.collect {
        invalidateAnalysis()
      }
    }
    scope.launch {
      permissionManager.events.collect {
        duplicateDetector.invalidateCache()
        invalidateAnalysis()
      }
    }
    scope.launch {
      viewerManager.modifications.collect {
        duplicateDetector.invalidateCache()
        invalidateAnalysis()
      }
    }
    scope.launch {
      categoryRepository.snapshot.collect {
        if (it.lastUpdatedMillis > 0L) {
          stale = true
        }
      }
    }
  }

  fun isAnalysisStale(): Boolean = stale

  fun invalidateAnalysis() {
    stale = true
  }

  suspend fun runAnalysis(
    forceRefresh: Boolean = false,
    includeDuplicates: Boolean = false,
  ): StorageAnalysisSnapshot = withContext(dispatchers.io) {
    mutex.withLock {
      val current = _snapshot.value
      val alreadyFresh = !forceRefresh && !stale && current.lastAnalyzedMillis > 0L
      if (alreadyFresh && (!includeDuplicates || current.duplicateScanCompleted)) {
        return@withContext current
      }

      try {
        _scanProgress.value = AnalyzerScanProgress(
          phaseLabel = "Scanning accessible storage…",
          detail = "Refreshing volumes and category index",
        )
        storageRepository.refresh()
        val indexSnapshot = categoryRepository.ensureLoaded(force = forceRefresh)
        val items = indexSnapshot.items
        val breakdowns = AnalyzerCatalogHelper.computeCategoryBreakdowns(items)

        _scanProgress.value = AnalyzerScanProgress(
          phaseLabel = "Scanning for empty folders…",
          detail = "Checking App Workspace and authorized SAF trees",
        )
        val showHidden = themePreferencesRepository.themeSettings.first().showHiddenFiles
        val emptyResult = findEmptyFolders(showHidden)

        var dupGroups = if (!forceRefresh && !stale) current.duplicateGroups else emptyList()
        var dupDone = if (!forceRefresh && !stale) current.duplicateScanCompleted else false
        var dupSkipped = if (!forceRefresh && !stale) current.duplicateSkippedCount else 0

        if (includeDuplicates) {
          val dupResult = duplicateDetector.detectDuplicates(
            items = items,
            openStream = ::openInputStreamForItem,
            onProgress = { phase, detail, done, total ->
              _scanProgress.value = AnalyzerScanProgress(
                phaseLabel = phase,
                detail = detail,
                completed = done,
                total = total,
              )
            },
          )
          dupGroups = dupResult.groups
          dupDone = true
          dupSkipped = dupResult.skippedFilesCount
        }

        val trees = safManager.getPersistedTrees()
        val reasons = buildIncompleteReasons(
          persistedTreeCount = trees.size,
          revokedTreeCount = trees.count { !it.canRead },
          emptySkipped = emptyResult.skippedCount,
          dupSkipped = dupSkipped,
          totalIndexedCount = items.size,
        )

        val updated = StorageAnalysisSnapshot(
          analyzedTotalBytes = items.sumOf { it.entry.sizeBytes.coerceAtLeast(0L) },
          analyzedFileCount = items.size,
          categoryBreakdowns = breakdowns,
          allAnalyzedItems = items,
          duplicateGroups = dupGroups,
          duplicateScanCompleted = dupDone,
          duplicateSkippedCount = dupSkipped,
          emptyFolders = emptyResult.folders,
          emptyFoldersSkippedCount = emptyResult.skippedCount,
          scannedSafTreeCount = trees.count { it.canRead },
          incompleteReasons = reasons,
          lastAnalyzedMillis = System.currentTimeMillis(),
        )
        _snapshot.value = updated
        stale = false
        updated
      } catch (ce: CancellationException) {
        throw ce
      } finally {
        _scanProgress.value = null
      }
    }
  }

  private fun openInputStreamForItem(item: CategoryItem): InputStream? {
    val entry = item.entry
    return if (!entry.isSafDocument && !entry.localPath.isNullOrBlank()) {
      val file = File(entry.localPath)
      if (file.exists() && file.canRead()) file.inputStream() else null
    } else {
      runCatching { context.contentResolver.openInputStream(entry.uri) }.getOrNull()
    }
  }

  private suspend fun findEmptyFolders(showHidden: Boolean): EmptyScanResult {
    val found = mutableListOf<EmptyFolderEntry>()
    var skipped = 0

    // 1. Accessible shared external storage roots (when Full Storage Access is granted)
    if (permissionManager.hasLiveFullStorageAccess()) {
      for (sharedRoot in localManager.getAccessibleExternalStorageRoots()) {
        currentCoroutineContext().ensureActive()
        val res = scanLocalEmptyFolders(
          rootDir = sharedRoot.directory,
          rootLabel = sharedRoot.title,
          showHidden = showHidden,
          skipStandardTopLevelDirs = sharedRoot.isPrimary,
        )
        found.addAll(res.folders)
        skipped += res.skippedCount
      }
    }

    // 2. Local App Workspace
    val workspaceRoot = localManager.getWorkspaceRoot()
    val localResult = scanLocalEmptyFolders(
      rootDir = workspaceRoot,
      rootLabel = "App Workspace",
      showHidden = showHidden,
      skipStandardTopLevelDirs = false,
    )
    found.addAll(localResult.folders)
    skipped += localResult.skippedCount

    // 3. Persisted SAF trees (fallback / removable drives)
    for (tree in safManager.getPersistedTrees()) {
      currentCoroutineContext().ensureActive()
      if (!tree.canRead) {
        skipped++
        continue
      }
      val rootDoc = runCatching { DocumentFile.fromTreeUri(context, tree.uri) }.getOrNull()
      if (rootDoc == null || !rootDoc.canRead()) {
        skipped++
        continue
      }
      val safRes = scanSafEmptyFolders(
        treeUri = tree.uri,
        rootDoc = rootDoc,
        rootLabel = tree.displayName,
        showHidden = showHidden,
      )
      found.addAll(safRes.folders)
      skipped += safRes.skippedCount
    }

    return EmptyScanResult(
      folders = found.sortedWith(compareByDescending<EmptyFolderEntry> { it.depth }.thenBy { it.displayPath }),
      skippedCount = skipped,
    )
  }

  private suspend fun scanLocalEmptyFolders(
    rootDir: File,
    rootLabel: String,
    showHidden: Boolean,
    skipStandardTopLevelDirs: Boolean,
  ): EmptyScanResult {
    val found = mutableListOf<EmptyFolderEntry>()
    var skipped = 0
    val queue = ArrayDeque<Pair<File, Int>>()
    queue.add(rootDir to 0)
    var visited = 0

    while (queue.isNotEmpty() && visited < MAX_EMPTY_SCAN_DIRS) {
      currentCoroutineContext().ensureActive()
      val (dir, depth) = queue.removeFirst()
      if (localManager.isRestrictedAndroidPath(dir)) continue
      visited++
      val children = dir.listFiles()
      if (children == null) {
        skipped++
        continue
      }
      val isProtectedStandard = skipStandardTopLevelDirs && depth == 1 && dir.name in PROTECTED_SYSTEM_MEDIA_DIRS
      if (dir.absolutePath != rootDir.absolutePath && !isProtectedStandard && children.isEmpty()) {
        val rel = dir.absolutePath.removePrefix(rootDir.absolutePath).trimStart(File.separatorChar)
        found.add(
          EmptyFolderEntry(
            entry = localManager.fileToBrowseEntry(dir),
            displayPath = "$rootLabel/$rel",
            depth = depth,
            sourceLabel = rootLabel,
          ),
        )
      } else {
        for (child in children) {
          if (!child.isDirectory) continue
          if (localManager.isRestrictedAndroidPath(child)) continue
          val hidden = child.isHidden || child.name.startsWith(".")
          if (!showHidden && hidden) continue
          if (queue.size < MAX_EMPTY_SCAN_DIRS) {
            queue.add(child to depth + 1)
          }
        }
      }
    }
    if (queue.isNotEmpty()) skipped += queue.size
    return EmptyScanResult(found, skipped)
  }

  private suspend fun scanSafEmptyFolders(
    treeUri: android.net.Uri,
    rootDoc: DocumentFile,
    rootLabel: String,
    showHidden: Boolean,
  ): EmptyScanResult {
    val found = mutableListOf<EmptyFolderEntry>()
    var skipped = 0
    val queue = ArrayDeque<SafDirNode>()
    queue.add(SafDirNode(doc = rootDoc, parentUri = null, path = rootLabel, depth = 0))
    var visited = 0

    while (queue.isNotEmpty() && visited < MAX_EMPTY_SCAN_DIRS) {
      currentCoroutineContext().ensureActive()
      val node = queue.removeFirst()
      visited++
      val children = runCatching { node.doc.listFiles() }.getOrNull()
      if (children == null) {
        skipped++
        continue
      }
      // Never flag the authorized root tree itself as an empty folder to delete.
      if (node.depth > 0 && children.isEmpty()) {
        val name = node.doc.name ?: "Empty Folder"
        found.add(
          EmptyFolderEntry(
            entry = BrowseEntry(
              uri = node.doc.uri,
              name = name,
              isDirectory = true,
              sizeBytes = 0L,
              lastModifiedMillis = node.doc.lastModified().coerceAtLeast(0L),
              mimeType = null,
              locationLabel = node.path,
              isSafDocument = true,
              treeUri = treeUri,
              parentUri = node.parentUri,
              isHidden = name.startsWith("."),
              canRead = node.doc.canRead(),
              canWrite = node.doc.canWrite(),
              childCount = 0,
            ),
            displayPath = node.path,
            depth = node.depth,
            sourceLabel = rootLabel,
          ),
        )
      } else {
        for (child in children) {
          if (!child.isDirectory) continue
          val name = child.name ?: continue
          val hidden = name.startsWith(".")
          if (!showHidden && hidden) continue
          if (queue.size < MAX_EMPTY_SCAN_DIRS) {
            queue.add(
              SafDirNode(
                doc = child,
                parentUri = node.doc.uri,
                path = "${node.path}/$name",
                depth = node.depth + 1,
              ),
            )
          }
        }
      }
    }
    if (queue.isNotEmpty()) skipped += queue.size
    return EmptyScanResult(found, skipped)
  }

  private fun buildIncompleteReasons(
    persistedTreeCount: Int,
    revokedTreeCount: Int,
    emptySkipped: Int,
    dupSkipped: Int,
    totalIndexedCount: Int,
  ): List<String> = buildList {
    val perm = permissionManager.refreshPermissionState()
    if (perm.isGranted) {
      add("Android OS continues to protect Android/data, Android/obb, system partitions, and other apps' private internal directories.")
    } else {
      add("Full Storage Access is not granted — analysis currently covers MediaStore collections, App Workspace, and authorized SAF folders.")
      if (persistedTreeCount == 0) {
        add("Grant Full Storage Access (or authorize individual folders via SAF) to inspect Downloads, Documents, and general folders.")
      }
    }
    if (revokedTreeCount > 0) {
      add("$revokedTreeCount authorized SAF folder(s) could not be read (permission revoked or storage unmounted).")
    }
    if (emptySkipped > 0 || dupSkipped > 0) {
      add("Skipped ${emptySkipped + dupSkipped} unreadable or capped item(s) during traversal.")
    }
    if (totalIndexedCount >= 3000) {
      add("Large collection cap reached for responsive analysis; refine via folder browsing for exhaustive checks.")
    }
  }

  private data class SafDirNode(
    val doc: DocumentFile,
    val parentUri: android.net.Uri?,
    val path: String,
    val depth: Int,
  )

  private data class EmptyScanResult(
    val folders: List<EmptyFolderEntry>,
    val skippedCount: Int,
  )

  companion object {
    private const val MAX_EMPTY_SCAN_DIRS = 500
    private val PROTECTED_SYSTEM_MEDIA_DIRS = setOf(
      "Alarms", "Android", "Audiobooks", "DCIM", "Documents", "Download",
      "Movies", "Music", "Notifications", "Pictures", "Podcasts", "Ringtones",
    )
  }
}
