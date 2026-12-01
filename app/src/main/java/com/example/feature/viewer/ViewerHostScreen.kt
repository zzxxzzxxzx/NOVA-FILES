package com.example.feature.viewer

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.di.AppContainer
import com.example.core.di.NovaViewModelFactory
import com.example.core.favorites.entryKeySet
import com.example.core.storage.BrowseEntry
import com.example.core.viewer.ViewerKind
import com.example.feature.explorer.ConfirmDeleteDialog
import com.example.feature.explorer.ConfirmUnsupportedPermanentDeleteDialog
import com.example.feature.explorer.FilePropertiesDialog
import com.example.feature.explorer.RenameEntryDialog

@Composable
fun ViewerHostScreen(
  appContainer: AppContainer,
  hostViewModel: ViewerHostViewModel,
  onNavigateBack: () -> Unit,
  onOpenExternal: (BrowseEntry) -> Unit,
  onShare: (BrowseEntry) -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val sessionState by hostViewModel.session.collectAsStateWithLifecycle()
  val activeDialog by hostViewModel.activeDialog.collectAsStateWithLifecycle()
  val isReadable by hostViewModel.isEntryReadable.collectAsStateWithLifecycle()
  val favoriteKeys by hostViewModel.favoriteKeys.collectAsStateWithLifecycle()

  val mediaTrashLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    hostViewModel.onMediaStoreTrashCompleted(result.resultCode == Activity.RESULT_OK)
  }

  LaunchedEffect(hostViewModel) {
    hostViewModel.events.collect { msg -> onShowMessage(msg) }
  }
  LaunchedEffect(hostViewModel) {
    hostViewModel.navigateBack.collect { onNavigateBack() }
  }
  LaunchedEffect(hostViewModel) {
    hostViewModel.mediaStoreTrashRequests.collect { sender ->
      mediaTrashLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }
  }

  val session = sessionState
  if (session == null) {
    LaunchedEffect(Unit) { onNavigateBack() }
    Box(modifier = modifier.fillMaxSize())
    return
  }

  val entry = session.entry
  LaunchedEffect(entry.uri) {
    hostViewModel.verifyAccess(entry)
  }

  val isEntryFavorite = entryKeySet(entry).any { it in favoriteKeys }

  if (!isReadable) {
    Column(modifier = modifier.fillMaxSize()) {
      ViewerTopBar(
        title = entry.name,
        subtitle = "Access unavailable",
        onBack = onNavigateBack,
        onOpenWith = { onOpenExternal(entry) },
        onShare = { onShare(entry) },
        onProperties = { hostViewModel.showProperties(entry) },
        isFavorite = isEntryFavorite,
        onToggleFavorite = { hostViewModel.toggleFavorite(entry) },
      )
      UnsupportedViewerContent(
        entry = entry,
        title = "File unavailable",
        description = "This file may have been moved, deleted, or its folder permission was revoked.",
        onOpenExternal = { onOpenExternal(entry) },
        onShare = { onShare(entry) },
        onProperties = { hostViewModel.showProperties(entry) },
      )
    }
  } else {
    when (session.viewerKind) {
      ViewerKind.IMAGE -> {
        val imageVm: ImageViewerViewModel = viewModel(
          factory = NovaViewModelFactory {
            ImageViewerViewModel(appContainer.appContext, appContainer.dispatchers)
          },
        )
        val metadataMap by imageVm.metadata.collectAsStateWithLifecycle()
        ImageViewerScreen(
          images = session.adjacentImages,
          initialEntry = entry,
          metadataMap = metadataMap,
          onInspectMetadata = imageVm::inspectDimensions,
          onCurrentImageChanged = hostViewModel::onImagePageChanged,
          onBack = onNavigateBack,
          onOpenWith = onOpenExternal,
          onShare = onShare,
          onRename = hostViewModel::showRenameDialog,
          onProperties = hostViewModel::showProperties,
          onDelete = hostViewModel::showDeleteDialog,
          favoriteKeys = favoriteKeys,
          onToggleFavorite = hostViewModel::toggleFavorite,
          modifier = modifier,
        )
      }

      ViewerKind.VIDEO -> {
        val videoVm: VideoPlayerViewModel = viewModel(
          factory = NovaViewModelFactory {
            VideoPlayerViewModel(
              context = appContainer.appContext,
              playbackPositionRepository = appContainer.playbackPositionRepository,
              dispatchers = appContainer.dispatchers,
            )
          },
        )
        VideoPlayerScreen(
          entry = entry,
          viewModel = videoVm,
          onBack = onNavigateBack,
          onOpenWith = onOpenExternal,
          onShare = onShare,
          onRename = hostViewModel::showRenameDialog,
          onProperties = hostViewModel::showProperties,
          onDelete = hostViewModel::showDeleteDialog,
          isFavorite = isEntryFavorite,
          onToggleFavorite = hostViewModel::toggleFavorite,
          modifier = modifier,
        )
      }

      ViewerKind.PDF -> {
        val pdfVm: PdfViewerViewModel = viewModel(
          factory = NovaViewModelFactory {
            PdfViewerViewModel(appContainer.appContext, appContainer.dispatchers)
          },
        )
        PdfViewerScreen(
          entry = entry,
          viewModel = pdfVm,
          onBack = onNavigateBack,
          onOpenWith = onOpenExternal,
          onShare = onShare,
          onRename = hostViewModel::showRenameDialog,
          onProperties = hostViewModel::showProperties,
          onDelete = hostViewModel::showDeleteDialog,
          isFavorite = isEntryFavorite,
          onToggleFavorite = hostViewModel::toggleFavorite,
          modifier = modifier,
        )
      }

      ViewerKind.AUDIO -> {
        val audioVm: AudioPlayerViewModel = viewModel(
          factory = NovaViewModelFactory {
            AudioPlayerViewModel(appContainer.appContext, appContainer.dispatchers)
          },
        )
        AudioPlayerScreen(
          entry = entry,
          playlist = session.audioPlaylist,
          viewModel = audioVm,
          onActiveTrackChanged = hostViewModel::onAudioTrackChanged,
          onBack = onNavigateBack,
          onOpenWith = onOpenExternal,
          onShare = onShare,
          onRename = hostViewModel::showRenameDialog,
          onProperties = hostViewModel::showProperties,
          onDelete = hostViewModel::showDeleteDialog,
          isFavorite = isEntryFavorite,
          onToggleFavorite = hostViewModel::toggleFavorite,
          modifier = modifier,
        )
      }

      ViewerKind.TEXT -> {
        val textVm: TextViewerViewModel = viewModel(
          factory = NovaViewModelFactory {
            TextViewerViewModel(appContainer.appContext, appContainer.dispatchers)
          },
        )
        TextViewerScreen(
          entry = entry,
          viewModel = textVm,
          onBack = onNavigateBack,
          onOpenWith = onOpenExternal,
          onShare = onShare,
          onRename = hostViewModel::showRenameDialog,
          onProperties = hostViewModel::showProperties,
          onDelete = hostViewModel::showDeleteDialog,
          onShowMessage = onShowMessage,
          isFavorite = isEntryFavorite,
          onToggleFavorite = hostViewModel::toggleFavorite,
          modifier = modifier,
        )
      }

      ViewerKind.UNSUPPORTED -> {
        Column(modifier = modifier.fillMaxSize()) {
          ViewerTopBar(
            title = entry.name,
            subtitle = entry.kind.label,
            onBack = onNavigateBack,
            onOpenWith = { onOpenExternal(entry) },
            onShare = { onShare(entry) },
            onRename = { hostViewModel.showRenameDialog(entry) },
            onProperties = { hostViewModel.showProperties(entry) },
            onDelete = { hostViewModel.showDeleteDialog(entry) },
            isFavorite = isEntryFavorite,
            onToggleFavorite = { hostViewModel.toggleFavorite(entry) },
          )
          UnsupportedViewerContent(
            entry = entry,
            onOpenExternal = { onOpenExternal(entry) },
            onShare = { onShare(entry) },
            onProperties = { hostViewModel.showProperties(entry) },
          )
        }
      }
    }
  }

  when (val dialog = activeDialog) {
    is ViewerDialog.Rename -> {
      RenameEntryDialog(
        entry = dialog.entry,
        errorMessage = dialog.errorMessage,
        onConfirm = { newName -> hostViewModel.confirmRename(dialog.entry, newName) },
        onDismiss = hostViewModel::dismissDialog,
      )
    }
    is ViewerDialog.ConfirmDelete -> {
      ConfirmDeleteDialog(
        entries = listOf(dialog.entry),
        onConfirm = { hostViewModel.confirmDelete(dialog.entry) },
        onDismiss = hostViewModel::dismissDialog,
      )
    }
    is ViewerDialog.ConfirmPermanentDeleteFallback -> {
      ConfirmUnsupportedPermanentDeleteDialog(
        candidates = dialog.candidates,
        onConfirmPermanentDelete = {
          dialog.candidates.firstOrNull()?.let { hostViewModel.confirmPermanentDeleteFallback(it.entry) }
        },
        onDismiss = hostViewModel::dismissDialog,
      )
    }
    is ViewerDialog.Properties -> {
      FilePropertiesDialog(info = dialog.info, onDismiss = hostViewModel::dismissDialog)
    }
    null -> Unit
  }
}
