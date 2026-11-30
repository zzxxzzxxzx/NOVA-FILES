package com.example

import android.app.Application
import com.example.core.di.AppContainer
import com.example.core.di.DefaultAppContainer

class NovaFilesApplication : Application() {
  lateinit var appContainer: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    appContainer = DefaultAppContainer(this).also { container ->
      // Trigger asynchronous DataStore theme initialization on IO dispatcher before MainActivity starts.
      container.themePreferencesRepository.themeInitState
    }
  }
}
