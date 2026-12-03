package com.example.core.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
    label = "storage_ring_fraction",
  )

  NovaCard(
    modifier = modifier.fillMaxWidth(),
    shape = NovaTheme.shapes.heroCard,
    elevated = true,
    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
    onClick = onClick,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      StorageRingGauge(
        fraction = animatedFraction,
        percentageLabel = if (hasTelemetry) "${volume!!.usedPercentage}%" else "--",
        modifier = Modifier.size(70.dp),
      )

      Spacer(modifier = Modifier.width(NovaTheme.spacing.md))

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = volume?.label ?: stringResource(R.string.home_storage_overview),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        if (hasTelemetry) {
          val usedFormatted = ByteFormatter.format(volume!!.usedBytes)
          val totalFormatted = ByteFormatter.format(volume.totalBytes)
          Text(
            text = buildAnnotatedString {
              withStyle(
                SpanStyle(
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.SemiBold,
                ),
              ) {
                append(usedFormatted)
              }
              withStyle(
                SpanStyle(
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  fontWeight = FontWeight.Medium,
                ),
              ) {
                append(" / $totalFormatted")
              }
            },
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        } else if (isLoading) {
          Text(
            text = "Inspecting mounted storage…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Text(
            text = stringResource(R.string.home_storage_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (onClick != null) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(NovaTheme.iconSizes.lg),
        )
      } else if (onRefresh != null) {
        IconButton(
          onClick = onRefresh,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("storage_card_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = stringResource(R.string.home_refresh),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(NovaTheme.iconSizes.md),
          )
        }
      }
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
  val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh

  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokeWidth = 7.dp.toPx()
      drawArc(
        color = trackColor,
        startAngle = -90f,
        sweepAngle = 360f,
        useCenter = false,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
      )
      if (fraction > 0f) {
        drawArc(
          color = primary,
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
