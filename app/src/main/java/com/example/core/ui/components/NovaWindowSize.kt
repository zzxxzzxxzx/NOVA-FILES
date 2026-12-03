package com.example.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NovaTheme

enum class NovaWindowWidthClass {
  COMPACT,
  MEDIUM,
  EXPANDED,
}

@Immutable
data class NovaWindowMetrics(
  val widthClass: NovaWindowWidthClass,
  val isCompactHeight: Boolean,
  val recommendedGridColumns: Int,
  val recommendedCategoryColumns: Int,
  val recommendedContentMaxWidth: Dp,
)

@Composable
fun NovaAdaptiveLayoutBox(
  content: @Composable (NovaWindowWidthClass) -> Unit,
) {
  BoxWithConstraints {
    val widthClass =
      when {
        maxWidth < 600.dp -> NovaWindowWidthClass.COMPACT
        maxWidth < 840.dp -> NovaWindowWidthClass.MEDIUM
        else -> NovaWindowWidthClass.EXPANDED
      }
    content(widthClass)
  }
}

@Composable
fun NovaResponsiveLayoutBox(
  content: @Composable (NovaWindowMetrics) -> Unit,
) {
  BoxWithConstraints {
    val widthClass =
      when {
        maxWidth < 600.dp -> NovaWindowWidthClass.COMPACT
        maxWidth < 840.dp -> NovaWindowWidthClass.MEDIUM
        else -> NovaWindowWidthClass.EXPANDED
      }
    val isCompactHeight = maxHeight < 500.dp
    val metrics = NovaWindowMetrics(
      widthClass = widthClass,
      isCompactHeight = isCompactHeight,
      recommendedGridColumns = when (widthClass) {
        NovaWindowWidthClass.COMPACT -> 2
        NovaWindowWidthClass.MEDIUM -> 3
        NovaWindowWidthClass.EXPANDED -> 4
      },
      recommendedCategoryColumns = when (widthClass) {
        NovaWindowWidthClass.COMPACT -> 2
        NovaWindowWidthClass.MEDIUM -> 3
        NovaWindowWidthClass.EXPANDED -> 4
      },
      recommendedContentMaxWidth = when (widthClass) {
        NovaWindowWidthClass.COMPACT -> Dp.Unspecified
        NovaWindowWidthClass.MEDIUM -> 760.dp
        NovaWindowWidthClass.EXPANDED -> 960.dp
      },
    )
    content(metrics)
  }
}

@Composable
fun NovaResponsiveContainer(
  maxWidth: Dp = 840.dp,
  horizontalPadding: Dp = NovaTheme.spacing.screenHorizontal,
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = horizontalPadding),
    contentAlignment = Alignment.TopCenter,
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = maxWidth),
      content = content,
    )
  }
}
