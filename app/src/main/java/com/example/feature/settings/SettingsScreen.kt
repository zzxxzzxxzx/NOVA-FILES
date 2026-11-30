package com.example.feature.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.storage.FileViewMode
import com.example.core.storage.SortOrder
import com.example.core.storage.StoragePermissionSnapshot
import com.example.core.theme.AccentPreset
import com.example.core.theme.ThemeMode
import com.example.core.theme.ThemeSettings
import com.example.core.ui.components.NovaGlassCard
import com.example.core.ui.components.NovaTopBar
import com.example.ui.theme.NovaTheme

@Composable
fun SettingsScreen(
  themeSettings: ThemeSettings,
  permissionSnapshot: StoragePermissionSnapshot? = null,
  onSelectThemeMode: (ThemeMode) -> Unit,
  onSelectAccentPreset: (AccentPreset) -> Unit,
  onToggleReducedTransparency: (Boolean) -> Unit,
  onSelectDefaultViewMode: (FileViewMode) -> Unit,
  onSelectSortOrder: (SortOrder) -> Unit,
  onToggleFoldersFirst: (Boolean) -> Unit,
  onToggleShowExtensions: (Boolean) -> Unit,
  onToggleShowHiddenFiles: (Boolean) -> Unit,
  onOpenStorageSettings: () -> Unit,
  onOpenPermissionSettings: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var showThemeMenu by remember { mutableStateOf(false) }
  var showAccentMenu by remember { mutableStateOf(false) }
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
        .padding(bottom = NovaTheme.spacing.xxl),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sectionGap),
      ) {
        // Section 1: Appearance & Theme
        SettingsSection(title = stringResource(R.string.settings_section_appearance)) {
          Box {
            val themeIcon =
              when (themeSettings.themeMode) {
                ThemeMode.SYSTEM -> Icons.Outlined.AutoAwesome
                ThemeMode.LIGHT -> Icons.Filled.LightMode
                ThemeMode.DARK -> Icons.Filled.DarkMode
              }
            SettingsActionRow(
              icon = themeIcon,
              title = stringResource(R.string.settings_theme_label),
              valueText = themeSettings.themeMode.label,
              onClick = { showThemeMenu = true },
              modifier = Modifier.testTag("settings_theme_row"),
            )
            DropdownMenu(
              expanded = showThemeMenu,
              onDismissRequest = { showThemeMenu = false },
            ) {
              ThemeMode.entries.forEach { mode ->
                DropdownMenuItem(
                  text = { Text(mode.label) },
                  trailingIcon = {
                    if (themeSettings.themeMode == mode) {
                      Icon(Icons.Filled.Check, contentDescription = null)
                    }
                  },
                  onClick = {
                    showThemeMenu = false
                    onSelectThemeMode(mode)
                  },
                  modifier = Modifier.testTag("settings_theme_${mode.key}"),
                )
              }
            }
          }

          SettingsDivider()

          Box {
            SettingsActionRow(
              icon = Icons.Outlined.Palette,
              title = stringResource(R.string.settings_accent_label),
              valueText = themeSettings.accentPreset.displayName,
              trailingSwatch = themeSettings.accentPreset,
              onClick = { showAccentMenu = true },
              modifier = Modifier.testTag("settings_accent_row"),
            )
            DropdownMenu(
              expanded = showAccentMenu,
              onDismissRequest = { showAccentMenu = false },
            ) {
              AccentPreset.entries.forEach { preset ->
                DropdownMenuItem(
                  text = { Text(preset.displayName) },
                  trailingIcon = {
                    if (themeSettings.accentPreset == preset) {
                      Icon(Icons.Filled.Check, contentDescription = null)
                    }
                  },
                  onClick = {
                    showAccentMenu = false
                    onSelectAccentPreset(preset)
                  },
                  modifier = Modifier.testTag("settings_accent_${preset.key}"),
                )
              }
            }
          }

          SettingsDivider()

          SettingsSwitchRow(
            title = stringResource(R.string.settings_reduced_transparency),
            subtitle = stringResource(R.string.settings_reduced_transparency_desc),
            checked = themeSettings.reducedTransparency,
            onCheckedChange = onToggleReducedTransparency,
            modifier = Modifier.testTag("settings_reduced_transparency_switch"),
          )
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
    NovaGlassCard(
      modifier = Modifier.fillMaxWidth(),
      elevated = true,
    ) {
      content()
    }
  }
}

@Composable
private fun SettingsDivider() {
  HorizontalDivider(
    modifier = Modifier.padding(vertical = 4.dp),
    color = NovaTheme.glass.borderStroke.copy(alpha = 0.5f),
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
  trailingSwatch: AccentPreset? = null,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(NovaTheme.shapes.chip)
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .padding(vertical = 8.dp),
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
      if (trailingSwatch != null) {
        Spacer(modifier = Modifier.width(8.dp))
        Box(
          modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                colors = listOf(trailingSwatch.lightPrimary, trailingSwatch.darkSecondary),
              ),
            )
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), CircleShape),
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
