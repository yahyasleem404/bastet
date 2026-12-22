package io.github.yahyasleem404.bastet

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player

@Composable
fun BastetApp(
    library: List<Band>?, tracks: List<Track>, folders: Set<String>, allowed: Boolean, player: Player?,
    onFolders: (Set<String>) -> Unit, onAllow: () -> Unit, onPlay: (List<Track>, Int, Boolean) -> Unit,
    openPlayer: Boolean, onPlayerOpened: () -> Unit, name: String, onName: (String) -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var bandName by rememberSaveable { mutableStateOf<String?>(null) }
    var albumId by rememberSaveable { mutableStateOf<Long?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var playingOpen by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    val artistsState = rememberLazyListState()
    val homeState = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    val albumsState = rememberLazyGridState()
    val collection = rememberCollectionStore()

    val band = library?.find { it.name == bandName }
    val album = band?.albums?.find { it.id == albumId }

    LaunchedEffect(openPlayer) {
        if (openPlayer) {
            playingOpen = true
            onPlayerOpened()
        }
    }

    fun back() {
        when {
            playingOpen -> playingOpen = false
            choosing -> choosing = false
            albumId != null -> {
                albumId = null
                if (tab != 1) bandName = null
            }
            else -> bandName = null
        }
    }
    BackHandler(enabled = playingOpen || choosing || bandName != null || tab != 0) {
        if (!playingOpen && !choosing && bandName == null) tab = 0 else back()
    }

    val scheme = darkColorScheme(
        background = Night, surface = Night, primary = Ice, onPrimary = Night,
        onSurface = Snow, onSurfaceVariant = Mist, outline = Mist, surfaceContainerHighest = Slate,
    )
    MaterialTheme(colorScheme = scheme) {
        val tint = rememberTint(player?.let { rememberNow(it).albumId })
        Tinted(tint) {
            Surface(Modifier.fillMaxSize(), color = Night, contentColor = Snow) {
                Column(Modifier.background(Brush.verticalGradient(listOf(tint.wash, Night))).safeDrawingPadding()) {
                    if (playingOpen && player != null) {
                        NowPlaying(player, collection) { playingOpen = false }
                        return@Column
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            !allowed -> Message("Bastet needs access to your music files.", "Allow access", onAllow)
                            library == null -> Message("Reading your shelf…")
                            choosing -> FoldersScreen(tracks, folders, onFolders) { choosing = false }
                            tab == 5 -> SettingsScreen(name, onName, folders.size) { choosing = true }
                            library.isEmpty() -> Message("No music found here.", "Choose folders") { choosing = true }
                            album != null -> AlbumScreen(album, onPlay, collection)
                            band != null -> BandScreen(band, onPlay, collection) { albumId = it }
                            tab == 0 -> HomeScreen(
                                library, name, player?.let { rememberNow(it).trackId }, homeState,
                                query, { query = it }, { bandName = it },
                                { bandName = it.band; albumId = it.id }, onPlay,
                            )
                            tab == 2 -> AlbumsScreen(library, albumsState, sort, { sort = it }) {
                                bandName = it.band
                                albumId = it.id
                            }
                            tab == 3 -> FavoritesScreen(library, tracks, collection, onPlay) { bandName = it }
                            tab == 4 -> PlaylistsScreen(tracks, collection, onPlay)
                            else -> ArtistsScreen(library, artistsState) { bandName = it }
                        }
                    }
                    if (player != null) MiniPlayer(player) { playingOpen = true }
                    NavigationBar(containerColor = Color.Transparent, windowInsets = WindowInsets(0.dp)) {
                        listOf("Home", "Artists", "Albums", "Favorites", "Playlists", "Settings").forEachIndexed { index, label ->
                            NavigationBarItem(
                                selected = tab == index,
                                onClick = {
                                    tab = index
                                    bandName = null
                                    albumId = null
                                    choosing = false
                                },
                                icon = {},
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        }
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
