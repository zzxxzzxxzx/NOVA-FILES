package com.example.core.storage

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class StoragePermissionState(val label: String) {
  NOT_REQUESTED("Not Requested"),
  ACCESS_REQUIRED("Access Required"),
  SETTINGS_OPENED("Settings Opened"),
  ACCESS_GRANTED("Access Granted"),
  ACCESS_DENIED("Access Denied"),
  ACCESS_REVOKED("Access Revoked"),
}

data class StoragePermissionSnapshot(
  val state: StoragePermissionState,
  val isGranted: Boolean,
  val isAllFilesAccessApi: Boolean,
  val isLegacyRuntimeApi: Boolean,
  val hasRequestedBefore: Boolean,
  val onboardingDismissed: Boolean,
  val canDirectBrowseSharedRoot: Boolean,
  val settingsIntentError: String? = null,
  val statusDescription: String,
) {
  val shouldShowOnboarding: Boolean
    get() = !isGranted && !onboardingDismissed
}

sealed interface StoragePermissionEvent {
  data object Granted : StoragePermissionEvent
  data object Revoked : StoragePermissionEvent
}

/**
 * Centralized version-aware storage permission manager.
 * - Android 11+ (API 30+): MANAGE_EXTERNAL_STORAGE checked live via [Environment.isExternalStorageManager]
 *   and requested via [Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION] with fallback.
 * - Android 8–10 (API 26–29): READ_EXTERNAL_STORAGE / WRITE_EXTERNAL_STORAGE runtime permissions.
 *
 * Persisted SharedPreferences store UI flags only (`has_requested`, `was_ever_granted`,
 * `onboarding_dismissed`). Live OS permission state is always re-evaluated dynamically.
 */
