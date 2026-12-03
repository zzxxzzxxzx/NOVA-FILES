package com.example.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.core.archive.ArchiveFormatDetector
import com.example.core.di.AppContainer
import com.example.core.di.NovaViewModelFactory
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.FileLauncher
import com.example.core.storage.MediaCategory
import com.example.core.storage.StoragePermissionEvent
import com.example.core.storage.StoragePermissionSnapshot
import com.example.core.ui.components.NovaAdaptiveLayoutBox
import com.example.core.ui.components.NovaBottomNavigationBar
import com.example.core.ui.components.NovaNavigationDrawer
import com.example.core.ui.components.NovaNavigationRail
import com.example.core.ui.components.NovaScreenBackground
import com.example.core.ui.components.NovaWindowWidthClass
import com.example.core.ui.components.TopLevelDestination
import com.example.feature.archive.ArchiveBrowserScreen
import com.example.feature.archive.ArchiveBrowserViewModel
import com.example.feature.categories.CategoriesScreen
import com.example.feature.categories.CategoriesViewModel
import com.example.feature.categories.CategoryDetailScreen
import com.example.feature.categories.CategoryDetailViewModel
import com.example.feature.explorer.ExplorerScreen
import com.example.feature.explorer.ExplorerViewModel
import com.example.feature.favorites.FavoritesScreen
import com.example.feature.favorites.FavoritesViewModel
import com.example.feature.home.HomeScreen
import com.example.feature.home.HomeViewModel
import com.example.feature.permissions.StoragePermissionScreen
import com.example.feature.recent.RecentFilesScreen
import com.example.feature.recent.RecentFilesViewModel
import com.example.feature.search.SearchScreen
import com.example.feature.search.SearchViewModel
import com.example.feature.settings.SettingsScreen
import com.example.feature.settings.SettingsViewModel
import com.example.feature.storage.StorageScreen
import com.example.feature.storage.StorageViewModel
import com.example.feature.trash.TrashScreen
import com.example.feature.trash.TrashViewModel
import com.example.feature.viewer.ViewerHostScreen
import com.example.feature.viewer.ViewerHostViewModel
import com.example.ui.theme.NovaTheme
import kotlinx.coroutines.launch

