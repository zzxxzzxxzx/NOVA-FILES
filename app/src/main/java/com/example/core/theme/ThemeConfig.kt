package com.example.core.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.example.core.storage.FileViewMode
import com.example.core.storage.SortOrder
import kotlin.math.roundToInt

enum class ThemeMode(val key: String, val label: String) {
  SYSTEM("system", "Follow System"),
  LIGHT("light", "Light"),
  DARK("dark", "Dark");

  companion object {
    fun fromKey(key: String?): ThemeMode =
      entries.firstOrNull { it.key == key } ?: SYSTEM
  }
}

enum class AccentPreset(
  val key: String,
  val displayName: String,
  val seedColor: Color,
) {
  OCEAN_BLUE("ocean_blue", "Ocean Blue", Color(0xFF0066CC)),
  CYAN("cyan", "Cyan", Color(0xFF0891B2)),
  TEAL("teal", "Teal", Color(0xFF0D9488)),
  EMERALD_GREEN("emerald_green", "Emerald Green", Color(0xFF059669)),
  LIME("lime", "Lime", Color(0xFF65A30D)),
  AMBER("amber", "Amber", Color(0xFFD97706)),
  ORANGE("orange", "Orange", Color(0xFFEA580C)),
  CORAL("coral", "Coral", Color(0xFFE85D4A)),
  RED("red", "Red", Color(0xFFDC2626)),
  PINK("pink", "Pink", Color(0xFFDB2777)),
  ROSE("rose", "Rose", Color(0xFFE11D48)),
  VIOLET("violet", "Violet", Color(0xFF7C3AED)),
  PURPLE("purple", "Purple", Color(0xFF9333EA)),
  INDIGO("indigo", "Indigo", Color(0xFF4F46E5)),
  SLATE("slate", "Slate", Color(0xFF475569)),
  GRAPHITE("graphite", "Graphite", Color(0xFF52525B)),
  CUSTOM("custom", "Custom", Color(0xFF0066CC));

  companion object {
    val defaultPreset: AccentPreset = INDIGO
    val builtInPresets: List<AccentPreset> = entries.filter { it != CUSTOM }

    fun fromKey(key: String?): AccentPreset =
      when (key) {
        "oceanic_cyan", "deep_azure" -> OCEAN_BLUE
        "arctic_teal" -> TEAL
        else -> entries.firstOrNull { it.key == key } ?: defaultPreset
      }
  }
}

data class AccessibleAccentVariants(
  val primary: Color,
  val onPrimary: Color,
  val primaryContainer: Color,
  val onPrimaryContainer: Color,
  val secondary: Color,
  val onSecondary: Color,
  val secondaryContainer: Color,
  val onSecondaryContainer: Color,
  val tertiary: Color,
  val onTertiary: Color,
  val tertiaryContainer: Color,
  val onTertiaryContainer: Color,
)

object AccentColorUtils {
  const val DEFAULT_CUSTOM_HEX = "#4F46E5"

  private val LightSurfaceArgb = 0xFFFFFFFF.toInt()
  private val DarkSurfaceArgb = 0xFF1B1D29.toInt()
  private val DarkInkArgb = 0xFF12131A.toInt()
  private val LightInkArgb = 0xFFFFFFFF.toInt()

  fun normalizeHexOrNull(raw: String): String? {
    val cleaned = raw.trim().removePrefix("#").uppercase()
    val sixHex = when (cleaned.length) {
      6 -> cleaned
      8 -> cleaned.substring(2) // Drop alpha if #AARRGGBB is pasted
      else -> return null
    }
    if (!sixHex.all { it in '0'..'9' || it in 'A'..'F' }) return null
    return "#$sixHex"
  }

  fun parseHexColor(
    hex: String?,
    fallback: Color = AccentPreset.defaultPreset.seedColor,
  ): Color {
    val normalized = hex?.let(::normalizeHexOrNull) ?: return fallback
    val value = normalized.removePrefix("#").toLongOrNull(16) ?: return fallback
    return Color((0xFF000000L or value).toInt())
  }

  fun colorToHex(color: Color): String {
    val rgb = color.toArgb() and 0xFFFFFF
    return String.format("#%06X", rgb)
  }

  fun generateAccessibleVariants(seedColor: Color, isDark: Boolean): AccessibleAccentVariants {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seedColor.toArgb(), hsl)
    val hue = hsl[0]
    val saturation = hsl[1]

    val secondaryHue = (hue + 14f) % 360f
    val secondarySat = (saturation * 0.68f).coerceIn(0f, 1f)
    val tertiaryHue = (hue + 48f) % 360f
    val tertiarySat = if (saturation < 0.20f) 0.28f else (saturation * 0.78f).coerceIn(0.28f, 0.82f)

