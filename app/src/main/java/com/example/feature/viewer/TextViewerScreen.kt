package com.example.feature.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.NovaFilterChip
import com.example.core.ui.components.NovaLoadingIndicator
import com.example.core.ui.components.NovaSearchBar
import com.example.ui.theme.NovaColors
import com.example.ui.theme.NovaTheme
import kotlinx.coroutines.launch

@Composable
fun TextViewerScreen(
  entry: BrowseEntry,
  viewModel: TextViewerViewModel,
  onBack: () -> Unit,
  onOpenWith: (BrowseEntry) -> Unit,
  onShare: (BrowseEntry) -> Unit,
  onRename: (BrowseEntry) -> Unit,
  onProperties: (BrowseEntry) -> Unit,
  onDelete: (BrowseEntry) -> Unit,
  onShowMessage: (String) -> Unit,
  isFavorite: Boolean = false,
  onToggleFavorite: ((BrowseEntry) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val clipboardManager = LocalClipboardManager.current
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()
  var searchVisible by remember { mutableStateOf(false) }

  val systemDark = isSystemInDarkTheme()
  val readerDark = uiState.forceDarkReader ?: systemDark
  val readerBg = if (readerDark) NovaColors.DarkBackground else NovaColors.LightBackground
  val readerFg = if (readerDark) NovaColors.DarkOnBackground else NovaColors.LightOnBackground
  val lineNumColor = if (readerDark) NovaColors.DarkOnSurfaceVariant else NovaColors.LightOnSurfaceVariant
  val matchHighlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)

  val monoFamily = remember { FontFamily(Font(R.font.jetbrains_mono)) }

  LaunchedEffect(entry.uri) {
    viewModel.loadDocument(entry)
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(readerBg),
  ) {
    ViewerTopBar(
      title = entry.name,
      subtitle = uiState.content?.let { "${it.encodingName} • ${ByteFormatter.format(entry.sizeBytes)}" }
        ?: ByteFormatter.format(entry.sizeBytes),
      onBack = onBack,
      onOpenWith = { onOpenWith(entry) },
      onShare = { onShare(entry) },
      onRename = { onRename(entry) },
      onProperties = { onProperties(entry) },
      onDelete = { onDelete(entry) },
      isFavorite = isFavorite,
      onToggleFavorite = onToggleFavorite?.let { fn -> { fn(entry) } },
      containerColor = readerBg,
      contentColor = readerFg,
      extraActions = {
        IconButton(
          onClick = { searchVisible = !searchVisible },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(Icons.Filled.Search, contentDescription = "Find in document")
        }
        IconButton(
          onClick = {
            val text = viewModel.fullTextSnapshot()
            if (text.isNotEmpty()) {
              clipboardManager.setText(AnnotatedString(text))
              onShowMessage("Copied text to clipboard")
            }
          },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.viewer_copy_all))
        }
      },
    )

    // Lightweight Reader Toolbar (Font, Size, Wrap, JSON Format, Theme)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      NovaFilterChip(
        selected = uiState.monospace,
        label = if (uiState.monospace) "Mono" else "Sans",
        onClick = viewModel::toggleMonospace,
        leadingIcon = { Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp)) },
      )
      NovaFilterChip(
        selected = uiState.wordWrap,
        label = "Wrap",
        onClick = viewModel::toggleWordWrap,
        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.WrapText, contentDescription = null, modifier = Modifier.size(16.dp)) },
      )
      if (uiState.content?.isJson == true && uiState.content?.hasNextChunk == false) {
        NovaFilterChip(
          selected = uiState.prettyJsonEnabled,
          label = "Format JSON",
          onClick = viewModel::togglePrettyJson,
          leadingIcon = { Icon(Icons.Filled.DataObject, contentDescription = null, modifier = Modifier.size(16.dp)) },
        )
      }
      IconButton(
        onClick = { viewModel.adjustFontSize(-2) },
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(Icons.Filled.TextDecrease, contentDescription = "Decrease font size", tint = readerFg)
      }
      Text(
        text = "${uiState.fontSizeSp}sp",
        style = MaterialTheme.typography.labelMedium,
        color = readerFg,
      )
      IconButton(
        onClick = { viewModel.adjustFontSize(2) },
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(Icons.Filled.TextIncrease, contentDescription = "Increase font size", tint = readerFg)
      }
      IconButton(
        onClick = { viewModel.toggleReaderTheme(readerDark) },
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = if (readerDark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
          contentDescription = "Toggle Light/Dark reading theme",
          tint = readerFg,
        )
      }
    }

    AnimatedVisibility(visible = searchVisible) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = NovaTheme.spacing.screenHorizontal, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        NovaSearchBar(
          query = uiState.searchQuery,
          onQueryChange = viewModel::onSearchQueryChange,
          placeholder = stringResource(R.string.viewer_text_search),
          modifier = Modifier.weight(1f),
        )
        if (uiState.matchingLineIndices.isNotEmpty()) {
          Text(
            text = "${uiState.activeMatchIndex + 1}/${uiState.matchingLineIndices.size}",
            style = MaterialTheme.typography.labelMedium,
            color = readerFg,
            modifier = Modifier.padding(horizontal = 6.dp),
          )
          IconButton(
            onClick = {
              viewModel.stepMatch(-1)?.let { lineIdx -> scope.launch { listState.animateScrollToItem(lineIdx) } }
            },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous match", tint = readerFg)
          }
          IconButton(
            onClick = {
              viewModel.stepMatch(1)?.let { lineIdx -> scope.launch { listState.animateScrollToItem(lineIdx) } }
            },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next match", tint = readerFg)
          }
        }
      }
    }

    HorizontalDivider(
      color = if (uiState.forceDarkReader == null) {
        MaterialTheme.colorScheme.outlineVariant
      } else {
        lineNumColor.copy(alpha = 0.25f)
      },
    )

    val doc = uiState.content
    when {
      uiState.isLoading -> {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          NovaLoadingIndicator(label = "Streaming text content…")
        }
      }
      uiState.errorMessage != null -> {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          UnsupportedViewerContent(
            entry = entry,
            title = "Cannot read file",
            description = uiState.errorMessage ?: "Unable to open text file.",
            onOpenExternal = { onOpenWith(entry) },
            onShare = { onShare(entry) },
            onProperties = { onProperties(entry) },
          )
        }
      }
      doc != null && doc.isBinary -> {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          UnsupportedViewerContent(
            entry = entry,
            title = "Binary file detected",
            description = "This file contains non-text binary bytes and cannot be displayed safely as plain text.",
            onOpenExternal = { onOpenWith(entry) },
            onShare = { onShare(entry) },
            onProperties = { onProperties(entry) },
          )
        }
      }
      doc != null -> {
        if (doc.isTruncated) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Streaming ${ByteFormatter.format(doc.bytesLoaded)} chunk for fast preview.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
              )
              if (doc.hasNextChunk) {
                TextButton(onClick = { viewModel.loadDocument(entry, doc.nextByteOffset) }) {
                  Text("Load next chunk")
                }
              }
            }
          }
        }

        val activeMatchedLine = uiState.matchingLineIndices.getOrNull(uiState.activeMatchIndex)
        val fontFamily = if (uiState.monospace) monoFamily else MaterialTheme.typography.bodyMedium.fontFamily
        val textStyle = MaterialTheme.typography.bodyMedium.copy(
          fontFamily = fontFamily,
          fontSize = uiState.fontSizeSp.sp,
          lineHeight = (uiState.fontSizeSp + 6).sp,
          color = readerFg,
        )

        val horizontalModifier = if (uiState.wordWrap) {
          Modifier.fillMaxSize()
        } else {
          Modifier
            .fillMaxSize()
            .horizontalScroll(rememberScrollState())
        }

        SelectionContainer(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
          Box(modifier = horizontalModifier) {
            LazyColumn(
              state = listState,
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
              itemsIndexed(doc.lines) { index, line ->
                val isCurrentMatchLine = index == activeMatchedLine
                val annotated = remember(line, uiState.searchQuery, isCurrentMatchLine) {
                  highlightMatches(line, uiState.searchQuery, matchHighlightBg)
                }
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isCurrentMatchLine) matchHighlightBg.copy(alpha = 0.35f) else Color.Transparent)
                    .padding(vertical = 1.dp),
                ) {
                  Text(
                    text = "${index + 1}",
                    style = textStyle.copy(color = lineNumColor, fontSize = (uiState.fontSizeSp - 2).sp),
                    modifier = Modifier.width(42.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = annotated,
                    style = textStyle,
                    softWrap = uiState.wordWrap,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun highlightMatches(
  line: String,
  query: String,
  highlightColor: Color,
): AnnotatedString {
  val q = query.trim()
  if (q.isEmpty()) return AnnotatedString(line)
  return buildAnnotatedString {
    append(line)
    var start = 0
    while (true) {
      val idx = line.indexOf(q, startIndex = start, ignoreCase = true)
      if (idx == -1) break
      addStyle(
        style = SpanStyle(background = highlightColor, fontWeight = FontWeight.SemiBold),
        start = idx,
        end = idx + q.length,
      )
      start = idx + q.length
    }
  }
}
