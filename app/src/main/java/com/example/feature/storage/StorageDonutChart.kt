package com.example.feature.storage

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.analyzer.AnalyzerCategory
import com.example.core.analyzer.CategoryStorageBreakdown
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.solidBadgeTint
import com.example.ui.theme.NovaColors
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
    elevated = true,
  ) {
    Text(
      text = "Analyzed Accessible Breakdown",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
      text = "Tap a chart slice to highlight or tap a category row to open files",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(14.dp))

    Box(
      modifier = Modifier.fillMaxWidth(),
      contentAlignment = Alignment.Center,
    ) {
      val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
      val sliceColors = nonZeroSlices.map { colorForAnalyzerCategory(it.category) }
      val sliceSweeps = nonZeroSlices.map { (it.fraction * 360f).coerceAtLeast(3f) }
      val totalSweep = sliceSweeps.sum().coerceAtLeast(1f)
      val normalizedSweeps = sliceSweeps.map { (it / totalSweep) * 360f }

      Box(
        modifier = Modifier.size(210.dp),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(
          modifier = Modifier
            .size(210.dp)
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
                  // Angle starting from -90 deg (12 o'clock), going clockwise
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
          val strokeWidth = 30.dp.toPx()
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
            val activeStroke = if (isSelected) strokeWidth + 6.dp.toPx() else strokeWidth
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
              text = selectedBreakdown.category.label,
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = colorForAnalyzerCategory(selectedBreakdown.category),
              textAlign = TextAlign.Center,
            )
            Text(
              text = ByteFormatter.format(selectedBreakdown.totalBytes),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "${selectedBreakdown.fileCount} file(s) • ${selectedBreakdown.percentage}%",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Text(
              text = "Analyzed",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = ByteFormatter.format(analyzedTotalBytes),
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "$analyzedFileCount file(s)",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      breakdowns.forEach { item ->
        val accent = colorForAnalyzerCategory(item.category)
        val isHighlighted = selectedCategory == item.category
        val highlightFill = solidBadgeTint(accent, MaterialTheme.colorScheme.surface)
        Card(
          onClick = { onOpenCategory(item.category) },
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize(),
          shape = MaterialTheme.shapes.small,
          colors = CardDefaults.cardColors(
            containerColor = if (isHighlighted) highlightFill else MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
          ),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          border = BorderStroke(
            width = if (isHighlighted) 1.5.dp else 1.dp,
            color = if (isHighlighted) accent else MaterialTheme.colorScheme.outlineVariant,
          ),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accent),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = item.category.label,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "(${item.fileCount})",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = "${ByteFormatter.format(item.totalBytes)} • ${item.percentage}%",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                  contentDescription = "Open ${item.category.label}",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
            LinearProgressIndicator(
              progress = { item.fraction.coerceIn(0f, 1f) },
              modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape),
              color = accent,
              trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              strokeCap = StrokeCap.Round,
            )
          }
        }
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
