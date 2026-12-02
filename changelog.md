# Changelog — NOVA Files

All notable changes to NOVA Files will be documented in this file.

## [v1.17.0] — 2026-12-02 (NOVA Files — Home Screen Redesign)
- **Home Dashboard**: Refreshed the Home header and adaptive Quick Access grid, added repository-backed Quick Locations for internal, removable, and authorized storage, and tightened the Recent Files section with type, size, and modified-date details.
- **Navigation & Data**: Connected quick locations to their actual Browse paths and retained existing Storage Analyzer, Search, Favorites, Trash, recent-file actions, and APK opening behavior.
- **Build & APK Export**: Bumped version to `v1.17.0` (`versionCode = 20`) and exported the matching debug APK to the release.

## [v1.16.0] — 2026-12-02 (NOVA Files — Modern Minimal Design Foundation)
- **Adaptive Application Shell**: Added a persistent Search destination and responsive shell navigation with a compact bottom bar, medium-width rail, and expanded-width labeled drawer, preserving existing route and file-operation behavior.
- **Reusable Design Tokens**: Centralized button and navigation icon sizing, applied the shared button shape token, and retained existing light/dark themes, accent presets, and custom HEX colors.

## [v1.13.0] — 2026-12-01 (NOVA Files — Material 3 Consistency & UI Polish)
- **Unified Top App Bars & Selection Headers**: Added optional `leadingBadge`, `isSelectionMode`, and `showBottomDivider` to `NovaTopBar`, migrating `HomeScreen`'s custom `TopAppBar` and `ExplorerScreen`'s `SelectionTopBar` plus `TrashScreen`, `CategoryDetailScreen`, `StorageScreen`, and `ArchiveBrowserScreen` selection states to the shared `NovaTopBar` (`surfaceContainerHigh` + `Close` icon + divider).
- **Shared Banners, Empty/Error States & Destructive Actions**: Added shared `NovaWarningBanner` (`errorContainer`/`onErrorContainer`) for unavailable Favorites/Recent items, `extraActions` on `NovaErrorState`, and `isDestructive` support on `NovaOutlinedButton` (`TrashScreen` & `StorageScreen` delete actions), simplifying wrapped action layouts in `CategoryDetailScreen` and `ArchiveBrowserScreen`.
- **Material 3 Tokens, Contrast & Touch Targets**: Replaced remaining `NovaTheme.shapes.*` references with `MaterialTheme.shapes`, fixed `onPrimaryContainer` icon contrast in `StoragePermissionScreen`, refined typography weights (`SemiBold`/token defaults) across charts, breadcrumbs, sort menus, and viewers, unified `42.dp` tinted icon badges and `NovaTheme.spacing.xs` top content padding, wrapped `StorageScreen` recovery buttons in `FlowRow`, and enforced `minimumInteractiveComponentSize()` on viewer/settings controls.
- **Build & APK Export**: Bumped version to `v1.13.0` (`versionCode = 16`), verified build compilation, and exported updated `NOVA Files.apk` to the project root.

## [v1.12.0] — 2026-12-01 (NOVA Files — App-wide Material 3 UI Migration)
- **Full-App Screen Migration**: Migrated every remaining screen, viewer, dialog, sheet, selection bar, and list/grid item across Home, Browse/Explorer, Search, Categories & Category Details, Favorites, Recent Files, Storage Analyzer, Archive Manager, Trash, Permissions, Image/Video/Audio/PDF/Text Viewers, and Settings to native `androidx.compose.material3` components consuming the centralized `NovaFilesTheme`.
- **Standardized Material 3 Surfaces & Selection Controls**: Adopted `NovaSelectableCard`, M3 `Checkbox`, `RadioButton`, `Switch`, `TopAppBar`, `ModalBottomSheet` with `ListItem`, `NovaFilterChip`, `NovaErrorState`, `NovaStatusPill`, `LinearProgressIndicator` with `surfaceContainerHighest` track colors, and standardized `extraLarge` `AlertDialog`s (`surfaceContainerHigh`) while preserving all business logic, ViewModels, repositories, navigation, and `testTag`s.
- **Build & APK Export**: Bumped version to `v1.12.0` (`versionCode = 15`), verified compilation, and exported updated `NOVA Files.apk` to the project root.