class StoragePermissionManager(
  private val context: Context,
  private val sdkIntProvider: () -> Int = { Build.VERSION.SDK_INT },
  private val liveGrantChecker: (() -> Boolean)? = null,
) {

  private val uiPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private var settingsOpenedInSession: Boolean = false
  private var deniedInSession: Boolean = false
  private var lastSettingsError: String? = null
  private var lastKnownGranted: Boolean? = null

  private val _snapshot = MutableStateFlow(computeSnapshot())
  val snapshot: StateFlow<StoragePermissionSnapshot> = _snapshot.asStateFlow()

  private val _events = MutableSharedFlow<StoragePermissionEvent>(extraBufferCapacity = 4)
  val events: SharedFlow<StoragePermissionEvent> = _events.asSharedFlow()

  fun isAllFilesAccessApi(): Boolean = sdkIntProvider() >= Build.VERSION_CODES.R

  fun hasLiveFullStorageAccess(): Boolean {
    liveGrantChecker?.let { return it() }
    return if (isAllFilesAccessApi()) {
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()
    } else {
      val readOk = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_EXTERNAL_STORAGE,
      ) == PackageManager.PERMISSION_GRANTED
      val writeOk = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
      ) == PackageManager.PERMISSION_GRANTED
      readOk && writeOk
    }
  }

  fun legacyRuntimePermissions(): Array<String> = arrayOf(
    Manifest.permission.READ_EXTERNAL_STORAGE,
    Manifest.permission.WRITE_EXTERNAL_STORAGE,
  )

  fun onAppResumed() {
    if (settingsOpenedInSession && !hasLiveFullStorageAccess()) {
      settingsOpenedInSession = false
      deniedInSession = true
    }
    refreshPermissionState()
  }

  fun refreshPermissionState(): StoragePermissionSnapshot {
    val prevGranted = lastKnownGranted
    val updated = computeSnapshot()
    _snapshot.value = updated
    if (prevGranted != null && !prevGranted && updated.isGranted) {
      _events.tryEmit(StoragePermissionEvent.Granted)
    } else if (prevGranted == true && !updated.isGranted) {
      _events.tryEmit(StoragePermissionEvent.Revoked)
    }
    lastKnownGranted = updated.isGranted
    return updated
  }

  fun createAllFilesAccessIntent(): Intent? {
    val pkgUri = Uri.fromParts("package", context.packageName, null)
    if (isAllFilesAccessApi()) {
      val appIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkgUri)
      if (canResolve(appIntent)) return appIntent

      val globalIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
      if (canResolve(globalIntent)) return globalIntent
    }
    val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
    return if (canResolve(detailsIntent)) detailsIntent else null
  }

  fun openAllFilesAccessSettings(launcher: (Intent) -> Unit): Boolean {
    val intent = createAllFilesAccessIntent()
    if (intent == null) {
      lastSettingsError =
        "This device does not support the All files access Settings screen. You can continue using SAF folder selection."
      settingsOpenedInSession = false
      refreshPermissionState()
      return false
    }

    uiPrefs.edit().putBoolean(KEY_HAS_REQUESTED, true).apply()
    settingsOpenedInSession = true
    deniedInSession = false
    lastSettingsError = null

    return try {
      launcher(intent)
      refreshPermissionState()
      true
    } catch (_: ActivityNotFoundException) {
      // Fallback to general all-files or app-details settings if OEM fails to start direct activity.
      val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
      }
      try {
        launcher(fallback)
        refreshPermissionState()
        true
      } catch (_: Throwable) {
        settingsOpenedInSession = false
        lastSettingsError = "Unable to open Android Settings automatically on this device."
        refreshPermissionState()
        false
      }
    } catch (_: Throwable) {
      settingsOpenedInSession = false
      lastSettingsError = "Unable to open Android Settings automatically on this device."
      refreshPermissionState()
      false
    }
  }

  fun onLegacyPermissionsResult(results: Map<String, Boolean>) {
    uiPrefs.edit().putBoolean(KEY_HAS_REQUESTED, true).apply()
    val allGranted = legacyRuntimePermissions().all { perm ->
      results[perm] == true ||
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
    if (allGranted) {
      deniedInSession = false
      lastSettingsError = null
      uiPrefs.edit()
        .putBoolean(KEY_WAS_EVER_GRANTED, true)
        .putBoolean(KEY_ONBOARDING_DISMISSED, true)
        .apply()
    } else {
      deniedInSession = true
    }
    refreshPermissionState()
  }

  fun dismissOnboarding() {
    uiPrefs.edit()
      .putBoolean(KEY_HAS_REQUESTED, true)
      .putBoolean(KEY_ONBOARDING_DISMISSED, true)
      .apply()
    refreshPermissionState()
  }

  fun reopenOnboarding() {
    uiPrefs.edit().putBoolean(KEY_ONBOARDING_DISMISSED, false).apply()
    lastSettingsError = null
    refreshPermissionState()
  }

  private fun computeSnapshot(): StoragePermissionSnapshot {
    val sdk = sdkIntProvider()
    val allFilesApi = sdk >= Build.VERSION_CODES.R
    val granted = hasLiveFullStorageAccess()
    val hasRequested = uiPrefs.getBoolean(KEY_HAS_REQUESTED, false)
    val wasEverGranted = uiPrefs.getBoolean(KEY_WAS_EVER_GRANTED, false)
    val dismissed = uiPrefs.getBoolean(KEY_ONBOARDING_DISMISSED, false)

    if (granted) {
      settingsOpenedInSession = false
      deniedInSession = false
      lastSettingsError = null
      if (!wasEverGranted || !hasRequested) {
        uiPrefs.edit()
          .putBoolean(KEY_WAS_EVER_GRANTED, true)
          .putBoolean(KEY_HAS_REQUESTED, true)
          .apply()
      }
    }

    val state = when {
      granted -> StoragePermissionState.ACCESS_GRANTED
      settingsOpenedInSession -> StoragePermissionState.SETTINGS_OPENED
      wasEverGranted -> StoragePermissionState.ACCESS_REVOKED
      deniedInSession -> StoragePermissionState.ACCESS_DENIED
      hasRequested -> StoragePermissionState.ACCESS_REQUIRED
      else -> StoragePermissionState.NOT_REQUESTED
    }

    val directSharedRootReadable = granted && checkSharedRootReadable()

    val description = when (state) {
      StoragePermissionState.ACCESS_GRANTED -> {
        if (allFilesApi) {
          "All files access is active. Shared storage can be browsed and managed (Android/data & Android/obb remain OS-protected)."
        } else if (directSharedRootReadable) {
          "Shared storage permissions are granted on Android $sdk."
        } else {
          "Storage permissions are granted. Android 10 Scoped Storage may still limit direct root listing; MediaStore and SAF remain available."
        }
      }
      StoragePermissionState.SETTINGS_OPENED ->
        "Waiting for All files access confirmation from Android Settings."
      StoragePermissionState.ACCESS_REVOKED ->
        "Storage access was previously granted and has been revoked in Android Settings."
      StoragePermissionState.ACCESS_DENIED ->
        if (allFilesApi) {
          "All files access was not enabled in Settings. Grant access to browse shared storage directly, or continue with SAF."
        } else {
          "Storage permission was denied. Allow access to browse shared storage files directly."
        }
      StoragePermissionState.ACCESS_REQUIRED ->
        "Full shared-storage permission is required to browse and manage internal shared folders directly."
      StoragePermissionState.NOT_REQUESTED ->
        "Authorize broad shared-storage access once for native file browsing, management, search, and storage analysis."
    }

    return StoragePermissionSnapshot(
      state = state,
      isGranted = granted,
      isAllFilesAccessApi = allFilesApi,
      isLegacyRuntimeApi = !allFilesApi,
      hasRequestedBefore = hasRequested || granted,
      onboardingDismissed = dismissed,
      canDirectBrowseSharedRoot = directSharedRootReadable,
      settingsIntentError = lastSettingsError,
      statusDescription = description,
    )
  }

  private fun checkSharedRootReadable(): Boolean {
    return runCatching {
      @Suppress("DEPRECATION")
      val root = Environment.getExternalStorageDirectory()
      root != null && root.exists() && root.isDirectory && root.canRead() && root.listFiles() != null
    }.getOrDefault(false)
  }

  private fun canResolve(intent: Intent): Boolean =
    runCatching {
      context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
    }.getOrDefault(false)

  companion object {
    private const val PREFS_NAME = "nova_storage_permission_ui"
    private const val KEY_HAS_REQUESTED = "has_requested"
    private const val KEY_WAS_EVER_GRANTED = "was_ever_granted"
    private const val KEY_ONBOARDING_DISMISSED = "onboarding_dismissed"
  }
}
