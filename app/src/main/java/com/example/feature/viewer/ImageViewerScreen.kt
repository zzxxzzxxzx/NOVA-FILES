package com.example.feature.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.R
import com.example.core.favorites.entryKeySet
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.NovaActionSheet
import com.example.core.ui.components.NovaSheetActionRow
import com.example.core.viewer.ImageMetadata
import com.example.ui.theme.NovaTheme
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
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
  var topMenuExpanded by remember { mutableStateOf(false) }
  var showMoreSheet by remember { mutableStateOf(false) }

  LaunchedEffect(pagerState.currentPage, effectiveList) {
    val current = effectiveList.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
    onCurrentImageChanged(current)
    onInspectMetadata(current)
  }

  val activeMeta = metadataMap[activeEntry.uri]
  val isCurrentFavorite = entryKeySet(activeEntry).any { it in favoriteKeys }
  val counterText = "${pagerState.currentPage + 1} / ${effectiveList.size}"
  val metaSummary = buildString {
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

    // Minimal Top Bar matching Panel 4: Back | Centered "1 / N" | Overflow
    AnimatedVisibility(
      visible = chromeVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.TopCenter),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(Color.Black.copy(alpha = 0.72f))
          .windowInsetsPadding(WindowInsets.statusBars)
          .height(56.dp)
          .padding(horizontal = 4.dp),
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier
            .align(Alignment.CenterStart)
            .minimumInteractiveComponentSize()
            .testTag("viewer_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.cd_navigate_back),
            tint = Color.White,
          )
        }

        Text(
          text = counterText,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
          color = Color.White,
          modifier = Modifier.align(Alignment.Center),
        )

        Box(modifier = Modifier.align(Alignment.CenterEnd)) {
          IconButton(
            onClick = { topMenuExpanded = true },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("viewer_top_overflow_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.MoreVert,
              contentDescription = stringResource(R.string.cd_more_options),
              tint = Color.White,
            )
          }
          DropdownMenu(
            expanded = topMenuExpanded,
            onDismissRequest = { topMenuExpanded = false },
          ) {
            DropdownMenuItem(
              text = {
                Text(
                  if (actualSizeMode) {
                    stringResource(R.string.viewer_fit_screen)
                  } else {
                    stringResource(R.string.viewer_actual_size)
                  },
                )
              },
              leadingIcon = {
                Icon(
                  imageVector = if (actualSizeMode) Icons.Filled.FitScreen else Icons.Filled.ZoomIn,
                  contentDescription = null,
                )
              },
              onClick = {
                topMenuExpanded = false
                actualSizeMode = !actualSizeMode
              },
            )
            if (onToggleFavorite != null) {
              DropdownMenuItem(
                text = {
                  Text(
                    stringResource(
                      if (isCurrentFavorite) R.string.action_remove_favorite else R.string.action_add_favorite,
                    ),
                  )
                },
                leadingIcon = {
                  Icon(
                    imageVector = if (isCurrentFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = null,
                    tint = if (isCurrentFavorite) NovaTheme.surface.folderTint else MaterialTheme.colorScheme.onSurface,
                  )
                },
                onClick = {
                  topMenuExpanded = false
                  onToggleFavorite(activeEntry)
                },
              )
            }
            DropdownMenuItem(
              text = { Text(stringResource(R.string.action_rename)) },
              leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null) },
              onClick = {
                topMenuExpanded = false
                onRename(activeEntry)
              },
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
              leadingIcon = {
                Icon(
                  Icons.Outlined.DeleteOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                )
              },
              onClick = {
                topMenuExpanded = false
                onDelete(activeEntry)
              },
            )
          }
        }
      }
    }

    // Bottom Dark 4-Action Bar matching Panel 4
    AnimatedVisibility(
      visible = chromeVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF171822),
        contentColor = Color.White,
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(vertical = 8.dp, horizontal = 8.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ViewerBottomBarAction(
            icon = Icons.Outlined.Share,
            label = stringResource(R.string.action_share),
            onClick = { onShare(activeEntry) },
            modifier = Modifier.weight(1f),
          )
          ViewerBottomBarAction(
            icon = Icons.AutoMirrored.Rounded.OpenInNew,
            label = stringResource(R.string.action_open_with),
            onClick = { onOpenWith(activeEntry) },
            modifier = Modifier.weight(1f),
          )
          ViewerBottomBarAction(
            icon = Icons.Outlined.Info,
            label = stringResource(R.string.viewer_info_short),
            onClick = { onProperties(activeEntry) },
            modifier = Modifier.weight(1f),
          )
          ViewerBottomBarAction(
            icon = Icons.Filled.MoreVert,
            label = stringResource(R.string.viewer_more_short),
            onClick = { showMoreSheet = true },
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }

  if (showMoreSheet) {
    NovaActionSheet(
      headerTitle = activeEntry.name,
      headerSubtitle = metaSummary,
      onDismiss = { showMoreSheet = false },
    ) {
      NovaSheetActionRow(
        icon = if (actualSizeMode) Icons.Filled.FitScreen else Icons.Filled.ZoomIn,
        label = if (actualSizeMode) "Fit to Screen" else "Actual Size (1:1)",
        onClick = {
          showMoreSheet = false
          actualSizeMode = !actualSizeMode
        },
      )
      if (onToggleFavorite != null) {
        NovaSheetActionRow(
          icon = if (isCurrentFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
          label = stringResource(
            if (isCurrentFavorite) R.string.action_remove_favorite else R.string.action_add_favorite,
          ),
          onClick = {
            showMoreSheet = false
            onToggleFavorite(activeEntry)
          },
        )
      }
      NovaSheetActionRow(
        icon = Icons.Outlined.DriveFileRenameOutline,
        label = stringResource(R.string.action_rename),
        onClick = {
          showMoreSheet = false
          onRename(activeEntry)
        },
      )
      NovaSheetActionRow(
        icon = Icons.Outlined.DeleteOutline,
        label = stringResource(R.string.action_delete),
        isDestructive = true,
        onClick = {
          showMoreSheet = false
          onDelete(activeEntry)
        },
      )
    }
  }
}

@Composable
private fun ViewerBottomBarAction(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .padding(vertical = 6.dp, horizontal = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = Color.White,
      modifier = Modifier.size(22.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = Color.White.copy(alpha = 0.88f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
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
