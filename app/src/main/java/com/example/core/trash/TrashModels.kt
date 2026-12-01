package com.example.core.trash

import android.content.IntentSender
import com.example.core.favorites.PersistedEntryRecord
import com.example.core.storage.BrowseEntry
import kotlinx.serialization.Serializable

@Serializable
enum class TrashBackend {
  LOCAL_VAULT,
  SAF_VAULT,
  MEDIA_STORE_NATIVE,
}

enum class TrashSortOrder(val label: String) {
  DELETED_DESC("Deleted (Newest)"),
  DELETED_ASC("Deleted (Oldest)"),
  NAME_ASC("Name (A–Z)"),
  NAME_DESC("Name (Z–A)"),
  SIZE_DESC("Size (Largest)"),
  SIZE_ASC("Size (Smallest)"),
}

enum class RestoreConflictResolution {
  RENAME,
  REPLACE,
  CANCEL,
}

@Serializable
data class TrashRecord(
  val id: String,
  val backend: TrashBackend,
  val originalEntry: PersistedEntryRecord,
  val vaultDirName: String? = null,
  val payloadName: String? = null,
  val mediaStoreUriString: String? = null,
  val originalParentPath: String? = null,
  val originalParentUriString: String? = null,
  val originalTreeUriString: String? = null,
  val originalLocationLabel: String = "",
  val trashedAtMillis: Long,
  val totalSizeBytes: Long,
  val itemCount: Int = 1,
  val supportsSafMove: Boolean = false,
)

data class TrashItem(
  val id: String,
  val record: TrashRecord,
  val entry: BrowseEntry,
  val backend: TrashBackend,
  val originalLocation: String,
  val trashedAtMillis: Long,
  val totalSizeBytes: Long,
  val itemCount: Int,
  val isMediaStoreNative: Boolean,
)

data class UnsupportedTrashCandidate(
  val entry: BrowseEntry,
  val reason: String,
)

data class MoveToTrashOutcome(
  val trashedEntries: List<BrowseEntry> = emptyList(),
  val mediaStoreConsentIntent: IntentSender? = null,
  val mediaStorePendingEntries: List<BrowseEntry> = emptyList(),
  val unsupportedCandidates: List<UnsupportedTrashCandidate> = emptyList(),
  val failedMessages: List<String> = emptyList(),
) {
  val trashedCount: Int get() = trashedEntries.size
}

data class RestoreConflict(
  val item: TrashItem,
  val targetName: String,
  val destinationLabel: String,
)

data class MissingRestoreParent(
  val item: TrashItem,
  val missingLocation: String,
)

data class RestoreOutcome(
  val restoredItems: List<TrashItem> = emptyList(),
  val restoredEntries: List<BrowseEntry> = emptyList(),
  val conflicts: List<RestoreConflict> = emptyList(),
  val missingParents: List<MissingRestoreParent> = emptyList(),
  val mediaStoreConsentIntent: IntentSender? = null,
  val mediaStorePendingItems: List<TrashItem> = emptyList(),
  val failedReasons: List<String> = emptyList(),
) {
  val restoredCount: Int get() = restoredItems.size
}

data class PermanentDeleteOutcome(
  val deletedItems: List<TrashItem> = emptyList(),
  val mediaStoreConsentIntent: IntentSender? = null,
  val mediaStorePendingItems: List<TrashItem> = emptyList(),
  val failedReasons: List<String> = emptyList(),
) {
  val deletedCount: Int get() = deletedItems.size
}
