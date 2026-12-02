package com.example.feature.viewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.viewer.PdfDocumentMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class PdfViewerUiState(
  val isLoading: Boolean = true,
  val pageCount: Int = 0,
  val metadata: PdfDocumentMetadata? = null,
  val errorMessage: String? = null,
  val searchQuery: String = "",
  val isSearching: Boolean = false,
  val searchSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM,
  val matchingPages: List<Int> = emptyList(),
  val activeMatchIndex: Int = 0,
)

class PdfViewerViewModel(
  context: Context,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val appContext = context.applicationContext
  private val renderMutex = Mutex()
  private var fileDescriptor: ParcelFileDescriptor? = null
  private var pdfRenderer: PdfRenderer? = null
  private var loadedUri: Uri? = null
  private var openJob: Job? = null
  private var searchJob: Job? = null

  // Bounded LRU cache of up to 5 rendered pages so large PDFs never exhaust memory.
  // Bitmaps are NOT eagerly recycled on eviction because Compose may still draw a cached frame.
  private val pageCache = LruCache<String, Bitmap>(5)

  private val _uiState = MutableStateFlow(PdfViewerUiState())
  val uiState: StateFlow<PdfViewerUiState> = _uiState.asStateFlow()

  fun openPdf(uri: Uri) {
    if (loadedUri == uri && pdfRenderer != null) return
    loadedUri = uri
    openJob?.cancel()
    searchJob?.cancel()
    openJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoading = true,
          errorMessage = null,
          matchingPages = emptyList(),
          activeMatchIndex = 0,
          isSearching = false,
        )
      }
      val result = withContext(dispatchers.io) {
        renderMutex.withLock {
          closeInternal()
          runCatching {
            val pfd = appContext.contentResolver.openFileDescriptor(uri, "r")
              ?: throw IllegalStateException("Cannot open PDF file descriptor.")
            val renderer = PdfRenderer(pfd)
            fileDescriptor = pfd
            pdfRenderer = renderer
            val formLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
              when (renderer.pdfFormType) {
                PdfRenderer.PDF_FORM_TYPE_ACRO_FORM -> "AcroForm"
                PdfRenderer.PDF_FORM_TYPE_XFA_FULL -> "XFA Form"
                else -> "Standard PDF"
              }
            } else {
              null
            }
            PdfDocumentMetadata(
              pageCount = renderer.pageCount,
              isLinearized = null,
              formTypeLabel = formLabel,
            )
          }
        }
      }
      if (loadedUri != uri) return@launch
      result.fold(
        onSuccess = { meta ->
          _uiState.update {
            it.copy(
              isLoading = false,
              pageCount = meta.pageCount,
              metadata = meta,
              errorMessage = if (meta.pageCount == 0) "This PDF document has no renderable pages." else null,
            )
          }
        },
        onFailure = { throwable ->
          loadedUri = null
          val msg = when (throwable) {
            is SecurityException -> "This PDF is password-protected or access was denied."
            else -> throwable.message ?: "This PDF document cannot be rendered."
          }
          _uiState.update {
            it.copy(isLoading = false, pageCount = 0, errorMessage = msg)
          }
        },
      )
    }
  }

  suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(dispatchers.io) {
    val clampedWidth = targetWidthPx.coerceIn(320, 1800)
    val cacheKey = "${pageIndex}_$clampedWidth"
    pageCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

    renderMutex.withLock {
      pageCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withLock it }
      val renderer = pdfRenderer ?: return@withLock null
      if (pageIndex !in 0 until renderer.pageCount) return@withLock null

      runCatching {
        renderer.openPage(pageIndex).use { page ->
          val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
          val bitmapHeight = (clampedWidth * aspect).toInt().coerceIn(200, 2800)
          val bitmap = Bitmap.createBitmap(clampedWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
          bitmap.eraseColor(Color.WHITE)
          page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          pageCache.put(cacheKey, bitmap)
          bitmap
        }
      }.getOrNull()
    }
  }

  fun searchText(query: String) {
    val trimmed = query.trim()
    searchJob?.cancel()
    _uiState.update { it.copy(searchQuery = query) }
    if (trimmed.isEmpty()) {
      _uiState.update { it.copy(matchingPages = emptyList(), activeMatchIndex = 0, isSearching = false) }
      return
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return

    searchJob = viewModelScope.launch {
      _uiState.update { it.copy(isSearching = true) }
      val matches = withContext(dispatchers.io) {
        renderMutex.withLock {
          val renderer = pdfRenderer ?: return@withLock emptyList()
          val found = mutableListOf<Int>()
          for (i in 0 until renderer.pageCount) {
            val hasMatch = runCatching {
              renderer.openPage(i).use { page ->
                page.searchText(trimmed).isNotEmpty()
              }
            }.getOrDefault(false)
            if (hasMatch) found.add(i)
          }
          found
        }
      }
      _uiState.update {
        it.copy(
          isSearching = false,
          matchingPages = matches,
          activeMatchIndex = 0,
        )
      }
    }
  }

  fun stepMatch(delta: Int): Int? {
    val matches = _uiState.value.matchingPages
    if (matches.isEmpty()) return null
    val next = (_uiState.value.activeMatchIndex + delta).mod(matches.size)
    _uiState.update { it.copy(activeMatchIndex = next) }
    return matches[next]
  }

  private fun closeInternal() {
    pageCache.evictAll()
    runCatching { pdfRenderer?.close() }
    pdfRenderer = null
    runCatching { fileDescriptor?.close() }
    fileDescriptor = null
  }

  override fun onCleared() {
    CoroutineScope(NonCancellable + dispatchers.io).launch {
      renderMutex.withLock { closeInternal() }
    }
    super.onCleared()
  }
}
