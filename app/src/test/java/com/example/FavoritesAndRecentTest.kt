package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.error.DefaultErrorHandler
import com.example.core.favorites.DataStoreFavoritesRepository
import com.example.core.favorites.DataStoreRecentFilesRepository
import com.example.core.favorites.EntryAvailabilityResolver
import com.example.core.favorites.PersistedEntryRecord
import com.example.core.favorites.toPersistedRecord
import com.example.core.storage.AndroidStorageCapabilityInspector
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.DefaultStorageFoundationRepository
import com.example.core.storage.FileOperationEngine
import com.example.core.storage.LocalPermittedStorageManager
import com.example.core.storage.SafTreeAccessManager
import com.example.core.storage.StoragePermissionManager
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FavoritesAndRecentTest {

  private lateinit var context: Context
  private lateinit var localManager: LocalPermittedStorageManager
  private lateinit var safManager: SafTreeAccessManager
  private lateinit var resolver: EntryAvailabilityResolver
  private lateinit var workspaceDir: File

  private val testDispatchers = object : DispatcherProvider {
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
    override val main: CoroutineDispatcher = Dispatchers.Main
  }

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    File(context.filesDir, "datastore").deleteRecursively()
    localManager = LocalPermittedStorageManager(context)
    safManager = SafTreeAccessManager(context)
    val permissionManager = StoragePermissionManager(context = context, liveGrantChecker = { false })
    val errorHandler = DefaultErrorHandler()
    val storageRepository = DefaultStorageFoundationRepository(
      inspector = AndroidStorageCapabilityInspector(context, permissionManager),
      safManager = safManager,
      localManager = localManager,
      permissionManager = permissionManager,
      fileOperationEngine = FileOperationEngine(context, safManager, localManager, testDispatchers),
      dispatchers = testDispatchers,
      errorHandler = errorHandler,
    )
    resolver = EntryAvailabilityResolver(
      context = context,
      safManager = safManager,
      localManager = localManager,
      storageRepository = storageRepository,
    )
    workspaceDir = File(localManager.getWorkspaceRoot(), "fav_recent_test").apply {
      deleteRecursively()
      mkdirs()
    }
  }

  private fun localEntry(file: File): BrowseEntry = BrowseEntry(
    uri = Uri.fromFile(file),
    name = file.name,
    isDirectory = file.isDirectory,
    sizeBytes = if (file.isDirectory) 0L else file.length(),
    lastModifiedMillis = file.lastModified(),
    mimeType = if (file.isDirectory) null else "text/plain",
    locationLabel = file.parentFile?.absolutePath ?: "",
    isSafDocument = false,
    localPath = file.absolutePath,
    canRead = true,
    canWrite = true,
  )

  @Test
  fun `favorites add toggle persist across repository re-instantiation and serialize cleanly`() = runTest {
    val fileA = File(workspaceDir, "notes.txt").apply { writeText("hello") }
    val folderB = File(workspaceDir, "projects").apply { mkdirs() }

    val entryA = localEntry(fileA)
    val entryB = localEntry(folderB)

    val repo1 = DataStoreFavoritesRepository(context, resolver, testDispatchers)
    repo1.awaitLoaded()
    assertFalse(repo1.isLoading.value)
    assertEquals(null, repo1.errorMessage.value)
    repo1.favorites.value.toList().forEach { repo1.removeFavoriteByKeyOrUri(it.canonicalKey) }

    assertTrue(repo1.addFavorite(entryA))
    assertFalse(repo1.addFavorite(entryA)) // duplicate prevented
    assertTrue(repo1.toggleFavorite(entryB)) // added folder
    assertEquals(2, repo1.favorites.value.size)
    assertTrue(repo1.isFavorite(entryA))
    assertTrue(repo1.isFavorite(entryB))

    // Verify JSON round-trip of persisted records
    val json = Json { ignoreUnknownKeys = true }
    val encoded = json.encodeToString(listOf(entryA.toPersistedRecord(1234L), entryB.toPersistedRecord(5678L)))
    val decoded = json.decodeFromString<List<PersistedEntryRecord>>(encoded)
    assertEquals(2, decoded.size)
    assertEquals("notes.txt", decoded[0].toBrowseEntry().name)
    assertTrue(decoded[1].toBrowseEntry().isDirectory)

    // Recreate repository against persisted DataStore
    val repo2 = DataStoreFavoritesRepository(context, resolver, testDispatchers)
    repo2.awaitLoaded()
    repo2.refreshAvailability()
    assertEquals(2, repo2.favorites.value.size)
    assertTrue(repo2.isFavorite(entryA))
    assertTrue(repo2.isFavorite(entryB))

    // Unpin fileA via toggle
    assertFalse(repo2.toggleFavorite(entryA))
    assertEquals(1, repo2.favorites.value.size)
    assertFalse(repo2.isFavorite(entryA))
    assertTrue(repo2.isFavorite(entryB))
  }

  @Test
  fun `favorites track rename move including folder descendants and unavailable deleted items`() = runTest {
    val folder = File(workspaceDir, "alpha").apply { mkdirs() }
    val nestedFile = File(folder, "child.txt").apply { writeText("nested") }
    val destRoot = File(workspaceDir, "archive_dir").apply { mkdirs() }

    val folderEntry = localEntry(folder)
    val childEntry = localEntry(nestedFile)

    val repo = DataStoreFavoritesRepository(context, resolver, testDispatchers)
    repo.awaitLoaded()
    repo.favorites.value.toList().forEach { repo.removeFavoriteByKeyOrUri(it.canonicalKey) }
    repo.addFavorites(listOf(folderEntry, childEntry))
    assertEquals(2, repo.favorites.value.size)

    // Rename folder alpha -> beta on disk and notify repo
    val renamedFolder = File(workspaceDir, "beta")
    assertTrue(folder.renameTo(renamedFolder))
    repo.onEntryRenamed(folderEntry, "beta")

    val afterRenameFolder = repo.favorites.value.first { it.entry.isDirectory }
    val afterRenameChild = repo.favorites.value.first { !it.entry.isDirectory }
    assertEquals("beta", afterRenameFolder.entry.name)
    assertEquals(renamedFolder.absolutePath, afterRenameFolder.entry.localPath)
    assertTrue(afterRenameFolder.isAvailable)
    assertEquals(File(renamedFolder, "child.txt").absolutePath, afterRenameChild.entry.localPath)
    assertTrue(afterRenameChild.isAvailable)

    // Move renamed folder beta -> archive_dir/beta on disk and notify repo
    val movedFolder = File(destRoot, "beta")
    assertTrue(renamedFolder.renameTo(movedFolder))
    val destLocation = BrowseLocation.LocalFolder(
      path = destRoot.absolutePath,
      rootPath = localManager.getWorkspaceRoot().absolutePath,
      title = destRoot.name,
    )
    repo.onEntriesMoved(listOf(afterRenameFolder.entry), destLocation)

    val afterMoveFolder = repo.favorites.value.first { it.entry.isDirectory }
    val afterMoveChild = repo.favorites.value.first { !it.entry.isDirectory }
    assertEquals(movedFolder.absolutePath, afterMoveFolder.entry.localPath)
    assertEquals(File(movedFolder, "child.txt").absolutePath, afterMoveChild.entry.localPath)
    assertTrue(afterMoveChild.isAvailable)

    // Delete child file on disk -> refreshAvailability marks unavailable; cleanup removes only unavailable
    val movedChildFile = File(movedFolder, "child.txt")
    assertTrue(movedChildFile.delete())
    repo.refreshAvailability()

    val unavailableChild = repo.favorites.value.first { !it.entry.isDirectory }
    assertFalse(unavailableChild.isAvailable)
    val removedCount = repo.removeUnavailableFavorites()
    assertEquals(1, removedCount)
    assertEquals(1, repo.favorites.value.size)
    assertTrue(repo.favorites.value.first().entry.isDirectory)
  }

  @Test
  fun `recent files record opened files only deduplicate bump order and support clear history`() = runTest {
    val folder = File(workspaceDir, "dir_only").apply { mkdirs() }
    val file1 = File(workspaceDir, "first.pdf").apply { writeText("pdf1") }
    val file2 = File(workspaceDir, "second.txt").apply { writeText("txt2") }

    val repo = DataStoreRecentFilesRepository(context, resolver, testDispatchers)
    repo.awaitLoaded()
    repo.clearHistory()

    // Directories must be ignored in Recent Files
    repo.recordOpened(localEntry(folder), openedAtMillis = 1_000L)
    assertTrue(repo.recentFiles.value.isEmpty())

    // Record file1 then file2
    repo.recordOpened(localEntry(file1), openedAtMillis = 2_000L)
    repo.recordOpened(localEntry(file2), openedAtMillis = 3_000L)
    assertEquals(listOf("second.txt", "first.pdf"), repo.recentFiles.value.map { it.entry.name })

    // Reopen file1 with newer timestamp -> deduplicated & moved to top
    repo.recordOpened(localEntry(file1), openedAtMillis = 4_000L)
    assertEquals(2, repo.recentFiles.value.size)
    assertEquals(listOf("first.pdf", "second.txt"), repo.recentFiles.value.map { it.entry.name })
    assertEquals(4_000L, repo.recentFiles.value.first().lastOpenedAtMillis)

    // Verify persisted state via a new repository instance
    val repoReloaded = DataStoreRecentFilesRepository(context, resolver, testDispatchers)
    repoReloaded.awaitLoaded()
    repoReloaded.refreshAvailability()
    assertEquals(listOf("first.pdf", "second.txt"), repoReloaded.recentFiles.value.map { it.entry.name })

    // Delete file2 -> marked unavailable
    assertTrue(file2.delete())
    repoReloaded.refreshAvailability()
    assertTrue(repoReloaded.recentFiles.value[0].isAvailable)
    assertFalse(repoReloaded.recentFiles.value[1].isAvailable)

    // Remove individual recent item & clear history
    repoReloaded.removeRecent(repoReloaded.recentFiles.value[0].entry)
    assertEquals(1, repoReloaded.recentFiles.value.size)
    repoReloaded.clearHistory()
    assertTrue(repoReloaded.recentFiles.value.isEmpty())
  }
}
