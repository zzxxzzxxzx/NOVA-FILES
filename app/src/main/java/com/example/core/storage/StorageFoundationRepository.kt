package com.example.core.storage

import android.net.Uri
import android.os.Environment
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.error.ErrorHandler
import com.example.core.error.NovaError
import com.example.core.result.NovaResult
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface StorageFoundationRepository {
  val volumes: StateFlow<NovaResult<List<StorageVolumeSummary>>>
  val persistedTrees: StateFlow<List<PersistedSafTree>>
  val sharedStorageRoots: StateFlow<List<BrowseLocation.LocalFolder>>
  val permissionSnapshot: StateFlow<StoragePermissionSnapshot>
  val capabilitySnapshot: Flow<StorageCapabilitySnapshot>
  val fileOperationEngine: FileOperationEngine

  fun getLocalWorkspaceLocation(): BrowseLocation.LocalFolder
  fun getPrimarySharedStorageLocation(): BrowseLocation.LocalFolder?
  fun getDownloadsLocation(): BrowseLocation.LocalFolder?
  fun getQuickSharedFolders(): List<BrowseLocation.LocalFolder>
  suspend fun refresh(): NovaResult<List<StorageVolumeSummary>>
  suspend fun registerSafTree(uri: Uri): NovaResult<PersistedSafTree>
  suspend fun releaseSafTree(uri: Uri): NovaResult<Unit>
  suspend fun listLocation(location: BrowseLocation, showHidden: Boolean): NovaResult<List<BrowseEntry>>
  suspend fun listSafChildren(treeUri: Uri, folderUri: Uri? = null): NovaResult<List<BrowseEntry>>
}

