package com.example.feature.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.R
import com.example.core.favorites.entryKeySet
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.viewer.ImageMetadata
import com.example.ui.theme.NovaTheme
import kotlin.math.abs

@Composable
fun ImageViewerScreen(
  images: List<BrowseEntry>,
  initialEntry: BrowseEntry,
  metadataMap: Map<android.net.Uri, ImageMetadata>,
  onInspectMetadata: (BrowseEntry) -> Unit,
  onCurrentImageChanged: (BrowseEntry) -> Unit,
  onBack: () -> Unit,
  onOpenWith: (BrowseEntry) -> Unit,
  onShare: (BrowseEntry) -> Unit,
  onRename: (BrowseEntry) -> Unit,
  onProperties: (BrowseEntry) -> Unit,
  onDelete: (BrowseEntry) -> Unit,
  favoriteKeys: Set<String> = emptySet(),
  onToggleFavorite: ((BrowseEntry) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val effectiveList = remember(images, initialEntry) {
    if (images.isEmpty()) listOf(initialEntry) else images
  }
  val initialPage = remember(effectiveList, initialEntry.uri) {
    effectiveList.indexOfFirst { it.uri == initialEntry.uri }.coerceAtLeast(0)
  }
  val pagerState = rememberPagerState(initialPage = initialPage) { effectiveList.size }
  val activeEntry = effectiveList.getOrElse(pagerState.currentPage) { initialEntry }

  var chromeVisible by remember { mutableStateOf(true) }
  var actualSizeMode by remember { mutableStateOf(false) }

  LaunchedEffect(pagerState.currentPage, effectiveList) {
    val current = effectiveList.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
    onCurrentImageChanged(current)
    onInspectMetadata(current)
  }

  val activeMeta = metadataMap[activeEntry.uri]
  val subtitle = buildString {
    if (effectiveList.size > 1) append("${pagerState.currentPage + 1}/${effectiveList.size} • ")
    if (activeMeta != null && activeMeta.width > 0 && activeMeta.height > 0) {
      append("${activeMeta.width}×${activeMeta.height} • ")
    }
    append(ByteFormatter.format(activeEntry.sizeBytes))
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black),
  ) {
    HorizontalPager(
      state = pagerState,
      beyondViewportPageCount = 1,
      modifier = Modifier.fillMaxSize(),
    ) { pageIndex ->
      val pageEntry = effectiveList[pageIndex]
      ZoomableImagePage(
        entry = pageEntry,
        actualSizeMode = actualSizeMode,
        onSingleTap = { chromeVisible = !chromeVisible },
        onOpenExternal = { onOpenWith(pageEntry) },
        onShare = { onShare(pageEntry) },
        onProperties = { onProperties(pageEntry) },
      )
    }

    AnimatedVisibility(
      visible = chromeVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.TopCenter),
    ) {
      val isCurrentFavorite = entryKeySet(activeEntry).any { it in favoriteKeys }
      ViewerTopBar(
        title = activeEntry.name,
        subtitle = subtitle,
        onBack = onBack,
        onOpenWith = { onOpenWith(activeEntry) },
        onShare = { onShare(activeEntry) },
        onRename = { onRename(activeEntry) },
        onProperties = { onProperties(activeEntry) },
        onDelete = { onDelete(activeEntry) },
        isFavorite = isCurrentFavorite,
        onToggleFavorite = onToggleFavorite?.let { fn -> { fn(activeEntry) } },
        containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.62f),
        contentColor = Color.White,
        extraActions = {
          IconButton(
            onClick = { actualSizeMode = !actualSizeMode },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = if (actualSizeMode) Icons.Filled.FitScreen else Icons.Filled.ZoomIn,
              contentDescription = if (actualSizeMode) {
                stringResource(R.string.viewer_fit_screen)
              } else {
                stringResource(R.string.viewer_actual_size)
              },
              tint = Color.White,
            )
          }
        },
      )
    }

    AnimatedVisibility(
      visible = chromeVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = NovaTheme.spacing.screenHorizontal, vertical = 12.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.62f),
        contentColor = Color.White,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (actualSizeMode) "Actual Size (1:1)" else "Fit to Screen",
            style = MaterialTheme.typography.labelMedium,
          )
          activeMeta?.mimeType?.let { mime ->
            Text(
              text = mime.uppercase().removePrefix("IMAGE/"),
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.78f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ZoomableImagePage(
  entry: BrowseEntry,
  actualSizeMode: Boolean,
  onSingleTap: () -> Unit,
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
  onProperties: () -> Unit,
) {
  val context = LocalContext.current
  var scale by remember(entry.uri, actualSizeMode) { mutableFloatStateOf(1f) }
  var offset by remember(entry.uri, actualSizeMode) { mutableStateOf(Offset.Zero) }

  val imageRequest = remember(entry.uri, actualSizeMode) {
    ImageRequest.Builder(context)
      .data(entry.uri)
      .size(if (actualSizeMode) Size.ORIGINAL else Size(2048, 2048))
      .crossfade(true)
      .build()
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .pointerInput(entry.uri) {
        detectTapGestures(
          onTap = { onSingleTap() },
          onDoubleTap = {
            if (scale > 1.05f) {
              scale = 1f
              offset = Offset.Zero
            } else {
              scale = 2.5f
            }
          },
        )
      }
      .pointerInput(entry.uri) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          do {
            val event = awaitPointerEvent()
            val pointerCount = event.changes.count { it.pressed }
            val zoomChange = event.calculateZoom()
            val panChange = event.calculatePan()

            if (pointerCount > 1 || scale > 1.02f || abs(zoomChange - 1f) > 0.01f) {
              val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
              scale = nextScale
              if (nextScale <= 1.01f) {
                offset = Offset.Zero
              } else {
                val maxPanX = (size.width * (nextScale - 1f)) / 2f
                val maxPanY = (size.height * (nextScale - 1f)) / 2f
                offset = Offset(
                  x = (offset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                  y = (offset.y + panChange.y).coerceIn(-maxPanY, maxPanY),
                )
              }
              event.changes.forEach { if (it.positionChanged()) it.consume() }
            }
          } while (event.changes.any { it.pressed })
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    SubcomposeAsyncImage(
      model = imageRequest,
      contentDescription = entry.name,
      contentScale = if (actualSizeMode) ContentScale.None else ContentScale.Fit,
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
          translationX = offset.x
          translationY = offset.y
        },
      loading = {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = Color.White)
        }
      },
      error = {
        Column(modifier = Modifier.fillMaxSize()) {
          UnsupportedViewerContent(
            entry = entry,
            title = "Unable to decode image",
            description = "This image may be corrupted, unsupported, or inaccessible.",
            onOpenExternal = onOpenExternal,
            onShare = onShare,
            onProperties = onProperties,
          )
        }
      },
    )
  }
}