    return if (isDark) {
      val primaryArgb = tuneForTargetLuminance(hue, saturation.coerceAtMost(0.84f), targetLuminance = 0.48)
      val primary = Color(primaryArgb)
      val onPrimary = Color(bestContrastInk(primaryArgb))

      val primaryContainerArgb = ColorUtils.blendARGB(
        DarkSurfaceArgb,
        tuneForLightness(hue, saturation.coerceAtMost(0.85f), lightness = 0.52f),
        0.26f,
      )
      val onPrimaryContainerArgb = tuneForLightness(hue, (saturation * 0.55f).coerceAtMost(0.6f), lightness = 0.88f)

      val secondaryArgb = tuneForTargetLuminance(
        secondaryHue,
        secondarySat.coerceAtMost(0.70f),
        targetLuminance = 0.40,
      )
      val secondaryContainerArgb = ColorUtils.blendARGB(
        DarkSurfaceArgb,
        tuneForLightness(secondaryHue, secondarySat, lightness = 0.44f),
        0.18f,
      )
      val onSecondaryContainerArgb = tuneForLightness(
        secondaryHue,
        (secondarySat * 0.5f).coerceAtMost(0.55f),
        lightness = 0.86f,
      )

      val tertiaryArgb = tuneForTargetLuminance(
        tertiaryHue,
        tertiarySat.coerceAtMost(0.76f),
        targetLuminance = 0.42,
      )
      val tertiaryContainerArgb = ColorUtils.blendARGB(
        DarkSurfaceArgb,
        tuneForLightness(tertiaryHue, tertiarySat, lightness = 0.46f),
        0.20f,
      )
      val onTertiaryContainerArgb = tuneForLightness(
        tertiaryHue,
        (tertiarySat * 0.55f).coerceAtMost(0.60f),
        lightness = 0.87f,
      )

      AccessibleAccentVariants(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = Color(primaryContainerArgb),
        onPrimaryContainer = Color(ensureMinContrast(onPrimaryContainerArgb, primaryContainerArgb, 4.5, preferLight = true)),
        secondary = Color(secondaryArgb),
        onSecondary = Color(bestContrastInk(secondaryArgb)),
        secondaryContainer = Color(secondaryContainerArgb),
        onSecondaryContainer = Color(ensureMinContrast(onSecondaryContainerArgb, secondaryContainerArgb, 4.5, preferLight = true)),
        tertiary = Color(tertiaryArgb),
        onTertiary = Color(bestContrastInk(tertiaryArgb)),
        tertiaryContainer = Color(tertiaryContainerArgb),
        onTertiaryContainer = Color(ensureMinContrast(onTertiaryContainerArgb, tertiaryContainerArgb, 4.5, preferLight = true)),
      )
    } else {
      // Target luminance <= 0.178 guarantees >= 4.5:1 contrast against pure white surface AND white onPrimary text.
      val primaryArgb = tuneForTargetLuminance(hue, saturation, targetLuminance = 0.155)
      val primary = Color(primaryArgb)
      val onPrimary = Color(bestContrastInk(primaryArgb))

      val primaryContainerArgb = ColorUtils.blendARGB(
        LightSurfaceArgb,
        tuneForLightness(hue, saturation.coerceAtMost(0.9f), lightness = 0.50f),
        0.13f,
      )
      val onPrimaryContainerBase = tuneForLightness(hue, saturation.coerceAtMost(0.9f), lightness = 0.20f)
      val onPrimaryContainerArgb = ensureMinContrast(
        foreground = onPrimaryContainerBase,
        background = primaryContainerArgb,
        minRatio = 7.0,
        preferLight = false,
      )

      val secondaryArgb = tuneForTargetLuminance(secondaryHue, secondarySat, targetLuminance = 0.17)
      val secondaryContainerArgb = ColorUtils.blendARGB(
        LightSurfaceArgb,
        tuneForLightness(secondaryHue, secondarySat, lightness = 0.50f),
        0.10f,
      )
      val onSecondaryContainerBase = tuneForLightness(secondaryHue, secondarySat, lightness = 0.22f)
      val onSecondaryContainerArgb = ensureMinContrast(
        foreground = onSecondaryContainerBase,
        background = secondaryContainerArgb,
        minRatio = 6.5,
        preferLight = false,
      )

      val tertiaryArgb = tuneForTargetLuminance(tertiaryHue, tertiarySat, targetLuminance = 0.165)
      val tertiaryContainerArgb = ColorUtils.blendARGB(
        LightSurfaceArgb,
        tuneForLightness(tertiaryHue, tertiarySat, lightness = 0.50f),
        0.12f,
      )
      val onTertiaryContainerBase = tuneForLightness(tertiaryHue, tertiarySat, lightness = 0.21f)
      val onTertiaryContainerArgb = ensureMinContrast(
        foreground = onTertiaryContainerBase,
        background = tertiaryContainerArgb,
        minRatio = 6.5,
        preferLight = false,
      )

      AccessibleAccentVariants(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = Color(primaryContainerArgb),
        onPrimaryContainer = Color(onPrimaryContainerArgb),
        secondary = Color(secondaryArgb),
        onSecondary = Color(bestContrastInk(secondaryArgb)),
        secondaryContainer = Color(secondaryContainerArgb),
        onSecondaryContainer = Color(onSecondaryContainerArgb),
        tertiary = Color(tertiaryArgb),
        onTertiary = Color(bestContrastInk(tertiaryArgb)),
        tertiaryContainer = Color(tertiaryContainerArgb),
        onTertiaryContainer = Color(onTertiaryContainerArgb),
      )
    }
  }

  private fun tuneForLightness(hue: Float, saturation: Float, lightness: Float): Int =
    ColorUtils.HSLToColor(floatArrayOf(hue, saturation.coerceIn(0f, 1f), lightness.coerceIn(0f, 1f)))

  private fun tuneForTargetLuminance(hue: Float, saturation: Float, targetLuminance: Double): Int {
    var low = 0.08f
    var high = 0.88f
    var bestArgb = tuneForLightness(hue, saturation, 0.45f)
    repeat(16) {
      val mid = (low + high) * 0.5f
      val candidate = tuneForLightness(hue, saturation, mid)
      bestArgb = candidate
      val lum = ColorUtils.calculateLuminance(candidate)
      if (lum < targetLuminance) {
        low = mid
      } else {
        high = mid
      }
    }
    return bestArgb
  }

  private fun bestContrastInk(backgroundArgb: Int): Int {
    val lightContrast = ColorUtils.calculateContrast(LightInkArgb, backgroundArgb)
    val darkContrast = ColorUtils.calculateContrast(DarkInkArgb, backgroundArgb)
    return if (lightContrast >= darkContrast) LightInkArgb else DarkInkArgb
  }

  private fun ensureMinContrast(
    foreground: Int,
    background: Int,
    minRatio: Double,
    preferLight: Boolean,
  ): Int {
    if (ColorUtils.calculateContrast(foreground, background) >= minRatio) return foreground
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(foreground, hsl)
    for (step in 1..20) {
      val delta = step * 0.04f
      val nextL = if (preferLight) (hsl[2] + delta).coerceAtMost(0.98f) else (hsl[2] - delta).coerceAtLeast(0.05f)
      val candidate = ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1], nextL))
      if (ColorUtils.calculateContrast(candidate, background) >= minRatio) {
        return candidate
      }
    }
    return if (preferLight) LightInkArgb else DarkInkArgb
  }
}

