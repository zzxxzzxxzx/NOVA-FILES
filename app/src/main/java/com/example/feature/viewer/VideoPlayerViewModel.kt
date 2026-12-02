package com.example.feature.viewer

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.viewer.PlaybackPositionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class VideoPlayerUiState(
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = true,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val playbackSpeed: Float = 1f,
  val errorMessage: String? = null,
)

class VideoPlayerViewModel(
  context: Context,
  private val playbackPositionRepository: PlaybackPositionRepository,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val appContext = context.applicationContext
  private var activeUri: Uri? = null
  private var positionPollingJob: Job? = null
  private var loadJob: Job? = null

  private val _uiState = MutableStateFlow(VideoPlayerUiState())
  val uiState: StateFlow<VideoPlayerUiState> = _uiState.asStateFlow()

  val player: ExoPlayer = ExoPlayer.Builder(appContext)
    .setAudioAttributes(
      AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .setUsage(C.USAGE_MEDIA)
        .build(),
      true,
    )
    .setHandleAudioBecomingNoisy(true)
    .build()

  private val playerListener = object : Player.Listener {
    override fun onIsPlayingChanged(isPlaying: Boolean) {
      _uiState.update { it.copy(isPlaying = isPlaying) }
      if (isPlaying) startPollingPosition() else stopPollingPosition()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
      val duration = player.duration.coerceAtLeast(0L)
      _uiState.update {
        it.copy(
          isBuffering = playbackState == Player.STATE_BUFFERING,
          durationMs = duration,
          positionMs = player.currentPosition.coerceAtLeast(0L),
        )
      }
    }

    override fun onPlayerError(error: PlaybackException) {
      _uiState.update {
        it.copy(
          isPlaying = false,
          isBuffering = false,
          errorMessage = error.localizedMessage ?: "Unable to play this video format.",
        )
      }
    }
  }

  init {
    player.addListener(playerListener)
  }

  fun loadVideo(uri: Uri) {
    if (activeUri == uri) return
    if (activeUri != null) {
      saveProgress()
    }
    activeUri = uri
    loadJob?.cancel()
    _uiState.value = VideoPlayerUiState(isBuffering = true)
    loadJob = viewModelScope.launch {
      val savedPos = playbackPositionRepository.getPosition(uri.toString())
      if (activeUri != uri) return@launch
      player.setMediaItem(MediaItem.fromUri(uri))
      if (savedPos > 0L) {
        player.seekTo(savedPos)
      }
      player.prepare()
      player.playWhenReady = true
    }
  }

  fun togglePlayPause() {
    if (player.playbackState == Player.STATE_ENDED) {
      player.seekTo(0L)
      player.play()
    } else if (player.isPlaying) {
      player.pause()
    } else {
      player.play()
    }
  }

  fun seekTo(positionMs: Long) {
    val clamped = positionMs.coerceIn(0L, player.duration.coerceAtLeast(0L))
    player.seekTo(clamped)
    _uiState.update { it.copy(positionMs = clamped) }
  }

  fun seekRelative(deltaMs: Long) {
    seekTo(player.currentPosition + deltaMs)
  }

  fun setPlaybackSpeed(speed: Float) {
    player.setPlaybackSpeed(speed)
    _uiState.update { it.copy(playbackSpeed = speed) }
  }

  fun pausePlayback() {
    if (player.isPlaying) {
      player.pause()
    }
  }

  fun saveProgress() {
    val uriStr = activeUri?.toString() ?: return
    val pos = player.currentPosition.coerceAtLeast(0L)
    val dur = player.duration.coerceAtLeast(0L)
    CoroutineScope(NonCancellable + dispatchers.io).launch {
      playbackPositionRepository.savePosition(uriStr, pos, dur)
    }
  }

  private fun startPollingPosition() {
    positionPollingJob?.cancel()
    positionPollingJob = viewModelScope.launch {
      while (isActive) {
        _uiState.update {
          it.copy(
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = player.duration.coerceAtLeast(0L),
          )
        }
        delay(250L)
      }
    }
  }

  private fun stopPollingPosition() {
    positionPollingJob?.cancel()
    positionPollingJob = null
  }

  override fun onCleared() {
    loadJob?.cancel()
    stopPollingPosition()
    saveProgress()
    player.removeListener(playerListener)
    player.release()
    super.onCleared()
  }
}
