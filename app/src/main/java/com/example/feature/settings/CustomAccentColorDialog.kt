package com.example.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.theme.AccentColorUtils
import com.example.core.theme.AccentPreset
import com.example.core.theme.ThemeMode
import com.example.core.theme.formatContrastRatio
import com.example.core.theme.hsvToColor
import com.example.core.theme.toHsvTriple
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme

@Composable
fun CustomAccentColorDialog(
  initialHex: String,
  themeMode: ThemeMode,
  onApply: (String) -> Unit,
  onResetDefault: () -> Unit,
  onDismiss: () -> Unit,
) {
  val initialColor = remember(initialHex) {
    AccentColorUtils.parseHexColor(initialHex, AccentPreset.OCEAN_BLUE.seedColor)
  }
  val (initH, initS, initV) = remember(initialColor) { initialColor.toHsvTriple() }

  var hue by remember(initialColor) { mutableFloatStateOf(initH) }
  var saturation by remember(initialColor) { mutableFloatStateOf(initS.coerceAtLeast(0.15f)) }
  var value by remember(initialColor) { mutableFloatStateOf(initV.coerceAtLeast(0.25f)) }
  var hexInput by remember(initialHex) {
    mutableStateOf(AccentColorUtils.normalizeHexOrNull(initialHex) ?: AccentColorUtils.DEFAULT_CUSTOM_HEX)
  }

  val parsedInputHex = AccentColorUtils.normalizeHexOrNull(hexInput)
  val isHexValid = parsedInputHex != null
  val previewSeedColor = remember(hue, saturation, value) { hsvToColor(hue, saturation, value) }
  val resolvedHex = parsedInputHex ?: AccentColorUtils.colorToHex(previewSeedColor)

  val systemDark = isSystemInDarkTheme()
  val isDarkPreview = when (themeMode) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }
  val previewVariants = remember(previewSeedColor, isDarkPreview) {
    AccentColorUtils.generateAccessibleVariants(previewSeedColor, isDark = isDarkPreview)
  }
  val previewSurfaceBg = if (isDarkPreview) NovaColors.DarkSurface else NovaColors.LightSurface
  val previewTextFg = if (isDarkPreview) NovaColors.DarkOnSurface else NovaColors.LightOnSurface
  val previewBorder = if (isDarkPreview) NovaColors.DarkOutlineVariant else NovaColors.LightOutlineVariant

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = {
      Text(
        text = "Custom Accent Color",
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 520.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Visual Saturation x Brightness Color Area
        SaturationBrightnessBox(
          hue = hue,
          saturation = saturation,
          value = value,
          onChange = { nextS, nextV ->
            saturation = nextS
            value = nextV
            hexInput = AccentColorUtils.colorToHex(hsvToColor(hue, nextS, nextV))
          },
          modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .testTag("custom_color_sv_canvas"),
        )

        // Hue Spectrum Bar
        HueSliderBar(
          hue = hue,
          onHueChange = { nextH ->
            hue = nextH
            hexInput = AccentColorUtils.colorToHex(hsvToColor(nextH, saturation, value))
          },
          modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .testTag("custom_color_hue_bar"),
        )

        // HEX Input & Active Swatch
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier = Modifier
              .size(44.dp)
              .clip(NovaTheme.shapes.button)
              .background(previewSeedColor)
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, NovaTheme.shapes.button),
          )
          OutlinedTextField(
            value = hexInput,
            onValueChange = { raw ->
              val filtered = raw.uppercase().take(7)
              hexInput = filtered
              val valid = AccentColorUtils.normalizeHexOrNull(filtered)
              if (valid != null) {
                val (h, s, v) = AccentColorUtils.parseHexColor(valid).toHsvTriple()
                hue = h
                saturation = s
                value = v
              }
            },
            singleLine = true,
            label = { Text("HEX code") },
            placeholder = { Text("#0066CC") },
            isError = !isHexValid,
            supportingText = if (!isHexValid) {
              { Text("Enter 6-digit hex like #0066CC") }
            } else {
              null
            },
            modifier = Modifier
              .weight(1f)
              .testTag("custom_color_hex_input"),
          )
        }

        // Live Component Contrast Preview
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          val ratio = formatContrastRatio(previewVariants.onPrimary, previewVariants.primary)
          Text(
            text = "Live Preview (${if (isDarkPreview) "Dark" else "Light"} • Button contrast $ratio)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = NovaTheme.shapes.card,
            color = previewSurfaceBg,
            border = BorderStroke(1.dp, previewBorder),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(NovaTheme.shapes.chip)
                  .background(previewVariants.primaryContainer)
                  .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "Selected folder highlight",
                  style = MaterialTheme.typography.labelLarge,
                  color = previewVariants.onPrimaryContainer,
                )
                Icon(
                  imageVector = Icons.Filled.Check,
                  contentDescription = null,
                  tint = previewVariants.primary,
                  modifier = Modifier.size(18.dp),
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Button(
                  onClick = {},
                  shape = NovaTheme.shapes.button,
                  colors = ButtonDefaults.buttonColors(
                    containerColor = previewVariants.primary,
                    contentColor = previewVariants.onPrimary,
                  ),
                ) {
                  Text("Primary")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Checkbox(
                    checked = true,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(
                      checkedColor = previewVariants.primary,
                      checkmarkColor = previewVariants.onPrimary,
                    ),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Switch(
                    checked = true,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                      checkedThumbColor = previewVariants.onPrimary,
                      checkedTrackColor = previewVariants.primary,
                    ),
                  )
                }
              }

              LinearProgressIndicator(
                progress = { 0.68f },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(6.dp)
                  .clip(CircleShape),
                color = previewVariants.primary,
                trackColor = previewBorder,
                strokeCap = StrokeCap.Round,
              )

              Text(
                text = "Seed $resolvedHex • Accessible light & dark tokens auto-tuned",
                style = MaterialTheme.typography.labelSmall,
                color = previewTextFg.copy(alpha = 0.72f),
              )
            }
          }
        }

        TextButton(
          onClick = {
            onResetDefault()
            onDismiss()
          },
          modifier = Modifier.testTag("custom_color_reset_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.RestartAlt,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Reset to Ocean Blue", fontWeight = FontWeight.Medium)
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onApply(resolvedHex) },
        enabled = isHexValid,
        modifier = Modifier.testTag("custom_color_apply_button"),
      ) {
        Text("Apply")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}

