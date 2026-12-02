package com.example

import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.storage.FileLauncher
import com.example.core.theme.ThemeInitState
import com.example.navigation.NovaAppShell
import com.example.ui.theme.NovaFilesTheme

class MainActivity : ComponentActivity() {

  private val hostId: Int get() = System.identityHashCode(this)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val appContainer = (application as NovaFilesApplication).appContainer
    val themeRepository = appContainer.themePreferencesRepository

    val unknownSourcesLauncher = registerForActivityResult(
      ActivityResultContracts.StartActivityForResult(),
    ) {
      FileLauncher.onUnknownSourcesSettingsReturned(this, appContainer.errorHandler)
    }

    val apkInstallerLauncher = registerForActivityResult(
      ActivityResultContracts.StartActivityForResult(),
    ) { result ->
      FileLauncher.onPackageInstallerResult(result.resultCode, appContainer.errorHandler)
    }

    FileLauncher.attachInstallHost(
      hostId = hostId,
      unknownSourcesLauncher = unknownSourcesLauncher,
      apkInstallerLauncher = apkInstallerLauncher,
    )

    // Hold the first frame / system launch window via OnPreDrawListener until DataStore theme is Ready.
    val content: View = findViewById(android.R.id.content)
    content.viewTreeObserver.addOnPreDrawListener(
      object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
          return if (themeRepository.themeInitState.value is ThemeInitState.Ready) {
            content.viewTreeObserver.removeOnPreDrawListener(this)
            true
          } else {
            false
          }
        }
      },
    )

    setContent {
      val initState by themeRepository.themeInitState.collectAsStateWithLifecycle()

      when (val state = initState) {
        ThemeInitState.Loading -> Unit
        is ThemeInitState.Ready -> {
          NovaFilesTheme(themeSettings = state.settings) {
            NovaAppShell(appContainer = appContainer)
          }
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    val appContainer = (application as NovaFilesApplication).appContainer
    appContainer.storagePermissionManager.onAppResumed()
    FileLauncher.onAppResumed(this, appContainer.errorHandler)
  }

  override fun onDestroy() {
    FileLauncher.detachInstallHost(hostId)
    super.onDestroy()
  }
}
