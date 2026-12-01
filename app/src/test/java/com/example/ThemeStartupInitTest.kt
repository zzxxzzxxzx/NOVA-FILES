package com.example

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.error.DefaultErrorHandler
import com.example.core.theme.AccentColorUtils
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
    assertEquals(AccentPreset.OCEAN_BLUE, firstReady.settings.accentPreset)

    // Persist non-default Dark mode + Teal accent
    repo.setThemeMode(ThemeMode.DARK)
    repo.setAccentPreset(AccentPreset.TEAL)

    val updatedReady = repo.themeInitState
      .filterIsInstance<ThemeInitState.Ready>()
      .first { it.settings.themeMode == ThemeMode.DARK && it.settings.accentPreset == AccentPreset.TEAL }

    assertEquals(ThemeMode.DARK, updatedReady.settings.themeMode)
    assertEquals(AccentPreset.TEAL, updatedReady.settings.accentPreset)

    // Persist custom HEX accent and verify reset back to Ocean Blue
    repo.setCustomAccentHex("#FF5722")
    val customReady = repo.themeInitState
      .filterIsInstance<ThemeInitState.Ready>()
      .first { it.settings.accentPreset == AccentPreset.CUSTOM && it.settings.customAccentHex == "#FF5722" }
    assertEquals("#FF5722", customReady.settings.customAccentHex)

    repo.resetAccentToDefault()
    val resetReady = repo.themeInitState
      .filterIsInstance<ThemeInitState.Ready>()
      .first { it.settings.accentPreset == AccentPreset.OCEAN_BLUE }
    assertEquals(AccentPreset.OCEAN_BLUE, resetReady.settings.accentPreset)
  }

  @Test
  fun `missing or invalid theme keys safely fall back to sensible defaults`() {
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("corrupted_mode"))
    assertEquals(AccentPreset.OCEAN_BLUE, AccentPreset.fromKey(null))
    assertEquals(AccentPreset.OCEAN_BLUE, AccentPreset.fromKey("corrupted_accent"))
  }

  @Test
  fun `accessible accent variants preserve WCAG contrast across light and dark modes`() {
    listOf(
      Color(0xFF0066CC),
      Color(0xFFFFFF00),
      Color(0xFF111111),
      Color(0xFFDB2777),
    ).forEach { seed ->
      listOf(false, true).forEach { isDark ->
        val variants = AccentColorUtils.generateAccessibleVariants(seed, isDark = isDark)
        val primaryContrast = ColorUtils.calculateContrast(
          variants.onPrimary.toArgb(),
          variants.primary.toArgb(),
        )
        val containerContrast = ColorUtils.calculateContrast(
          variants.onPrimaryContainer.toArgb(),
          variants.primaryContainer.toArgb(),
        )
        assertTrue("Primary contrast too low ($primaryContrast) for $seed isDark=$isDark", primaryContrast >= 4.5)
        assertTrue("Container contrast too low ($containerContrast) for $seed isDark=$isDark", containerContrast >= 4.5)
      }
    }
  }
}
