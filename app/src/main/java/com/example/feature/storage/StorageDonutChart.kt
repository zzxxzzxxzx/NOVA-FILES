package com.example.feature.storage

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.analyzer.AnalyzerCategory
import com.example.core.analyzer.CategoryStorageBreakdown
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaPrimaryButton
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme
import kotlin.math.atan2
import kotlin.math.hypot

@Composable
fun StorageCategoryDonutSection(
  breakdowns: List<CategoryStorageBreakdown>,
  analyzedTotalBytes: Long,
  analyzedFileCount: Int,
  selectedCategory: AnalyzerCategory?,
  onSelectChartSlice: (AnalyzerCategory?) -> Unit,
  onOpenCategory: (AnalyzerCategory) -> Unit,
  modifier: Modifier = Modifier,
  deviceUsedPercentage: Int? = null,
  onManageLargeFiles: (() -> Unit)? = null,
) {
  val nonZeroSlices = breakdowns.filter { it.totalBytes > 0L }
  val animatedReveal by animateFloatAsState(
    targetValue = if (nonZeroSlices.isEmpty()) 0f else 1f,
    animationSpec = tween(durationMillis = 360),
    label = "donutReveal",
  )

  val selectedBreakdown = breakdowns.firstOrNull { it.category == selectedCategory }

  NovaCard(
    modifier = modifier.fillMaxWidth(),
    shape = NovaTheme.shapes.heroCard,
    elevated = true,
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
      val sliceColors = nonZeroSlices.map { colorForAnalyzerCategory(it.category) }
      val sliceSweeps = nonZeroSlices.map { (it.fraction * 360f).coerceAtLeast(3f) }
      val totalSweep = sliceSweeps.sum().coerceAtLeast(1f)
      val normalizedSweeps = sliceSweeps.map { (it / totalSweep) * 360f }

      Box(
        modifier = Modifier.size(196.dp),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(
          modifier = Modifier
            .size(196.dp)
            .pointerInput(nonZeroSlices) {
              detectTapGestures { offset ->
                if (nonZeroSlices.isEmpty()) return@detectTapGestures
                val center = Offset(size.width / 2f, size.height / 2f)
                val dx = offset.x - center.x
                val dy = offset.y - center.y
                val dist = hypot(dx, dy)
                val outerRadius = minOf(size.width, size.height) / 2f
                val innerRadius = outerRadius * 0.48f
                if (dist in innerRadius..outerRadius) {
                  var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                  if (angle < 0f) angle += 360f
                  var startAngle = 0f
                  for (idx in nonZeroSlices.indices) {
                    val sweep = normalizedSweeps[idx]
                    if (angle >= startAngle && angle <= startAngle + sweep) {
                      onSelectChartSlice(nonZeroSlices[idx].category)
                      break
                    }
                    startAngle += sweep
                  }
                } else {
                  onSelectChartSlice(null)
                }
              }
            },
        ) {
          val strokeWidth = 24.dp.toPx()
          val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
          val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

          drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth),
          )

          var start = -90f
          nonZeroSlices.forEachIndexed { idx, slice ->
            val sweep = normalizedSweeps[idx] * animatedReveal
            val isSelected = selectedCategory == slice.category
            val activeStroke = if (isSelected) strokeWidth + 5.dp.toPx() else strokeWidth
            val alpha = if (selectedCategory == null || isSelected) 1f else 0.42f
            drawArc(
              color = sliceColors[idx].copy(alpha = alpha),
              startAngle = start,
              sweepAngle = (sweep - 2.5f).coerceAtLeast(1f),
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = activeStroke, cap = StrokeCap.Butt),
            )
            start += sweep
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(horizontal = 24.dp),
        ) {
          if (selectedBreakdown != null) {
            Text(
              text = "${selectedBreakdown.percentage}%",
              style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
              color = colorForAnalyzerCategory(selectedBreakdown.category),
            )
            Text(
              text = selectedBreakdown.category.label,
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = ByteFormatter.format(selectedBreakdown.totalBytes),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else if (deviceUsedPercentage != null) {
            Text(
              text = "$deviceUsedPercentage%",
              style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(R.string.categories_used_label),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Text(
              text = ByteFormatter.format(analyzedTotalBytes),
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "$analyzedFileCount file(s)",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(20.dp))

      // Clean Dot-Legend Table matching Panel 5
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        breakdowns.forEach { item ->
          val accent = colorForAnalyzerCategory(item.category)
          val isHighlighted = selectedCategory == item.category
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.small)
              .background(
                if (isHighlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent,
              )
              .minimumInteractiveComponentSize()
              .clickable { onOpenCategory(item.category) }
              .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(accent),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
              text = item.category.label,
              style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Medium,
              ),
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = ByteFormatter.format(item.totalBytes),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(18.dp))
            Text(
              text = "${item.percentage}%",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
              textAlign = TextAlign.End,
              modifier = Modifier.width(38.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Soft Tip Card matching Panel 5
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = NovaTheme.shapes.card,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Lightbulb,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(R.string.storage_tip_title),
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(R.string.storage_tip_body),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (onManageLargeFiles != null) {
        Spacer(modifier = Modifier.height(16.dp))
        NovaPrimaryButton(
          text = stringResource(R.string.storage_manage_large_files),
          onClick = onManageLargeFiles,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("storage_manage_large_files_button"),
        )
      }
    }
  }
}

fun colorForAnalyzerCategory(category: AnalyzerCategory): Color =
  when (category) {
    AnalyzerCategory.IMAGES -> NovaColors.RecentAccent
    AnalyzerCategory.VIDEOS -> NovaColors.VideoAccent
    AnalyzerCategory.AUDIO -> NovaColors.AudioAccent
    AnalyzerCategory.DOCUMENTS -> NovaColors.ApkAccentLight
    AnalyzerCategory.APK_FILES -> NovaColors.FolderAccentLight
    AnalyzerCategory.ARCHIVES -> NovaColors.ArchiveAccent
    AnalyzerCategory.OTHER -> NovaColors.LargeAccent
  }
