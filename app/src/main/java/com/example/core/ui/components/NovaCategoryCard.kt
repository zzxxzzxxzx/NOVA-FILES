package com.example.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.example.ui.theme.NovaTheme

@Composable
fun NovaCategoryCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  secondarySubtitle: String? = null,
) {
  val baseSurface = NovaTheme.surface.surfacePrimary
  val cardTint = softCategoryCardTint(accentColor, baseSurface)
  val badgeFill = solidBadgeTint(accentColor, cardTint)

  Card(
    onClick = onClick,
    modifier = modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize(),
    shape = NovaTheme.shapes.heroCard,
    colors = CardDefaults.cardColors(
      containerColor = cardTint,
      contentColor = MaterialTheme.colorScheme.onSurface,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.Start,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(NovaTheme.shapes.chip)
          .background(badgeFill),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(NovaTheme.iconSizes.md),
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!secondarySubtitle.isNullOrBlank()) {
          Text(
            text = secondarySubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
fun NovaQuickAccessTile(
  title: String,
  icon: ImageVector,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val baseSurface = NovaTheme.surface.surfacePrimary
  val badgeFill = solidBadgeTint(accentColor, baseSurface)

  NovaCard(
    modifier = modifier,
    shape = NovaTheme.shapes.card,
    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
    onClick = onClick,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(NovaTheme.shapes.chip)
          .background(badgeFill),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(NovaTheme.iconSizes.md),
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

fun solidBadgeTint(accentColor: Color, baseSurface: Color): Color {
  val isDarkSurface = ColorUtils.calculateLuminance(baseSurface.toArgb()) < 0.25
  val ratio = if (isDarkSurface) 0.20f else 0.13f
  return Color(ColorUtils.blendARGB(baseSurface.toArgb(), accentColor.toArgb(), ratio))
}

fun softCategoryCardTint(accentColor: Color, baseSurface: Color): Color {
  val isDarkSurface = ColorUtils.calculateLuminance(baseSurface.toArgb()) < 0.25
  val ratio = if (isDarkSurface) 0.12f else 0.06f
  return Color(ColorUtils.blendARGB(baseSurface.toArgb(), accentColor.toArgb(), ratio))
}
