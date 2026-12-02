package com.example.feature.viewer

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.storage.BrowseEntry
import com.example.core.viewer.AudioTrackMetadata
import com.example.core.viewer.NovaAudioPlaybackService
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AudioPlayerUiState(
  val isConnecting: Boolean = true,
  val isPlaying: Boolean = false,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val playbackSpeed: Float = 1f,
  val currentIndex: Int = 0,
  val totalTracks: Int = 1,
  val hasPrevious: Boolean = false,
  val hasNext: Boolean = false,
  val trackMetadata: AudioTrackMetadata? = null,
  val albumArt: Bitmap? = null,
  val errorMessage: String? = null,
)

class AudioPlayerViewModel(
  context: Context,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val appContext = context.applicationContext
  private var controllerFuture: ListenableFuture<MediaController>? = null
  private var mediaController: MediaController? = null
  private var pollingJob: Job? = null
  private var metadataJob: Job? = null
  private var playlist: List<BrowseEntry> = emptyList()
  private var onActiveTrackChangedCallback: ((BrowseEntry) -> Unit)? = null
  private var initializedPlaylistIds: List<String>? = null

  private val _uiState = MutableStateFlow(AudioPlayerUiState())
  val uiState: StateFlow<AudioPlayerUiState> = _uiState.asStateFlow()

  private val controllerListener = object : Player.Listener {
    override fun onIsPlayingChanged(isPlaying: Boolean) {
      _uiState.update { it.copy(isPlaying = isPlaying) }
      if (isPlaying) startPolling() else stopPolling()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
      syncControllerState()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
      syncControllerState()
      val controller = mediaController ?: return
      val idx = controller.currentMediaItemIndex
      playlist.getOrNull(idx)?.let { track ->
        loadMetadata(track)
        onActiveTrackChangedCallback?.invoke(track)
      }
    }

    override fun onPlayerError(error: PlaybackException) {
      _uiState.update {
        it.copy(
          isPlaying = false,
          errorMessage = error.localizedMessage ?: "Unable to play this audio file.",
        )
      }
    }
  }

  fun attachAndLoad(
    initialEntry: BrowseEntry,
    tracks: List<BrowseEntry>,
    onActiveTrackChanged: (BrowseEntry) -> Unit,
  ) {
    onActiveTrackChangedCallback = onActiveTrackChanged
    val effectivePlaylist = if (tracks.isEmpty()) listOf(initialEntry) else tracks
    val effectiveIds = effectivePlaylist.map { it.uri.toString() }
    if (
      initializedPlaylistIds == effectiveIds &&
      mediaController != null &&
      effectivePlaylist.any { it.uri == initialEntry.uri }
    ) {
      syncControllerState()
      return
    }
    initializedPlaylistIds = effectiveIds
    playlist = effectivePlaylist
    val startIndex = playlist.indexOfFirst { it.uri == initialEntry.uri }.coerceAtLeast(0)
    loadMetadata(playlist[startIndex])

    val existing = mediaController
    if (existing != null) {
      bindPlaylistToController(existing, startIndex, initialEntry, effectiveIds)
      return
    }

    val token = SessionToken(appContext, ComponentName(appContext, NovaAudioPlaybackService::class.java))
    val future = MediaController.Builder(appContext, token).buildAsync()
    controllerFuture = future
    future.addListener(
      {
        runCatching {
          val controller = future.get()
          mediaController = controller
          controller.addListener(controllerListener)
          bindPlaylistToController(controller, startIndex, initialEntry, effectiveIds)
        }.onFailure { throwable ->
          initializedPlaylistIds = null
          _uiState.update {
            it.copy(
              isConnecting = false,
              errorMessage = throwable.localizedMessage ?: "Audio playback service unavailable.",
            )
          }
        }
      },
      ContextCompat.getMainExecutor(appContext),
    )
  }

  private fun bindPlaylistToController(
    controller: MediaController,
    startIndex: Int,
    initialEntry: BrowseEntry,
    playlistIds: List<String>,
  ) {
    val controllerIds = (0 until controller.mediaItemCount).map { controller.getMediaItemAt(it).mediaId }
    val alreadyPlayingThis = controller.currentMediaItem?.mediaId == initialEntry.uri.toString() &&
      controllerIds == playlistIds
    if (!alreadyPlayingThis) {
      val mediaItems = playlist.map { track ->
        MediaItem.Builder()
          .setMediaId(track.uri.toString())
          .setUri(track.uri)
          .setMediaMetadata(
            MediaMetadata.Builder()
              .setTitle(track.name.substringBeforeLast('.').ifBlank { track.name })
              .build(),
          )
          .build()
      }
      controller.setMediaItems(mediaItems, startIndex, 0L)
      controller.prepare()
      controller.play()
    }
    _uiState.update { it.copy(isConnecting = false, errorMessage = null) }
    syncControllerState()
    if (controller.isPlaying) startPolling()
  }

  fun togglePlayPause() {
    val controller = mediaController ?: return
    if (controller.playbackState == Player.STATE_ENDED) {
      controller.seekTo(0L)
      controller.play()
    } else if (controller.isPlaying) {
      controller.pause()
    } else {
      controller.play()
    }
  }

  fun seekTo(positionMs: Long) {
    val controller = mediaController ?: return
    val maxDuration = controller.duration.coerceAtLeast(_uiState.value.trackMetadata?.durationMs ?: 0L).coerceAtLeast(0L)
    val clamped = positionMs.coerceIn(0L, maxDuration)
    controller.seekTo(clamped)
    _uiState.update { it.copy(positionMs = clamped) }
  }

  fun skipPrevious() {
    val controller = mediaController ?: return
    if (controller.hasPreviousMediaItem()) {
      controller.seekToPreviousMediaItem()
    } else {
      controller.seekTo(0L)
    }
  }

  fun skipNext() {
    val controller = mediaController ?: return
    if (controller.hasNextMediaItem()) {
      controller.seekToNextMediaItem()
    }
  }

  fun setPlaybackSpeed(speed: Float) {
    mediaController?.setPlaybackSpeed(speed)
    _uiState.update { it.copy(playbackSpeed = speed) }
  }

  private fun syncControllerState() {
    val controller = mediaController ?: return
    _uiState.update {
      it.copy(
        isConnecting = false,
        isPlaying = controller.isPlaying,
        positionMs = controller.currentPosition.coerceAtLeast(0L),
        durationMs = controller.duration.coerceAtLeast(0L),
        currentIndex = controller.currentMediaItemIndex.coerceAtLeast(0),
        totalTracks = controller.mediaItemCount.coerceAtLeast(1),
        hasPrevious = controller.hasPreviousMediaItem(),
        hasNext = controller.hasNextMediaItem(),
        playbackSpeed = controller.playbackParameters.speed,
      )
    }
  }

  private fun loadMetadata(entry: BrowseEntry) {
    metadataJob?.cancel()
    metadataJob = viewModelScope.launch {
      val (meta, art) = withContext(dispatchers.io) {
        val retriever = MediaMetadataRetriever()
        try {
          retriever.setDataSource(appContext, entry.uri)
          val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: entry.name.substringBeforeLast('.').ifBlank { entry.name }
          val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() }
          val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            ?.takeIf { it.isNotBlank() }
          val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L
          val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
            ?.toLongOrNull()

          val pictureBytes = retriever.embeddedPicture
          val bitmap = pictureBytes?.let { bytes -> decodeDownsampledBitmap(bytes, 512) }

          AudioTrackMetadata(
            title = title,
            artist = artist,
            album = album,
            durationMs = duration,
            bitrateBps = bitrate,
          ) to bitmap
        } catch (_: Throwable) {
          AudioTrackMetadata(title = entry.name) to null
        } finally {
          runCatching { retriever.release() }
        }
      }
      _uiState.update { it.copy(trackMetadata = meta, albumArt = art) }
    }
  }

  private fun decodeDownsampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
      sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
  }

  private fun startPolling() {
    pollingJob?.cancel()
    pollingJob = viewModelScope.launch {
      while (isActive) {
        val c = mediaController
        if (c != null) {
          _uiState.update {
            it.copy(
              positionMs = c.currentPosition.coerceAtLeast(0L),
              durationMs = c.duration.coerceAtLeast(it.trackMetadata?.durationMs ?: 0L),
            )
          }
        }
        delay(250L)
      }
    }
  }

  private fun stopPolling() {
    pollingJob?.cancel()
    pollingJob = null
  }

  override fun onCleared() {
    stopPolling()
    metadataJob?.cancel()
    mediaController?.removeListener(controllerListener)
    controllerFuture?.let { MediaController.releaseFuture(it) }
    controllerFuture = null
    mediaController = null
    super.onCleared()
  }
}
