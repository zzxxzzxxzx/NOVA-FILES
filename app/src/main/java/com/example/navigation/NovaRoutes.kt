package com.example.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface NovaRoute {
  @Serializable data object Home : NovaRoute
  @Serializable data object Explorer : NovaRoute
  @Serializable data object Categories : NovaRoute
  @Serializable data object Search : NovaRoute
  @Serializable data object Storage : NovaRoute
  @Serializable data object Favorites : NovaRoute
  @Serializable data object RecentFiles : NovaRoute
  @Serializable data object Trash : NovaRoute
  @Serializable data object Settings : NovaRoute
  @Serializable data object PermissionOnboarding : NovaRoute
  @Serializable data class Viewer(val uriString: String) : NovaRoute
  @Serializable data class CategoryDetail(val categoryKey: String) : NovaRoute
  @Serializable data class ArchiveBrowser(val uriString: String) : NovaRoute
}
