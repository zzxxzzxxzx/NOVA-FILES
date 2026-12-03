package com.example.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.NovaTheme

@Composable
fun NovaConfirmDialog(
  title: String,
  message: String,
  confirmLabel: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  dismissLabel: String = stringResource(R.string.browse_cancel),
  icon: ImageVector? = null,
  isDestructive: Boolean = false,
  confirmButtonModifier: Modifier = Modifier,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = modifier,
    shape = NovaTheme.shapes.dialog,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    icon = icon?.let { iconVector ->
      {
        Icon(
          imageVector = iconVector,
          contentDescription = null,
          tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(NovaTheme.iconSizes.xl),
        )
      }
    },
    title = {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    },
    text = {
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    },
    confirmButton = {
      if (isDestructive) {
        Button(
          onClick = onConfirm,
          modifier = confirmButtonModifier,
          shape = NovaTheme.shapes.button,
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          ),
        ) {
          Text(confirmLabel, style = MaterialTheme.typography.labelLarge)
        }
      } else {
        TextButton(
          onClick = onConfirm,
          modifier = confirmButtonModifier,
        ) {
          Text(confirmLabel, style = MaterialTheme.typography.labelLarge)
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(
          text = dismissLabel,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
  )
}

@Composable
fun NovaInputDialog(
  title: String,
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  confirmLabel: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  dismissLabel: String = stringResource(R.string.browse_cancel),
  errorMessage: String? = null,
  confirmEnabled: Boolean = value.isNotBlank(),
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = modifier,
    shape = NovaTheme.shapes.dialog,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    },
    text = {
      OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        isError = errorMessage != null,
        supportingText = errorMessage?.let { msg -> { Text(msg) } },
        label = { Text(label) },
        shape = NovaTheme.shapes.searchField,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      TextButton(
        onClick = onConfirm,
        enabled = confirmEnabled,
      ) {
        Text(confirmLabel, style = MaterialTheme.typography.labelLarge)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(
          text = dismissLabel,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaActionSheet(
  onDismiss: () -> Unit,
  headerTitle: String? = null,
  headerSubtitle: String? = null,
  headerIcon: ImageVector? = null,
  headerAccentColor: Color = MaterialTheme.colorScheme.primary,
  content: @Composable ColumnScope.() -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = NovaTheme.shapes.sheet,
    containerColor = NovaTheme.surface.surfacePrimary,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(bottom = NovaTheme.spacing.md),
    ) {
      if (!headerTitle.isNullOrBlank()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NovaTheme.spacing.lg, vertical = NovaTheme.spacing.xs),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (headerIcon != null) {
            Box(
              modifier = Modifier
                .size(NovaTheme.iconSizes.badgeBox)
                .clip(NovaTheme.shapes.chip)
                .background(solidBadgeTint(headerAccentColor, NovaTheme.surface.surfacePrimary)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = headerIcon,
                contentDescription = null,
                tint = headerAccentColor,
                modifier = Modifier.size(NovaTheme.iconSizes.lg),
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
          }
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = headerTitle,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (!headerSubtitle.isNullOrBlank()) {
              Text(
                text = headerSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
        HorizontalDivider(
          modifier = Modifier.padding(
            horizontal = NovaTheme.spacing.lg,
            vertical = NovaTheme.spacing.xs,
          ),
          thickness = 1.dp,
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        )
      }
      content()
    }
  }
}

@Composable
fun NovaSheetActionRow(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tint: Color? = null,
  isDestructive: Boolean = false,
) {
  val effectiveTint = tint ?: if (isDestructive) {
    MaterialTheme.colorScheme.error
  } else {
    MaterialTheme.colorScheme.onSurface
  }
  val iconColor = tint ?: if (isDestructive) {
    MaterialTheme.colorScheme.error
  } else {
    MaterialTheme.colorScheme.onSurfaceVariant
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .padding(horizontal = NovaTheme.spacing.lg, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = iconColor,
      modifier = Modifier.size(NovaTheme.iconSizes.lg),
    )
    Spacer(modifier = Modifier.width(16.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
      color = effectiveTint,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
