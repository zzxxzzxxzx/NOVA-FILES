package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.dispatchers.DispatcherProvider
import com.example.core.result.NovaResult
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.FileOperationEngine
import com.example.core.storage.LocalPermittedStorageManager
import com.example.core.storage.SafTreeAccessManager
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FileOperationEngineTest {

  private val testDispatchers = object : DispatcherProvider {
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
    override val main: CoroutineDispatcher = Dispatchers.Main
  }

  @Test
  fun `copy progress counts each copied byte once`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localManager = LocalPermittedStorageManager(context)
    val root = File(localManager.getWorkspaceRoot(), "copy_progress_test").apply {
      deleteRecursively()
      mkdirs()
    }
    try {
      val source = File(root, "source.bin").apply { writeBytes(ByteArray(96 * 1024) { it.toByte() }) }
      val destinationDir = File(root, "destination").apply { mkdirs() }
      val entry = BrowseEntry(
        uri = Uri.fromFile(source),
        name = source.name,
        isDirectory = false,
        // Keep the test independent of Robolectric's virtual StatFs implementation.
        // The file still contains data, so the callback accounting is fully exercised.
        sizeBytes = 0L,
        lastModifiedMillis = source.lastModified(),
        mimeType = "application/octet-stream",
        locationLabel = root.absolutePath,
        localPath = source.absolutePath,
        canRead = true,
        canWrite = true,
      )
      val destination = BrowseLocation.LocalFolder(
        path = destinationDir.absolutePath,
        rootPath = root.absolutePath,
        title = destinationDir.name,
      )
      val progress = mutableListOf<Long>()
      val engine = FileOperationEngine(context, SafTreeAccessManager(context), localManager, testDispatchers)

      val result = engine.copy(listOf(entry), destination) { progress += it.bytesProcessed }

      assertTrue(result is NovaResult.Success)
      assertTrue(File(destinationDir, source.name).exists())
      assertEquals(source.length(), progress.maxOrNull())
    } finally {
      root.deleteRecursively()
    }
  }
}
