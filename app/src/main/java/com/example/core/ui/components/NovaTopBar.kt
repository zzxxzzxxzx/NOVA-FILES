package com.example.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaTopBar(
  title: String,
  subtitle: String? = null,
  onNavigateBack: (() -> Unit)? = null,
  leadingBadge: (@Composable () -> Unit)? = null,
  isSelectionMode: Boolean = false,
  showBottomDivider: Boolean = false,
  actions: @Composable RowScope.() -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val containerColor = if (isSelectionMode) {
    MaterialTheme.colorScheme.surfaceContainerHigh
  } else {
    MaterialTheme.colorScheme.background
  }

  Column(modifier = modifier.fillMaxWidth()) {
    TopAppBar(
      windowInsets = WindowInsets.statusBars,
      colors = TopAppBarDefaults.topAppBarColors(
        containerColor = containerColor,
        scrolledContainerColor = if (isSelectionMode) {
          MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
          MaterialTheme.colorScheme.surfaceContainer
        },
        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
        titleContentColor = MaterialTheme.colorScheme.onBackground,
        actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
      ),
      navigationIcon = {
        if (onNavigateBack != null) {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("top_bar_back_button"),
          ) {
            Icon(
              imageVector = if (isSelectionMode) Icons.Filled.Close else Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(
                if (isSelectionMode) R.string.browse_deselect_all else R.string.cd_navigate_back,
              ),
            )
          }
        }
      },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (leadingBadge != null && !isSelectionMode && onNavigateBack == null) {
            leadingBadge()
            Spacer(modifier = Modifier.width(10.dp))
          }
          Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
              text = title,
              style = if (isSelectionMode) {
                MaterialTheme.typography.titleLarge
              } else {
                MaterialTheme.typography.headlineSmall
              },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
              Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      },
      actions = {
        Row(
          modifier = Modifier.padding(end = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          content = actions,
        )
      },
    )
    if (showBottomDivider || isSelectionMode) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
  }
}
