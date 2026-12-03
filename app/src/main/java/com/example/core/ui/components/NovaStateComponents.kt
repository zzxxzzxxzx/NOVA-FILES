package com.example.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.NovaTheme

@Composable
fun NovaEmptyState(
  icon: ImageVector,
  title: String,
  description: String,
  modifier: Modifier = Modifier,
  actionLabel: String? = null,
  actionIcon: ImageVector? = null,
  onAction: (() -> Unit)? = null,
) {
  NovaCard(
    modifier = modifier.fillMaxWidth(),
    elevated = false,
    contentPadding = androidx.compose.foundation.layout.PaddingValues(
      horizontal = NovaTheme.spacing.xl,
      vertical = NovaTheme.spacing.xl,
    ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier
          .size(NovaTheme.iconSizes.badgeLarge)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(NovaTheme.iconSizes.xl),
        )
      }
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (actionLabel != null && onAction != null) {
        Spacer(modifier = Modifier.height(6.dp))
        NovaPrimaryButton(
          text = actionLabel,
          icon = actionIcon,
          onClick = onAction,
        )
      }
    }
  }
}

@Composable
fun NovaErrorState(
  title: String,
  description: String,
  modifier: Modifier = Modifier,
  icon: ImageVector = Icons.Outlined.ErrorOutline,
  retryLabel: String? = stringResource(R.string.home_refresh),
  onRetry: (() -> Unit)? = null,
  extraActions: (@Composable RowScope.() -> Unit)? = null,
) {
  NovaCard(
    modifier = modifier.fillMaxWidth(),
    elevated = true,
    contentPadding = androidx.compose.foundation.layout.PaddingValues(
      horizontal = NovaTheme.spacing.xl,
      vertical = NovaTheme.spacing.xl,
    ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier
          .size(NovaTheme.iconSizes.badgeLarge)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.errorContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(NovaTheme.iconSizes.xl),
        )
      }
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (retryLabel != null && onRetry != null) {
        Spacer(modifier = Modifier.height(6.dp))
        NovaTonalButton(
          text = retryLabel,
          icon = Icons.Outlined.Refresh,
          onClick = onRetry,
        )
      }
      if (extraActions != null) {
        Spacer(modifier = Modifier.height(4.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
          content = extraActions,
        )
      }
    }
  }
}

@Composable
fun NovaWarningBanner(
  message: String,
  modifier: Modifier = Modifier,
  icon: ImageVector = Icons.Outlined.WarningAmber,
  actionLabel: String? = null,
  actionIcon: ImageVector? = null,
  onAction: (() -> Unit)? = null,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = NovaTheme.shapes.card,
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.errorContainer,
      contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.size(NovaTheme.iconSizes.md),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
        )
      }
      if (actionLabel != null && onAction != null) {
        TextButton(
          onClick = onAction,
          modifier = Modifier.minimumInteractiveComponentSize(),
          colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
          ),
        ) {
          if (actionIcon != null) {
            Icon(
              imageVector = actionIcon,
              contentDescription = null,
              modifier = Modifier.size(NovaTheme.iconSizes.xs),
            )
            Spacer(modifier = Modifier.width(4.dp))
          }
          Text(actionLabel)
        }
      }
    }
  }
}

@Composable
fun NovaLoadingIndicator(
  label: String,
  modifier: Modifier = Modifier,
) {
  NovaCard(
    modifier = modifier.fillMaxWidth(),
    elevated = false,
    contentPadding = androidx.compose.foundation.layout.PaddingValues(
      horizontal = NovaTheme.spacing.xl,
      vertical = NovaTheme.spacing.xl,
    ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CircularProgressIndicator(
        modifier = Modifier.size(30.dp),
        strokeWidth = 3.dp,
        strokeCap = StrokeCap.Round,
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
