package com.example.feature.categories

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.storage.ByteFormatter
import com.example.core.storage.MediaCategory
import com.example.core.ui.components.NovaAdaptiveLayoutBox
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaCategoryCard
import com.example.core.ui.components.NovaSectionHeader
import com.example.core.ui.components.NovaTopBar
import com.example.core.ui.components.NovaTopBarAction
import com.example.core.ui.components.NovaWindowWidthClass
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
  uiState: CategoriesUiState,
  onOpenCategory: (MediaCategory) -> Unit,
  onOpenStorageAnalysis: () -> Unit,
  onOpenSearch: () -> Unit,
  onRefresh: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize()) {
    NovaTopBar(
      title = stringResource(R.string.categories_title),
      actions = {
        NovaTopBarAction(
          icon = Icons.Filled.Search,
          contentDescription = stringResource(R.string.cd_open_search),
          onClick = onOpenSearch,
          modifier = Modifier.testTag("categories_search_button"),
        )
      },
    )

    if (uiState.isScanning) {
      LinearProgressIndicator(
        modifier = Modifier
          .fillMaxWidth()
          .height(2.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      )
    }

    PullToRefreshBox(
      isRefreshing = uiState.isScanning,
      onRefresh = onRefresh,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      NovaAdaptiveLayoutBox { widthClass ->
        val columns =
          when (widthClass) {
            NovaWindowWidthClass.COMPACT -> 2
            NovaWindowWidthClass.MEDIUM -> 3
            NovaWindowWidthClass.EXPANDED -> 4
          }

        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = NovaTheme.spacing.screenHorizontal)
            .padding(top = NovaTheme.spacing.xs, bottom = NovaTheme.spacing.xxl),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .widthIn(max = 880.dp),
            verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sectionGap),
          ) {
            // 2-Column Tinted Category Grid matching Panel 3
            Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sm)) {
              uiState.descriptors.chunked(columns).forEach { rowItems ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(NovaTheme.spacing.sm),
                ) {
                  rowItems.forEach { item ->
                    val (icon, tint) = categoryVisuals(item.category)
                    val sizeLabel = when {
                      item.itemCount != null -> ByteFormatter.format(item.totalBytes)
                      uiState.isScanning -> "Scanning…"
                      else -> stringResource(R.string.categories_scoped_hint)
                    }
                    val countLabel = item.itemCount?.let { count ->
                      val formattedCount = NumberFormat.getIntegerInstance(Locale.getDefault()).format(count)
                      val unit = if (count == 1) "file" else "files"
                      "($formattedCount $unit)"
                    }
                    NovaCategoryCard(
                      title = item.category.label,
                      subtitle = sizeLabel,
                      secondarySubtitle = countLabel,
                      icon = icon,
                      accentColor = tint,
                      onClick = { onOpenCategory(item.category) },
                      modifier = Modifier
                        .weight(1f)
                        .testTag("category_card_${item.category.name.lowercase()}"),
                    )
                  }
                  repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                  }
                }
              }
            }

            // Usage Summary Section matching Panel 3
            Column(verticalArrangement = Arrangement.spacedBy(NovaTheme.spacing.xs)) {
              NovaSectionHeader(title = stringResource(R.string.categories_usage_summary))

              val vol = uiState.primaryVolume
              val usedPct = vol?.usedPercentage ?: 0
              val segmentColors = listOf(
                NovaColors.RecentAccent,
                NovaColors.VideoAccent,
                NovaColors.ApkAccentLight,
                NovaColors.AudioAccent,
                NovaColors.ArchiveAccent,
                NovaColors.LargeAccent,
              )
              val categorySlices = uiState.descriptors
                .filter { it.totalBytes > 0L }
                .take(6)

              NovaCard(
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("categories_storage_analysis_card"),
                shape = NovaTheme.shapes.heroCard,
                elevated = true,
                contentPadding = PaddingValues(16.dp),
                onClick = onOpenStorageAnalysis,
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                  ) {
                    // Mini multi-segment ring
                    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    Box(
                      modifier = Modifier.size(56.dp),
                      contentAlignment = Alignment.Center,
                    ) {
                      Canvas(modifier = Modifier.size(56.dp)) {
                        val strokePx = 7.dp.toPx()
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        val topLeft = Offset(strokePx / 2f, strokePx / 2f)
                        drawArc(
                          color = trackColor,
                          startAngle = 0f,
                          sweepAngle = 360f,
                          useCenter = false,
                          topLeft = topLeft,
                          size = arcSize,
                          style = Stroke(width = strokePx),
                        )
                        val sliceTotal = categorySlices.sumOf { it.totalBytes }.coerceAtLeast(1L)
                        if (categorySlices.isNotEmpty()) {
                          var startAngle = -90f
                          categorySlices.forEachIndexed { idx, slice ->
                            val sweep = ((slice.totalBytes.toDouble() / sliceTotal.toDouble()) * 360f)
                              .toFloat()
                              .coerceAtLeast(8f)
                            drawArc(
                              color = segmentColors[idx % segmentColors.size],
                              startAngle = startAngle,
                              sweepAngle = (sweep - 3f).coerceAtLeast(2f),
                              useCenter = false,
                              topLeft = topLeft,
                              size = arcSize,
                              style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                            )
                            startAngle += sweep
                          }
                        } else if (usedPct > 0) {
                          drawArc(
                            color = segmentColors.first(),
                            startAngle = -90f,
                            sweepAngle = (usedPct / 100f) * 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                          )
                        }
                      }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(
                        text = "$usedPct%",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                      Text(
                        text = stringResource(R.string.categories_used_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }

                  Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    if (vol != null && vol.totalBytes > 0L) {
                      Text(
                        text = ByteFormatter.format(vol.usedBytes),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                      Text(
                        text = "of ${ByteFormatter.format(vol.totalBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    } else {
                      Text(
                        text = buildAnnotatedString {
                          withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                            append("${uiState.mediaStoreCount + uiState.safAndWorkspaceCount}")
                          }
                          append(" indexed")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                  modifier = Modifier.fillMaxWidth(),
                  contentAlignment = Alignment.Center,
                ) {
                  FilledTonalButton(
                    onClick = onOpenStorageAnalysis,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                      containerColor = MaterialTheme.colorScheme.primaryContainer,
                      contentColor = MaterialTheme.colorScheme.primary,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                  ) {
                    Text(
                      text = stringResource(R.string.categories_view_details),
                      style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun categoryVisuals(category: MediaCategory) =
  when (category) {
    MediaCategory.IMAGES -> Icons.Filled.Image to NovaColors.RecentAccent
    MediaCategory.VIDEO -> Icons.Filled.VideoFile to NovaColors.VideoAccent
    MediaCategory.AUDIO -> Icons.Filled.AudioFile to NovaColors.AudioAccent
    MediaCategory.DOCUMENTS -> Icons.Filled.Description to MaterialTheme.colorScheme.primary
    MediaCategory.APK_FILES -> Icons.Filled.Android to NovaTheme.surface.apkTint
    MediaCategory.ARCHIVES -> Icons.Filled.Archive to NovaColors.ArchiveAccent
    MediaCategory.LARGE_FILES -> Icons.Filled.Storage to NovaColors.LargeAccent
    MediaCategory.RECENTLY_ADDED -> Icons.Filled.History to NovaColors.RecentAccent
  }
