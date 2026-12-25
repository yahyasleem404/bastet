package io.github.yahyasleem404.bastet

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import org.json.JSONArray
import org.json.JSONObject

data class SavedPlayback(
    val items: List<MediaItem>,
    val currentIndex: Int,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: Int,
)

class PlaybackStateStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("bastet_playback", Context.MODE_PRIVATE)

    fun read(): SavedPlayback? = runCatching {
        val root = preferences.getString(KEY_STATE, null)?.let(::JSONObject) ?: return null
        val source = root.getJSONArray("items")
        val items = buildList {
            for (index in 0 until source.length()) {
                decodeItem(source.optJSONObject(index))?.let(::add)
            }
        }
        if (items.isEmpty()) return null
        SavedPlayback(
            items = items,
            currentIndex = root.optInt("currentIndex", 0).coerceIn(items.indices),
            positionMs = root.optLong("positionMs", 0L).coerceAtLeast(0L),
            shuffleEnabled = root.optBoolean("shuffleEnabled", false),
            repeatMode = root.optInt("repeatMode", Player.REPEAT_MODE_OFF)
                .coerceIn(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL),
        )
    }.getOrNull()

    fun restoreInto(player: Player): Boolean {
        val saved = read() ?: return false
        return runCatching {
            player.setMediaItems(saved.items, saved.currentIndex, saved.positionMs)
            player.shuffleModeEnabled = saved.shuffleEnabled
            player.repeatMode = saved.repeatMode
            player.prepare()
            player.pause()
            preferences.edit().remove(KEY_PENDING_RESTORE).remove(KEY_PENDING_CLEAR).apply()
            true
        }.getOrDefault(false)
    }

    fun clear() {
        preferences.edit().remove(KEY_STATE).remove(KEY_PENDING_RESTORE)
            .putBoolean(KEY_PENDING_CLEAR, true).commit()
    }

    private fun applyPendingRestore(player: Player): Boolean {
        if (!preferences.getBoolean(KEY_PENDING_RESTORE, false)) return false
        val saved = read()
        // Clear first so Player callbacks cannot recursively apply the same restore.
        preferences.edit().remove(KEY_PENDING_RESTORE).commit()
        if (saved == null) return false
        return runCatching {
            player.setMediaItems(saved.items, saved.currentIndex, saved.positionMs)
            player.shuffleModeEnabled = saved.shuffleEnabled
            player.repeatMode = saved.repeatMode
            player.prepare()
            player.pause()
            true
        }.getOrDefault(false)
    }

    fun save(player: Player, synchronous: Boolean = false) {
        if (preferences.getBoolean(KEY_PENDING_CLEAR, false)) {
            preferences.edit().remove(KEY_PENDING_CLEAR).commit()
            player.clearMediaItems()
            return
        }
        if (applyPendingRestore(player)) return
        val editor = preferences.edit()
        if (player.mediaItemCount == 0) {
            editor.remove(KEY_STATE)
        } else {
            val items = JSONArray()
            for (index in 0 until player.mediaItemCount) {
                encodeItem(player.getMediaItemAt(index))?.let(items::put)
            }
            if (items.length() == 0) {
                editor.remove(KEY_STATE)
            } else {
                val currentIndex = player.currentMediaItemIndex.coerceIn(0, items.length() - 1)
                val position = player.currentPosition.coerceAtLeast(0L)
                val root = JSONObject()
                    .put("version", 1)
                    .put("items", items)
                    .put("currentIndex", currentIndex)
                    .put("positionMs", position)
                    .put("shuffleEnabled", player.shuffleModeEnabled)
                    .put("repeatMode", player.repeatMode)
                editor.putString(KEY_STATE, root.toString())
            }
        }
        if (synchronous) editor.commit() else editor.apply()
    }

    /** Returns the last saved queue and position in the portable backup. */
    fun exportJson(): JSONObject? = runCatching {
        preferences.getString(KEY_STATE, null)?.let(::JSONObject)
    }.getOrNull()

    /** Restores a validated queue snapshot without starting playback. */
    fun importJson(json: JSONObject): Boolean = runCatching {
        require(isValidExport(json))
        val itemsJson = json.getJSONArray("items")
        val decoded = (0 until itemsJson.length()).mapNotNull {
            decodeItem(itemsJson.optJSONObject(it))
        }
        require(decoded.isNotEmpty())
        preferences.edit().putString(KEY_STATE, json.toString())
            .remove(KEY_PENDING_CLEAR).putBoolean(KEY_PENDING_RESTORE, true).commit()
    }.getOrDefault(false)

    private fun encodeItem(item: MediaItem): JSONObject? {
        val uri = item.localConfiguration?.uri ?: item.requestMetadata.mediaUri ?: return null
        val metadata = item.mediaMetadata
        val extras = JSONObject()
        metadata.extras?.keySet()?.forEach { key ->
            when (val value = metadata.extras?.get(key)) {
                is String, is Boolean, is Int, is Long, is Float, is Double ->
                    extras.put(key, value)
            }
        }
        return JSONObject()
            .put("mediaId", item.mediaId)
            .put("uri", uri.toString())
            .put("title", metadata.title?.toString().orEmpty())
            .put("artist", metadata.artist?.toString().orEmpty())
            .put("albumTitle", metadata.albumTitle?.toString().orEmpty())
            .put("albumArtist", metadata.albumArtist?.toString().orEmpty())
            .put("displayTitle", metadata.displayTitle?.toString().orEmpty())
            .put("subtitle", metadata.subtitle?.toString().orEmpty())
            .put("description", metadata.description?.toString().orEmpty())
            .put("artworkUri", metadata.artworkUri?.toString().orEmpty())
            .put("extras", extras)
    }

    private fun decodeItem(json: JSONObject?): MediaItem? {
        if (json == null) return null
        val uri = json.optString("uri").takeIf { it.isNotBlank() }?.let(Uri::parse) ?: return null
        val extrasJson = json.optJSONObject("extras") ?: JSONObject()
        val extras = Bundle()
        extrasJson.keys().forEach { key ->
            when (val value = extrasJson.opt(key)) {
                is String -> extras.putString(key, value)
                is Boolean -> extras.putBoolean(key, value)
                is Int -> extras.putInt(key, value)
                is Long -> extras.putLong(key, value)
                is Double -> extras.putDouble(key, value)
                is Float -> extras.putFloat(key, value)
            }
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(json.optString("title").takeIf { it.isNotBlank() })
            .setArtist(json.optString("artist").takeIf { it.isNotBlank() })
            .setAlbumTitle(json.optString("albumTitle").takeIf { it.isNotBlank() })
            .setAlbumArtist(json.optString("albumArtist").takeIf { it.isNotBlank() })
            .setDisplayTitle(json.optString("displayTitle").takeIf { it.isNotBlank() })
            .setSubtitle(json.optString("subtitle").takeIf { it.isNotBlank() })
            .setDescription(json.optString("description").takeIf { it.isNotBlank() })
            .setArtworkUri(json.optString("artworkUri").takeIf { it.isNotBlank() }?.let(Uri::parse))
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(json.optString("mediaId"))
            .setUri(uri)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(metadata)
            .build()
    }

    companion object {
        private const val KEY_STATE = "saved_playback_state"
        private const val KEY_PENDING_RESTORE = "pending_playback_restore"
        private const val KEY_PENDING_CLEAR = "pending_playback_clear"

        fun isValidExport(json: JSONObject): Boolean = runCatching {
            val items = json.getJSONArray("items")
            require(items.length() > 0)
            require(json.optInt("currentIndex", 0) in 0 until items.length())
            require(json.optLong("positionMs", -1L) >= 0L)
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                require(item.optString("uri").isNotBlank())
            }
            true
        }.getOrDefault(false)
    }
}
