package com.example.core.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.navigation.NovaRoute
import com.example.ui.theme.NovaTheme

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
  val glass = NovaTheme.glass
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    color = glass.surfaceElevatedFill,
    border = BorderStroke(1.dp, glass.borderStroke),
    shadowElevation = glass.panelElevation,
  ) {
    NavigationBar(
      containerColor = Color.Transparent,
      tonalElevation = 0.dp,
      windowInsets = WindowInsets.navigationBars,
    ) {
      TopLevelDestination.entries.forEach { destination ->
        val selected = destination == currentDestination
        val label = stringResource(destination.labelRes)
        val iconScale by animateFloatAsState(
          targetValue = if (selected) 1.08f else 1f,
          animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
          label = "nav_icon_scale",
        )
        val activeColor by animateColorAsState(
          targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          label = "nav_item_color",
        )

        NavigationBarItem(
          selected = selected,
          onClick = { onSelectDestination(destination) },
          modifier = Modifier.testTag(destination.testTag),
          icon = {
            Icon(
              imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
              contentDescription = label,
              modifier = Modifier.scale(iconScale),
            )
          },
          label = {
            Text(
              text = label,
              style = MaterialTheme.typography.labelMedium,
              color = activeColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          colors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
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
  val glass = NovaTheme.glass
  Surface(
    modifier = modifier.fillMaxHeight(),
    color = glass.surfaceElevatedFill,
    border = BorderStroke(1.dp, glass.borderStroke),
    shadowElevation = glass.panelElevation,
  ) {
    NavigationRail(
      containerColor = Color.Transparent,
      modifier = Modifier
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(vertical = 12.dp),
    ) {
      Spacer(modifier = Modifier.height(12.dp))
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
              style = MaterialTheme.typography.labelMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          colors = NavigationRailItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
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
