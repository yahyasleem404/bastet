package io.github.yahyasleem404.bastet

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executors

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var artLoader: ArtLoader? = null
    private var tracker: Tracker? = null
    private lateinit var playbackStateStore: PlaybackStateStore
    private lateinit var podcastStore: PodcastStore
    private val podcastProgressWriter = Executors.newSingleThreadExecutor()
    private val stateHandler = Handler(Looper.getMainLooper())
    private var stateSaver: Runnable? = null

    companion object {
        /** The audio session that equalizers attach to. */
        var audioSession = 0
            private set
        private const val STATE_SAVE_INTERVAL_MS = 5_000L
    }

    /** Lets the phone's sound effects know when this player opens or closes its audio. */
    private fun announce(action: String) = sendBroadcast(
        Intent(action)
            .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSession)
            .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
    )

    override fun onCreate() {
        super.onCreate()
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        // Float output keeps the full detail of 24-bit files.
        val renderers = DefaultRenderersFactory(this).setEnableAudioFloatOutput(true)
        val player = ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        playbackStateStore = PlaybackStateStore(this)
        podcastStore = PodcastStore(this)
        // Rebuild the last playlist while paused. A headset Play event can then
        // resume it even when Android has recreated this service from scratch.
        playbackStateStore.restoreInto(player)

        val prefs = getSharedPreferences("bastet", MODE_PRIVATE)
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val id = mediaItem?.mediaId?.toLongOrNull() ?: return
                prefs.edit().putLong("lastTrack", id).putLong("at_$id", System.currentTimeMillis()).apply()
            }

            override fun onEvents(player: Player, events: Player.Events) {
                // Progress ticks are not timeline or queue events. Avoid serializing the
                // entire queue on every position update; the periodic saver and onDestroy
                // retain reliable restoration without repeating disk work.
                if (
                    events.contains(Player.EVENT_TIMELINE_CHANGED) ||
                    events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
                    events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) ||
                    events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) ||
                    events.contains(Player.EVENT_POSITION_DISCONTINUITY)
                ) {
                    savePlaybackSnapshot(player)
                }
            }
        })
        stateSaver = object : Runnable {
            override fun run() {
                savePlaybackSnapshot(player)
                stateHandler.postDelayed(this, STATE_SAVE_INTERVAL_MS)
            }
        }.also { stateHandler.postDelayed(it, STATE_SAVE_INTERVAL_MS) }

        tracker = Tracker(this, player)
        audioSession = Util.generateAudioSessionIdV21(this)
        player.audioSessionId = audioSession
        announce(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
        val art = ArtLoader(this).also { artLoader = it }
        // Tapping the notification opens the now-playing screen.
        val openPlayer = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).putExtra(MainActivity.OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setBitmapLoader(art)
            .setSessionActivity(openPlayer)
            .setCallback(object : MediaSession.Callback {
                @OptIn(UnstableApi::class)
                override fun onConnect(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): MediaSession.ConnectionResult {
                    // The app's own MediaController needs playlist-editing commands for
                    // queue insertion, removal, and reordering. Keep external controllers
                    // on Media3's normal default command set.
                    val result = MediaSession.ConnectionResult.AcceptedResultBuilder(mediaSession)
                    if (controller.packageName == packageName) {
                        // Keep transport controls available even when the controller
                        // connects before a playlist exists.
                        val commands = Player.Commands.Builder()
                            .addAll(mediaSession.player.availableCommands)
                            .add(Player.COMMAND_CHANGE_MEDIA_ITEMS)
                            .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                            .add(Player.COMMAND_SEEK_TO_DEFAULT_POSITION)
                            .add(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
                            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                            .add(Player.COMMAND_SEEK_TO_NEXT)
                            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                            .build()
                        result.setAvailablePlayerCommands(commands)
                    }
                    return result.build()
                }

                @OptIn(UnstableApi::class)
                override fun onPlaybackResumption(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val saved = playbackStateStore.read()
                        ?: return Futures.immediateFailedFuture(IllegalStateException("No saved playback queue"))
                    return Futures.immediateFuture(
                        MediaSession.MediaItemsWithStartPosition(
                            saved.items,
                            saved.currentIndex,
                            saved.positionMs,
                        )
                    )
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    mediaItems.map { item ->
                        val uri = item.requestMetadata.mediaUri
                        if (item.localConfiguration == null && uri != null) {
                            item.buildUpon().setUri(uri).build()
                        } else item
                    }.toMutableList()
                )
            }).build()
    }

    private fun savePlaybackSnapshot(player: Player, synchronous: Boolean = false) {
        playbackStateStore.save(player, synchronous)
        val mediaId = player.currentMediaItem?.mediaId.orEmpty()
        if (mediaId.startsWith("podcast:")) {
            val guid = mediaId.removePrefix("podcast:")
            val duration = player.duration.takeIf { it > 0L } ?: 0L
            val position = player.currentPosition.coerceAtLeast(0L)
            runCatching {
                podcastProgressWriter.execute { podcastStore.updateProgress(guid, position, duration) }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        stateSaver?.let(stateHandler::removeCallbacks)
        stateSaver = null
        session?.let { playbackSession ->
            savePlaybackSnapshot(playbackSession.player, synchronous = true)
        }
        podcastProgressWriter.shutdown()
        announce(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        tracker?.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        artLoader?.release()
        super.onDestroy()
    }

}
