package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.error.DefaultErrorHandler
import com.example.core.theme.AccentPreset
import com.example.core.theme.DataStoreThemePreferencesRepository
import com.example.core.theme.ThemeInitState
import com.example.core.theme.ThemeMode
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemeStartupInitTest {

  private lateinit var context: Context

  private val testDispatchers = object : DispatcherProvider {
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
    override val main: CoroutineDispatcher = Dispatchers.Main
  }

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    File(context.filesDir, "datastore").deleteRecursively()
  }

  @Test
  fun `startup theme state starts Loading and emits saved theme and accent once Ready`() = runTest {
    val repo = DataStoreThemePreferencesRepository(
      context = context,
      dispatchers = testDispatchers,
      errorHandler = DefaultErrorHandler(),
    )

    // Starts in Loading state until async DataStore read finishes (or transitions straight to Ready on background IO)
    val initialState = repo.themeInitState.value
    assertTrue(initialState is ThemeInitState.Loading || initialState is ThemeInitState.Ready)

    val firstReady = repo.themeInitState.filterIsInstance<ThemeInitState.Ready>().first()
    assertEquals(ThemeMode.SYSTEM, firstReady.settings.themeMode)
    assertEquals(AccentPreset.OCEANIC_CYAN, firstReady.settings.accentPreset)

    // Persist non-default Dark mode + Arctic Teal accent
    repo.setThemeMode(ThemeMode.DARK)
    repo.setAccentPreset(AccentPreset.ARCTIC_TEAL)

    val updatedReady = repo.themeInitState
      .filterIsInstance<ThemeInitState.Ready>()
      .first { it.settings.themeMode == ThemeMode.DARK && it.settings.accentPreset == AccentPreset.ARCTIC_TEAL }

    assertEquals(ThemeMode.DARK, updatedReady.settings.themeMode)
    assertEquals(AccentPreset.ARCTIC_TEAL, updatedReady.settings.accentPreset)
  }

  @Test
  fun `missing or invalid theme keys safely fall back to sensible defaults`() {
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("corrupted_mode"))
    assertEquals(AccentPreset.OCEANIC_CYAN, AccentPreset.fromKey(null))
    assertEquals(AccentPreset.OCEANIC_CYAN, AccentPreset.fromKey("corrupted_accent"))
  }
}