## [v1.11.0] — 2026-12-01 (NOVA Files — Material 3 Design System Foundation)
- **Centralized Material 3 Color System**: Expanded `Theme.kt`, `Color.kt`, `ThemeConfig.kt`, and `NovaDesignTokens.kt` to populate complete Material 3 `ColorScheme` roles (`primary`, `secondary`, contrast-tuned analogous `tertiary` + containers, 5-step `surfaceContainerLowest`..`surfaceContainerHighest`, `surfaceDim`/`surfaceBright`, `inverseSurface`/`inverseOnSurface`/`inversePrimary`, `errorContainer`/`onErrorContainer`, `outline`/`outlineVariant`, and `scrim`), keeping `NovaTheme.surface` backed directly by the active M3 `ColorScheme` while preserving all 16 accent presets and custom HEX picker persistence.
- **Complete M3 Typography & Shapes**: Populated all 15 Material 3 `Typography` roles (`displayLarge`..`labelSmall`) with scalable `sp` units and all 5 Material 3 `Shapes` roles (`extraSmall`..`extraLarge`) aligned with `NovaShapes`.
- **Standardized Material 3 Component Foundation**: Upgraded `NovaTopBar` to official `TopAppBar`, `NovaSearchBar` to M3 `OutlinedTextField`, `NovaCard` to M3 `Card`, added M3 `NovaFilterChip`, `NovaTonalButton`, and `NovaErrorState`, aligned `NovaBottomNavigationBar`/`NovaNavigationRail` with `surfaceContainer` hierarchy, and removed remaining legacy glass descriptions (`metadata.json`). Updated version to `v1.11.0` (`versionCode = 14`).

## [v1.10.0] — 2026-12-01 (NOVA Files — Trash & File Recovery)
- **Trash Core & Storage Compatibility**: Added persistent `DataStoreTrashRepository` (`TrashModels.kt`, `TrashRepository.kt`) routing deletions into safe recovery across local filesystem (`LOCAL_VAULT` recursive verified move/copy), SAF providers (`SAF_VAULT` verified backup with `FLAG_SUPPORTS_DELETE`/`FLAG_SUPPORTS_MOVE` checks), and Android 11+ MediaStore (`MEDIA_STORE_NATIVE` via `MediaStore.createTrashRequest`), with explicit confirmation dialogs whenever safe trashing is unsupported.
- **Trash Management UI & Safe Recovery**: Implemented `TrashScreen` and `TrashViewModel` matching the Clean Minimal Design System with List/Grid toggle, search, sorting, multi-select restore/delete, Empty Trash confirmation, original location metadata, conflict resolution (`Keep Both`, `Replace`, `Cancel`), and missing-parent folder recovery prompts.
- **Cross-App Integration**: Routed deletions in Explorer, Categories, Storage Analyzer, and Viewers through Trash while syncing Favorites, Recent Files, Categories, and Storage Analyzer state, plus Trash shortcuts on Home, Browse, Storage Analyzer, and Settings. Updated version to `v1.10.0` (`versionCode = 13`) and rebuilt `app-debug.apk`.

## [v1.9.1] — 2026-12-01 (NOVA Files — Favorites & Recent Files Loading/Error Polish)
- **Loading & Error States**: Added explicit `isLoading` and `errorMessage` state tracking in `FavoritesRepository` and `RecentFilesRepository`, propagating DataStore load/decode/write failures cleanly to `HomeScreen`, `FavoritesScreen`, and `RecentFilesScreen` with dedicated loading indicators, retry actions, and empty states.
- **Home Properties Support**: Wired real `FilePropertiesDialog` inspection (`inspectProperties` / `dismissProperties`) for Favorite and Recent File rows on Home.
- **Testing & Build**: Expanded `FavoritesAndRecentTest` for loading/error state verification and rebuilt `app-debug.apk`.

