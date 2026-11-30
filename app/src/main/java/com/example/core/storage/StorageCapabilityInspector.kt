package com.example.core.storage

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import java.io.File
import java.util.UUID

interface StorageCapabilityInspector {
  fun inspectMountedVolumes(): List<StorageVolumeSummary>
  fun inspectPlatformCapabilities(persistedSafCount: Int, removableCount: Int): StorageCapabilitySnapshot
}

class AndroidStorageCapabilityInspector(
  private val context: Context,
  private val permissionManager: StoragePermissionManager,
) : StorageCapabilityInspector {

  override fun inspectMountedVolumes(): List<StorageVolumeSummary> {
    val storageManager = context.getSystemService(StorageManager::class.java)
    val statsManager = context.getSystemService(StorageStatsManager::class.java)
    val volumes = storageManager?.storageVolumes.orEmpty()
    val hasFullAccess = permissionManager.hasLiveFullStorageAccess()

    if (volumes.isEmpty()) {
      return listOf(fallbackInternalVolume(statsManager, hasFullAccess))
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

        val volumeUuid: UUID? = when {
          volume.isPrimary -> StorageManager.UUID_DEFAULT
          !volume.uuid.isNullOrBlank() -> runCatching { UUID.fromString(volume.uuid) }.getOrNull()
          else -> null
        }

        val (total, available) = readVolumeStorageStats(statsManager, volumeUuid, statsDir)
        val directVolReadable = statsDir != null && runCatching {
          statsDir.exists() && statsDir.canRead() && statsDir.listFiles() != null
        }.getOrDefault(false)

        val mechanism = when {
          volume.isPrimary && hasFullAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            StorageAccessMechanism.FULL_FILESYSTEM
          volume.isPrimary && hasFullAccess ->
            StorageAccessMechanism.LEGACY_COMPAT
          !volume.isPrimary && directVolReadable ->
            StorageAccessMechanism.FULL_FILESYSTEM
          volume.isPrimary ->
            StorageAccessMechanism.SCOPED_MEDIA_STORE
          else ->
            StorageAccessMechanism.DOCUMENT_FILE_TREE
        }

        StorageVolumeSummary(
          id = volume.uuid ?: if (volume.isPrimary) "primary" else "volume_$index",
          label = label,
          kind = kind,
          accessMechanism = mechanism,
          totalBytes = total,
          availableBytes = available,
          isRemovable = volume.isRemovable,
          isMounted = isMounted,
          rootUri = statsDir?.absolutePath,
        )
      }

    return summaries.ifEmpty { listOf(fallbackInternalVolume(statsManager, hasFullAccess)) }
  }

  override fun inspectPlatformCapabilities(
    persistedSafCount: Int,
    removableCount: Int,
  ): StorageCapabilitySnapshot {
    val apiLevel = Build.VERSION.SDK_INT
    val permSnap = permissionManager.refreshPermissionState()
    val permStatus = when (permSnap.state) {
      StoragePermissionState.ACCESS_GRANTED -> PermissionStatus.GRANTED
      StoragePermissionState.ACCESS_DENIED,
      StoragePermissionState.ACCESS_REVOKED -> PermissionStatus.DENIED
      StoragePermissionState.NOT_REQUESTED,
      StoragePermissionState.ACCESS_REQUIRED,
      StoragePermissionState.SETTINGS_OPENED -> PermissionStatus.NOT_REQUESTED
    }
    return StorageCapabilitySnapshot(
      apiLevel = apiLevel,
      scopedStorageEnforced = apiLevel >= Build.VERSION_CODES.Q,
      photoPickerAvailable = MediaStoreAccessContract.isPhotoPickerAvailable(context),
      safTreeAccessSupported = true,
      persistedSafTreeCount = persistedSafCount,
      removableVolumeCount = removableCount,
      leastPrivilegeStatus = permStatus,
    )
  }

  private fun fallbackInternalVolume(
    statsManager: StorageStatsManager?,
    hasFullAccess: Boolean,
  ): StorageVolumeSummary {
    val (total, available) = readVolumeStorageStats(
      statsManager = statsManager,
      uuid = StorageManager.UUID_DEFAULT,
      directory = Environment.getDataDirectory(),
    )
    return StorageVolumeSummary(
      id = "primary",
      label = "Internal Shared Storage",
      kind = StorageVolumeKind.INTERNAL_SHARED,
      accessMechanism = if (hasFullAccess) StorageAccessMechanism.FULL_FILESYSTEM else StorageAccessMechanism.SCOPED_MEDIA_STORE,
      totalBytes = total,
      availableBytes = available,
      isRemovable = false,
      isMounted = true,
    )
  }

  private fun readVolumeStorageStats(
    statsManager: StorageStatsManager?,
    uuid: UUID?,
    directory: File?,
  ): Pair<Long, Long> {
    if (statsManager != null && uuid != null) {
      val statsPair = runCatching {
        val total = statsManager.getTotalBytes(uuid)
        val free = statsManager.getFreeBytes(uuid)
        if (total > 0L) total to free.coerceAtLeast(0L) else null
      }.getOrNull()
      if (statsPair != null) return statsPair
    }
    return readStatFs(directory)
  }

  private fun readStatFs(directory: File?): Pair<Long, Long> {
    if (directory == null || !directory.exists()) return 0L to 0L
    return runCatching {
      val stat = StatFs(directory.path)
      stat.totalBytes to stat.availableBytes
    }.getOrDefault(0L to 0L)
  }
}
