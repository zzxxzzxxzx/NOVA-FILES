package com.example.feature.viewer

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.PlayerView
import com.example.core.storage.BrowseEntry
import com.example.ui.theme.NovaTheme
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun VideoPlayerScreen(
  entry: BrowseEntry,
  viewModel: VideoPlayerViewModel,
  onBack: () -> Unit,
  onOpenWith: (BrowseEntry) -> Unit,
  onShare: (BrowseEntry) -> Unit,
  onRename: (BrowseEntry) -> Unit,
  onProperties: (BrowseEntry) -> Unit,
  onDelete: (BrowseEntry) -> Unit,
  isFavorite: Boolean = false,
  onToggleFavorite: ((BrowseEntry) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val view = LocalView.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val activity = remember(context) { context.findActivity() }
  val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var controlsVisible by remember { mutableStateOf(true) }
  var isFullscreen by remember { mutableStateOf(false) }
  var isLandscape by remember { mutableStateOf(false) }
  var speedMenuExpanded by remember { mutableStateOf(false) }
  var gestureHudText by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(entry.uri) {
    viewModel.loadVideo(entry.uri)
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_PAUSE -> viewModel.pausePlayback()
        Lifecycle.Event.ON_STOP -> viewModel.saveProgress()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  DisposableEffect(isFullscreen, activity) {
    val window = activity?.window
    if (window != null) {
      val controller = WindowCompat.getInsetsController(window, view)
      controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      if (isFullscreen) {
        controller.hide(WindowInsetsCompat.Type.systemBars())
      } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
    }
    onDispose {
      val win = activity?.window ?: return@onDispose
      WindowCompat.getInsetsController(win, view).show(WindowInsetsCompat.Type.systemBars())
    }
  }

  DisposableEffect(isLandscape, activity) {
    if (activity != null) {
      activity.requestedOrientation = if (isLandscape) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
      } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      }
    }
    onDispose {
      activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black),
  ) {
    if (uiState.errorMessage != null) {
      UnsupportedViewerContent(
        entry = entry,
        title = "Video playback error",
        description = uiState.errorMessage ?: "Unable to play this video.",
        onOpenExternal = { onOpenWith(entry) },
        onShare = { onShare(entry) },
        onProperties = { onProperties(entry) },
      )
    } else {
      AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            useController = false
            keepScreenOn = true
            player = viewModel.player
          }
        },
        update = { playerView ->
          if (playerView.player !== viewModel.player) {
            playerView.player = viewModel.player
          }
        },
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(Unit) {
            detectTapGestures(
              onTap = { controlsVisible = !controlsVisible },
              onDoubleTap = { viewModel.togglePlayPause() },
            )
          }
          .pointerInput(audioManager, activity) {
            var currentBrightness = activity?.window?.attributes?.screenBrightness
              ?.takeIf { it in 0f..1f } ?: 0.5f
            var currentVolFloat = audioManager?.let { am ->
              val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
              am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
            } ?: 0.5f

            detectVerticalDragGestures(
              onDragEnd = { gestureHudText = null },
              onDragCancel = { gestureHudText = null },
              onVerticalDrag = { change, dragAmount ->
                val heightPx = size.height.coerceAtLeast(1)
                val delta = -dragAmount / (heightPx * 0.7f)
                val isLeftSide = change.position.x < size.width / 2f
                if (isLeftSide && activity != null) {
                  currentBrightness = (currentBrightness + delta).coerceIn(0.05f, 1f)
                  val lp = activity.window.attributes
                  lp.screenBrightness = currentBrightness
                  activity.window.attributes = lp
                  gestureHudText = "Brightness ${(currentBrightness * 100).roundToInt()}%"
                } else if (!isLeftSide && audioManager != null) {
                  val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                  currentVolFloat = (currentVolFloat + delta).coerceIn(0f, 1f)
                  val targetVol = (currentVolFloat * maxVol).roundToInt().coerceIn(0, maxVol)
                  audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                  gestureHudText = "Volume ${(currentVolFloat * 100).roundToInt()}%"
                }
              },
            )
          },
      )
    }

    if (uiState.isBuffering && uiState.errorMessage == null) {
      CircularProgressIndicator(
        color = Color.White,
        modifier = Modifier.align(Alignment.Center),
      )
    }

    gestureHudText?.let { hud ->
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
        contentColor = Color.White,
        modifier = Modifier.align(Alignment.Center),
      ) {
        Text(
          text = hud,
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
      }
    }

    AnimatedVisibility(
      visible = controlsVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.TopCenter),
    ) {
      ViewerTopBar(
        title = entry.name,
        subtitle = "Video • ${uiState.playbackSpeed}x",
        onBack = onBack,
        onOpenWith = { onOpenWith(entry) },
        onShare = { onShare(entry) },
        onRename = { onRename(entry) },
        onProperties = { onProperties(entry) },
        onDelete = { onDelete(entry) },
        isFavorite = isFavorite,
        onToggleFavorite = onToggleFavorite?.let { fn -> { fn(entry) } },
        containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.62f),
        contentColor = Color.White,
        extraActions = {
          IconButton(
            onClick = { isLandscape = !isLandscape },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Filled.ScreenRotation,
              contentDescription = "Rotate orientation",
              tint = Color.White,
            )
          }
          IconButton(
            onClick = { isFullscreen = !isFullscreen },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
              contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
              tint = Color.White,
            )
          }
        },
      )
    }

    if (uiState.errorMessage == null) {
      AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter),
      ) {
        VideoBottomControls(
          uiState = uiState,
          speedMenuExpanded = speedMenuExpanded,
          onToggleSpeedMenu = { speedMenuExpanded = it },
          onSelectSpeed = { speed ->
            speedMenuExpanded = false
            viewModel.setPlaybackSpeed(speed)
          },
          onTogglePlayPause = viewModel::togglePlayPause,
          onSeekRelative = viewModel::seekRelative,
          onSeekTo = viewModel::seekTo,
        )
      }
    }
  }
}

