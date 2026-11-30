package com.example.feature.storage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ui.components.NovaGlassCard
import com.example.core.ui.components.NovaIconActionButton
import com.example.core.ui.components.NovaStorageUsageCard
import com.example.core.ui.components.NovaTopBar
import com.example.ui.theme.NovaTheme

@Composable
fun StorageScreen(
  uiState: StorageUiState,
  onRefresh: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    NovaTopBar(
      title = stringResource(R.string.storage_title),
      subtitle = stringResource(R.string.storage_subtitle),
      onNavigateBack = onNavigateBack,
      actions = {
        NovaIconActionButton(
          icon = Icons.Outlined.Refresh,
          contentDescription = stringResource(R.string.home_refresh),
          onClick = onRefresh,
          modifier = Modifier.testTag("storage_refresh_button"),
        )
      },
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
        Text(
          text = stringResource(R.string.storage_volumes_header),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )

        uiState.volumes.forEach { volume ->
          NovaStorageUsageCard(
            volume = volume,
            isLoading = uiState.isLoading,
          )
        }

        uiState.capabilities?.let { caps ->
          Text(
            text = stringResource(R.string.storage_capabilities_header),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          NovaGlassCard(
            modifier = Modifier.fillMaxWidth(),
            elevated = true,
          ) {
            CapabilityRow("Android API Level", "API ${caps.apiLevel}")
            CapabilityRow("Scoped Storage", if (caps.scopedStorageEnforced) "Enforced (API 29+)" else "Legacy Compat")
            CapabilityRow("Photo Picker", if (caps.photoPickerAvailable) "Available" else "SAF Fallback")
            CapabilityRow("SAF DocumentFile", "Active (${caps.persistedSafTreeCount} tree grants)")
            CapabilityRow("Permission Posture", caps.leastPrivilegeStatus.label)
          }
        }
      }
    }
  }
}

@Composable
private fun CapabilityRow(label: String, value: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(34.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
