package com.example.feature.viewer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.NovaGlassCard
import com.example.ui.theme.NovaTheme

@Composable
fun AudioPlayerScreen(
  entry: BrowseEntry,
  playlist: List<BrowseEntry>,
  viewModel: AudioPlayerViewModel,
  onActiveTrackChanged: (BrowseEntry) -> Unit,
  onBack: () -> Unit,
  onOpenWith: (BrowseEntry) -> Unit,
  onShare: (BrowseEntry) -> Unit,
  onRename: (BrowseEntry) -> Unit,
  onProperties: (BrowseEntry) -> Unit,
  onDelete: (BrowseEntry) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var speedExpanded by remember { mutableStateOf(false) }

  val notificationLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
    onResult = {},
  )

  LaunchedEffect(entry.uri) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
    viewModel.attachAndLoad(entry, playlist, onActiveTrackChanged)
  }

  Column(modifier = modifier.fillMaxSize()) {
    ViewerTopBar(
      title = entry.name,
      subtitle = if (uiState.totalTracks > 1) {
        "Track ${uiState.currentIndex + 1} of ${uiState.totalTracks}"
      } else {
        "Audio Player"
      },
      onBack = onBack,
      onOpenWith = { onOpenWith(entry) },
      onShare = { onShare(entry) },
      onRename = { onRename(entry) },
      onProperties = { onProperties(entry) },
      onDelete = { onDelete(entry) },
    )

    if (uiState.errorMessage != null) {
      UnsupportedViewerContent(
        entry = entry,
        title = "Audio playback error",
        description = uiState.errorMessage ?: "Unable to play this audio file.",
        onOpenExternal = { onOpenWith(entry) },
        onShare = { onShare(entry) },
        onProperties = { onProperties(entry) },
      )
    } else {
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = NovaTheme.spacing.screenHorizontal),
        contentAlignment = Alignment.Center,
      ) {
        NovaGlassCard(
          modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 500.dp),
          elevated = true,
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            // Album artwork or Liquid Glass audio emblem
            val art = uiState.albumArt
            Box(
              modifier = Modifier
                .size(210.dp)
                .clip(NovaTheme.shapes.heroCard)
                .background(
                  Brush.linearGradient(
                    listOf(
                      MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                      MaterialTheme.colorScheme.secondary.copy(alpha = 0.24f),
                    ),
                  ),
                )
                .border(1.dp, Color.White.copy(alpha = 0.25f), NovaTheme.shapes.heroCard),
              contentAlignment = Alignment.Center,
            ) {
              if (art != null && !art.isRecycled) {
                Image(
                  bitmap = art.asImageBitmap(),
                  contentDescription = uiState.trackMetadata?.title ?: entry.name,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
              } else {
                Icon(
                  imageVector = Icons.Filled.AudioFile,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(84.dp),
                )
              }
            }

            Spacer(modifier = Modifier.height(20.dp))

            val meta = uiState.trackMetadata
            Text(
              text = meta?.title ?: entry.name,
              style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            val subtitleLine = listOfNotNull(
              meta?.artist,
              meta?.album,
            ).joinToString(" • ").ifBlank {
              "${ByteFormatter.format(entry.sizeBytes)} • ${entry.extensionLabel.uppercase()}"
            }
            Text(
              text = subtitleLine,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(18.dp))

            var isScrubbing by remember { mutableStateOf(false) }
            var scrubValue by remember { mutableFloatStateOf(0f) }
            val totalDuration = uiState.durationMs.coerceAtLeast(meta?.durationMs ?: 1L).coerceAtLeast(1L).toFloat()
            val displayPos = if (isScrubbing) scrubValue else uiState.positionMs.toFloat().coerceIn(0f, totalDuration)

            Slider(
              value = displayPos,
              valueRange = 0f..totalDuration,
              onValueChange = {
                isScrubbing = true
                scrubValue = it
              },
              onValueChangeFinished = {
                viewModel.seekTo(scrubValue.toLong())
                isScrubbing = false
              },
              modifier = Modifier.fillMaxWidth(),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = formatMediaTime(displayPos.toLong()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = formatMediaTime(totalDuration.toLong()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceEvenly,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box {
                TextButton(onClick = { speedExpanded = true }) {
                  Icon(Icons.Filled.Speed, contentDescription = "Playback speed", modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("${uiState.playbackSpeed}x")
                }
                DropdownMenu(
                  expanded = speedExpanded,
                  onDismissRequest = { speedExpanded = false },
                ) {
                  listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                    DropdownMenuItem(
                      text = { Text("${speed}x") },
                      onClick = {
                        speedExpanded = false
                        viewModel.setPlaybackSpeed(speed)
                      },
                    )
                  }
                }
              }

              IconButton(
                onClick = viewModel::skipPrevious,
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(
                  imageVector = Icons.Filled.SkipPrevious,
                  contentDescription = "Previous track",
                  modifier = Modifier.size(32.dp),
                )
              }

              FilledIconButton(
                onClick = viewModel::togglePlayPause,
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.size(64.dp),
              ) {
                Icon(
                  imageVector = if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                  contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                  modifier = Modifier.size(34.dp),
                )
              }

              IconButton(
                onClick = viewModel::skipNext,
                enabled = uiState.hasNext,
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(
                  imageVector = Icons.Filled.SkipNext,
                  contentDescription = "Next track",
                  modifier = Modifier.size(32.dp),
                )
              }

              Spacer(modifier = Modifier.width(48.dp))
            }
          }
        }
      }
    }
  }
}