@Composable
private fun VideoBottomControls(
  uiState: VideoPlayerUiState,
  speedMenuExpanded: Boolean,
  onToggleSpeedMenu: (Boolean) -> Unit,
  onSelectSpeed: (Float) -> Unit,
  onTogglePlayPause: () -> Unit,
  onSeekRelative: (Long) -> Unit,
  onSeekTo: (Long) -> Unit,
) {
  var isScrubbing by remember { mutableStateOf(false) }
  var scrubPosition by remember { mutableFloatStateOf(0f) }
  val duration = uiState.durationMs.coerceAtLeast(1L).toFloat()
  val displayPosition = if (isScrubbing) scrubPosition else uiState.positionMs.toFloat().coerceIn(0f, duration)

  Surface(
    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.68f),
    contentColor = Color.White,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = NovaTheme.spacing.screenHorizontal, vertical = 10.dp),
    ) {
      Slider(
        value = displayPosition,
        valueRange = 0f..duration,
        onValueChange = {
          isScrubbing = true
          scrubPosition = it
        },
        onValueChangeFinished = {
          onSeekTo(scrubPosition.toLong())
          isScrubbing = false
        },
        colors = SliderDefaults.colors(
          thumbColor = MaterialTheme.colorScheme.primary,
          activeTrackColor = MaterialTheme.colorScheme.primary,
          inactiveTrackColor = Color.White.copy(alpha = 0.28f),
        ),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${formatMediaTime(displayPosition.toLong())} / ${formatMediaTime(uiState.durationMs)}",
          style = MaterialTheme.typography.labelMedium,
          color = Color.White.copy(alpha = 0.9f),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = { onSeekRelative(-10_000L) },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Filled.Replay10, contentDescription = "Rewind 10 seconds", tint = Color.White)
          }
          Spacer(modifier = Modifier.width(4.dp))
          IconButton(
            onClick = onTogglePlayPause,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = if (uiState.isPlaying) "Pause" else "Play",
              tint = Color.White,
              modifier = Modifier.size(32.dp),
            )
          }
          Spacer(modifier = Modifier.width(4.dp))
          IconButton(
            onClick = { onSeekRelative(10_000L) },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Filled.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White)
          }
        }

        Box {
          TextButton(onClick = { onToggleSpeedMenu(true) }) {
            Icon(
              imageVector = Icons.Filled.Speed,
              contentDescription = "Playback speed",
              tint = Color.White,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("${uiState.playbackSpeed}x", color = Color.White)
          }
          DropdownMenu(
            expanded = speedMenuExpanded,
            onDismissRequest = { onToggleSpeedMenu(false) },
          ) {
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
              DropdownMenuItem(
                text = { Text("${speed}x") },
                onClick = { onSelectSpeed(speed) },
              )
            }
          }
        }
      }
    }
  }
}

internal fun formatMediaTime(millis: Long): String {
  val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
  val hours = totalSeconds / 3600L
  val minutes = (totalSeconds % 3600L) / 60L
  val seconds = totalSeconds % 60L
  return if (hours > 0L) {
    String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format(Locale.US, "%02d:%02d", minutes, seconds)
  }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}
