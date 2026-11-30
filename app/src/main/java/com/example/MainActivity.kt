package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.theme.ThemeSettings
import com.example.navigation.NovaAppShell
import com.example.ui.theme.NovaFilesTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val appContainer = (application as NovaFilesApplication).appContainer

    setContent {
      val themeSettings by appContainer.themePreferencesRepository.themeSettings
        .collectAsStateWithLifecycle(initialValue = ThemeSettings())

      NovaFilesTheme(themeSettings = themeSettings) {
        NovaAppShell(appContainer = appContainer)
      }
    }
  }

  override fun onResume() {
    super.onResume()
    (application as NovaFilesApplication).appContainer.storagePermissionManager.onAppResumed()
  }
}
