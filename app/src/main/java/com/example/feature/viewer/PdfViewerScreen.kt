package com.example.feature.viewer

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaLoadingIndicator
import com.example.core.ui.components.NovaSearchBar
import com.example.ui.theme.NovaTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PdfViewerScreen(
  entry: BrowseEntry,
  viewModel: PdfViewerViewModel,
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
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()

  var zoomScale by remember { mutableFloatStateOf(1f) }
  var panOffset by remember { mutableStateOf(Offset.Zero) }
  var searchVisible by remember { mutableStateOf(false) }
  var showJumpDialog by remember { mutableStateOf(false) }
  var showDocInfoDialog by remember { mutableStateOf(false) }

  LaunchedEffect(entry.uri) {
    viewModel.openPdf(entry.uri)
  }

  val currentPage by remember(uiState.pageCount) {
    derivedStateOf {
      if (uiState.pageCount <= 0) 0 else (listState.firstVisibleItemIndex + 1).coerceIn(1, uiState.pageCount)
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    ViewerTopBar(
      title = entry.name,
      subtitle = if (uiState.pageCount > 0) "Page $currentPage of ${uiState.pageCount}" else "PDF Document",
      onBack = onBack,
      onOpenWith = { onOpenWith(entry) },
      onShare = { onShare(entry) },
      onRename = { onRename(entry) },
      onProperties = { onProperties(entry) },
      onDelete = { onDelete(entry) },
      isFavorite = isFavorite,
      onToggleFavorite = onToggleFavorite?.let { fn -> { fn(entry) } },
      extraActions = {
        IconButton(
          onClick = { searchVisible = !searchVisible },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = stringResource(R.string.viewer_pdf_search),
          )
        }
        IconButton(
          onClick = { showDocInfoDialog = true },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Filled.Info,
            contentDescription = "Document info",
          )
        }
      },
    )

    AnimatedVisibility(visible = searchVisible) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = NovaTheme.spacing.screenHorizontal, vertical = 6.dp),
      ) {
        if (!uiState.searchSupported) {
          NovaCard(
            elevated = false,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "In-document PDF text search requires Android 15 (API 35) or newer.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = { searchVisible = false },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.Filled.Close, contentDescription = "Close")
              }
            }
          }
        } else {
          Row(verticalAlignment = Alignment.CenterVertically) {
            NovaSearchBar(
              query = uiState.searchQuery,
              onQueryChange = viewModel::searchText,
              placeholder = stringResource(R.string.viewer_pdf_search),
              modifier = Modifier.weight(1f),
            )
            if (uiState.matchingPages.isNotEmpty()) {
              Text(
                text = "${uiState.activeMatchIndex + 1}/${uiState.matchingPages.size}",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 6.dp),
              )
              IconButton(
                onClick = {
                  viewModel.stepMatch(-1)?.let { page -> scope.launch { listState.animateScrollToItem(page) } }
                },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous match")
              }
              IconButton(
                onClick = {
                  viewModel.stepMatch(1)?.let { page -> scope.launch { listState.animateScrollToItem(page) } }
                },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next match")
              }
            }
          }
        }
      }
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      when {
        uiState.isLoading -> {
          NovaLoadingIndicator(label = "Opening PDF document…")
        }
        uiState.errorMessage != null -> {
          UnsupportedViewerContent(
            entry = entry,
            title = "Cannot render PDF",
            description = uiState.errorMessage ?: "Unable to render this PDF.",
            onOpenExternal = { onOpenWith(entry) },
            onShare = { onShare(entry) },
            onProperties = { onProperties(entry) },
          )
        }
        else -> {
          BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val pageRenderWidthPx = with(density) {
              (maxWidth.coerceAtMost(760.dp) * zoomScale.coerceAtMost(2f)).toPx().toInt()
            }
            val transformState = rememberTransformableState { zoomChange, panChange, _ ->
              val nextZoom = (zoomScale * zoomChange).coerceIn(1f, 3f)
              zoomScale = nextZoom
              panOffset = if (nextZoom <= 1.02f) {
                Offset.Zero
              } else {
                Offset(
                  x = (panOffset.x + panChange.x).coerceIn(-600f, 600f),
                  y = 0f,
                )
              }
            }

            LazyColumn(
              state = listState,
              modifier = Modifier
                .fillMaxSize()
                .transformable(state = transformState, canPan = { zoomScale > 1.02f })
                .graphicsLayer {
                  scaleX = zoomScale
                  scaleY = zoomScale
                  translationX = panOffset.x
                },
              contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 12.dp,
                bottom = 84.dp,
              ),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              items(uiState.pageCount, key = { it }) { pageIndex ->
                PdfPageCard(
                  entryUri = entry.uri,
                  pageIndex = pageIndex,
                  renderWidthPx = pageRenderWidthPx,
                  renderPage = viewModel::renderPage,
                )
              }
            }
          }

          // Clean Bottom Controls Pill (Page navigation + Zoom)
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .windowInsetsPadding(WindowInsets.navigationBars)
              .padding(horizontal = 16.dp, vertical = 12.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = {
                  val target = (currentPage - 2).coerceAtLeast(0)
                  scope.launch { listState.animateScrollToItem(target) }
                },
                enabled = currentPage > 1,
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous page")
              }
              Text(
                text = "$currentPage / ${uiState.pageCount}",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                  .clickable { showJumpDialog = true }
                  .padding(horizontal = 8.dp, vertical = 6.dp),
              )
              IconButton(
                onClick = {
                  val target = currentPage.coerceAtMost(uiState.pageCount - 1)
                  scope.launch { listState.animateScrollToItem(target) }
                },
                enabled = currentPage < uiState.pageCount,
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next page")
              }
              Spacer(modifier = Modifier.width(6.dp))
              IconButton(
                onClick = {
                  zoomScale = (zoomScale - 0.5f).coerceAtLeast(1f)
                  if (zoomScale <= 1.02f) panOffset = Offset.Zero
                },
                enabled = zoomScale > 1f,
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out")
              }
              Text(
                text = "${(zoomScale * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clickable {
                  zoomScale = 1f
                  panOffset = Offset.Zero
                },
              )
              IconButton(
                onClick = { zoomScale = (zoomScale + 0.5f).coerceAtMost(3f) },
                enabled = zoomScale < 3f,
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in")
              }
            }
          }
        }
      }
    }
  }

  if (showJumpDialog && uiState.pageCount > 0) {
    var pageInput by remember { mutableStateOf(currentPage.toString()) }
    AlertDialog(
      onDismissRequest = { showJumpDialog = false },
      shape = MaterialTheme.shapes.extraLarge,
      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      title = { Text("Go to Page") },
      text = {
        OutlinedTextField(
          value = pageInput,
          onValueChange = { pageInput = it.filter { ch -> ch.isDigit() } },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          label = { Text("Page (1–${uiState.pageCount})") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(onClick = {
          val pageNum = pageInput.toIntOrNull()?.coerceIn(1, uiState.pageCount)
          if (pageNum != null) {
            scope.launch { listState.scrollToItem(pageNum - 1) }
          }
          showJumpDialog = false
        }) {
          Text("Go")
        }
      },
      dismissButton = {
        TextButton(onClick = { showJumpDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showDocInfoDialog) {
    AlertDialog(
      onDismissRequest = { showDocInfoDialog = false },
      shape = MaterialTheme.shapes.extraLarge,
      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      title = { Text("Document Information") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("File: ${entry.name}", style = MaterialTheme.typography.bodyMedium)
          Text("Pages: ${uiState.pageCount}", style = MaterialTheme.typography.bodyMedium)
          Text("Size: ${ByteFormatter.format(entry.sizeBytes)}", style = MaterialTheme.typography.bodyMedium)
          uiState.metadata?.formTypeLabel?.let {
            Text("Format: $it", style = MaterialTheme.typography.bodyMedium)
          }
          uiState.metadata?.isLinearized?.let {
            Text("Fast Web View: ${if (it) "Yes" else "No"}", style = MaterialTheme.typography.bodyMedium)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showDocInfoDialog = false }) { Text("Close") }
      },
    )
  }
}

@Composable
private fun PdfPageCard(
  entryUri: Uri,
  pageIndex: Int,
  renderWidthPx: Int,
  renderPage: suspend (Int, Int) -> Bitmap?,
) {
  var bitmap by remember(entryUri, pageIndex) { mutableStateOf<Bitmap?>(null) }

  LaunchedEffect(entryUri, pageIndex, renderWidthPx) {
    bitmap = renderPage(pageIndex, renderWidthPx)
  }

  val currentBmp = bitmap
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = Color.White,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 760.dp),
  ) {
    if (currentBmp != null && !currentBmp.isRecycled) {
      val aspect = currentBmp.width.toFloat() / currentBmp.height.coerceAtLeast(1).toFloat()
      Image(
        bitmap = currentBmp.asImageBitmap(),
        contentDescription = "Page ${pageIndex + 1}",
        contentScale = ContentScale.FillWidth,
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(aspect),
      )
    } else {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(420.dp)
          .background(Color.White),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(modifier = Modifier.size(28.dp))
      }
    }
  }
}
