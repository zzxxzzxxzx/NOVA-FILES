package com.example.core.viewer

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.dispatchers.DispatcherProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val Context.playbackPositionStore by preferencesDataStore(name = "nova_playback_positions")

/**
 * Persists recent video playback positions keyed by URI string so reopening a video resumes smoothly.
 */
class PlaybackPositionRepository(
  private val context: Context,
  private val dispatchers: DispatcherProvider,
) {
  private val positionsKey = stringPreferencesKey("video_positions_json")
  private val maxStoredEntries = 100

  suspend fun getPosition(uriString: String): Long = withContext(dispatchers.io) {
    runCatching {
      val raw = context.playbackPositionStore.data.first()[positionsKey] ?: return@withContext 0L
      val json = JSONObject(raw)
      json.optLong(uriString, 0L).coerceAtLeast(0L)
    }.getOrDefault(0L)
  }

  suspend fun savePosition(uriString: String, positionMs: Long, durationMs: Long) {
    withContext(dispatchers.io) {
      runCatching {
        context.playbackPositionStore.edit { prefs ->
          val raw = prefs[positionsKey]
          val json = if (raw.isNullOrBlank()) JSONObject() else runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
          val nearEnd = durationMs > 0L && positionMs >= (durationMs - 2_000L)
          if (nearEnd || positionMs < 1_500L) {
            json.remove(uriString)
          } else {
            json.put(uriString, positionMs)
          }
          // Trim oldest keys if exceeding capacity
          while (json.length() > maxStoredEntries) {
            val firstKey = json.keys().next()
            json.remove(firstKey)
          }
          prefs[positionsKey] = json.toString()
        }
      }
    }
  }
}
