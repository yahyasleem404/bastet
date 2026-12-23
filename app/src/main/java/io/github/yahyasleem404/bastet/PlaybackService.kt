package io.github.yahyasleem404.bastet

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.AudioEffect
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

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var artLoader: ArtLoader? = null
    private var tracker: Tracker? = null

    companion object {
        /** The audio session that equalizers attach to. */
        var audioSession = 0
            private set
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
        // Remember what was played, for "continue" and the forgotten albums.
        val prefs = getSharedPreferences("bastet", MODE_PRIVATE)
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val id = mediaItem?.mediaId?.toLongOrNull() ?: return
                prefs.edit().putLong("lastTrack", id).putLong("at_$id", System.currentTimeMillis()).apply()
            }
        })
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
                    // connects before a playlist exists. The player still decides whether
                    // a particular seek/skip is meaningful for its current timeline.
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

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>,
            ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                mediaItems.map { it.buildUpon().setUri(it.requestMetadata.mediaUri).build() }.toMutableList()
            )
        }).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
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
