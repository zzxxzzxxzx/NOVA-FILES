package com.example.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NovaTheme

@Composable
fun NovaCard(
  modifier: Modifier = Modifier,
  shape: Shape = NovaTheme.shapes.card,
  elevated: Boolean = true,
  selected: Boolean = false,
  outlined: Boolean = false,
  contentPadding: PaddingValues = PaddingValues(NovaTheme.spacing.md),
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val tokens = NovaTheme.surface
  val fillColor = when {
    selected -> MaterialTheme.colorScheme.primaryContainer
    elevated -> tokens.surfacePrimary
    else -> MaterialTheme.colorScheme.surfaceContainerLow
  }
  val contentColor = if (selected) {
    MaterialTheme.colorScheme.onPrimaryContainer
  } else {
    MaterialTheme.colorScheme.onSurface
  }
  val border = when {
    selected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    outlined -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    else -> null
  }
  val colors = CardDefaults.cardColors(
    containerColor = fillColor,
    contentColor = contentColor,
  )
  val elevation = CardDefaults.cardElevation(
    defaultElevation = NovaTheme.elevation.card,
    pressedElevation = NovaTheme.elevation.none,
    focusedElevation = NovaTheme.elevation.none,
    hoveredElevation = NovaTheme.elevation.none,
  )

  if (onClick != null) {
    Card(
      onClick = onClick,
      modifier = modifier.minimumInteractiveComponentSize(),
      shape = shape,
      colors = colors,
      elevation = elevation,
      border = border,
    ) {
      Column(
        modifier = Modifier.padding(contentPadding),
        content = content,
      )
    }
  } else {
    Card(
      modifier = modifier,
      shape = shape,
      colors = colors,
      elevation = elevation,
      border = border,
    ) {
      Column(
        modifier = Modifier.padding(contentPadding),
        content = content,
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NovaSelectableCard(
  selected: Boolean,
  onClick: () -> Unit,
  onLongClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
  shape: Shape = NovaTheme.shapes.card,
  contentPadding: PaddingValues = PaddingValues(0.dp),
  content: @Composable ColumnScope.() -> Unit,
) {
  val containerColor = if (selected) {
    MaterialTheme.colorScheme.primaryContainer
  } else {
    NovaTheme.surface.surfacePrimary
  }
  val contentColor = if (selected) {
    MaterialTheme.colorScheme.onPrimaryContainer
  } else {
    MaterialTheme.colorScheme.onSurface
  }
  val border = if (selected) {
    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
  } else {
    null
  }

  Card(
    modifier = modifier
      .clip(shape)
      .minimumInteractiveComponentSize()
      .let { base ->
        if (onLongClick != null) {
          base.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
          )
        } else {
          base.clickable(onClick = onClick)
        }
      },
    shape = shape,
    colors = CardDefaults.cardColors(
      containerColor = containerColor,
      contentColor = contentColor,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = NovaTheme.elevation.card),
    border = border,
  ) {
    Column(
      modifier = Modifier.padding(contentPadding),
      content = content,
    )
  }
}

@Composable
fun NovaSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    if (actionLabel != null && onAction != null) {
      TextButton(
        onClick = onAction,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Text(
          text = actionLabel,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
fun NovaListSectionCard(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  NovaCard(
    modifier = modifier.fillMaxWidth(),
    shape = NovaTheme.shapes.heroCard,
    contentPadding = PaddingValues(vertical = 4.dp),
    content = content,
  )
}

@Composable
fun NovaSectionDivider(modifier: Modifier = Modifier) {
  HorizontalDivider(
    modifier = modifier.padding(horizontal = NovaTheme.spacing.md),
    thickness = 1.dp,
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
  )
}

@Composable
fun NovaSettingsRow(
  icon: ImageVector,
  title: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  trailingLabel: String? = null,
  iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  showChevron: Boolean = true,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .padding(horizontal = NovaTheme.spacing.md, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = iconTint,
      modifier = Modifier.size(NovaTheme.iconSizes.md),
    )
    Spacer(modifier = Modifier.width(14.dp))
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    if (!trailingLabel.isNullOrBlank()) {
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = trailingLabel,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
    if (showChevron) {
      Spacer(modifier = Modifier.width(4.dp))
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
fun NovaStatusPill(
  text: String,
  modifier: Modifier = Modifier,
  accentColor: Color = MaterialTheme.colorScheme.primary,
) {
  Row(
    modifier = modifier
      .clip(NovaTheme.shapes.chip)
      .background(MaterialTheme.colorScheme.surfaceContainer)
      .padding(horizontal = 10.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier = Modifier
        .size(6.dp)
        .clip(CircleShape)
        .background(accentColor),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
fun NovaFilterChip(
  selected: Boolean,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  leadingIcon: (@Composable () -> Unit)? = null,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    modifier = modifier.minimumInteractiveComponentSize(),
    label = {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
      )
    },
    leadingIcon = leadingIcon,
    shape = NovaTheme.shapes.chip,
    colors = FilterChipDefaults.filterChipColors(
      containerColor = NovaTheme.surface.surfacePrimary,
      labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
      iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
      selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
      selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ),
    border = FilterChipDefaults.filterChipBorder(
      enabled = true,
      selected = selected,
      borderColor = Color.Transparent,
      selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
      borderWidth = 0.dp,
      selectedBorderWidth = 1.dp,
    ),
  )
}
