package com.example.core.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NovaTheme

@Composable
fun NovaGlassCard(
  modifier: Modifier = Modifier,
  shape: Shape = NovaTheme.shapes.card,
  elevated: Boolean = false,
  contentPadding: PaddingValues = PaddingValues(NovaTheme.spacing.md),
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val glass = NovaTheme.glass
  val fillColor = if (elevated) glass.surfaceElevatedFill else glass.surfaceFill
  val specularColor = glass.specularHighlight
  val borderColor = glass.borderStroke

  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (onClick != null && isPressed) 0.982f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "glass_card_press_scale",
  )

  val interactiveModifier =
    if (onClick != null) {
      Modifier
        .minimumInteractiveComponentSize()
        .clickable(
          interactionSource = interactionSource,
          indication = androidx.compose.material3.ripple(),
          role = Role.Button,
          onClick = onClick,
        )
    } else {
      Modifier
    }

  Surface(
    modifier = modifier
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .clip(shape)
      .then(interactiveModifier),
    shape = shape,
    color = fillColor,
    tonalElevation = 0.dp,
    shadowElevation = if (elevated) glass.panelElevation else glass.cardElevation,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Column(
      modifier = Modifier
        .drawBehind {
          drawLine(
            brush = Brush.horizontalGradient(
              colors = listOf(
                Color.Transparent,
                specularColor,
                Color.Transparent,
              ),
            ),
            start = Offset(size.width * 0.08f, 1.dp.toPx()),
            end = Offset(size.width * 0.92f, 1.dp.toPx()),
            strokeWidth = 1.25.dp.toPx(),
          )
        }
        .padding(contentPadding),
      content = content,
    )
  }
}

@Composable
fun NovaStatusPill(
  text: String,
  modifier: Modifier = Modifier,
  accentColor: Color = MaterialTheme.colorScheme.secondary,
) {
  val glass = NovaTheme.glass
  Row(
    modifier = modifier
      .clip(NovaTheme.shapes.chip)
      .background(glass.surfaceMutedFill)
      .border(1.dp, accentColor.copy(alpha = 0.30f), NovaTheme.shapes.chip)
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
