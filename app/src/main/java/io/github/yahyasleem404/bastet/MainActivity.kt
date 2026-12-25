package io.github.yahyasleem404.bastet

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var future: ListenableFuture<MediaController>? = null
    private var player by mutableStateOf<MediaController?>(null)
    private var openPlayer by mutableStateOf(false)
    private var pendingPodcast: PodcastEpisode? = null
    private var mediaObserver: ContentObserver? = null
    private val mediaObserverHandler = Handler(Looper.getMainLooper())
    private var pendingLibraryRefresh: Runnable? = null
    private var libraryRevision by mutableIntStateOf(0)

    private fun registerMediaObserver() {
        if (mediaObserver != null || checkSelfPermission(
                if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                else Manifest.permission.READ_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        mediaObserver = object : ContentObserver(mediaObserverHandler) {
            override fun onChange(selfChange: Boolean) {
                super.onChange(selfChange)
                pendingLibraryRefresh?.let(mediaObserverHandler::removeCallbacks)
                val refresh = Runnable { libraryRevision++ }
                pendingLibraryRefresh = refresh
                mediaObserverHandler.postDelayed(refresh, 750L)
            }
        }.also { observer ->
            contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer,
            )
        }
    }

    private fun unregisterMediaObserver() {
        pendingLibraryRefresh?.let(mediaObserverHandler::removeCallbacks)
        pendingLibraryRefresh = null
        mediaObserver?.let(contentResolver::unregisterContentObserver)
        mediaObserver = null
    }

    companion object {
        const val OPEN_PLAYER = "open_player"
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(OPEN_PLAYER, false)) openPlayer = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try { PodcastScheduler.ensure(applicationContext) } catch (_: Exception) { /* Podcast scheduling must never block app startup. */ }
        if (savedInstanceState == null) openPlayer = intent.getBooleanExtra(OPEN_PLAYER, false)
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)

        val audio = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        val wanted = if (Build.VERSION.SDK_INT >= 33) arrayOf(audio, Manifest.permission.POST_NOTIFICATIONS)
        else arrayOf(audio)

        setContent {
            var allowed by remember {
                mutableStateOf(checkSelfPermission(audio) == PackageManager.PERMISSION_GRANTED)
            }
            val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                allowed = checkSelfPermission(audio) == PackageManager.PERMISSION_GRANTED
            }
            var tracks by remember { mutableStateOf<List<Track>?>(null) }
            val prefs = remember { getSharedPreferences("bastet", MODE_PRIVATE) }
            var name by remember { mutableStateOf(prefs.getString("name", "Yahya")!!) }
            var podcastsEnabled by remember { mutableStateOf(prefs.getBoolean("podcastsEnabled", true)) }
            val defaultNavigationOrder = listOf("home", "tracks", "artists", "albums", "favorites", "playlists", "podcasts")
            var navigationOrder by remember {
                mutableStateOf(
                    prefs.getString("navigationOrder", defaultNavigationOrder.joinToString(","))!!
                        .split(",").filter { it.isNotBlank() }
                )
            }
            val defaultVisibleTabs = defaultNavigationOrder.toSet()
            var visibleNavigationTabs by remember {
                mutableStateOf(prefs.getStringSet("visibleNavigationTabs", defaultVisibleTabs)!!.toSet())
            }
            val defaultHomeSectionOrder = listOf("quote", "album_of_day", "continue_listening", "recently_added", "wrapped", "favorite_artists")
            var homeSectionOrder by remember {
                mutableStateOf(
                    prefs.getString("homeSectionOrder", defaultHomeSectionOrder.joinToString(","))!!
                        .split(",").filter { it.isNotBlank() }
                )
            }
            var visibleHomeSections by remember {
                mutableStateOf(prefs.getStringSet("visibleHomeSections", defaultHomeSectionOrder.toSet())!!.toSet())
            }
            remember {
                val savedSkinId = prefs.getString("skin", null)
                val preset = Skins.find { it.id == savedSkinId } ?: GoldenSkin
                Look.skin = if (savedSkinId == "custom") preset.copy(
                    id = "custom", label = "Custom palette", about = "Your own color palette",
                    night = Color(prefs.getInt("skinNight", GoldenSkin.night.toArgb())),
                    slate = Color(prefs.getInt("skinSlate", GoldenSkin.slate.toArgb())),
                    line = Color(prefs.getInt("skinLine", GoldenSkin.line.toArgb())),
                    snow = Color(prefs.getInt("skinSnow", GoldenSkin.snow.toArgb())),
                    mist = Color(prefs.getInt("skinMist", GoldenSkin.mist.toArgb())),
                    accent = Color(prefs.getInt("skinAccent", GoldenSkin.accent.toArgb())),
                    card = Color(prefs.getInt("skinSlate", GoldenSkin.slate.toArgb())),
                    onCard = Color(prefs.getInt("skinSnow", GoldenSkin.snow.toArgb())),
                    cardMuted = Color(prefs.getInt("skinMist", GoldenSkin.mist.toArgb())),
                    cardLabel = Color(prefs.getInt("skinAccent", GoldenSkin.accent.toArgb())),
                    coverBorder = Color(prefs.getInt("skinAccent", GoldenSkin.accent.toArgb())),
                ) else preset
                Look.coverColors = prefs.getBoolean("coverColors", true)
                Look.uiSounds = prefs.getBoolean("uiSounds", true)
            }
            LaunchedEffect(Look.skin, Look.coverColors, Look.uiSounds) {
                prefs.edit().putString("skin", Look.skin.id)
                    .putInt("skinNight", Look.skin.night.toArgb())
                    .putInt("skinSlate", Look.skin.slate.toArgb())
                    .putInt("skinLine", Look.skin.line.toArgb())
                    .putInt("skinSnow", Look.skin.snow.toArgb())
                    .putInt("skinMist", Look.skin.mist.toArgb())
                    .putInt("skinAccent", Look.skin.accent.toArgb())
                    .putBoolean("coverColors", Look.coverColors)
                    .putBoolean("uiSounds", Look.uiSounds)
                    .apply()
            }
            var folders by remember { mutableStateOf(prefs.getStringSet("folders", emptySet())!!.toSet()) }
            val library by produceState<List<Band>?>(null, tracks, folders) {
                value = tracks?.let { source ->
                    withContext(Dispatchers.Default) { buildLibrary(source, folders) }
                }
            }
            LaunchedEffect(Unit) { if (!allowed) ask.launch(wanted) }
            LaunchedEffect(allowed, libraryRevision) {
                if (allowed) {
                    tracks = withContext(Dispatchers.IO) { loadTracks(applicationContext) }
                } else {
                    tracks = null
                }
            }
            BastetApp(
                library, tracks.orEmpty(), folders, allowed, player,
                name = name,
                podcastsEnabled = podcastsEnabled,
                onPodcastsEnabled = {
                    podcastsEnabled = it
                    prefs.edit().putBoolean("podcastsEnabled", it).apply()
                },
                navigationOrder = navigationOrder,
                visibleNavigationTabs = visibleNavigationTabs,
                onNavigationChange = { order, visible ->
                    navigationOrder = order
                    visibleNavigationTabs = visible
                    prefs.edit()
                        .putString("navigationOrder", order.joinToString(","))
                        .putStringSet("visibleNavigationTabs", visible)
                        .apply()
                },
                homeSectionOrder = homeSectionOrder,
                visibleHomeSections = visibleHomeSections,
                onHomeSectionsChange = { order, visible ->
                    homeSectionOrder = order
                    visibleHomeSections = visible
                    prefs.edit()
                        .putString("homeSectionOrder", order.joinToString(","))
                        .putStringSet("visibleHomeSections", visible)
                        .apply()
                },
                onName = {
                    name = it
                    prefs.edit().putString("name", it).apply()
                },
                onFolders = {
                    folders = it
                    prefs.edit().putStringSet("folders", it).apply()
                },
                onAllow = { ask.launch(wanted) }, onPlay = ::play,
                openPlayer = openPlayer, onPlayerOpened = { openPlayer = false },
                onPlayPodcast = ::playPodcast,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        future = MediaController.Builder(this, token).buildAsync().also { f ->
            f.addListener({
                try {
                    if (!f.isCancelled) {
                        val connected = f.get()
                        player = connected
                        pendingPodcast?.let { episode -> pendingPodcast = null; startPodcast(connected, episode) }
                    }
                } catch (_: Exception) { pendingPodcast = null }
            }, mainExecutor)
        }
    }

    override fun onResume() {
        super.onResume()
        registerMediaObserver()
    }

    override fun onStop() {
        unregisterMediaObserver()
        future?.let { MediaController.releaseFuture(it) }
        player = null
        super.onStop()
    }

    private fun playPodcast(episode: PodcastEpisode) {
        val controller = player
        if (controller == null) {
            pendingPodcast = episode
            return
        }
        startPodcast(controller, episode)
    }

    private fun startPodcast(controller: MediaController, episode: PodcastEpisode) {
        val local = episode.localPath?.let { java.io.File(it) }?.takeIf { it.exists() }
        val uri = local?.let { android.net.Uri.fromFile(it) } ?: android.net.Uri.parse(episode.audioUrl)
        val item = MediaItem.Builder()
            .setMediaId("podcast:" + episode.guid)
            .setUri(uri)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(MediaMetadata.Builder().setTitle(episode.title).setArtist(episode.feed)
                .setAlbumTitle("Podcast").setArtworkUri(episode.image.takeIf { it.startsWith("http") }?.let(android.net.Uri::parse))
                .setExtras(android.os.Bundle().apply {
                    val podcastShow = PodcastStore(this@MainActivity).use { store -> store.shows().firstOrNull { it.feed == episode.feed } }
                    putString("bastet.podcast.showTitle", podcastShow?.title.orEmpty())
                    putString("bastet.podcast.showAuthor", podcastShow?.author.orEmpty())
                    putString("bastet.podcast.description", episode.description)
                    putString("bastet.podcast.image", episode.image)
                    putString("bastet.podcast.chaptersUrl", episode.chaptersUrl)
                }).build())
            .build()
        controller.setMediaItem(item, episode.playedPosition.coerceAtLeast(0L))
        controller.prepare()
        controller.play()
    }

    private fun play(tracks: List<Track>, start: Int, shuffle: Boolean) {
        val controller = player ?: return
        val items = tracks.map { it.toMediaItem() }
        controller.shuffleModeEnabled = shuffle
        controller.repeatMode = Player.REPEAT_MODE_OFF
        controller.setMediaItems(items, if (shuffle) items.indices.random() else start, 0L)
        controller.prepare()
        controller.play()
    }
}
