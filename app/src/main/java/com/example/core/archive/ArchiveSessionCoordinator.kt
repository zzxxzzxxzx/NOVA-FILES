package com.example.core.archive

import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class ArchiveSessionCoordinator {
  private val _activeArchive = MutableStateFlow<BrowseEntry?>(null)
  val activeArchive: StateFlow<BrowseEntry?> = _activeArchive.asStateFlow()

  private val _archiveCreatedEvents = MutableSharedFlow<BrowseLocation>(extraBufferCapacity = 8)
  val archiveCreatedEvents: SharedFlow<BrowseLocation> = _archiveCreatedEvents.asSharedFlow()

  fun openArchive(entry: BrowseEntry) {
    _activeArchive.value = entry
  }

  fun notifyArchiveUpdated(location: BrowseLocation) {
    _archiveCreatedEvents.tryEmit(location)
  }
}
