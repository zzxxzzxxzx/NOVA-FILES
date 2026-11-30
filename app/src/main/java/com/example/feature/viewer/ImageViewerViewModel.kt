package com.example.feature.viewer

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.storage.BrowseEntry
import com.example.core.viewer.ImageMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ImageViewerViewModel(
  private val context: Context,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val _metadata = MutableStateFlow<Map<Uri, ImageMetadata>>(emptyMap())
  val metadata: StateFlow<Map<Uri, ImageMetadata>> = _metadata.asStateFlow()

  fun inspectDimensions(entry: BrowseEntry) {
    if (_metadata.value.containsKey(entry.uri)) return
    viewModelScope.launch {
      val info = withContext(dispatchers.io) {
        runCatching {
          val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          context.contentResolver.openInputStream(entry.uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
          }
          ImageMetadata(
            width = options.outWidth.coerceAtLeast(0),
            height = options.outHeight.coerceAtLeast(0),
            mimeType = options.outMimeType ?: entry.mimeType,
          )
        }.getOrDefault(ImageMetadata(mimeType = entry.mimeType))
      }
      _metadata.value = _metadata.value + (entry.uri to info)
    }
  }
}
