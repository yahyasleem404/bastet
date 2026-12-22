package io.github.yahyasleem404.bastet

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.util.concurrent.Executors

/** Runs inside the playback service: records listening time and carries out the sleep timer. */
class Tracker(context: Context, private val player: ExoPlayer) : Player.Listener {
    private val db = StatsDb.get(context)
    private val handler = Handler(Looper.getMainLooper())
    private val writer = Executors.newSingleThreadExecutor()
    private var lastTick = SystemClock.elapsedRealtime()

    // Only touched on the writer thread.
    private var row = -1L
    private var heard = 0L

    private val tick = object : Runnable {
        override fun run() {
            record()
            sleep()
            handler.postDelayed(this, 1000)
        }
    }

    init {
        player.addListener(this)
        handler.post(tick)
    }

    private fun record() {
        val now = SystemClock.elapsedRealtime()
        val passed = now - lastTick
        lastTick = now
        val item = player.currentMediaItem ?: return
        val id = item.mediaId.toLongOrNull() ?: return
        if (!player.isPlaying) return
        val data = item.mediaMetadata
        val listen = Listen(
            id, data.title?.toString().orEmpty(),
            (data.albumArtist ?: data.artist)?.toString().orEmpty(),
            data.albumTitle?.toString().orEmpty(), System.currentTimeMillis(), 0,
        )
        writer.execute {
            if (row < 0) {
                heard = 0
                row = db.add(listen)
            }
            heard += passed.coerceAtMost(2000)
            db.setTime(row, heard)
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        writer.execute { row = -1 }
    }

    private fun albumAt(index: Int) =
        player.getMediaItemAt(index).mediaMetadata.albumTitle?.toString()

    private fun sleep() {
        val lastOfAlbum = player.mediaItemCount > 0 && player.nextMediaItemIndex.let { next ->
            next < 0 || albumAt(next) != albumAt(player.currentMediaItemIndex)
        }
        if (SleepTimer.mode == SleepMode.MINUTES && SystemClock.elapsedRealtime() >= SleepTimer.endsAt) {
            player.pause()
            SleepTimer.set(SleepMode.OFF)
        }
        player.pauseAtEndOfMediaItems =
            SleepTimer.mode == SleepMode.SONG || (SleepTimer.mode == SleepMode.ALBUM && lastOfAlbum)
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
            SleepTimer.set(SleepMode.OFF)
        }
    }

    fun release() {
        handler.removeCallbacks(tick)
        player.removeListener(this)
        writer.shutdown()
    }
}
