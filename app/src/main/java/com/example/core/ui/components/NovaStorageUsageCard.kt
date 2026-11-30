package com.example.core.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.storage.ByteFormatter
import com.example.core.storage.StorageVolumeSummary
import com.example.ui.theme.NovaTheme

@Composable
fun NovaStorageUsageCard(
  volume: StorageVolumeSummary?,
  isLoading: Boolean,
  onClick: (() -> Unit)? = null,
  onRefresh: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val hasTelemetry = volume != null && volume.totalBytes > 0L
  val animatedFraction by animateFloatAsState(
    targetValue = if (hasTelemetry) volume!!.usedFraction else 0f,
    animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
    label = "storage_ring_fraction",
  )

  NovaGlassCard(
    modifier = modifier.fillMaxWidth(),
    shape = NovaTheme.shapes.heroCard,
    elevated = true,
    onClick = onClick,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      StorageRingGauge(
        fraction = animatedFraction,
        percentageLabel = if (hasTelemetry) "${volume!!.usedPercentage}%" else "--",
        modifier = Modifier.size(84.dp),
      )

      Spacer(modifier = Modifier.width(NovaTheme.spacing.md))

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = volume?.label ?: stringResource(R.string.home_storage_overview),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (onRefresh != null) {
            NovaIconActionButton(
              icon = Icons.Outlined.Refresh,
              contentDescription = stringResource(R.string.home_refresh),
              onClick = onRefresh,
              modifier = Modifier.testTag("storage_card_refresh_button"),
            )
          }
        }

        if (hasTelemetry) {
          Text(
            text = stringResource(
              R.string.home_free_of_total,
              ByteFormatter.format(volume!!.usedBytes),
              ByteFormatter.format(volume.totalBytes),
            ),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(
              R.string.home_available_label,
              ByteFormatter.format(volume.availableBytes),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
          )
        } else if (isLoading) {
          Text(
            text = "Inspecting mounted storage…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Text(
            text = stringResource(R.string.home_storage_unavailable),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.home_storage_placeholder),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(NovaTheme.spacing.md))

    if (isLoading && !hasTelemetry) {
      LinearProgressIndicator(
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(CircleShape),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
      )
    } else {
      LinearProgressIndicator(
        progress = { animatedFraction },
        modifier = Modifier
          .fillMaxWidth()
          .height(7.dp)
          .clip(CircleShape),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
        strokeCap = StrokeCap.Round,
      )
    }
  }
}

@Composable
private fun StorageRingGauge(
  fraction: Float,
  percentageLabel: String,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary
  val trackColor = primary.copy(alpha = 0.16f)

  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokeWidth = 9.dp.toPx()
      drawArc(
        color = trackColor,
        startAngle = -90f,
        sweepAngle = 360f,
        useCenter = false,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
      )
      if (fraction > 0f) {
        drawArc(
          brush = Brush.sweepGradient(
            colors = listOf(primary, secondary, primary),
          ),
          startAngle = -90f,
          sweepAngle = 360f * fraction.coerceIn(0f, 1f),
          useCenter = false,
          style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
      }
    }
    Text(
      text = percentageLabel,
      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