@Composable
fun NovaAppShell(
  appContainer: AppContainer,
  modifier: Modifier = Modifier,
) {
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val permissionSnapshot by appContainer.storagePermissionManager.snapshot.collectAsStateWithLifecycle()

  LaunchedEffect(appContainer.errorHandler) {
    appContainer.errorHandler.errors.collect { error ->
      snackbarHostState.currentSnackbarData?.dismiss()
      snackbarHostState.showSnackbar(message = "${error.title}: ${error.message}")
    }
  }

  LaunchedEffect(Unit) {
    FileLauncher.messages.collect { message ->
      snackbarHostState.currentSnackbarData?.dismiss()
      snackbarHostState.showSnackbar(message = message)
    }
  }

  LaunchedEffect(appContainer.storagePermissionManager) {
    appContainer.storagePermissionManager.events.collect { event ->
      when (event) {
        StoragePermissionEvent.Granted -> {
          appContainer.storageFoundationRepository.refresh()
          appContainer.categoryMediaRepository.markDirtyAndScheduleRefresh()
          snackbarHostState.currentSnackbarData?.dismiss()
          snackbarHostState.showSnackbar("Full storage access granted")
        }
        StoragePermissionEvent.Revoked -> {
          appContainer.storageFoundationRepository.refresh()
          appContainer.categoryMediaRepository.markDirtyAndScheduleRefresh()
          snackbarHostState.currentSnackbarData?.dismiss()
          snackbarHostState.showSnackbar("Full storage access was revoked in Settings")
        }
      }
    }
  }

  val showMessage: (String) -> Unit = { message ->
    scope.launch {
      snackbarHostState.currentSnackbarData?.dismiss()
      snackbarHostState.showSnackbar(message = message)
    }
  }

  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination
  val currentTopLevel =
    TopLevelDestination.entries.firstOrNull { destination ->
      when (destination) {
        TopLevelDestination.HOME -> currentDestination?.hasRoute<NovaRoute.Home>() == true
        TopLevelDestination.SEARCH -> currentDestination?.hasRoute<NovaRoute.Search>() == true
        TopLevelDestination.BROWSE -> currentDestination?.hasRoute<NovaRoute.Explorer>() == true
        TopLevelDestination.CATEGORIES -> currentDestination?.hasRoute<NovaRoute.Categories>() == true
        TopLevelDestination.SETTINGS -> currentDestination?.hasRoute<NovaRoute.Settings>() == true
      }
    }

  val railSelectedDestination =
    when {
      currentTopLevel != null -> currentTopLevel
      currentDestination?.hasRoute<NovaRoute.CategoryDetail>() == true -> TopLevelDestination.CATEGORIES
      else -> null
    }

  val navigateTopLevel: (TopLevelDestination) -> Unit = { destination ->
    if (destination != currentTopLevel) {
      navController.navigate(destination.route) {
        popUpTo(navController.graph.findStartDestination().id) {
          saveState = true
        }
        launchSingleTop = true
        restoreState = true
      }
    }
  }

  val navigateToRoute: (NovaRoute) -> Unit = { route ->
    when (route) {
      NovaRoute.Home -> navigateTopLevel(TopLevelDestination.HOME)
      NovaRoute.Search -> navigateTopLevel(TopLevelDestination.SEARCH)
      NovaRoute.Explorer -> navigateTopLevel(TopLevelDestination.BROWSE)
      NovaRoute.Categories -> navigateTopLevel(TopLevelDestination.CATEGORIES)
      NovaRoute.Settings -> navigateTopLevel(TopLevelDestination.SETTINGS)
      NovaRoute.Storage,
      NovaRoute.Favorites,
      NovaRoute.RecentFiles,
      NovaRoute.Trash,
      NovaRoute.PermissionOnboarding,
      is NovaRoute.Viewer,
      is NovaRoute.CategoryDetail,
      is NovaRoute.ArchiveBrowser -> {
        navController.navigate(route) {
          launchSingleTop = true
        }
      }
    }
  }

  NovaScreenBackground(modifier = modifier) {
    if (permissionSnapshot.shouldShowOnboarding) {
      StoragePermissionScreen(
        snapshot = permissionSnapshot,
        permissionManager = appContainer.storagePermissionManager,
        showBackButton = false,
        onNavigateBack = {},
        onContinueLimited = { appContainer.storagePermissionManager.dismissOnboarding() },
      )
    } else {
      NovaAdaptiveLayoutBox { widthClass ->
        val useRail = widthClass == NovaWindowWidthClass.MEDIUM
        val useDrawer = widthClass == NovaWindowWidthClass.EXPANDED
        val isImmersiveRoute =
          currentDestination?.hasRoute<NovaRoute.Viewer>() == true ||
            currentDestination?.hasRoute<NovaRoute.ArchiveBrowser>() == true ||
            currentDestination?.hasRoute<NovaRoute.PermissionOnboarding>() == true
        val showBottomBar = widthClass == NovaWindowWidthClass.COMPACT && currentTopLevel != null
        val showNavigationRail = useRail && !isImmersiveRoute
        val showNavigationDrawer = useDrawer && !isImmersiveRoute

        Scaffold(
          containerColor = Color.Transparent,
          contentWindowInsets = WindowInsets(0, 0, 0, 0),
          snackbarHost = {
            SnackbarHost(
              hostState = snackbarHostState,
              modifier = Modifier.padding(horizontal = NovaTheme.spacing.md, vertical = NovaTheme.spacing.xs),
            ) { data ->
              Snackbar(
                snackbarData = data,
                shape = NovaTheme.shapes.button,
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                actionColor = MaterialTheme.colorScheme.inversePrimary,
              )
            }
          },
          bottomBar = {
            if (showBottomBar) {
              NovaBottomNavigationBar(
                currentDestination = currentTopLevel,
                onSelectDestination = navigateTopLevel,
              )
            }
          },
        ) { innerPadding ->
          Row(
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding),
          ) {
            if (showNavigationRail) {
              NovaNavigationRail(
                currentDestination = railSelectedDestination,
                onSelectDestination = navigateTopLevel,
                onOpenSearch = { navigateToRoute(NovaRoute.Search) },
              )
            }

            if (showNavigationDrawer) {
              NovaNavigationDrawer(
                currentDestination = railSelectedDestination,
                onSelectDestination = navigateTopLevel,
              )
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
              NovaNavHost(
                navController = navController,
                appContainer = appContainer,
                permissionSnapshot = permissionSnapshot,
                onNavigateToRoute = navigateToRoute,
                onShowMessage = showMessage,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun NovaNavHost(
  navController: NavHostController,
  appContainer: AppContainer,
  permissionSnapshot: StoragePermissionSnapshot,
  onNavigateToRoute: (NovaRoute) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val recordOpened: (BrowseEntry) -> Unit = { entry ->
    if (!entry.isDirectory) {
      scope.launch {
        appContainer.recentFilesRepository.recordOpened(entry)
      }
    }
  }

  val openEntryOrArchive: (BrowseEntry, List<BrowseEntry>, BrowseLocation?) -> Unit = { entry, peers, location ->
    recordOpened(entry)
    when {
      FileLauncher.isApkEntry(entry) -> {
        FileLauncher.installApk(context, entry, appContainer.errorHandler)
      }
      ArchiveFormatDetector.isKnownArchive(entry) -> {
        appContainer.archiveSessionCoordinator.openArchive(entry)
        onNavigateToRoute(NovaRoute.ArchiveBrowser(entry.uri.toString()))
      }
      else -> {
        appContainer.viewerManager.prepareViewer(entry, peers, location)
        onNavigateToRoute(NovaRoute.Viewer(entry.uri.toString()))
      }
    }
  }

  NavHost(
    navController = navController,
    startDestination = NovaRoute.Home,
    enterTransition = { fadeIn(animationSpec = tween(150)) },
    exitTransition = { fadeOut(animationSpec = tween(120)) },
    popEnterTransition = { fadeIn(animationSpec = tween(150)) },
    popExitTransition = { fadeOut(animationSpec = tween(120)) },
  ) {
    composable<NovaRoute.Home> {
      val vm: HomeViewModel = viewModel(
        factory = NovaViewModelFactory {
          HomeViewModel(
            storageRepository = appContainer.storageFoundationRepository,
            themePreferencesRepository = appContainer.themePreferencesRepository,
            categoryMediaRepository = appContainer.categoryMediaRepository,
            viewerManager = appContainer.viewerManager,
            favoritesRepository = appContainer.favoritesRepository,
            recentFilesRepository = appContainer.recentFilesRepository,
            trashRepository = appContainer.trashRepository,
          )
        },
      )
      LaunchedEffect(vm) {
        vm.messages.collect { msg -> onShowMessage(msg) }
      }
      val state by vm.uiState.collectAsStateWithLifecycle()
      HomeScreen(
        uiState = state,
        onNavigate = onNavigateToRoute,
        onRefreshStorage = vm::refreshStorage,
        onRequestFullStorageAccess = { onNavigateToRoute(NovaRoute.PermissionOnboarding) },
        onOpenInternalStorage = {
          val primary = appContainer.storageFoundationRepository.getPrimarySharedStorageLocation()
          if (primary != null) {
            appContainer.requestExplorerNavigation(listOf(BrowseLocation.Root, primary))
          } else {
            appContainer.requestExplorerNavigation(listOf(BrowseLocation.Root))
            onShowMessage("Grant Full Storage Access or authorize a folder via SAF")
          }
          onNavigateToRoute(NovaRoute.Explorer)
        },
        onOpenDownloads = {
          val primary = appContainer.storageFoundationRepository.getPrimarySharedStorageLocation()
          val downloads = appContainer.storageFoundationRepository.getDownloadsLocation()
          if (primary != null && downloads != null) {
            appContainer.requestExplorerNavigation(listOf(BrowseLocation.Root, primary, downloads))
          } else {
            appContainer.requestExplorerNavigation(listOf(BrowseLocation.Root))
            onShowMessage("Grant Full Storage Access or authorize Downloads via SAF")
          }
          onNavigateToRoute(NovaRoute.Explorer)
        },
        onOpenQuickLocation = { location ->
          val breadcrumbs = when (location) {
            is BrowseLocation.LocalFolder -> {
              val primary = appContainer.storageFoundationRepository.getPrimarySharedStorageLocation()
              if (
                primary != null &&
                location.path != location.rootPath &&
                primary.rootPath == location.rootPath
              ) {
                listOf(BrowseLocation.Root, primary, location)
              } else {
                listOf(BrowseLocation.Root, location)
              }
            }
            is BrowseLocation.SafFolder -> listOf(BrowseLocation.Root, location)
            BrowseLocation.Root -> listOf(BrowseLocation.Root)
          }
          appContainer.requestExplorerNavigation(breadcrumbs)
          onNavigateToRoute(NovaRoute.Explorer)
        },
        onOpenRecentFile = { recentItem ->
          vm.openRecentFile(recentItem) { entry, peers ->
            openEntryOrArchive(entry, peers, null)
          }
        },
        onOpenFavorite = { favItem ->
          vm.openFavorite(
            item = favItem,
            onOpenFile = { entry, peers ->
              openEntryOrArchive(entry, peers, null)
            },
            onOpenFolder = { crumbs ->
              appContainer.requestExplorerNavigation(crumbs)
              onNavigateToRoute(NovaRoute.Explorer)
            },
          )
        },
        onOpenLocation = { entry ->
          vm.openLocation(entry) { crumbs ->
            appContainer.requestExplorerNavigation(crumbs)
            onNavigateToRoute(NovaRoute.Explorer)
          }
        },
        onToggleFavorite = vm::toggleFavorite,
        onRemoveRecent = vm::removeRecent,
        onInstallApk = { entry ->
          recordOpened(entry)
          FileLauncher.installApk(context, entry, appContainer.errorHandler)
        },
        onShareEntry = { entry -> FileLauncher.shareEntries(context, listOf(entry), appContainer.errorHandler) },
        onInspectProperties = vm::inspectProperties,
        onDismissProperties = vm::dismissProperties,
        onShowMessage = onShowMessage,
      )
    }

    composable<NovaRoute.Explorer> {
      val vm: ExplorerViewModel = viewModel(
        factory = NovaViewModelFactory {
          ExplorerViewModel(
            storageRepository = appContainer.storageFoundationRepository,
            themePreferencesRepository = appContainer.themePreferencesRepository,
            errorHandler = appContainer.errorHandler,
            viewerManager = appContainer.viewerManager,
            archiveEngine = appContainer.archiveEngine,
            archiveSessionCoordinator = appContainer.archiveSessionCoordinator,
            categoryMediaRepository = appContainer.categoryMediaRepository,
            favoritesRepository = appContainer.favoritesRepository,
            recentFilesRepository = appContainer.recentFilesRepository,
            trashRepository = appContainer.trashRepository,
            storageAnalyzerRepository = appContainer.storageAnalyzerRepository,
          )
        },
      )
      LaunchedEffect(vm) {
        vm.messages.collect { msg -> onShowMessage(msg) }
      }
      val pendingCrumbs by appContainer.pendingExplorerBreadcrumbs.collectAsStateWithLifecycle()
      LaunchedEffect(pendingCrumbs) {
        pendingCrumbs?.let { crumbs ->
          vm.openBreadcrumbs(crumbs)
          appContainer.consumeExplorerNavigation()
        }
      }
      val state by vm.uiState.collectAsStateWithLifecycle()
      ExplorerScreen(
        uiState = state,
        onSafTreeSelected = vm::onSafTreeSelected,
        onReleaseTree = vm::onReleaseTree,
        onOpenTree = vm::openSafTree,
        onOpenLocalWorkspace = vm::openLocalWorkspace,
        onOpenLocalFolder = vm::openLocalLocation,
        onRequestFullStorageAccess = { onNavigateToRoute(NovaRoute.PermissionOnboarding) },
        onOpenFolder = vm::openFolder,
        onOpenFile = { entry ->
          openEntryOrArchive(entry, state.entries, state.currentLocation)
        },
        onBreadcrumbClick = vm::navigateToBreadcrumb,
        onNavigateUp = vm::handleBack,
        onRefresh = vm::refreshCurrentLocation,
        onSetViewMode = vm::setViewMode,
        onSetSortOrder = vm::setSortOrder,
        onToggleFoldersFirst = vm::setFoldersFirst,
        onToggleHiddenFiles = vm::setShowHiddenFiles,
        onToggleSelection = vm::toggleSelection,
        onEnterSelectionWith = vm::enterSelectionWith,
        onSelectAll = vm::selectAll,
        onClearSelection = vm::clearSelection,
        onOpenFolderSearch = vm::openFolderSearch,
        onCloseFolderSearch = vm::closeFolderSearch,
        onFolderSearchQueryChange = vm::onFolderSearchQueryChange,
        onOpenGlobalSearch = { onNavigateToRoute(NovaRoute.Search) },
        onShowCreateFolder = vm::showCreateFolderDialog,
        onCreateFolder = vm::createFolder,
        onShowRename = vm::showRenameDialog,
        onRenameEntry = vm::renameEntry,
        onShowDelete = vm::showDeleteDialog,
        onConfirmDelete = vm::confirmDelete,
        onConfirmPermanentDeleteFallback = vm::confirmPermanentDeleteFallback,
        mediaStoreTrashRequests = vm.mediaStoreTrashRequests,
        onMediaStoreTrashCompleted = vm::onMediaStoreTrashCompleted,
        onOpenTrash = { onNavigateToRoute(NovaRoute.Trash) },
        onStageClipboard = vm::stageClipboard,
        onClearClipboard = vm::clearClipboard,
        onExecutePaste = vm::executePaste,
        onCancelOperation = vm::cancelActiveOperation,
        onShareEntries = { entries -> FileLauncher.shareEntries(context, entries, appContainer.errorHandler) },
        onShowProperties = vm::showProperties,
        onShowCreateArchive = vm::showCreateArchiveDialog,
        onCreateZipArchive = vm::createZipArchive,
        onToggleFavorite = vm::toggleFavorite,
        onToggleSelectionFavorite = vm::toggleFavorites,
        onDismissDialog = vm::dismissDialog,
      )
    }

    composable<NovaRoute.Categories> {
      val vm: CategoriesViewModel = viewModel(
        factory = NovaViewModelFactory {
          CategoriesViewModel(
            categoryRepository = appContainer.categoryMediaRepository,
            storageRepository = appContainer.storageFoundationRepository,
          )
        },
      )
      val state by vm.uiState.collectAsStateWithLifecycle()
      CategoriesScreen(
        uiState = state,
        onOpenCategory = { category ->
          onNavigateToRoute(NovaRoute.CategoryDetail(category.name))
        },
        onOpenStorageAnalysis = { onNavigateToRoute(NovaRoute.Storage) },
        onOpenSearch = { onNavigateToRoute(NovaRoute.Search) },
        onRefresh = vm::refresh,
      )
    }

    composable<NovaRoute.CategoryDetail> { backStackEntry ->
      val route = backStackEntry.toRoute<NovaRoute.CategoryDetail>()
      val category = MediaCategory.entries.firstOrNull { it.name == route.categoryKey } ?: MediaCategory.IMAGES
      val vm: CategoryDetailViewModel = viewModel(
        key = "category_${category.name}",
        factory = NovaViewModelFactory {
          CategoryDetailViewModel(
            category = category,
            categoryRepository = appContainer.categoryMediaRepository,
            storageRepository = appContainer.storageFoundationRepository,
            themePreferencesRepository = appContainer.themePreferencesRepository,
            errorHandler = appContainer.errorHandler,
            favoritesRepository = appContainer.favoritesRepository,
            recentFilesRepository = appContainer.recentFilesRepository,
            trashRepository = appContainer.trashRepository,
          )
        },
      )
      val state by vm.uiState.collectAsStateWithLifecycle()
      CategoryDetailScreen(
        uiState = state,
        viewModel = vm,
        onNavigateBack = { navController.popBackStack() },
        onOpenViewer = { entry, peers ->
          recordOpened(entry)
          appContainer.viewerManager.prepareViewer(entry, peers, null)
          onNavigateToRoute(NovaRoute.Viewer(entry.uri.toString()))
        },
        onOpenArchive = { entry ->
          recordOpened(entry)
          appContainer.archiveSessionCoordinator.openArchive(entry)
          onNavigateToRoute(NovaRoute.ArchiveBrowser(entry.uri.toString()))
        },
        onOpenExternal = { entry ->
          recordOpened(entry)
          FileLauncher.openFile(context, entry, appContainer.errorHandler)
        },
        onInstallApk = { entry ->
          recordOpened(entry)
          FileLauncher.installApk(context, entry, appContainer.errorHandler)
        },
        onShareEntries = { entries -> FileLauncher.shareEntries(context, entries, appContainer.errorHandler) },
        onNavigateToLocation = { crumbs ->
          appContainer.requestExplorerNavigation(crumbs)
          onNavigateToRoute(NovaRoute.Explorer)
        },
        onShowMessage = onShowMessage,
      )
    }

    composable<NovaRoute.Search> {
      val vm: SearchViewModel = viewModel(
        factory = NovaViewModelFactory {
          SearchViewModel(
            storageRepository = appContainer.storageFoundationRepository,
            categoryRepository = appContainer.categoryMediaRepository,
            themePreferencesRepository = appContainer.themePreferencesRepository,
            favoritesRepository = appContainer.favoritesRepository,
          )
        },
      )
      LaunchedEffect(vm) {
        vm.messages.collect { msg -> onShowMessage(msg) }
      }
      val state by vm.uiState.collectAsStateWithLifecycle()
      SearchScreen(
        uiState = state,
        onQueryChange = vm::onQueryChange,
        onFilterChange = vm::onFilterChange,
        onDateFilterChange = vm::onDateFilterChange,
        onToggleMinSize = vm::onToggleMinSize,
        onOpenEntry = { entry ->
          openEntryOrArchive(entry, state.results, null)
        },
        onOpenFolder = { entry ->
          val crumbs = vm.resolveFolderBreadcrumbs(entry, openDirectory = true)
          if (crumbs != null) {
            appContainer.requestExplorerNavigation(crumbs)
            onNavigateToRoute(NovaRoute.Explorer)
          } else {
            onShowMessage("Cannot open folder \"${entry.name}\" in Browse")
          }
        },
        onOpenLocation = { entry ->
          val crumbs = vm.resolveFolderBreadcrumbs(entry, openDirectory = false)
          if (crumbs != null) {
            appContainer.requestExplorerNavigation(crumbs)
            onNavigateToRoute(NovaRoute.Explorer)
          } else {
            onShowMessage("Location unavailable (${entry.locationLabel.ifBlank { "Scoped MediaStore" }})")
          }
        },
        onToggleFavorite = vm::toggleFavorite,
        onInstallApk = { entry ->
          recordOpened(entry)
          FileLauncher.installApk(context, entry, appContainer.errorHandler)
        },
        onShareEntry = { entry -> FileLauncher.shareEntries(context, listOf(entry), appContainer.errorHandler) },
        onInspectProperties = vm::openProperties,
        onDismissProperties = vm::dismissProperties,
        onNavigateBack = { navController.popBackStack() },
        onShowMessage = onShowMessage,
      )
    }

    composable<NovaRoute.Storage> {
      val vm: StorageViewModel = viewModel(
        factory = NovaViewModelFactory {
          StorageViewModel(
            storageRepository = appContainer.storageFoundationRepository,
            analyzerRepository = appContainer.storageAnalyzerRepository,
            categoryRepository = appContainer.categoryMediaRepository,
            errorHandler = appContainer.errorHandler,
            favoritesRepository = appContainer.favoritesRepository,
            recentFilesRepository = appContainer.recentFilesRepository,
            trashRepository = appContainer.trashRepository,
          )
        },
      )
      val state by vm.uiState.collectAsStateWithLifecycle()
      StorageScreen(
        uiState = state,
        viewModel = vm,
        onNavigateBack = { navController.popBackStack() },
        onOpenEntry = { entry, peers ->
          openEntryOrArchive(entry, peers, null)
        },
        onOpenCategory = { category ->
          onNavigateToRoute(NovaRoute.CategoryDetail(category.name))
        },
        onShareEntries = { entries ->
          FileLauncher.shareEntries(context, entries, appContainer.errorHandler)
        },
        onOpenTrash = { onNavigateToRoute(NovaRoute.Trash) },
        onRequestFullStorageAccess = { onNavigateToRoute(NovaRoute.PermissionOnboarding) },
        onShowMessage = onShowMessage,
      )
    }

    composable<NovaRoute.Favorites> {
      val vm: FavoritesViewModel = viewModel(
        factory = NovaViewModelFactory {
          FavoritesViewModel(
            favoritesRepository = appContainer.favoritesRepository,
            storageRepository = appContainer.storageFoundationRepository,
            themePreferencesRepository = appContainer.themePreferencesRepository,
          )
        },
      )
      LaunchedEffect(vm) {
        vm.messages.collect { msg -> onShowMessage(msg) }
      }
      val state by vm.uiState.collectAsStateWithLifecycle()
      FavoritesScreen(
        uiState = state,
        onNavigateBack = { navController.popBackStack() },
        onRefresh = vm::refresh,
        onSelectFilter = vm::setFilter,
        onOpenFavorite = { favItem ->
          vm.openFavorite(
            item = favItem,
            onOpenFile = { entry, peers ->
              openEntryOrArchive(entry, peers, null)
            },
            onOpenFolder = { crumbs ->
              appContainer.requestExplorerNavigation(crumbs)
              onNavigateToRoute(NovaRoute.Explorer)
            },
          )
        },
        onOpenLocation = { favItem ->
          vm.openLocation(favItem) { crumbs ->
            appContainer.requestExplorerNavigation(crumbs)
            onNavigateToRoute(NovaRoute.Explorer)
          }
        },
        onRemoveFavorite = vm::removeFavorite,
        onRemoveUnavailable = vm::removeUnavailableFavorites,
        onInstallApk = { entry ->
          recordOpened(entry)
          FileLauncher.installApk(context, entry, appContainer.errorHandler)
        },
        onShareEntry = { entry -> FileLauncher.shareEntries(context, listOf(entry), appContainer.errorHandler) },
        onInspectProperties = vm::inspectProperties,
        onDismissProperties = vm::dismissProperties,
      )
    }

    composable<NovaRoute.RecentFiles> {
      val vm: RecentFilesViewModel = viewModel(
        factory = NovaViewModelFactory {
          RecentFilesViewModel(
            recentFilesRepository = appContainer.recentFilesRepository,
            favoritesRepository = appContainer.favoritesRepository,
            storageRepository = appContainer.storageFoundationRepository,
            themePreferencesRepository = appContainer.themePreferencesRepository,
          )
        },
      )
      LaunchedEffect(vm) {
        vm.messages.collect { msg -> onShowMessage(msg) }
      }
      val state by vm.uiState.collectAsStateWithLifecycle()
      RecentFilesScreen(
        uiState = state,
        onNavigateBack = { navController.popBackStack() },
        onRefresh = vm::refresh,
        onOpenRecent = { recentItem ->
          vm.openRecent(recentItem) { entry, peers ->
            openEntryOrArchive(entry, peers, null)
          }
        },
        onOpenLocation = { recentItem ->
          vm.openLocation(recentItem) { crumbs ->
            appContainer.requestExplorerNavigation(crumbs)
            onNavigateToRoute(NovaRoute.Explorer)
          }
        },
        onToggleFavorite = vm::toggleFavorite,
        onRemoveRecent = vm::removeRecent,
        onRemoveUnavailable = vm::removeUnavailable,
        onRequestClearHistory = vm::requestClearHistory,
        onConfirmClearHistory = vm::confirmClearHistory,
        onDismissClearHistory = vm::dismissClearHistory,
        onInstallApk = { entry ->
          recordOpened(entry)
          FileLauncher.installApk(context, entry, appContainer.errorHandler)
        },
        onShareEntry = { entry -> FileLauncher.shareEntries(context, listOf(entry), appContainer.errorHandler) },
        onInspectProperties = vm::inspectProperties,
        onDismissProperties = vm::dismissProperties,
      )
    }

    composable<NovaRoute.Trash> {
      val vm: TrashViewModel = viewModel(
        factory = NovaViewModelFactory {
          TrashViewModel(
            trashRepository = appContainer.trashRepository,
            categoryRepository = appContainer.categoryMediaRepository,
            analyzerRepository = appContainer.storageAnalyzerRepository,
            favoritesRepository = appContainer.favoritesRepository,
            recentFilesRepository = appContainer.recentFilesRepository,
          )
        },
      )
      val state by vm.uiState.collectAsStateWithLifecycle()
      TrashScreen(
        uiState = state,
        viewModel = vm,
        onNavigateBack = { navController.popBackStack() },
        onShowMessage = onShowMessage,
      )
    }

    composable<NovaRoute.Settings> {
      val vm: SettingsViewModel = viewModel(
        factory = NovaViewModelFactory {
          SettingsViewModel(appContainer.themePreferencesRepository)
        },
      )
      val settings by vm.themeSettings.collectAsStateWithLifecycle()
      SettingsScreen(
        themeSettings = settings,
        permissionSnapshot = permissionSnapshot,
        onSelectThemeMode = vm::setThemeMode,
        onSelectAccentPreset = vm::setAccentPreset,
        onSaveCustomHex = vm::setCustomAccentHex,
        onResetAccentDefault = vm::resetAccentToDefault,
        onSelectDefaultViewMode = vm::setDefaultViewMode,
        onSelectSortOrder = vm::setDefaultSortOrder,
        onToggleFoldersFirst = vm::setFoldersFirst,
        onToggleShowExtensions = vm::setShowFileExtensions,
        onToggleShowHiddenFiles = vm::setShowHiddenFiles,
        onOpenStorageSettings = { onNavigateToRoute(NovaRoute.Storage) },
        onOpenTrash = { onNavigateToRoute(NovaRoute.Trash) },
        onOpenPermissionSettings = { onNavigateToRoute(NovaRoute.PermissionOnboarding) },
      )
    }

    composable<NovaRoute.PermissionOnboarding> {
      StoragePermissionScreen(
        snapshot = permissionSnapshot,
        permissionManager = appContainer.storagePermissionManager,
        showBackButton = true,
        onNavigateBack = { navController.popBackStack() },
        onContinueLimited = {
          appContainer.storagePermissionManager.dismissOnboarding()
          navController.popBackStack()
        },
      )
    }

    composable<NovaRoute.Viewer> {
      val hostVm: ViewerHostViewModel = viewModel(
        factory = NovaViewModelFactory {
          ViewerHostViewModel(
            viewerManager = appContainer.viewerManager,
            storageRepository = appContainer.storageFoundationRepository,
            errorHandler = appContainer.errorHandler,
            favoritesRepository = appContainer.favoritesRepository,
            recentFilesRepository = appContainer.recentFilesRepository,
            trashRepository = appContainer.trashRepository,
            categoryMediaRepository = appContainer.categoryMediaRepository,
            storageAnalyzerRepository = appContainer.storageAnalyzerRepository,
          )
        },
      )
      ViewerHostScreen(
        appContainer = appContainer,
        hostViewModel = hostVm,
        onNavigateBack = { navController.popBackStack() },
        onOpenExternal = { entry ->
          recordOpened(entry)
          if (FileLauncher.isApkEntry(entry)) {
            FileLauncher.installApk(context, entry, appContainer.errorHandler)
          } else {
            FileLauncher.openFile(context, entry, appContainer.errorHandler)
          }
        },
        onShare = { entry -> FileLauncher.shareEntries(context, listOf(entry), appContainer.errorHandler) },
        onShowMessage = onShowMessage,
      )
    }

    composable<NovaRoute.ArchiveBrowser> { backStackEntry ->
      val route = backStackEntry.toRoute<NovaRoute.ArchiveBrowser>()
      val vm: ArchiveBrowserViewModel = viewModel(
        key = "archive_${route.uriString}",
        factory = NovaViewModelFactory {
          ArchiveBrowserViewModel(
            archiveEngine = appContainer.archiveEngine,
            archiveSessionCoordinator = appContainer.archiveSessionCoordinator,
            storageRepository = appContainer.storageFoundationRepository,
            viewerManager = appContainer.viewerManager,
            categoryMediaRepository = appContainer.categoryMediaRepository,
            errorHandler = appContainer.errorHandler,
          )
        },
      )
      val state by vm.uiState.collectAsStateWithLifecycle()
      ArchiveBrowserScreen(
        uiState = state,
        viewModel = vm,
        onNavigateBack = { navController.popBackStack() },
        onOpenViewer = { previewUri ->
          onNavigateToRoute(NovaRoute.Viewer(previewUri))
        },
        onOpenExternal = { entry ->
          recordOpened(entry)
          FileLauncher.openFile(context, entry, appContainer.errorHandler)
        },
        onShareEntry = { entry -> FileLauncher.shareEntries(context, listOf(entry), appContainer.errorHandler) },
        onShowMessage = onShowMessage,
      )
    }
  }
}
