package io.github.yahyasleem404.bastet

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player

private data class TabItem(val id: String, val label: String, val icon: Int)

private val tabs = listOf(
    TabItem("home", "Home", R.drawable.ic_home),
    TabItem("tracks", "Tracks", R.drawable.ic_tracks),
    TabItem("artists", "Artists", R.drawable.ic_artists),
    TabItem("albums", "Albums", R.drawable.ic_albums),
    TabItem("favorites", "Favorites", R.drawable.ic_favorite),
    TabItem("playlists", "Playlists", R.drawable.ic_playlist),
    TabItem("podcasts", "Podcasts", R.drawable.ic_podcast),
)

private val defaultNavigationOrder = tabs.map { it.id }

@Composable
fun BastetApp(
    library: List<Band>?, tracks: List<Track>, folders: Set<String>, allowed: Boolean, player: Player?,
    onFolders: (Set<String>) -> Unit, onAllow: () -> Unit, onPlay: (List<Track>, Int, Boolean) -> Unit,
    openPlayer: Boolean, onPlayerOpened: () -> Unit, name: String, onName: (String) -> Unit,
    podcastsEnabled: Boolean, onPodcastsEnabled: (Boolean) -> Unit,
    navigationOrder: List<String>, visibleNavigationTabs: Set<String>,
    onNavigationChange: (List<String>, Set<String>) -> Unit,
    homeSectionOrder: List<String>, visibleHomeSections: Set<String>,
    onHomeSectionsChange: (List<String>, Set<String>) -> Unit,
    onPlayPodcast: (PodcastEpisode) -> Unit,
) {
    var tab by rememberSaveable(key = "selected_navigation_destination") { mutableStateOf("home") }
    var bandName by rememberSaveable { mutableStateOf<String?>(null) }
    var albumId by rememberSaveable { mutableStateOf<Long?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var recap by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var playingOpen by rememberSaveable { mutableStateOf(false) }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var trackSort by rememberSaveable { mutableIntStateOf(0) }
    var trackQuery by rememberSaveable { mutableStateOf("") }
    val artistsState = rememberLazyListState()
    val homeState = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    val albumsState = rememberLazyGridState()
    val collection = rememberCollectionStore()
    val now = player?.let { rememberNow(it) }
    val allTracks = remember(library) { library?.flatMap { it.tracks }.orEmpty() }

    val band = library?.find { it.name == bandName }
    val album = band?.albums?.find { it.id == albumId }
    val screenMotionKey = when {
        choosing -> "folders"
        recap -> "recap"
        settingsOpen -> "settings"
        tab == "podcasts" && podcastsEnabled -> "podcasts"
        !allowed -> "permission"
        library == null -> "loading"
        library.isEmpty() -> "empty"
        album != null -> "album:${album.key}"
        band != null -> "artist:${band.name}"
        else -> tab
    }

    val orderedTabs = remember(navigationOrder) {
        (navigationOrder.filter { id -> tabs.any { it.id == id } } +
            defaultNavigationOrder.filterNot { it in navigationOrder }).distinct()
            .mapNotNull { id -> tabs.find { it.id == id } }
    }
    val availableTabs = remember(orderedTabs, visibleNavigationTabs, podcastsEnabled) {
        orderedTabs.filter { item ->
            (item.id == "home" || item.id in visibleNavigationTabs) &&
                (item.id != "podcasts" || podcastsEnabled)
        }
    }

    val defaultHomeSectionOrder = listOf("quote", "album_of_day", "continue_listening", "recently_added", "wrapped", "favorite_artists")
    val orderedHomeSections = remember(homeSectionOrder) {
        (homeSectionOrder.filter { it in defaultHomeSectionOrder } +
            defaultHomeSectionOrder.filterNot { it in homeSectionOrder }).distinct()
    }

    LaunchedEffect(podcastsEnabled, visibleNavigationTabs, navigationOrder) {
        if (tab !in availableTabs.map { it.id }) tab = "home"
    }

    LaunchedEffect(openPlayer) {
        if (openPlayer) {
            playingOpen = true
            onPlayerOpened()
        }
    }

    fun back() {
        when {
            queueOpen -> queueOpen = false
            playingOpen -> playingOpen = false
            choosing -> choosing = false
            recap -> recap = false
            settingsOpen -> settingsOpen = false
            albumId != null -> {
                albumId = null
                if (tab != "artists") bandName = null
            }
            else -> bandName = null
        }
    }
    BackHandler(enabled = queueOpen || playingOpen || choosing || recap || settingsOpen || bandName != null || tab != "home") {
        if (!playingOpen && !choosing && !recap && !settingsOpen && bandName == null) tab = "home" else back()
    }

    val scheme = darkColorScheme(
        background = Night, surface = Night, primary = Ice, onPrimary = Night,
        onSurface = Snow, onSurfaceVariant = Mist, outline = Mist, surfaceContainerHighest = Slate,
    )
    val textureMotion by rememberInfiniteTransition(label = "theme texture motion").animateFloat(
        initialValue = 0.045f, targetValue = 0.085f,
        animationSpec = infiniteRepeatable(tween(5200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ambient texture opacity",
    )
    MaterialTheme(colorScheme = scheme) {
        val tint = rememberTint(now?.albumId)
        Tinted(tint) {
            Surface(Modifier.fillMaxSize().uiSoundEffects(), color = Night, contentColor = Snow) {
                Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint.wash, Night))).drawBehind {
                    if (Look.skin.texture == "observatory") {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x223C9A65), Color.Transparent),
                                center = androidx.compose.ui.geometry.Offset(size.width * .88f, 0f),
                                radius = size.width * .78f,
                            ),
                        )
                    }
                    val ink = Look.skin.accent.copy(alpha = textureMotion)
                    val stepX = 76.dp.toPx()
                    val stepY = 88.dp.toPx()
                    when (Look.skin.texture) {
                        "observatory" -> {
                            val grid = 42.dp.toPx()
                            var x = 0f
                            while (x <= size.width) {
                                drawLine(ink.copy(alpha = .32f), androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), 0.7.dp.toPx())
                                x += grid
                            }
                            var y = 0f
                            while (y <= size.height) {
                                drawLine(ink.copy(alpha = .32f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 0.7.dp.toPx())
                                y += grid
                            }
                        }
                        "golden" -> {
                            var y = 24.dp.toPx()
                            while (y < size.height) {
                                var x = 18.dp.toPx()
                                while (x < size.width) {
                                    drawLine(ink, androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Offset(x + 28.dp.toPx(), y), 1.dp.toPx())
                                    drawCircle(ink, 2.2.dp.toPx(), androidx.compose.ui.geometry.Offset(x + 8.dp.toPx(), y - 7.dp.toPx()))
                                    drawLine(ink, androidx.compose.ui.geometry.Offset(x + 16.dp.toPx(), y - 5.dp.toPx()), androidx.compose.ui.geometry.Offset(x + 16.dp.toPx(), y + 5.dp.toPx()), 1.dp.toPx())
                                    x += stepX
                                }
                                y += stepY
                            }
                        }
                        "winter" -> {
                            var y = 30.dp.toPx()
                            while (y < size.height) {
                                var x = 24.dp.toPx()
                                while (x < size.width) {
                                    val c = androidx.compose.ui.geometry.Offset(x, y)
                                    drawCircle(ink, 2.dp.toPx(), c)
                                    for (angle in 0..2) {
                                        val a = Math.PI * angle / 3.0
                                        val dx = kotlin.math.cos(a).toFloat() * 8.dp.toPx()
                                        val dy = kotlin.math.sin(a).toFloat() * 8.dp.toPx()
                                        drawLine(ink, androidx.compose.ui.geometry.Offset(x-dx,y-dy), androidx.compose.ui.geometry.Offset(x+dx,y+dy), 1.dp.toPx())
                                    }
                                    x += stepX
                                }
                                y += stepY
                            }
                        }
                        "grimoire" -> {
                            var y = 20.dp.toPx()
                            while (y < size.height) {
                                drawLine(ink, androidx.compose.ui.geometry.Offset(0f,y), androidx.compose.ui.geometry.Offset(size.width,y), 1.dp.toPx())
                                var x = 20.dp.toPx()
                                while (x < size.width) {
                                    drawLine(ink, androidx.compose.ui.geometry.Offset(x,y+8.dp.toPx()), androidx.compose.ui.geometry.Offset(x,y+42.dp.toPx()), 2.dp.toPx())
                                    x += stepX
                                }
                                y += stepY
                            }
                        }
                        "vinyl" -> {
                            var y = 42.dp.toPx()
                            while (y < size.height) {
                                var x = 38.dp.toPx()
                                while (x < size.width) {
                                    val c = androidx.compose.ui.geometry.Offset(x,y)
                                    for (radius in listOf(12.dp,18.dp,24.dp)) drawCircle(ink, radius.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                                    drawCircle(ink, 2.dp.toPx(), c)
                                    x += stepX * 1.5f
                                }
                                y += stepY * 1.5f
                            }
                        }
                        else -> {
                            var x = 24.dp.toPx()
                            while (x < size.width) {
                                drawLine(ink, androidx.compose.ui.geometry.Offset(x,0f), androidx.compose.ui.geometry.Offset(x,size.height), 2.dp.toPx())
                                var y = 30.dp.toPx()
                                while (y < size.height) {
                                    drawCircle(ink, 13.dp.toPx(), androidx.compose.ui.geometry.Offset(x+12.dp.toPx(),y), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                                    y += stepY
                                }
                                x += stepX
                            }
                        }
                    }
                }.safeDrawingPadding()) {
                    if (playingOpen && player != null) {
                        if (queueOpen) {
                            QueueScreen(player) { queueOpen = false }
                        } else if (now != null) {
                            NowPlaying(
                                player, now, collection,
                                close = { playingOpen = false },
                                openQueue = { queueOpen = true },
                                openArtist = {
                                    playingOpen = false
                                    recap = false
                                    bandName = it
                                    albumId = null
                                },
                            )
                        }
                        return@Column
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = screenMotionKey,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 18 }) togetherWith
                                (fadeOut(tween(150)) + slideOutHorizontally(tween(190)) { -it / 24 })
                        },
                        label = "destination transition",
                    ) { destination ->
                    Box(Modifier.fillMaxSize()) {
                        when (destination) {
                            "folders" -> FoldersScreen(tracks, folders, onFolders) { choosing = false }
                            "recap" -> RecapScreen { recap = false }
                            "settings" -> SettingsScreen(
                                name, onName, folders.size, tracks, podcastsEnabled, onPodcastsEnabled,
                                orderedTabs.map { it.id }, visibleNavigationTabs, onNavigationChange,
                                orderedHomeSections, visibleHomeSections, onHomeSectionsChange,
                                { choosing = true },
                            ) { recap = true }
                            "podcasts" -> PodcastsScreen(onPlayPodcast)
                            "permission" -> Message("Bastet needs access to your music files.", "Allow access", onAllow)
                            "loading" -> LoadingShelf()
                            "empty" -> Message("No music found here.", "Choose folders") { choosing = true }
                            else -> when {
                                destination.startsWith("album:") -> {
                                    val targetAlbum = library.orEmpty().asSequence().flatMap { it.albums.asSequence() }
                                        .firstOrNull { "album:${it.key}" == destination }
                                    targetAlbum?.let { AlbumScreen(it, onPlay, collection, player) } ?: LoadingShelf()
                                }
                                destination.startsWith("artist:") -> {
                                    val targetBand = library.orEmpty().firstOrNull { "artist:${it.name}" == destination }
                                    targetBand?.let { BandScreen(it, onPlay, collection) { albumId = it } } ?: LoadingShelf()
                                }
                                destination == "home" -> HomeScreen(
                                    library.orEmpty(), name, now?.trackId, homeState, collection,
                                    query, { query = it }, { bandName = it },
                                    { bandName = it.band; albumId = it.id }, onPlay, { recap = true },
                                    orderedHomeSections, visibleHomeSections,
                                )
                                destination == "tracks" -> TracksScreen(allTracks, trackQuery, { trackQuery = it }, trackSort, { trackSort = it }, collection, onPlay, player)
                                destination == "albums" -> AlbumsScreen(library.orEmpty(), albumsState, sort, { sort = it }) {
                                    bandName = it.band
                                    albumId = it.id
                                }
                                destination == "favorites" -> FavoritesScreen(library.orEmpty(), tracks, collection, onPlay, { bandName = it }, player)
                                destination == "playlists" -> PlaylistsScreen(tracks, collection, onPlay, player)
                                destination == "artists" -> ArtistsScreen(library.orEmpty(), artistsState, collection) { bandName = it }
                            }
                        }
                    }
                    }
                    IconButton(
                        onClick = { settingsOpen = !settingsOpen; bandName = null; albumId = null; choosing = false; recap = false },
                        modifier = Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 4.dp),
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_settings), contentDescription = "Settings", tint = if (settingsOpen) Ice else Mist)
                    }
                    }
                    AnimatedVisibility(
                        visible = player != null,
                        enter = fadeIn() + slideInVertically { it / 3 },
                        exit = fadeOut() + slideOutVertically { it / 3 },
                    ) {
                        player?.let { activePlayer ->
                            val snapshot = now
                            if (snapshot != null) MiniPlayer(activePlayer, snapshot) { playingOpen = true }
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(22.dp),
                        color = Slate,
                        tonalElevation = 0.dp,
                        shadowElevation = 14.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Line.copy(alpha = .9f)),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            availableTabs.forEach { item ->
                                val selected = tab == item.id
                                val selectedContainer by animateColorAsState(
                                    if (selected) Ice.copy(alpha = .16f) else Color.Transparent,
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                    label = "tab selection background",
                                )
                                val selectedTint by animateColorAsState(
                                    if (selected) Ice else Mist.copy(alpha = .82f),
                                    animationSpec = tween(180),
                                    label = "tab selection tint",
                                )
                                val iconScale by animateFloatAsState(
                                    if (selected) 1.08f else 1f,
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                    label = "tab icon emphasis",
                                )
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                        .background(selectedContainer)
                                        .clickable {
                                            if (settingsOpen) settingsOpen = false
                                            tab = item.id
                                            bandName = null
                                            albumId = null
                                            choosing = false
                                            recap = false
                                        }
                                        .semantics { contentDescription = item.label }
                                        .padding(vertical = 7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(item.icon),
                                        contentDescription = null,
                                        tint = selectedTint,
                                        modifier = Modifier.size(19.dp).graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        },
                                    )
                                    Text(
                                        item.label,
                                        color = selectedTint,
                                        fontSize = 9.sp,
                                        letterSpacing = .2.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingShelf() {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            color = Ice,
            trackColor = Line,
            strokeWidth = 2.dp,
            modifier = Modifier.size(34.dp),
        )
        Text("Preparing your shelf", Modifier.padding(top = 22.dp), style = serif(23), color = Snow)
        Text(
            "Finding albums and arranging your music",
            Modifier.padding(top = 6.dp),
            color = Mist,
            fontSize = 12.sp,
        )
        LinearProgressIndicator(
            Modifier.fillMaxWidth(.56f).padding(top = 24.dp),
            color = Ice,
            trackColor = Line,
        )
    }
}

@Composable
private fun Message(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = serif(24))
        if (action != null) Button(onClick = onAction, Modifier.padding(top = 20.dp)) { Text(action) }
    }
}
