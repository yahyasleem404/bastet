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

    // Timing state is confined to the player's application thread.
    private var pendingListen: Listen? = null
    private var pendingMs = 0L
    private var lastFlush = lastTick

    // Database row state is confined to the writer thread.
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
        val passed = (now - lastTick).coerceAtLeast(0L)
        lastTick = now

        val item = player.currentMediaItem
        val id = item?.mediaId?.toLongOrNull()
        if (player.isPlaying && item != null && id != null) {
            val data = item.mediaMetadata
            val listen = Listen(
                id, data.title?.toString().orEmpty(),
                (data.albumArtist ?: data.artist)?.toString().orEmpty(),
                data.albumTitle?.toString().orEmpty(), System.currentTimeMillis(), 0,
            )

            if (pendingListen?.trackId != id) {
                flushPending()
                writer.execute {
                    row = -1L
                    heard = 0L
                }
                pendingListen = listen
            }
            pendingMs += passed.coerceAtMost(2000L)
        }

        if (pendingMs >= 15_000L || now - lastFlush >= 15_000L) {
            flushPending()
        }
    }

    /** Queue one database update for the accumulated interval, never one per second. */
    private fun flushPending() {
        val listen = pendingListen
        val elapsed = pendingMs
        if (listen != null && elapsed > 0L) {
            writer.execute {
                if (row < 0L) {
                    row = db.add(listen)
                    heard = 0L
                }
                if (row >= 0L) {
                    heard += elapsed
                    db.setTime(row, heard)
                }
            }
        }
        pendingMs = 0L
        lastFlush = SystemClock.elapsedRealtime()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        flushPending()
        pendingListen = null
        writer.execute {
            row = -1L
            heard = 0L
        }
        lastTick = SystemClock.elapsedRealtime()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (!isPlaying) {
            flushPending()
        } else {
            lastTick = SystemClock.elapsedRealtime()
        }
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
        flushPending()
        player.removeListener(this)
        writer.shutdown()
    }
}
