package com.example.feature.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.example.R
import com.example.core.storage.FileViewMode
import com.example.core.storage.SortOrder
import com.example.core.storage.StoragePermissionSnapshot
import com.example.core.theme.AccentPreset
import com.example.core.theme.ThemeMode
import com.example.core.theme.ThemeSettings
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaTopBar
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  themeSettings: ThemeSettings,
  permissionSnapshot: StoragePermissionSnapshot? = null,
  onSelectThemeMode: (ThemeMode) -> Unit,
  onSelectAccentPreset: (AccentPreset) -> Unit,
  onSaveCustomHex: (String) -> Unit,
  onResetAccentDefault: () -> Unit,
  onSelectDefaultViewMode: (FileViewMode) -> Unit,
  onSelectSortOrder: (SortOrder) -> Unit,
  onToggleFoldersFirst: (Boolean) -> Unit,
  onToggleShowExtensions: (Boolean) -> Unit,
  onToggleShowHiddenFiles: (Boolean) -> Unit,
  onOpenStorageSettings: () -> Unit,
  onOpenTrash: () -> Unit = {},
  onOpenPermissionSettings: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var showCustomColorDialog by remember { mutableStateOf(false) }
  var showViewModeMenu by remember { mutableStateOf(false) }
  var showSortMenu by remember { mutableStateOf(false) }

  Column(modifier = modifier.fillMaxWidth()) {
    NovaTopBar(
      title = stringResource(R.string.settings_title),
      subtitle = stringResource(R.string.settings_subtitle),
    )

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = NovaTheme.spacing.screenHorizontal)
        .padding(top = NovaTheme.spacing.xs, bottom = NovaTheme.spacing.xxl),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sectionGap),
      ) {
        // Section 1: Dedicated Appearance Section
        SettingsSection(title = stringResource(R.string.settings_section_appearance)) {
          // Theme Mode Segmented Selector
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = stringResource(R.string.settings_theme_label),
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
              ThemeMode.entries.forEachIndexed { index, mode ->
                val selected = themeSettings.themeMode == mode
                val icon = when (mode) {
                  ThemeMode.SYSTEM -> Icons.Outlined.AutoAwesome
                  ThemeMode.LIGHT -> Icons.Filled.LightMode
                  ThemeMode.DARK -> Icons.Filled.DarkMode
                }
                SegmentedButton(
                  selected = selected,
                  onClick = { onSelectThemeMode(mode) },
                  shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = ThemeMode.entries.size,
                  ),
                  colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    inactiveContainerColor = MaterialTheme.colorScheme.surface,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    activeBorderColor = MaterialTheme.colorScheme.primary,
                    inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
                  ),
                  icon = {
                    Icon(
                      imageVector = icon,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  modifier = Modifier.testTag("settings_theme_${mode.key}"),
                ) {
                  Text(
                    text = if (mode == ThemeMode.SYSTEM) "System" else mode.label,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }

          SettingsDivider()

          // Accent Color Presets + Custom Picker
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Outlined.Palette,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text(
                    text = stringResource(R.string.settings_accent_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = themeSettings.accentDisplayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }

              if (themeSettings.accentPreset != AccentPreset.OCEAN_BLUE) {
                TextButton(
                  onClick = onResetAccentDefault,
                  modifier = Modifier.testTag("settings_accent_reset_button"),
                ) {
                  Text("Reset")
                }
              }
            }

            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AccentPreset.builtInPresets.forEach { preset ->
                val isSelected = themeSettings.accentPreset == preset
                AccentSwatchChip(
                  label = preset.displayName,
                  swatchColor = preset.seedColor,
                  selected = isSelected,
                  onClick = { onSelectAccentPreset(preset) },
                  modifier = Modifier.testTag("settings_accent_${preset.key}"),
                )
              }

              val isCustomSelected = themeSettings.accentPreset == AccentPreset.CUSTOM
              AccentSwatchChip(
                label = if (isCustomSelected) "Custom (${themeSettings.customAccentHex})" else "Custom",
                swatchColor = if (isCustomSelected) themeSettings.effectiveSeedColor else MaterialTheme.colorScheme.primary,
                selected = isCustomSelected,
                isCustomPicker = true,
                onClick = { showCustomColorDialog = true },
                modifier = Modifier.testTag("settings_accent_custom"),
              )
            }
          }
        }

        // Section 2: File Preferences
        SettingsSection(title = stringResource(R.string.settings_section_browsing)) {
          Box {
            SettingsActionRow(
              icon = if (themeSettings.defaultViewMode == FileViewMode.GRID) {
                Icons.Filled.GridView
              } else {
                Icons.AutoMirrored.Rounded.ViewList
              },
              title = stringResource(R.string.settings_default_view_label),
              valueText = themeSettings.defaultViewMode.label,
              onClick = { showViewModeMenu = true },
              modifier = Modifier.testTag("settings_view_mode_row"),
            )
            DropdownMenu(
              expanded = showViewModeMenu,
              onDismissRequest = { showViewModeMenu = false },
            ) {
              FileViewMode.entries.forEach { mode ->
                DropdownMenuItem(
                  text = { Text(mode.label) },
                  trailingIcon = {
                    if (themeSettings.defaultViewMode == mode) {
                      Icon(Icons.Filled.Check, contentDescription = null)
                    }
                  },
                  onClick = {
                    showViewModeMenu = false
                    onSelectDefaultViewMode(mode)
                  },
                )
              }
            }
          }

          SettingsDivider()

          Box {
            SettingsActionRow(
              icon = Icons.AutoMirrored.Rounded.Sort,
              title = stringResource(R.string.settings_sort_label),
              valueText = themeSettings.defaultSortOrder.label,
              onClick = { showSortMenu = true },
              modifier = Modifier.testTag("settings_sort_row"),
            )
            DropdownMenu(
              expanded = showSortMenu,
              onDismissRequest = { showSortMenu = false },
            ) {
              SortOrder.entries.forEach { order ->
                DropdownMenuItem(
                  text = { Text(order.label) },
                  trailingIcon = {
                    if (themeSettings.defaultSortOrder == order) {
                      Icon(Icons.Filled.Check, contentDescription = null)
                    }
                  },
                  onClick = {
                    showSortMenu = false
                    onSelectSortOrder(order)
                  },
                )
              }
            }
          }

          SettingsDivider()

          SettingsSwitchRow(
            title = stringResource(R.string.settings_folders_first),
            subtitle = stringResource(R.string.settings_folders_first_desc),
            checked = themeSettings.foldersFirst,
            onCheckedChange = onToggleFoldersFirst,
            modifier = Modifier.testTag("settings_folders_first_switch"),
          )

          SettingsDivider()

          SettingsSwitchRow(
            title = stringResource(R.string.settings_show_extensions),
            subtitle = stringResource(R.string.settings_show_extensions_desc),
            checked = themeSettings.showFileExtensions,
            onCheckedChange = onToggleShowExtensions,
            modifier = Modifier.testTag("settings_show_extensions_switch"),
          )

          SettingsDivider()

          SettingsSwitchRow(
            title = stringResource(R.string.settings_hidden_files),
            subtitle = stringResource(R.string.settings_hidden_files_desc),
            checked = themeSettings.showHiddenFiles,
            onCheckedChange = onToggleShowHiddenFiles,
            modifier = Modifier.testTag("settings_show_hidden_switch"),
          )
        }

        // Section 3: Storage & About NOVA Files
        SettingsSection(title = stringResource(R.string.settings_section_storage)) {
          SettingsActionRow(
            icon = Icons.Filled.AdminPanelSettings,
            title = "Full Storage Access",
            subtitle = "Manage All files access & shared-storage permissions",
            valueText = permissionSnapshot?.state?.label ?: "Check Status",
            onClick = onOpenPermissionSettings,
            modifier = Modifier.testTag("settings_full_storage_access_row"),
          )

          SettingsDivider()

          SettingsActionRow(
            icon = Icons.Filled.Storage,
            title = stringResource(R.string.settings_storage_manage),
            subtitle = stringResource(R.string.settings_storage_manage_desc),
            valueText = null,
            onClick = onOpenStorageSettings,
            modifier = Modifier.testTag("settings_storage_row"),
          )

          SettingsDivider()

          SettingsActionRow(
            icon = Icons.Filled.DeleteOutline,
            title = stringResource(R.string.trash_title),
            subtitle = stringResource(R.string.settings_trash_desc),
            valueText = null,
            onClick = onOpenTrash,
            modifier = Modifier.testTag("settings_trash_row"),
          )

          SettingsDivider()

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.Info,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.settings_about_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = stringResource(R.string.settings_about_version) + " • Android API ${Build.VERSION.SDK_INT}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }

  if (showCustomColorDialog) {
    CustomAccentColorDialog(
      initialHex = themeSettings.customAccentHex,
      themeMode = themeSettings.themeMode,
      onApply = { hex ->
        showCustomColorDialog = false
        onSaveCustomHex(hex)
      },
      onResetDefault = {
        showCustomColorDialog = false
        onResetAccentDefault()
      },
      onDismiss = { showCustomColorDialog = false },
    )
  }
}

@Composable
private fun AccentSwatchChip(
  label: String,
  swatchColor: Color,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  isCustomPicker: Boolean = false,
) {
  val checkTint = if (ColorUtils.calculateLuminance(swatchColor.toArgb()) > 0.45) {
    NovaColors.DarkBackground
  } else {
    Color.White
  }

  Surface(
    onClick = onClick,
    modifier = modifier.minimumInteractiveComponentSize(),
    shape = MaterialTheme.shapes.small,
    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(
      width = if (selected) 1.5.dp else 1.dp,
      color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
    ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      Box(
        modifier = Modifier
          .size(18.dp)
          .clip(CircleShape)
          .background(swatchColor)
          .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        if (selected) {
          Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            tint = checkTint,
            modifier = Modifier.size(12.dp),
          )
        } else if (isCustomPicker) {
          Icon(
            imageVector = Icons.Filled.Colorize,
            contentDescription = null,
            tint = checkTint,
            modifier = Modifier.size(11.dp),
          )
        }
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        ),
        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
private fun SettingsSection(
  title: String,
  content: @Composable () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
    )
    NovaCard(
      modifier = Modifier.fillMaxWidth(),
      elevated = true,
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
      content()
    }
  }
}

@Composable
private fun SettingsDivider() {
  HorizontalDivider(
    modifier = Modifier.padding(vertical = 8.dp),
    color = MaterialTheme.colorScheme.outlineVariant,
  )
}

@Composable
private fun SettingsActionRow(
  icon: ImageVector,
  title: String,
  valueText: String?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.small)
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
      if (valueText != null) {
        Text(
          text = valueText,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(4.dp))
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
    )
  }
}
