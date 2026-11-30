package com.example

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.core.storage.LocalPermittedStorageManager
import com.example.core.storage.StoragePermissionEvent
import com.example.core.storage.StoragePermissionManager
import com.example.core.storage.StoragePermissionState
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StoragePermissionTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("nova_storage_permission_ui", Context.MODE_PRIVATE)
      .edit()
      .clear()
      .commit()
  }

  private fun registerSettingsAction(action: String, withPackageScheme: Boolean) {
    val shadowPm = shadowOf(context.packageManager)
    val component = ComponentName("com.android.settings", "com.android.settings.Activity_$action")
    shadowPm.addActivityIfNotPresent(component)
    val filter = IntentFilter(action).apply {
      addCategory(android.content.Intent.CATEGORY_DEFAULT)
      if (withPackageScheme) {
        addDataScheme("package")
      }
    }
    shadowPm.addIntentFilterForActivity(component, filter)
  }

  @Test
  fun `API 30 plus permission lifecycle transitions through requested denied granted and revoked`() = runTest {
    registerSettingsAction(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, withPackageScheme = true)

    var liveGranted = false
    val manager = StoragePermissionManager(
      context = context,
      sdkIntProvider = { Build.VERSION_CODES.TIRAMISU },
      liveGrantChecker = { liveGranted },
    )

    assertEquals(StoragePermissionState.NOT_REQUESTED, manager.snapshot.value.state)
    assertTrue(manager.snapshot.value.shouldShowOnboarding)
    assertTrue(manager.snapshot.value.isAllFilesAccessApi)

    var launchedAction: String? = null
    val opened = manager.openAllFilesAccessSettings { intent ->
      launchedAction = intent.action
    }
    assertTrue(opened)
    assertEquals(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, launchedAction)
    assertEquals(StoragePermissionState.SETTINGS_OPENED, manager.snapshot.value.state)

    // User returns from Settings without granting
    manager.onAppResumed()
    assertEquals(StoragePermissionState.ACCESS_DENIED, manager.snapshot.value.state)
    assertFalse(manager.snapshot.value.isGranted)

    // User returns from Settings after granting
    val grantedEvent = async(start = CoroutineStart.UNDISPATCHED) { manager.events.first() }
    liveGranted = true
    manager.onAppResumed()
    assertEquals(StoragePermissionState.ACCESS_GRANTED, manager.snapshot.value.state)
    assertTrue(manager.snapshot.value.isGranted)
    assertFalse(manager.snapshot.value.shouldShowOnboarding)
    assertEquals(StoragePermissionEvent.Granted, grantedEvent.await())

    // Permission revoked externally in Settings and app restarted (new manager instance)
    liveGranted = false
    val relaunchedManager = StoragePermissionManager(
      context = context,
      sdkIntProvider = { Build.VERSION_CODES.TIRAMISU },
      liveGrantChecker = { liveGranted },
    )
    assertEquals(StoragePermissionState.ACCESS_REVOKED, relaunchedManager.snapshot.value.state)
    assertFalse(relaunchedManager.snapshot.value.isGranted)

    // Also test in-session revocation event
    liveGranted = true
    relaunchedManager.onAppResumed()
    val revokedEvent = async(start = CoroutineStart.UNDISPATCHED) { relaunchedManager.events.first() }
    liveGranted = false
    relaunchedManager.onAppResumed()
    assertEquals(StoragePermissionState.ACCESS_REVOKED, relaunchedManager.snapshot.value.state)
    assertEquals(StoragePermissionEvent.Revoked, revokedEvent.await())
  }

  @Test
  fun `settings intent fallback resolves global all files or app details and handles unsupported device`() {
    val manager = StoragePermissionManager(
      context = context,
      sdkIntProvider = { Build.VERSION_CODES.R },
      liveGrantChecker = { false },
    )

    // No Settings activities registered -> null intent + graceful error message
    assertNull(manager.createAllFilesAccessIntent())
    val failedOpen = manager.openAllFilesAccessSettings { }
    assertFalse(failedOpen)
    assertNotNull(manager.snapshot.value.settingsIntentError)

    // Register fallback ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION
    registerSettingsAction(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION, withPackageScheme = false)
    val fallbackIntent = manager.createAllFilesAccessIntent()
    assertEquals(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION, fallbackIntent?.action)
  }

  @Test
  fun `API 28 and 29 legacy runtime permission flow and onboarding dismiss work cleanly`() {
    var legacyGranted = false
    val manager = StoragePermissionManager(
      context = context,
      sdkIntProvider = { Build.VERSION_CODES.Q },
      liveGrantChecker = { legacyGranted },
    )

    assertFalse(manager.isAllFilesAccessApi())
    assertTrue(manager.snapshot.value.isLegacyRuntimeApi)

    manager.onLegacyPermissionsResult(
      mapOf(
        Manifest.permission.READ_EXTERNAL_STORAGE to false,
        Manifest.permission.WRITE_EXTERNAL_STORAGE to false,
      ),
    )
    assertEquals(StoragePermissionState.ACCESS_DENIED, manager.snapshot.value.state)

    manager.dismissOnboarding()
    assertFalse(manager.snapshot.value.shouldShowOnboarding)
    assertFalse(manager.snapshot.value.isGranted)

    legacyGranted = true
    manager.onLegacyPermissionsResult(
      mapOf(
        Manifest.permission.READ_EXTERNAL_STORAGE to true,
        Manifest.permission.WRITE_EXTERNAL_STORAGE to true,
      ),
    )
    assertEquals(StoragePermissionState.ACCESS_GRANTED, manager.snapshot.value.state)
    assertTrue(manager.snapshot.value.isGranted)
  }

  @Test
  fun `LocalPermittedStorageManager blocks Android data and obb while listing normal folders`() {
    val root = Files.createTempDirectory("nova_restricted_test").toFile()
    try {
      val androidData = File(root, "Android/data/com.other.app").apply { mkdirs() }
      val androidObb = File(root, "Android/obb").apply { mkdirs() }
      val normalDir = File(root, "Documents").apply { mkdirs() }
      File(normalDir, "readme.txt").writeText("hello")

      val localManager = LocalPermittedStorageManager(context)
      assertTrue(localManager.isRestrictedAndroidPath(File(root, "Android/data")))
      assertTrue(localManager.isRestrictedAndroidPath(androidData))
      assertTrue(localManager.isRestrictedAndroidPath(androidObb))
      assertFalse(localManager.isRestrictedAndroidPath(normalDir))

      val dataResult = localManager.listDirectory(androidData.absolutePath, showHidden = true)
      assertTrue(dataResult.isFailure)
      assertTrue(dataResult.exceptionOrNull() is SecurityException)

      val obbResult = localManager.listDirectory(androidObb.absolutePath, showHidden = true)
      assertTrue(obbResult.isFailure)
      assertTrue(obbResult.exceptionOrNull() is SecurityException)

      val docsResult = localManager.listDirectory(normalDir.absolutePath, showHidden = false)
      assertTrue(docsResult.isSuccess)
      assertEquals(listOf("readme.txt"), docsResult.getOrThrow().map { it.name })
      assertEquals(Uri.fromFile(File(normalDir, "readme.txt")), docsResult.getOrThrow().single().uri)
    } finally {
      root.deleteRecursively()
    }
  }
}