## [v1.9.0] — 2026-12-01 (NOVA Files — Favorites & Recent Files)
- **Favorites Persistence & Management**: Replaced the placeholder `FavoritesViewModel` with a DataStore-backed `FavoritesRepository` (`DataStoreFavoritesRepository`), added All/Folders/Files filters, opening pinned files or jumping directly into pinned folders and parent locations in Browse, graceful unavailable-item detection, and one-tap cleanup in `FavoritesScreen`.
- **True Opened-File Recent History**: Implemented `RecentFilesRepository` (`DataStoreRecentFilesRepository`) to record files actually opened through NOVA Files (built-in viewers, Archive Browser, external `Open With`, and APK installer), keeping `Recent Files` distinct from Categories `Recently Added`, deduplicating reopened files with updated access timestamps, supporting individual removal, unavailable cleanup, and Clear History confirmation.
- **Cross-Screen Integration & Lifecycle Sync**: Wired Favorite star toggles, Favorite/Recent context menus, "Open File Location", and multi-select batch Favorite actions across Home, Browse/Explorer, Categories, Search, and all built-in Viewers (`ViewerTopBar`), while syncing renames, moves, and deletions from Explorer, Categories, Storage Analyzer, and Viewers.
- **Testing & Verification**: Added Robolectric persistence and lifecycle tests (`FavoritesAndRecentTest`), updated app version to `v1.9.0` (`versionCode = 11`), and rebuilt `app-debug.apk`.

## [v1.8.0] — 2026-12-01 (NOVA Files — Clean Minimal Design System)
- **Liquid Glass Removal**: Removed all glassmorphism, translucent card fills, blur/glow surfaces, decorative gradients, and unnecessary elevation shadows; replaced with solid Material 3 surfaces and crisp `1.dp` hairline borders (`NovaDesignTokens.kt`, `NovaScreenBackground.kt`, `NovaSurfaceComponents.kt`).
- **Dynamic 16-Preset & Custom Accent Color System**: Added 16 curated preset accents (`Ocean Blue`, `Cyan`, `Teal`, `Emerald Green`, `Lime`, `Amber`, `Orange`, `Coral`, `Red`, `Pink`, `Rose`, `Violet`, `Purple`, `Indigo`, `Slate`, `Graphite`) plus a Custom HSV color picker + `#RRGGBB` HEX input dialog (`CustomAccentColorDialog`) with live Light/Dark preview, contrast-safe variant generation (`AccentColorUtils.generateAccessibleVariants`), and reset to `Ocean Blue`.
- **Full Screen Redesign**: Redesigned Home (with compact Categories summary strip), Browse/Explorer, Categories, Search, Settings (segmented Theme selector + Appearance customization), Storage Analyzer, Permissions, Archive Browser, and built-in Viewers with fast lightweight transitions while preserving startup theme preload (`ThemeInitState`) and all file/APK/media/archive features.
- **Testing & Verification**: Updated unit and Robolectric startup tests (`NovaFoundationUnitTest`, `ThemeStartupInitTest`) and rebuilt `app-debug.apk`.

## [v1.7.2] — 2026-11-30 (NOVA Files — Eliminate Startup Theme Flash)
- **Single-Source Async Theme Initialization**: Added `ThemeInitState` (`Loading` / `Ready`) in `DataStoreThemePreferencesRepository` with `ReplaceFileCorruptionHandler` fallback and eager IO preload in `NovaFilesApplication.onCreate`, avoiding duplicate storage and main-thread disk I/O.
- **Launch Window / Pre-Draw Hold**: Updated `MainActivity` to hold the first frame via `ViewTreeObserver.OnPreDrawListener` and defer `NovaFilesTheme` composition until `ThemeInitState.Ready` emits the saved theme mode and accent color.
- **Testing & Verification**: Added `ThemeStartupInitTest` and assembled `app-debug.apk`.

