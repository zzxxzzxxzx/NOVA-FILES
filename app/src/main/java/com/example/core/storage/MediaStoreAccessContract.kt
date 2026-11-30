package com.example.core.storage

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts

/**
 * Defines least-privilege MediaStore collection URIs and Photo Picker compatibility contracts.
 */
object MediaStoreAccessContract {

  data class CollectionSpec(
    val category: MediaCategory,
    val contentUri: Uri?,
    val usesPhotoPickerRecommended: Boolean,
  )

  fun isPhotoPickerAvailable(context: Context): Boolean {
    return ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)
  }

  fun collectionFor(category: MediaCategory): CollectionSpec {
    val volumeName =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.VOLUME_EXTERNAL
      } else {
        "external"
      }
    val uri =
      when (category) {
        MediaCategory.IMAGES -> MediaStore.Images.Media.getContentUri(volumeName)
        MediaCategory.VIDEO -> MediaStore.Video.Media.getContentUri(volumeName)
        MediaCategory.AUDIO -> MediaStore.Audio.Media.getContentUri(volumeName)
        MediaCategory.DOCUMENTS,
        MediaCategory.APK_FILES,
        MediaCategory.ARCHIVES,
        MediaCategory.LARGE_FILES,
        MediaCategory.RECENTLY_ADDED -> MediaStore.Files.getContentUri(volumeName)
      }
    val preferPhotoPicker = category == MediaCategory.IMAGES || category == MediaCategory.VIDEO
    return CollectionSpec(
      category = category,
      contentUri = uri,
      usesPhotoPickerRecommended = preferPhotoPicker,
    )
  }
}
