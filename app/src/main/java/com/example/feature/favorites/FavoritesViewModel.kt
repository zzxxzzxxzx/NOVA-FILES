package com.example.feature.favorites

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class FavoritesUiState(
  val pinnedCount: Int = 0,
)

class FavoritesViewModel : ViewModel() {
  private val _uiState = MutableStateFlow(FavoritesUiState())
  val uiState: StateFlow<FavoritesUiState> = _uiState.asStateFlow()
}
