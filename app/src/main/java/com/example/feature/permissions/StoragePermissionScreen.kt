package com.example.feature.permissions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.storage.StoragePermissionManager
import com.example.core.storage.StoragePermissionSnapshot
import com.example.core.storage.StoragePermissionState
import com.example.core.ui.components.NovaGlassButton
import com.example.core.ui.components.NovaGlassCard
import com.example.core.ui.components.NovaPrimaryButton
import com.example.core.ui.components.NovaTopBar
import com.example.ui.theme.NovaPalette
import com.example.ui.theme.NovaTheme

@Composable
fun StoragePermissionScreen(
  snapshot: StoragePermissionSnapshot,
  permissionManager: StoragePermissionManager,
  showBackButton: Boolean,
  onNavigateBack: () -> Unit,
  onContinueLimited: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val legacyPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { results ->
    permissionManager.onLegacyPermissionsResult(results)
  }

  val onGrantClicked: () -> Unit = {
    if (permissionManager.isAllFilesAccessApi()) {
      permissionManager.openAllFilesAccessSettings { intent ->
        context.startActivity(intent)
      }
    } else {
      legacyPermissionLauncher.launch(permissionManager.legacyRuntimePermissions())
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .windowInsetsPadding(WindowInsets.navigationBars),
  ) {
    if (showBackButton) {
      NovaTopBar(
        title = "Full Storage Access",
        subtitle = "Shared device storage authorization",
        onNavigateBack = onNavigateBack,
      )
    } else {
      Spacer(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars))
    }

    Column(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = NovaTheme.spacing.screenHorizontal, vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 560.dp),
        verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.md),
      ) {
        NovaGlassCard(modifier = Modifier.fillMaxWidth(), elevated = true) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier = Modifier
                .size(56.dp)
                .clip(NovaTheme.shapes.card)
                .background(
                  Brush.linearGradient(
                    colors = listOf(
                      MaterialTheme.colorScheme.primary,
                      MaterialTheme.colorScheme.secondary,
                    ),
                  ),
                ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.AdminPanelSettings,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp),
              )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Full Storage Access",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(4.dp))
              PermissionStateChip(state = snapshot.state)
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "NOVA Files requires broad shared-storage access to act as a complete native file manager across your device without making you authorize every folder one by one.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = snapshot.statusDescription,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "What this permission enables",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(10.dp))
          CapabilityBullet(
            icon = Icons.Filled.FolderOpen,
            title = "Direct Shared-Storage Browsing",
            detail = "Browse Internal Shared Storage, Downloads, Documents, DCIM, and accessible directories immediately.",
          )
          Spacer(modifier = Modifier.height(10.dp))
          CapabilityBullet(
            icon = Icons.Filled.CheckCircle,
            title = "Complete File Operations & Analysis",
            detail = "Copy, move, rename, delete, search, inspect large or duplicate files, and manage archives.",
          )
          Spacer(modifier = Modifier.height(10.dp))
          CapabilityBullet(
            icon = Icons.Filled.Lock,
            title = "Platform Protections Respected",
            detail = "Android OS continues to protect other apps' private internal data as well as Android/data and Android/obb.",
          )
          Spacer(modifier = Modifier.height(10.dp))
          CapabilityBullet(
            icon = Icons.Filled.Security,
            title = "On-Device Privacy",
            detail = "Your files are accessed only for file manager actions you initiate. Nothing is uploaded or transmitted.",
          )
        }

        snapshot.settingsIntentError?.let { errMsg ->
          NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Top) {
              Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = NovaPalette.WarningAmberBright,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = errMsg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        if (snapshot.isGranted) {
          NovaPrimaryButton(
            text = "Continue to NOVA Files",
            icon = Icons.Filled.CheckCircle,
            onClick = if (showBackButton) onNavigateBack else onContinueLimited,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("continue_granted_button"),
          )
        } else {
          NovaPrimaryButton(
            text = "Grant Full Storage Access",
            icon = Icons.Filled.AdminPanelSettings,
            onClick = onGrantClicked,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("grant_full_storage_access_button"),
          )

          if (snapshot.isAllFilesAccessApi) {
            Text(
              text = "Opens Android Settings -> All files access for NOVA Files. Enable the toggle and return to the app to load your files automatically.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            NovaGlassButton(
              text = "Retry Check",
              icon = Icons.Filled.Refresh,
              onClick = { permissionManager.refreshPermissionState() },
              modifier = Modifier
                .weight(1f)
                .testTag("recheck_storage_permission_button"),
            )
            TextButton(
              onClick = onContinueLimited,
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("continue_limited_access_button"),
            ) {
              Text("Continue Limited")
            }
          }
        }
      }
    }
  }
}

@Composable
fun StoragePermissionStatusBanner(
  snapshot: StoragePermissionSnapshot,
  onGrantClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (snapshot.isGranted) return

  val isAlert = snapshot.state == StoragePermissionState.ACCESS_REVOKED ||
    snapshot.state == StoragePermissionState.ACCESS_DENIED
  val accentColor = if (isAlert) NovaPalette.WarningAmberBright else MaterialTheme.colorScheme.primary

  NovaGlassCard(
    modifier = modifier.fillMaxWidth(),
    elevated = true,
    contentPadding = PaddingValues(14.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = if (isAlert) Icons.Filled.Warning else Icons.Filled.AdminPanelSettings,
        contentDescription = null,
        tint = accentColor,
        modifier = Modifier.size(26.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = if (snapshot.state == StoragePermissionState.ACCESS_REVOKED) {
            "Full Storage Access Revoked"
          } else {
            "Full Storage Access Recommended"
          },
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = snapshot.statusDescription,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Spacer(modifier = Modifier.height(10.dp))
    NovaPrimaryButton(
      text = "Grant Full Storage Access",
      icon = Icons.Filled.AdminPanelSettings,
      onClick = onGrantClick,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("banner_grant_storage_button"),
    )
  }
}

@Composable
fun PermissionStateChip(
  state: StoragePermissionState,
  modifier: Modifier = Modifier,
) {
  val (fg, bg) = when (state) {
    StoragePermissionState.ACCESS_GRANTED -> Color(0xFF059669) to Color(0xFF10B981).copy(alpha = 0.16f)
    StoragePermissionState.ACCESS_DENIED,
    StoragePermissionState.ACCESS_REVOKED -> NovaPalette.WarningAmberBright to NovaPalette.WarningAmberBright.copy(alpha = 0.16f)
    StoragePermissionState.SETTINGS_OPENED -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
    StoragePermissionState.ACCESS_REQUIRED,
    StoragePermissionState.NOT_REQUESTED -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
  }
  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = bg,
    border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
  ) {
    Text(
      text = state.label,
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
      color = fg,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun CapabilityBullet(
  icon: ImageVector,
  title: String,
  detail: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top,
  ) {
    Box(
      modifier = Modifier
        .size(34.dp)
        .clip(NovaTheme.shapes.chip)
        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), NovaTheme.shapes.chip),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
    }
    Spacer(modifier = Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = detail,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