@Composable
private fun SaturationBrightnessBox(
  hue: Float,
  saturation: Float,
  value: Float,
  onChange: (Float, Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val pureHueColor = remember(hue) { hsvToColor(hue, 1f, 1f) }
  Canvas(
    modifier = modifier
      .clip(NovaTheme.shapes.card)
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, NovaTheme.shapes.card)
      .pointerInput(Unit) {
        detectTapGestures { offset ->
          val nextS = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
          val nextV = 1f - (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
          onChange(nextS, nextV)
        }
      }
      .pointerInput(Unit) {
        detectDragGestures { change, _ ->
          change.consume()
          val nextS = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
          val nextV = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
          onChange(nextS, nextV)
        }
      },
  ) {
    drawRoundRect(
      brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor)),
      cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
    )
    drawRoundRect(
      brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)),
      cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
    )
    val thumbX = saturation.coerceIn(0f, 1f) * size.width
    val thumbY = (1f - value.coerceIn(0f, 1f)) * size.height
    drawCircle(
      color = Color.White,
      radius = 8.dp.toPx(),
      center = Offset(thumbX, thumbY),
      style = Stroke(width = 2.5.dp.toPx()),
    )
    drawCircle(
      color = Color.Black.copy(alpha = 0.45f),
      radius = 9.5.dp.toPx(),
      center = Offset(thumbX, thumbY),
      style = Stroke(width = 1.dp.toPx()),
    )
  }
}

@Composable
private fun HueSliderBar(
  hue: Float,
  onHueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val spectrum = remember {
    listOf(
      Color(0xFFFF0000),
      Color(0xFFFFFF00),
      Color(0xFF00FF00),
      Color(0xFF00FFFF),
      Color(0xFF0000FF),
      Color(0xFFFF00FF),
      Color(0xFFFF0000),
    )
  }
  Canvas(
    modifier = modifier
      .clip(CircleShape)
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
      .pointerInput(Unit) {
        detectTapGestures { offset ->
          val nextH = ((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
          onHueChange(nextH)
        }
      }
      .pointerInput(Unit) {
        detectDragGestures { change, _ ->
          change.consume()
          val nextH = ((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
          onHueChange(nextH)
        }
      },
  ) {
    drawRoundRect(
      brush = Brush.horizontalGradient(spectrum),
      cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
    )
    val thumbX = (hue.coerceIn(0f, 360f) / 360f) * size.width
    val center = Offset(thumbX.coerceIn(10.dp.toPx(), size.width - 10.dp.toPx()), size.height / 2f)
    drawCircle(
      color = Color.White,
      radius = (size.height / 2f) - 2.dp.toPx(),
      center = center,
      style = Stroke(width = 2.5.dp.toPx()),
    )
  }
}
