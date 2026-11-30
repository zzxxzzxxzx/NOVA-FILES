package com.example.core.storage

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import java.io.File

interface StorageCapabilityInspector {
  fun inspectMountedVolumes(): List<StorageVolumeSummary>
  fun inspectPlatformCapabilities(persistedSafCount: Int, removableCount: Int): StorageCapabilitySnapshot
}

class AndroidStorageCapabilityInspector(
  private val context: Context,
) : StorageCapabilityInspector {

  override fun inspectMountedVolumes(): List<StorageVolumeSummary> {
    val storageManager = context.getSystemService(StorageManager::class.java)
    val volumes = storageManager?.storageVolumes.orEmpty()

    if (volumes.isEmpty()) {
      return listOf(fallbackInternalVolume())
    }

    val summaries =
      volumes.mapIndexedNotNull { index, volume ->
        val isMounted = volume.state == Environment.MEDIA_MOUNTED ||
          volume.state == Environment.MEDIA_MOUNTED_READ_ONLY
        val label = volume.getDescription(context).takeIf { it.isNotBlank() }
          ?: if (volume.isPrimary) "Internal Shared Storage" else "Removable Volume ${index + 1}"

        val kind =
          when {
            volume.isPrimary -> StorageVolumeKind.INTERNAL_SHARED
            volume.isRemovable -> StorageVolumeKind.REMOVABLE_SD
            else -> StorageVolumeKind.USB_OTG
          }

        val statsDir: File? =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            volume.directory
          } else if (volume.isPrimary) {
            Environment.getDataDirectory()
          } else {
            null
          }

        val (total, available) = readStatFs(statsDir)

        StorageVolumeSummary(
          id = volume.uuid ?: if (volume.isPrimary) "primary" else "volume_$index",
          label = label,
          kind = kind,
          accessMechanism =
            if (volume.isPrimary) {
              StorageAccessMechanism.SCOPED_MEDIA_STORE
            } else {
              StorageAccessMechanism.DOCUMENT_FILE_TREE
            },
          totalBytes = total,
          availableBytes = available,
          isRemovable = volume.isRemovable,
          isMounted = isMounted,
        )
      }

    return summaries.ifEmpty { listOf(fallbackInternalVolume()) }
  }

  override fun inspectPlatformCapabilities(
    persistedSafCount: Int,
    removableCount: Int,
  ): StorageCapabilitySnapshot {
    val apiLevel = Build.VERSION.SDK_INT
    return StorageCapabilitySnapshot(
      apiLevel = apiLevel,
      scopedStorageEnforced = apiLevel >= Build.VERSION_CODES.Q,
      photoPickerAvailable = MediaStoreAccessContract.isPhotoPickerAvailable(context),
      safTreeAccessSupported = true,
      persistedSafTreeCount = persistedSafCount,
      removableVolumeCount = removableCount,
      leastPrivilegeStatus = PermissionStatus.NOT_REQUIRED,
    )
  }

  private fun fallbackInternalVolume(): StorageVolumeSummary {
    val (total, available) = readStatFs(Environment.getDataDirectory())
    return StorageVolumeSummary(
      id = "primary",
      label = "Internal Shared Storage",
      kind = StorageVolumeKind.INTERNAL_SHARED,
      accessMechanism = StorageAccessMechanism.SCOPED_MEDIA_STORE,
      totalBytes = total,
      availableBytes = available,
      isRemovable = false,
      isMounted = true,
    )
  }

  private fun readStatFs(directory: File?): Pair<Long, Long> {
    if (directory == null || !directory.exists()) return 0L to 0L
    return runCatching {
      val stat = StatFs(directory.path)
      stat.totalBytes to stat.availableBytes
    }.getOrDefault(0L to 0L)
  }
}
