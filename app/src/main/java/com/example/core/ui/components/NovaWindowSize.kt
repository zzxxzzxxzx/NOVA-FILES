package com.example.core.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

enum class NovaWindowWidthClass {
  COMPACT,
  MEDIUM,
  EXPANDED,
}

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