class DefaultStorageFoundationRepository(
  private val inspector: StorageCapabilityInspector,
  private val safManager: SafTreeAccessManager,
  private val localManager: LocalPermittedStorageManager,
  private val permissionManager: StoragePermissionManager,
  override val fileOperationEngine: FileOperationEngine,
  private val dispatchers: DispatcherProvider,
  private val errorHandler: ErrorHandler,
) : StorageFoundationRepository {

  private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)

  private val _volumes = MutableStateFlow<NovaResult<List<StorageVolumeSummary>>>(NovaResult.Loading)
  override val volumes: StateFlow<NovaResult<List<StorageVolumeSummary>>> = _volumes.asStateFlow()

  private val _persistedTrees = MutableStateFlow<List<PersistedSafTree>>(emptyList())
  override val persistedTrees: StateFlow<List<PersistedSafTree>> = _persistedTrees.asStateFlow()

  private val _sharedStorageRoots = MutableStateFlow<List<BrowseLocation.LocalFolder>>(emptyList())
  override val sharedStorageRoots: StateFlow<List<BrowseLocation.LocalFolder>> = _sharedStorageRoots.asStateFlow()

  override val permissionSnapshot: StateFlow<StoragePermissionSnapshot> = permissionManager.snapshot

  override val capabilitySnapshot: Flow<StorageCapabilitySnapshot> =
    combine(_volumes, _persistedTrees, permissionManager.snapshot) { volumeResult, trees, _ ->
      val removableCount =
        (volumeResult as? NovaResult.Success)?.data?.count { it.isRemovable && it.isMounted } ?: 0
      inspector.inspectPlatformCapabilities(
        persistedSafCount = trees.size,
        removableCount = removableCount,
      )
    }

  init {
    scope.launch {
      permissionManager.events.collect {
        refresh()
      }
    }
  }

  override fun getLocalWorkspaceLocation(): BrowseLocation.LocalFolder {
    val root = localManager.getWorkspaceRoot()
    return BrowseLocation.LocalFolder(
      path = root.absolutePath,
      rootPath = root.absolutePath,
      title = "App Workspace",
    )
  }

  override fun getPrimarySharedStorageLocation(): BrowseLocation.LocalFolder? {
    if (!permissionManager.hasLiveFullStorageAccess()) return null
    val root = localManager.getPrimarySharedStorageRoot() ?: return null
    return BrowseLocation.LocalFolder(
      path = root.absolutePath,
      rootPath = root.absolutePath,
      title = "Internal Shared Storage",
    )
  }

  override fun getDownloadsLocation(): BrowseLocation.LocalFolder? {
    val primary = getPrimarySharedStorageLocation() ?: return null
    val downloads = localManager.getCommonSharedFolder(Environment.DIRECTORY_DOWNLOADS) ?: return null
    return BrowseLocation.LocalFolder(
      path = downloads.absolutePath,
      rootPath = primary.rootPath,
      title = "Downloads",
    )
  }

  override fun getQuickSharedFolders(): List<BrowseLocation.LocalFolder> {
    val primary = getPrimarySharedStorageLocation() ?: return emptyList()
    val candidates = listOf(
      Environment.DIRECTORY_DOWNLOADS to "Downloads",
      Environment.DIRECTORY_DOCUMENTS to "Documents",
      Environment.DIRECTORY_DCIM to "DCIM",
      Environment.DIRECTORY_PICTURES to "Pictures",
      Environment.DIRECTORY_MUSIC to "Music",
      Environment.DIRECTORY_MOVIES to "Movies",
    )
    return candidates.mapNotNull { (dirName, label) ->
      val folder = localManager.getCommonSharedFolder(dirName) ?: return@mapNotNull null
      BrowseLocation.LocalFolder(
        path = folder.absolutePath,
        rootPath = primary.rootPath,
        title = label,
      )
    }
  }

  override suspend fun refresh(): NovaResult<List<StorageVolumeSummary>> =
    withContext(dispatchers.io) {
      runCatching {
        val permState = permissionManager.refreshPermissionState()
        val mounted = inspector.inspectMountedVolumes()
        val trees = safManager.getPersistedTrees()
        val externalRoots = if (permState.isGranted) {
          localManager.getAccessibleExternalStorageRoots().map { root ->
            BrowseLocation.LocalFolder(
              path = root.directory.absolutePath,
              rootPath = root.directory.absolutePath,
              title = root.title,
            )
          }
        } else {
          emptyList()
        }
        _persistedTrees.value = trees
        _sharedStorageRoots.value = externalRoots
        val result = NovaResult.Success(mounted)
        _volumes.value = result
        result
      }.getOrElse { throwable ->
        val error = NovaError.Unexpected(
          message = "Failed to inspect mounted storage volumes.",
          cause = throwable,
        )
        _volumes.value = NovaResult.Error(error)
        errorHandler.report(error)
        NovaResult.Error(error)
      }
    }

  override suspend fun registerSafTree(uri: Uri): NovaResult<PersistedSafTree> =
    withContext(dispatchers.io) {
      safManager.persistTreePermission(uri).fold(
        onSuccess = { tree ->
          _persistedTrees.value = safManager.getPersistedTrees()
          NovaResult.Success(tree)
        },
        onFailure = {
          val error = NovaError.SafTreeNotGranted()
          errorHandler.report(error)
          NovaResult.Error(error)
        },
      )
    }

  override suspend fun releaseSafTree(uri: Uri): NovaResult<Unit> =
    withContext(dispatchers.io) {
      safManager.releaseTreePermission(uri).fold(
        onSuccess = {
          _persistedTrees.value = safManager.getPersistedTrees()
          NovaResult.Success(Unit)
        },
        onFailure = {
          val error = NovaError.InvalidUri()
          errorHandler.report(error)
          NovaResult.Error(error)
        },
      )
    }

  override suspend fun listLocation(
    location: BrowseLocation,
    showHidden: Boolean,
  ): NovaResult<List<BrowseEntry>> =
    withContext(dispatchers.io) {
      when (location) {
        BrowseLocation.Root -> NovaResult.Success(emptyList())
        is BrowseLocation.SafFolder -> {
          safManager.listChildren(location.treeUri, location.folderUri, showHidden).fold(
            onSuccess = { entries -> NovaResult.Success(entries) },
            onFailure = { throwable ->
              val err = if (throwable is SecurityException) {
                NovaError.StorageAccessDenied(throwable.message ?: "Access revoked for folder.")
              } else {
                NovaError.InvalidUri("Could not read contents of the selected folder.")
              }
              NovaResult.Error(err)
            },
          )
        }
        is BrowseLocation.LocalFolder -> {
          localManager.listDirectory(location.path, showHidden).fold(
            onSuccess = { entries -> NovaResult.Success(entries) },
            onFailure = { throwable ->
              val err = if (throwable is SecurityException) {
                NovaError.StorageAccessDenied(throwable.message ?: "Access denied.")
              } else {
                NovaError.OperationFailed("Directory Unavailable", File(location.path).name + " could not be read.")
              }
              NovaResult.Error(err)
            },
          )
        }
      }
    }

  override suspend fun listSafChildren(
    treeUri: Uri,
    folderUri: Uri?,
  ): NovaResult<List<BrowseEntry>> =
    listLocation(
      location = BrowseLocation.SafFolder(treeUri, folderUri ?: treeUri, ""),
      showHidden = true,
    )
}
