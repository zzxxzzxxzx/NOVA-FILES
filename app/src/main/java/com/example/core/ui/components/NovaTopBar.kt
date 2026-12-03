package com.example.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R

data class NovaOverflowAction(
  val label: String,
  val icon: ImageVector? = null,
  val isDestructive: Boolean = false,
  val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaTopBar(
  title: String,
  subtitle: String? = null,
  onNavigateBack: (() -> Unit)? = null,
  leadingBadge: (@Composable () -> Unit)? = null,
  isSelectionMode: Boolean = false,
  showBottomDivider: Boolean = false,
  onGlobalSearch: (() -> Unit)? = null,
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
          MaterialTheme.colorScheme.surfaceContainerLow
        },
        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
        titleContentColor = MaterialTheme.colorScheme.onBackground,
        actionIconContentColor = MaterialTheme.colorScheme.onSurface,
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
            Spacer(modifier = Modifier.width(12.dp))
          }
          Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
              text = title,
              style = if (isSelectionMode || onNavigateBack != null) {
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
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          if (onGlobalSearch != null && !isSelectionMode) {
            IconButton(
              onClick = onGlobalSearch,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("top_bar_global_search_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = stringResource(R.string.cd_open_search),
                tint = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
          actions()
        }
      },
    )
    if (showBottomDivider || isSelectionMode) {
      HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaSelectionTopBar(
  selectedCount: Int,
  onClearSelection: () -> Unit,
  primaryActions: @Composable RowScope.() -> Unit = {},
  overflowActions: List<NovaOverflowAction> = emptyList(),
  modifier: Modifier = Modifier,
) {
  var overflowExpanded by remember { mutableStateOf(false) }

  NovaTopBar(
    title = stringResource(R.string.browse_selected_count, selectedCount),
    onNavigateBack = onClearSelection,
    isSelectionMode = true,
    showBottomDivider = true,
    modifier = modifier.testTag("selection_top_bar"),
    actions = {
      primaryActions()
      if (overflowActions.isNotEmpty()) {
        Box {
          IconButton(
            onClick = { overflowExpanded = true },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("selection_overflow_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.MoreVert,
              contentDescription = stringResource(R.string.cd_more_options),
            )
          }
          DropdownMenu(
            expanded = overflowExpanded,
            onDismissRequest = { overflowExpanded = false },
          ) {
            overflowActions.forEach { action ->
              DropdownMenuItem(
                text = {
                  Text(
                    text = action.label,
                    color = if (action.isDestructive) {
                      MaterialTheme.colorScheme.error
                    } else {
                      MaterialTheme.colorScheme.onSurface
                    },
                  )
                },
                leadingIcon = action.icon?.let { iconVector ->
                  {
                    Icon(
                      imageVector = iconVector,
                      contentDescription = null,
                      tint = if (action.isDestructive) {
                        MaterialTheme.colorScheme.error
                      } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      },
                    )
                  }
                },
                onClick = {
                  overflowExpanded = false
                  action.onClick()
                },
              )
            }
          }
        }
      }
    },
  )
}

@Composable
fun NovaTopBarAction(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  active: Boolean = false,
) {
  IconButton(
    onClick = onClick,
    modifier = modifier.minimumInteractiveComponentSize(),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    )
  }
}