data class ThemeSettings(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val accentPreset: AccentPreset = AccentPreset.defaultPreset,
  val customAccentHex: String = AccentColorUtils.DEFAULT_CUSTOM_HEX,
  val defaultViewMode: FileViewMode = FileViewMode.LIST,
  val defaultSortOrder: SortOrder = SortOrder.NAME_ASC,
  val foldersFirst: Boolean = true,
  val showFileExtensions: Boolean = true,
  val showHiddenFiles: Boolean = false,
) {
  val effectiveSeedColor: Color
    get() = if (accentPreset == AccentPreset.CUSTOM) {
      AccentColorUtils.parseHexColor(customAccentHex)
    } else {
      accentPreset.seedColor
    }

  val accentDisplayName: String
    get() = if (accentPreset == AccentPreset.CUSTOM) {
      "Custom ($customAccentHex)"
    } else {
      accentPreset.displayName
    }
}

fun Color.toHsvTriple(): Triple<Float, Float, Float> {
  val hsv = FloatArray(3)
  android.graphics.Color.colorToHSV(this.toArgb(), hsv)
  return Triple(hsv[0], hsv[1], hsv[2])
}

fun hsvToColor(hue: Float, saturation: Float, value: Float): Color {
  val argb = android.graphics.Color.HSVToColor(
    floatArrayOf(
      hue.coerceIn(0f, 360f),
      saturation.coerceIn(0f, 1f),
      value.coerceIn(0f, 1f),
    ),
  )
  return Color(argb)
}

fun formatContrastRatio(foreground: Color, background: Color): String {
  val ratio = ColorUtils.calculateContrast(foreground.toArgb(), background.toArgb())
  return "${(ratio * 10).roundToInt() / 10.0}:1"
}
