package com.example.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import com.example.ui.theme.NovaTheme

/**
 * Restrained oceanic atmospheric canvas behind Liquid Glass surfaces.
 * Uses subtle radial ambient blooms rather than heavy gradients or costly per-frame blur.
 */
@Composable
fun NovaAtmosphereBackground(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val backgroundColor = MaterialTheme.colorScheme.background
  val primaryAccent = MaterialTheme.colorScheme.primary
  val secondaryAccent = MaterialTheme.colorScheme.secondary
  val glass = NovaTheme.glass

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(backgroundColor),
  ) {
    if (!glass.reducedTransparency) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val topBloomRadius = size.maxDimension * 0.65f
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(
              primaryAccent.copy(alpha = if (glass.isDark) 0.16f else 0.11f),
              primaryAccent.copy(alpha = 0f),
            ),
            center = Offset(size.width * 0.15f, size.height * 0.08f),
            radius = topBloomRadius,
          ),
          radius = topBloomRadius,
          center = Offset(size.width * 0.15f, size.height * 0.08f),
        )

        val sideBloomRadius = size.maxDimension * 0.55f
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(
              secondaryAccent.copy(alpha = if (glass.isDark) 0.14f else 0.09f),
              secondaryAccent.copy(alpha = 0f),
            ),
            center = Offset(size.width * 0.92f, size.height * 0.34f),
            radius = sideBloomRadius,
          ),
          radius = sideBloomRadius,
          center = Offset(size.width * 0.92f, size.height * 0.34f),
        )
      }
    }
    content()
  }
}
