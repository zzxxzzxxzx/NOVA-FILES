package com.example.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NovaTheme

@Composable
fun NovaCard(
  modifier: Modifier = Modifier,
  shape: Shape = MaterialTheme.shapes.medium,
  elevated: Boolean = true,
  selected: Boolean = false,
  contentPadding: PaddingValues = PaddingValues(NovaTheme.spacing.md),
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val tokens = NovaTheme.surface
  val fillColor = when {
    selected -> MaterialTheme.colorScheme.primaryContainer
    elevated -> tokens.surfacePrimary
    else -> MaterialTheme.colorScheme.surfaceContainer
  }
  val contentColor = if (selected) {
    MaterialTheme.colorScheme.onPrimaryContainer
  } else {
    MaterialTheme.colorScheme.onSurface
  }
  val borderColor = if (selected) {
    MaterialTheme.colorScheme.primary
  } else {
    MaterialTheme.colorScheme.outlineVariant
  }
  val borderWidth = if (selected) 1.5.dp else 1.dp
  val colors = CardDefaults.cardColors(
    containerColor = fillColor,
    contentColor = contentColor,
  )
  val elevation = CardDefaults.cardElevation(
    defaultElevation = 0.dp,
    pressedElevation = 0.dp,
    focusedElevation = 0.dp,
    hoveredElevation = 0.dp,
  )
  val border = BorderStroke(borderWidth, borderColor)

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
  shape: Shape = MaterialTheme.shapes.medium,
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
  val borderColor = if (selected) {
    MaterialTheme.colorScheme.primary
  } else {
    MaterialTheme.colorScheme.outlineVariant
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
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
  ) {
    Column(
      modifier = Modifier.padding(contentPadding),
      content = content,
    )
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
      .clip(MaterialTheme.shapes.small)
      .background(MaterialTheme.colorScheme.surfaceContainerHigh)
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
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
    shape = MaterialTheme.shapes.small,
    colors = FilterChipDefaults.filterChipColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
      iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
      selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
      selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ),
    border = FilterChipDefaults.filterChipBorder(
      enabled = true,
      selected = selected,
      borderColor = MaterialTheme.colorScheme.outlineVariant,
      selectedBorderColor = MaterialTheme.colorScheme.primary,
      borderWidth = 1.dp,
      selectedBorderWidth = 1.5.dp,
    ),
  )
}
