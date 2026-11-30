package com.example.feature.favorites

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ui.components.NovaEmptyState
import com.example.core.ui.components.NovaTopBar
import com.example.ui.theme.NovaTheme

@Composable
fun FavoritesScreen(
  @Suppress("UNUSED_PARAMETER") uiState: FavoritesUiState,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    NovaTopBar(
      title = stringResource(R.string.favorites_title),
      subtitle = stringResource(R.string.favorites_subtitle),
      onNavigateBack = onNavigateBack,
    )

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = NovaTheme.spacing.screenHorizontal),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      NovaEmptyState(
        icon = Icons.Filled.Star,
        title = stringResource(R.string.home_favorites_empty_title),
        description = stringResource(R.string.favorites_empty),
        modifier = Modifier.widthIn(max = 680.dp),
      )
    }
  }
}
