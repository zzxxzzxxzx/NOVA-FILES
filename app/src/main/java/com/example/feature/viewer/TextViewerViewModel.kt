package com.example.feature.viewer

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.storage.BrowseEntry
import com.example.core.viewer.TextDocumentContent
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class TextViewerUiState(
  val isLoading: Boolean = true,
  val content: TextDocumentContent? = null,
  val errorMessage: String? = null,
  val monospace: Boolean = true,
  val wordWrap: Boolean = true,
  val fontSizeSp: Int = 14,
  val searchQuery: String = "",
  val matchingLineIndices: List<Int> = emptyList(),
  val activeMatchIndex: Int = 0,
  val prettyJsonEnabled: Boolean = false,
  val forceDarkReader: Boolean? = null,
)

class TextViewerViewModel(
  context: Context,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  companion object {
    private const val MAX_CHUNK_BYTES = 512 * 1024 // 512 KB per streamed chunk
    private const val BINARY_SAMPLE_BYTES = 4096
  }

  private val appContext = context.applicationContext
  private var loadedUri: Uri? = null
  private var rawLinesCache: List<String> = emptyList()
  private var isJsonFile: Boolean = false
  private var loadJob: Job? = null
  private var prettyJsonJob: Job? = null

  private val _uiState = MutableStateFlow(TextViewerUiState())
  val uiState: StateFlow<TextViewerUiState> = _uiState.asStateFlow()

  fun loadDocument(entry: BrowseEntry, byteOffset: Long = 0L) {
    if (loadedUri == entry.uri && byteOffset == 0L && _uiState.value.content != null) return
    loadedUri = entry.uri
    loadJob?.cancel()
    prettyJsonJob?.cancel()
    val ext = entry.extensionLabel.lowercase()
    isJsonFile = ext == "json" || entry.mimeType == "application/json"

    loadJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      val result = withContext(dispatchers.io) {
        runCatching {
          appContext.contentResolver.openInputStream(entry.uri)?.use { stream ->
            var remainingToSkip = byteOffset
            while (remainingToSkip > 0L) {
              val skipped = stream.skip(remainingToSkip)
              if (skipped <= 0L) {
                if (stream.read() == -1) break
                remainingToSkip--
              } else {
                remainingToSkip -= skipped
              }
            }

            val buffer = ByteArray(16 * 1024)
            val baos = ByteArrayOutputStream()
            var totalRead = 0
            var hasMore = false
            while (totalRead < MAX_CHUNK_BYTES) {
              val toRead = (MAX_CHUNK_BYTES - totalRead).coerceAtMost(buffer.size)
              val read = stream.read(buffer, 0, toRead)
              if (read == -1) break
              baos.write(buffer, 0, read)
              totalRead += read
            }
            if (totalRead >= MAX_CHUNK_BYTES && stream.read() != -1) {
              hasMore = true
            }

            val bytes = baos.toByteArray()
            if (isBinaryContent(bytes)) {
              return@use TextDocumentContent(
                lines = emptyList(),
                encodingName = "Binary",
                bytesLoaded = bytes.size.toLong(),
                isTruncated = hasMore,
                hasNextChunk = false,
                nextByteOffset = byteOffset,
                isBinary = true,
                isJson = false,
              )
            }

            val (charset, bomLength) = detectCharsetAndBom(bytes)
            val decoded = String(bytes, bomLength, (bytes.size - bomLength).coerceAtLeast(0), charset)
            val lines = decoded.lines()

            TextDocumentContent(
              lines = lines,
              encodingName = charset.name(),
              bytesLoaded = bytes.size.toLong(),
              isTruncated = hasMore || byteOffset > 0L,
              hasNextChunk = hasMore,
              nextByteOffset = byteOffset + bytes.size,
              isBinary = false,
              isJson = isJsonFile,
            )
          } ?: throw IllegalStateException("Could not open file stream.")
        }
      }

      result.fold(
        onSuccess = { doc ->
          rawLinesCache = doc.lines
          _uiState.update {
            it.copy(
              isLoading = false,
              content = doc,
              prettyJsonEnabled = false,
              monospace = ext != "txt" && ext != "md",
            )
          }
          recomputeMatches()
        },
        onFailure = { throwable ->
          if (byteOffset == 0L && _uiState.value.content == null) {
            loadedUri = null
          }
          _uiState.update {
            it.copy(
              isLoading = false,
              errorMessage = throwable.message ?: "Unable to read this text file.",
            )
          }
        },
      )
    }
  }

  fun toggleMonospace() {
    _uiState.update { it.copy(monospace = !it.monospace) }
  }

  fun toggleWordWrap() {
    _uiState.update { it.copy(wordWrap = !it.wordWrap) }
  }

  fun adjustFontSize(delta: Int) {
    _uiState.update { it.copy(fontSizeSp = (it.fontSizeSp + delta).coerceIn(11, 24)) }
  }

  fun toggleReaderTheme(currentlyDark: Boolean) {
    _uiState.update { state ->
      val next = when (state.forceDarkReader) {
        null -> !currentlyDark
        true -> false
        false -> null
      }
      state.copy(forceDarkReader = next)
    }
  }

  fun togglePrettyJson() {
    val current = _uiState.value.content ?: return
    if (!current.isJson || current.hasNextChunk) return
    prettyJsonJob?.cancel()
    val nextPretty = !_uiState.value.prettyJsonEnabled
    if (!nextPretty) {
      _uiState.update {
        it.copy(prettyJsonEnabled = false, content = current.copy(lines = rawLinesCache))
      }
      recomputeMatches()
      return
    }

    prettyJsonJob = viewModelScope.launch {
      val formattedLines = withContext(dispatchers.io) {
        val raw = rawLinesCache.joinToString("\n").trim()
        runCatching {
          when {
            raw.startsWith("{") -> JSONObject(raw).toString(2).lines()
            raw.startsWith("[") -> JSONArray(raw).toString(2).lines()
            else -> rawLinesCache
          }
        }.getOrDefault(rawLinesCache)
      }
      _uiState.update {
        it.copy(prettyJsonEnabled = true, content = current.copy(lines = formattedLines))
      }
      recomputeMatches()
    }
  }

  fun onSearchQueryChange(query: String) {
    _uiState.update { it.copy(searchQuery = query, activeMatchIndex = 0) }
    recomputeMatches()
  }

  fun stepMatch(delta: Int): Int? {
    val matches = _uiState.value.matchingLineIndices
    if (matches.isEmpty()) return null
    val next = (_uiState.value.activeMatchIndex + delta).mod(matches.size)
    _uiState.update { it.copy(activeMatchIndex = next) }
    return matches[next]
  }

  fun fullTextSnapshot(): String = _uiState.value.content?.lines?.joinToString("\n").orEmpty()

  private fun recomputeMatches() {
    val q = _uiState.value.searchQuery.trim()
    val lines = _uiState.value.content?.lines.orEmpty()
    if (q.isEmpty() || lines.isEmpty()) {
      _uiState.update { it.copy(matchingLineIndices = emptyList(), activeMatchIndex = 0) }
      return
    }
    val matched = buildList {
      lines.forEachIndexed { idx, line ->
        if (line.contains(q, ignoreCase = true)) add(idx)
      }
    }
    _uiState.update { it.copy(matchingLineIndices = matched, activeMatchIndex = 0) }
  }

  private fun detectCharsetAndBom(bytes: ByteArray): Pair<Charset, Int> {
    if (bytes.size >= 3 &&
      bytes[0] == 0xEF.toByte() &&
      bytes[1] == 0xBB.toByte() &&
      bytes[2] == 0xBF.toByte()
    ) {
      return Charsets.UTF_8 to 3
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
      return Charsets.UTF_16BE to 2
    }
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
      return Charsets.UTF_16LE to 2
    }
    return Charsets.UTF_8 to 0
  }

  private fun isBinaryContent(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    // Skip UTF-16 detection false positive
    val isUtf16 = bytes.size >= 2 && (
      (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) ||
        (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte())
      )
    if (isUtf16) return false

    val sampleLen = bytes.size.coerceAtMost(BINARY_SAMPLE_BYTES)
    var controlCount = 0
    for (i in 0 until sampleLen) {
      val b = bytes[i].toInt() and 0xFF
      if (b == 0) return true
      if (b < 32 && b != '\n'.code && b != '\r'.code && b != '\t'.code) {
        controlCount++
      }
    }
    return controlCount.toFloat() / sampleLen.toFloat() > 0.15f
  }
}