## [v1.7.1] — 2026-11-30 (NOVA Files — Fix APK Installation and Android Package Installer Integration)
- **Correct APK URI Handling**: Fixed document URI resolution in `FileLauncher` to correctly preserve valid `content://` URIs (from MediaStore and SAF) and securely map local paths or `file://` URIs via `FileProvider`, eliminating "Invalid document URI" errors when tapping APK files.
- **Android Package Installer Integration**: Implemented launching `ACTION_VIEW` intents with MIME type `application/vnd.android.package-archive`, including `FLAG_GRANT_READ_URI_PERMISSION` and `ClipData` permissions.
- **Unknown App Installation Permission**: Added `REQUEST_INSTALL_PACKAGES` permission in `AndroidManifest.xml` and automated check for `canRequestPackageInstalls()` on API 26+ with automatic fallback to `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES`.
- **Testing & Verification**: Assembled debug APK (`app-debug.apk`) successfully.

## [v1.7.0] — 2026-11-30 (Phase 8: Full Storage Access Implementation)
- **Primary Permission Strategy**: Upgraded storage permission model from SAF-only onboarding to native Full Storage Access (`MANAGE_EXTERNAL_STORAGE` on Android 11+ / API 30+, falling back to `ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION` and `ACTION_APPLICATION_DETAILS_SETTINGS`; runtime `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` with `maxSdkVersion="29"` for Android 8–10).
- **Permission Onboarding UI & State Management**: Created centralized `StoragePermissionManager` and `StoragePermissionScreen` supporting clean live permission checks, OEM settings intent fallbacks, recheck actions, and limited-access continuation.
- **Shared Storage & OS Protections**: Integrated direct browsing of Internal Shared Storage and removable volumes, added quick folder chips, and protected OS-restricted directories (`Android/data` and `Android/obb`).
- **Testing & Verification**: Added comprehensive Robolectric unit tests for permission state machine transitions, settings fallbacks, and `Android/data`/`obb` security enforcement. Assembled `app-debug.apk`.

## [v1.6.0] — 2026-11-30 (Phase 7: Storage Analyzer & Storage Management)
- **Storage Dashboard**: Implemented capacity breakdown, used/available stats, category storage consumption charts, and partial/full analysis status indicators.
- **Advanced Cleanups**: Added Large Files threshold selector, Old Files date/age preset filter, Duplicates detector (byte-verified SHA-256 comparison keeping newest copy), Empty Folders finder, and Cleanup Assistant with reclaimable space estimation and MediaStore delete intent integration.

## [v1.5.0] — 2026-11-30 (Phase 6: Archive Manager)
- **Archive Management**: Implemented ZIP archive browsing, creation with compression level selection, password protection support, and selective extraction.

## [v1.4.0] — 2026-11-30 (Phase 5: Categories & Media Management)
- **Media Discovery**: Implemented structured category views for Images, Videos, Audio, Documents, APK files, and Archives backed by MediaStore and storage repositories.
- **Media Gallery**: Responsive thumbnail grid gallery with multi-select and batch actions.

## [v1.3.0] — 2026-11-30 (Phase 4: File Viewer & Media Preview)
- **In-App Viewers**: Implemented fullscreen image viewer with pinch-to-zoom and pan, video player, audio player, text reader, PDF viewer, and external application intent launcher for unsupported formats.

## [v1.2.0] — 2026-11-30 (Phase 3: Real File Explorer Engine)
- **Storage Engine**: Connected Browse to real local permitted storage, Storage Access Framework (SAF) tree permissions, ContentResolver, and DocumentFile operations (copy, move, rename, delete, create folder, search).

## [v1.1.0] — 2026-11-30 (App Icon Generation)
- **Adaptive Launcher Icon**: Created custom adaptive vector launcher icon with clean Liquid Glass branding.

## [v1.0.0] — 2026-11-30 (Phase 1: UI/UX & Main Navigation)
- **Core Architecture**: Established Jetpack Compose UI, Clean Liquid Glass design system, Oceanic Blue/Cyan theme, dynamic light/dark modes, and 4-destination bottom navigation (Home, Browse, Categories, Settings).
