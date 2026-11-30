package com.example.core.di

import android.content.Context
import com.example.core.archive.ArchiveEngine
import com.example.core.archive.ArchiveSessionCoordinator
import com.example.core.categories.CategoryMediaRepository
import com.example.core.dispatchers.DefaultDispatcherProvider
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.error.DefaultErrorHandler
import com.example.core.error.ErrorHandler
import com.example.core.storage.AndroidStorageCapabilityInspector
import com.example.core.storage.BrowseLocation
import com.example.core.storage.DefaultStorageFoundationRepository
import com.example.core.storage.FileOperationEngine
import com.example.core.storage.LocalPermittedStorageManager
import com.example.core.storage.SafTreeAccessManager
import com.example.core.storage.StorageCapabilityInspector
import com.example.core.storage.StorageFoundationRepository
import com.example.core.theme.DataStoreThemePreferencesRepository
import com.example.core.theme.ThemePreferencesRepository
import com.example.core.viewer.PlaybackPositionRepository
import com.example.core.viewer.ViewerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface AppContainer {
  val appContext: Context
  val dispatchers: DispatcherProvider
  val errorHandler: ErrorHandler
  val themePreferencesRepository: ThemePreferencesRepository
  val storageFoundationRepository: StorageFoundationRepository
  val viewerManager: ViewerManager
  val playbackPositionRepository: PlaybackPositionRepository
  val categoryMediaRepository: CategoryMediaRepository
  val archiveEngine: ArchiveEngine
  val archiveSessionCoordinator: ArchiveSessionCoordinator
  val pendingExplorerBreadcrumbs: StateFlow<List<BrowseLocation>?>
  fun requestExplorerNavigation(breadcrumbs: List<BrowseLocation>)
  fun consumeExplorerNavigation()
}

class DefaultAppContainer(context: Context) : AppContainer {
  override val appContext: Context = context.applicationContext

  override val dispatchers: DispatcherProvider by lazy {
    DefaultDispatcherProvider()
  }

  override val errorHandler: ErrorHandler by lazy {
    DefaultErrorHandler()
  }

  override val themePreferencesRepository: ThemePreferencesRepository by lazy {
    DataStoreThemePreferencesRepository(
      context = appContext,
      dispatchers = dispatchers,
      errorHandler = errorHandler,
    )
  }

  private val storageInspector: StorageCapabilityInspector by lazy {
    AndroidStorageCapabilityInspector(appContext)
  }

  private val safTreeAccessManager: SafTreeAccessManager by lazy {
    SafTreeAccessManager(appContext)
  }

  private val localPermittedStorageManager: LocalPermittedStorageManager by lazy {
    LocalPermittedStorageManager(appContext)
  }

  private val fileOperationEngine: FileOperationEngine by lazy {
    FileOperationEngine(
      context = appContext,
      safManager = safTreeAccessManager,
      localManager = localPermittedStorageManager,
      dispatchers = dispatchers,
    )
  }

  override val storageFoundationRepository: StorageFoundationRepository by lazy {
    DefaultStorageFoundationRepository(
      inspector = storageInspector,
      safManager = safTreeAccessManager,
      localManager = localPermittedStorageManager,
      fileOperationEngine = fileOperationEngine,
      dispatchers = dispatchers,
      errorHandler = errorHandler,
    )
  }

  override val viewerManager: ViewerManager by lazy {
    ViewerManager(appContext)
  }

  override val playbackPositionRepository: PlaybackPositionRepository by lazy {
    PlaybackPositionRepository(
      context = appContext,
      dispatchers = dispatchers,
    )
  }

  override val categoryMediaRepository: CategoryMediaRepository by lazy {
    CategoryMediaRepository(
      context = appContext,
      storageRepository = storageFoundationRepository,
      safManager = safTreeAccessManager,
      localManager = localPermittedStorageManager,
      themePreferencesRepository = themePreferencesRepository,
      viewerManager = viewerManager,
      dispatchers = dispatchers,
    )
  }

  override val archiveEngine: ArchiveEngine by lazy {
    ArchiveEngine(
      context = appContext,
      safManager = safTreeAccessManager,
      localManager = localPermittedStorageManager,
      dispatchers = dispatchers,
    )
  }

  override val archiveSessionCoordinator: ArchiveSessionCoordinator by lazy {
    ArchiveSessionCoordinator()
  }

  private val _pendingExplorerBreadcrumbs = MutableStateFlow<List<BrowseLocation>?>(null)
  override val pendingExplorerBreadcrumbs: StateFlow<List<BrowseLocation>?> =
    _pendingExplorerBreadcrumbs.asStateFlow()

  override fun requestExplorerNavigation(breadcrumbs: List<BrowseLocation>) {
    _pendingExplorerBreadcrumbs.value = breadcrumbs
  }

  override fun consumeExplorerNavigation() {
    _pendingExplorerBreadcrumbs.value = null
  }
}
