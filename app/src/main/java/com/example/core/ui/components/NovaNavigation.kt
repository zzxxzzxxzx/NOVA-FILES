package com.example.core.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.navigation.NovaRoute

enum class TopLevelDestination(
  val route: NovaRoute,
  @StringRes val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  HOME(
    route = NovaRoute.Home,
    labelRes = R.string.nav_home,
    selectedIcon = Icons.Filled.Home,
    unselectedIcon = Icons.Outlined.Home,
    testTag = "nav_item_home",
  ),
  BROWSE(
    route = NovaRoute.Explorer,
    labelRes = R.string.nav_browse,
    selectedIcon = Icons.Filled.Folder,
    unselectedIcon = Icons.Outlined.Folder,
    testTag = "nav_item_browse",
  ),
  CATEGORIES(
    route = NovaRoute.Categories,
    labelRes = R.string.nav_categories,
    selectedIcon = Icons.Filled.Category,
    unselectedIcon = Icons.Outlined.Category,
    testTag = "nav_item_categories",
  ),
  SETTINGS(
    route = NovaRoute.Settings,
    labelRes = R.string.nav_settings,
    selectedIcon = Icons.Filled.Settings,
    unselectedIcon = Icons.Outlined.Settings,
    testTag = "nav_item_settings",
  ),
}

@Composable
fun NovaBottomNavigationBar(
  currentDestination: TopLevelDestination?,
  onSelectDestination: (TopLevelDestination) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    NavigationBar(
      containerColor = MaterialTheme.colorScheme.surfaceContainer,
      contentColor = MaterialTheme.colorScheme.onSurface,
      tonalElevation = 0.dp,
      windowInsets = WindowInsets.navigationBars,
    ) {
      TopLevelDestination.entries.forEach { destination ->
        val selected = destination == currentDestination
        val label = stringResource(destination.labelRes)

        NavigationBarItem(
          selected = selected,
          onClick = { onSelectDestination(destination) },
          modifier = Modifier.testTag(destination.testTag),
          icon = {
            Icon(
              imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
              contentDescription = label,
            )
          },
          label = {
            Text(
              text = label,
              style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              ),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          colors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
        )
      }
    }
  }
}

@Composable
fun NovaNavigationRail(
  currentDestination: TopLevelDestination?,
  onSelectDestination: (TopLevelDestination) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(modifier = modifier.fillMaxHeight()) {
    NavigationRail(
      containerColor = MaterialTheme.colorScheme.surfaceContainer,
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(vertical = 8.dp),
    ) {
      Spacer(modifier = Modifier.height(8.dp))
      TopLevelDestination.entries.forEach { destination ->
        val selected = destination == currentDestination
        val label = stringResource(destination.labelRes)

        NavigationRailItem(
          selected = selected,
          onClick = { onSelectDestination(destination) },
          modifier = Modifier.testTag(destination.testTag),
          icon = {
            Icon(
              imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
              contentDescription = label,
            )
          },
          label = {
            Text(
              text = label,
              style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              ),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          colors = NavigationRailItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
        )
      }
    }
    VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
  }
}
