package com.example.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NovaTheme

@Composable
fun NovaCard(
  modifier: Modifier = Modifier,
  shape: Shape = NovaTheme.shapes.card,
  elevated: Boolean = true,
  selected: Boolean = false,
  contentPadding: PaddingValues = PaddingValues(NovaTheme.spacing.md),
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val tokens = NovaTheme.surface
  val fillColor = when {
    selected -> tokens.selectedFill
    elevated -> tokens.surfacePrimary
    else -> tokens.surfaceMuted
  }
  val borderColor = if (selected) tokens.selectedBorder else tokens.border
  val borderWidth = if (selected) 1.5.dp else 1.dp

  val interactionSource = remember { MutableInteractionSource() }
  val interactiveModifier =
    if (onClick != null) {
      Modifier
        .minimumInteractiveComponentSize()
        .clickable(
          interactionSource = interactionSource,
          indication = ripple(),
          role = Role.Button,
          onClick = onClick,
        )
    } else {
      Modifier
    }

  Surface(
    modifier = modifier
      .clip(shape)
      .then(interactiveModifier),
    shape = shape,
    color = fillColor,
    tonalElevation = 0.dp,
    shadowElevation = 0.dp,
    border = BorderStroke(borderWidth, borderColor),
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
      .clip(NovaTheme.shapes.chip)
      .background(NovaTheme.surface.surfaceSubtle)
      .border(1.dp, NovaTheme.surface.border, NovaTheme.shapes.chip)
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
