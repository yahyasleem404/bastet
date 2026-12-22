package io.github.yahyasleem404.bastet.desktop

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.math.max
import kotlin.math.PI
import kotlin.math.sin
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import java.util.concurrent.Executors

private data class Palette(
    val background: Color, val surface: Color, val line: Color,
    val text: Color, val muted: Color, val accent: Color, val card: Color,
)

private val palettes = mapOf(
    "winter" to Palette(Color(0xFF0D1217), Color(0xFF161E26), Color(0xFF222D37),
        Color(0xFFDCE4EA), Color(0xFF8D9DAC), Color(0xFFA9CBE0), Color(0xFF172531)),
    "grimoire" to Palette(Color(0xFF0E0A08), Color(0xFF1C130E), Color(0xFF3A2C1C),
        Color(0xFFE6D8B8), Color(0xFFA8946C), Color(0xFFD9B36C), Color(0xFF241A10)),
    "vinyl" to Palette(Color(0xFF2A1A10), Color(0xFF4A2F1C), Color(0xFF5A3D28),
        Color(0xFFF3E3C6), Color(0xFFC3A983), Color(0xFFD9A441), Color(0xFF3A2517)),
)

private enum class Page(val label: String) {
    HOME("Home"), ARTISTS("Artists"), ALBUMS("Albums"), FAVORITES("Favorites"),
    PLAYLISTS("Playlists"), SETTINGS("Settings"), WRAPPED("Wrapped"),
}

private fun dataDirectory(): Path {
    val base = System.getenv("XDG_DATA_HOME")?.takeIf(String::isNotBlank)
        ?: "${System.getProperty("user.home")}/.local/share"
    return Path.of(base, "bastet")
}

fun main() = application {
    val store = remember { ShelfStore(dataDirectory().resolve("collection.json")) }
    val player = remember { MpvPlayer() }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var playback by remember { mutableStateOf(PlaybackState()) }
    var page by remember { mutableStateOf(Page.HOME) }
    var selectedArtist by remember { mutableStateOf<String?>(null) }
    var selectedAlbum by remember { mutableStateOf<RecordAlbum?>(null) }
    var search by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var timerDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { status = store.loadError }
    player.onState = {
        playback = it
        it.error?.let { message -> status = "Playback or collection error: $message" }
    }
    player.onListened = store::played

    fun scan(paths: List<String>) {
        scope.launch {
            status = "Reading your shelf…"
            runCatching { withContext(Dispatchers.IO) { scanLibrary(paths.map(Path::of)) } }
                .onSuccess { result ->
                    songs = result.songs
                    status = when {
                        result.songs.isEmpty() && result.problems.isNotEmpty() ->
                            "No supported music found; ${result.problems.size} folders or files could not be read."
                        result.songs.isEmpty() -> "No supported music found in those folders."
                        result.problems.isNotEmpty() -> "Found ${result.songs.size} tracks; ${result.problems.size} files or folders could not be read."
                        else -> "Found ${result.songs.size} tracks across ${buildArtists(result.songs).sumOf { it.albums.size }} albums."
                    }
                }
                .onFailure { status = "Could not scan music folders: ${it.message ?: it.javaClass.simpleName}" }
        }
    }

    LaunchedEffect(Unit) {
        if (store.data.folders.isNotEmpty()) scan(store.data.folders)
        while (true) {
            delay(1000)
            player.tick()
        }
    }

    Window(
        title = "Bastet",
        onCloseRequest = {
            player.close()
            exitApplication()
        },
    ) {
        val palette = palettes[store.data.theme] ?: palettes.getValue("winter")
        val fontResource = when (store.data.theme) {
            "grimoire" -> "fonts/fell.ttf"
            "vinyl" -> "fonts/fraunces.ttf"
            else -> "fonts/cormorant.ttf"
        }
        val fontFamily = remember(fontResource) {
            FontFamily(androidx.compose.ui.text.platform.Font(fontResource, FontWeight.Normal))
        }
        val baseTypography = Typography()
        val themedTypography = baseTypography.copy(
            displayLarge = baseTypography.displayLarge.copy(fontFamily = fontFamily),
            displayMedium = baseTypography.displayMedium.copy(fontFamily = fontFamily),
            displaySmall = baseTypography.displaySmall.copy(fontFamily = fontFamily),
            headlineLarge = baseTypography.headlineLarge.copy(fontFamily = fontFamily),
            headlineMedium = baseTypography.headlineMedium.copy(fontFamily = fontFamily),
            headlineSmall = baseTypography.headlineSmall.copy(fontFamily = fontFamily),
            titleLarge = baseTypography.titleLarge.copy(fontFamily = fontFamily),
            titleMedium = baseTypography.titleMedium.copy(fontFamily = fontFamily),
            titleSmall = baseTypography.titleSmall.copy(fontFamily = fontFamily),
            bodyLarge = baseTypography.bodyLarge.copy(fontFamily = fontFamily),
            bodyMedium = baseTypography.bodyMedium.copy(fontFamily = fontFamily),
            bodySmall = baseTypography.bodySmall.copy(fontFamily = fontFamily),
            labelLarge = baseTypography.labelLarge.copy(fontFamily = fontFamily),
            labelMedium = baseTypography.labelMedium.copy(fontFamily = fontFamily),
            labelSmall = baseTypography.labelSmall.copy(fontFamily = fontFamily),
        )
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = palette.accent, onPrimary = palette.background,
                background = palette.background, surface = palette.surface,
                onSurface = palette.text, onSurfaceVariant = palette.muted,
                outline = palette.line, secondary = palette.accent,
            ),
            typography = themedTypography,
        ) {
            Column(Modifier.fillMaxSize().background(palette.background).uiSoundEffects(store.data.sounds, store.data.theme)) {
                Row(
                    Modifier.fillMaxWidth().background(palette.surface).padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("BASTET", style = androidx.compose.ui.text.TextStyle(
                        fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = palette.accent, letterSpacing = 3.sp,
                    ))
                    Spacer(Modifier.width(28.dp))
                    Page.entries.forEach { destination ->
                        TextButton(onClick = {
                            page = destination
                            selectedArtist = null
                            selectedAlbum = null
                        }) {
                            Text(destination.label, color = if (page == destination) palette.accent else palette.muted)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (songs.isEmpty()) TextButton(onClick = {
                        chooseDirectories()?.let { roots ->
                            store.setFolders(roots)
                            scan(roots)
                        }
                    }) { Text("Choose music folders") }
                }
                HorizontalDivider(color = palette.line)

                val artists = remember(songs) { buildArtists(songs) }
                when {
                    selectedAlbum != null -> AlbumPage(
                        selectedAlbum!!, store, player,
                        back = { selectedAlbum = null },
                        openArtist = { selectedArtist = it; selectedAlbum = null },
                    )
                    selectedArtist != null -> artists.find { it.name == selectedArtist }?.let { artist ->
                                ArtistPage(artist, store, player, { selectedArtist = null }) { selectedAlbum = it }
                    }
                    else -> when (page) {
                        Page.HOME -> HomePage(
                            songs, artists, store, playback, search, { search = it },
                            player, onOpenArtist = { selectedArtist = it },
                            onOpenAlbum = { selectedAlbum = it },
                        )
                        Page.ARTISTS -> ArtistsPage(artists, store) { selectedArtist = it }
                        Page.ALBUMS -> AlbumsPage(artists.flatMap { it.albums }, store) { selectedAlbum = it }
                        Page.FAVORITES -> FavoritesPage(songs, artists, store, player) {
                            selectedArtist = it
                        }
                        Page.PLAYLISTS -> PlaylistsPage(songs, store, player)
                        Page.SETTINGS -> SettingsPage(
                            songs, store, onScan = ::scan, onWrapped = { page = Page.WRAPPED },
                            onStatus = { status = it },
                        )
                        Page.WRAPPED -> WrappedPage(store) { page = Page.SETTINGS }
                    }
                }

                if (timerDialog) {
                    AlertDialog(
                        onDismissRequest = { timerDialog = false },
                        title = { Text("Sleep timer") },
                        text = {
                            Column {
                                listOf(
                                    "Stop after this song" to player::stopAfterSong,
                                    "Stop after this album" to player::stopAfterAlbum,
                                    "Stop in 30 minutes" to player::stopAfterThirtyMinutes,
                                ).forEach { (label, action) ->
                                    TextButton(onClick = { action(); timerDialog = false }) { Text(label) }
                                }
                                if (player.timerLabel() != null) {
                                    TextButton(onClick = { player.cancelSleepTimer(); timerDialog = false }) {
                                        Text("Cancel timer")
                                    }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { timerDialog = false }) { Text("Close") } },
                    )
                }
                status?.let {
                    Text(it, Modifier.fillMaxWidth().background(palette.surface).padding(horizontal = 18.dp, vertical = 6.dp),
                        color = palette.muted, fontSize = 12.sp)
                }
                if (playback.song != null) {
                    PlayerBar(playback, player, palette) { timerDialog = true }
                }
            }
        }
    }
}

@Composable
private fun HomePage(
    songs: List<Song>, artists: List<Artist>, store: ShelfStore, playback: PlaybackState,
    search: String, onSearch: (String) -> Unit, player: MpvPlayer,
    onOpenArtist: (String) -> Unit, onOpenAlbum: (RecordAlbum) -> Unit,
) {
    val filtered = remember(songs, search) {
        if (search.isBlank()) emptyList() else songs.filter {
            it.title.contains(search, true) || it.band.contains(search, true) || it.album.contains(search, true)
        }.take(100)
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 28.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Text("Your collection", style = heading(34), modifier = Modifier.padding(top = 22.dp))
            Text("${songs.size} tracks · ${artists.sumOf { it.albums.size }} albums · ${artists.size} artists", color = Muted)
            OutlinedTextField(search, onSearch, Modifier.fillMaxWidth().padding(top = 16.dp), singleLine = true,
                placeholder = { Text("Search songs, albums and artists") })
        }
        if (search.isBlank()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = 18.dp).background(Card, RoundedCornerShape(14.dp)).clickable {
                        dailyAlbum(artists.flatMap { it.albums }, store)?.let(onOpenAlbum)
                    }.padding(18.dp),
                ) {
                    Text("A thought for the day", color = Accent, fontSize = 12.sp)
                    Text("Without music, life would be a mistake.", style = heading(21), modifier = Modifier.padding(top = 5.dp))
                    Text("Friedrich Nietzsche", Modifier.align(Alignment.End).padding(top = 8.dp), color = Muted)
                }
            }
            val daily = dailyAlbum(artists.flatMap { it.albums }, store)
            if (daily != null) item { AlbumRow("Album of the day", daily, onOpenAlbum) }
            if (playback.song != null) item {
                SongRow(
                    playback.song,
                    { player.play(songs, songs.indexOfFirst { it.id == playback.song.id }.coerceAtLeast(0)) },
                    store, onOpenArtist,
                )
            }
            if (store.data.favoriteArtists.isNotEmpty()) item {
                Text("Favorite artists", style = heading(23), modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    artists.filter { it.name in store.data.favoriteArtists }.forEach { artist ->
                        Column(Modifier.width(120.dp).clickable { onOpenArtist(artist.name) }) {
                            CoverTile(artist.albums.firstOrNull()?.songs?.firstOrNull(), Modifier.fillMaxWidth())
                            Text(artist.name, Modifier.padding(top = 5.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item {
                Text("Recently added", style = heading(23), modifier = Modifier.padding(top = 22.dp, bottom = 8.dp))
                artists.flatMap { it.albums }
                    .sortedByDescending { album -> album.songs.maxOfOrNull { it.modifiedAt } ?: 0 }
                    .take(8).forEach { album ->
                        AlbumRow("${album.band} · ${album.year.takeIf { it > 0 } ?: ""}", album, onOpenAlbum)
                    }
            }
        } else {
            items(filtered, key = { it.id }) {
                song -> SongRow(song, { player.play(filtered, filtered.indexOf(song)) }, store, onOpenArtist)
            }
        }
        if (songs.isEmpty()) item {
            Text("Choose a music folder to start building your shelf.", color = Muted, modifier = Modifier.padding(top = 24.dp))
        }
    }
}

@Composable
private fun ArtistsPage(artists: List<Artist>, store: ShelfStore, openArtist: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 28.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { PageTitle("Artists", "${artists.size} on your shelf") }
        items(artists, key = { it.name }) { artist ->
            Row(Modifier.fillMaxWidth().clickable { openArtist(artist.name) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                CoverTile(artist.albums.firstOrNull()?.songs?.firstOrNull(), Modifier.width(58.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(artist.name, style = heading(20))
                    Text("${artist.albums.size} albums", color = Muted, fontSize = 12.sp)
                }
                FavoriteControl(artist.name in store.data.favoriteArtists) { store.toggleArtist(artist.name) }
            }
            HorizontalDivider(color = Line)
        }
    }
}

@Composable
private fun ArtistPage(
    artist: Artist, store: ShelfStore, player: MpvPlayer, back: () -> Unit,
    openAlbum: (RecordAlbum) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
        TextButton(onClick = back, modifier = Modifier.padding(top = 8.dp)) { Text("Back to artists") }
        PageTitle(artist.name, "${artist.albums.size} albums · ${artist.songs.size} tracks")
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                editText("Artist note", store.data.notes["artist:${artist.name}"].orEmpty())
                    ?.let { store.setNote("artist:${artist.name}", it) }
            }) {
                Text(if (store.data.notes["artist:${artist.name}"].isNullOrBlank()) "Add artist note" else store.data.notes.getValue("artist:${artist.name}"))
            }
            FavoriteControl(artist.name in store.data.favoriteArtists) { store.toggleArtist(artist.name) }
            TextButton(onClick = {
                editText("Album you don't own yet", "")?.let { store.addMissingAlbum(artist.name, it) }
            }) {
                Text("+ Album to find")
            }
        }
        store.data.missingAlbums[artist.name].orEmpty().forEach { title ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f))
                TextButton(onClick = { store.removeMissingAlbum(artist.name, title) }) { Text("Remove") }
            }
        }
        artist.albums.forEach { album ->
            AlbumRow("${album.year.takeIf { it > 0 } ?: "Year unknown"} · ${album.songs.size} tracks", album, openAlbum)
        }
    }
}

@Composable
private fun AlbumsPage(albums: List<RecordAlbum>, store: ShelfStore, openAlbum: (RecordAlbum) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 28.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { PageTitle("Albums", "${albums.size} records") }
        items(albums, key = { it.key }) { album ->
            AlbumRow("${album.band} · ${album.year.takeIf { it > 0 } ?: "—"}", album, openAlbum)
        }
    }
}

@Composable
private fun AlbumPage(
    album: RecordAlbum, store: ShelfStore, player: MpvPlayer, back: () -> Unit,
    openArtist: (String) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 28.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            TextButton(onClick = back, modifier = Modifier.padding(top = 8.dp)) { Text("Back to albums") }
            PageTitle(album.title, "${album.band} · ${album.year.takeIf { it > 0 } ?: "Year unknown"}")
            Row {
                Button(onClick = { player.play(album.songs) }) { Text("Play album") }
                TextButton(onClick = {
                    editText("Album note", store.data.notes["album:${album.key}"].orEmpty())
                        ?.let { store.setNote("album:${album.key}", it) }
                }) { Text("Album note") }
            }
            store.data.notes["album:${album.key}"]?.let { Text(it, color = Muted) }
        }
        items(album.songs, key = { it.id }) { song ->
            Row(Modifier.fillMaxWidth().clickable { player.play(album.songs, album.songs.indexOf(song)) }
                .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(song.trackNumber.takeIf { it > 0 }?.toString() ?: "·", Modifier.width(36.dp), color = Muted)
                Column(Modifier.weight(1f)) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { openArtist(song.band) }, contentPadding = PaddingValues(0.dp)) {
                        Text(song.band, color = Muted, fontSize = 12.sp)
                    }
                }
                FavoriteControl(song.id in store.data.favoriteSongs) { store.toggleSong(song.id) }
                TextButton(onClick = {
                    editText("Song note", store.data.notes["song:${song.id}"].orEmpty())
                        ?.let { store.setNote("song:${song.id}", it) }
                }) { Text("Note") }
            }
            HorizontalDivider(color = Line)
        }
    }
}

@Composable
private fun FavoritesPage(
    songs: List<Song>, artists: List<Artist>, store: ShelfStore, player: MpvPlayer, openArtist: (String) -> Unit,
) {
    val bands = artists.filter { it.name in store.data.favoriteArtists }
    val favorites = songs.filter { it.id in store.data.favoriteSongs }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 28.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            PageTitle("Favorites", "${favorites.size} songs · ${bands.size} artists")
            Text("Artists", style = heading(22), modifier = Modifier.padding(bottom = 8.dp))
        }
        items(bands, key = { it.name }) { artist ->
            Row(Modifier.fillMaxWidth().clickable { openArtist(artist.name) }.padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(artist.name, Modifier.weight(1f))
                FavoriteControl(true) { store.toggleArtist(artist.name) }
            }
        }
        item { Text("Songs", style = heading(22), modifier = Modifier.padding(vertical = 10.dp)) }
        item { if (favorites.isNotEmpty()) Button(onClick = { player.play(favorites) }) { Text("Play favorite songs") } }
        items(favorites, key = { it.id }) {
            song -> SongRow(song, { player.play(favorites, favorites.indexOf(song)) }, store, openArtist)
        }
    }
}

@Composable
private fun PlaylistsPage(songs: List<Song>, store: ShelfStore, player: MpvPlayer) {
    var create by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        PageTitle("Playlists", "${store.data.playlists.size} lists")
        Row {
            Button(onClick = { create = true }) { Text("New playlist") }
            selected?.let { TextButton(onClick = { selected = null }) { Text("All playlists") } }
        }
        if (create) {
            editText("Playlist name", "")?.let(store::createPlaylist)?.let { selected = it }
            create = false
        }
        if (selected == null) {
            store.data.playlists.forEach { (name, ids) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selected = name }, modifier = Modifier.weight(1f)) {
                        Text("$name · ${ids.size} songs")
                    }
                    TextButton(onClick = { store.deletePlaylist(name) }) { Text("Delete") }
                }
            }
        } else {
            val playlist = songs.filter { it.id in store.data.playlists[selected].orEmpty() }
            val missing = store.data.playlists[selected].orEmpty().size - playlist.size
            if (missing > 0) Text("$missing tracks are not currently in your library.", color = Muted)
            Button(onClick = { player.play(playlist) }, enabled = playlist.isNotEmpty()) { Text("Play playlist") }
            playlist.forEach { song ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${song.title} · ${song.band}", Modifier.weight(1f))
                    TextButton(onClick = { store.removeFromPlaylist(selected!!, song.id) }) { Text("Remove") }
                }
            }
            TextButton(onClick = {
                val songsToAdd = songs.filter { it.id !in store.data.playlists[selected].orEmpty() }
                chooseSong(songsToAdd)?.let { store.addToPlaylist(selected!!, it.id) }
            }) { Text("Add track") }
        }
    }
}

@Composable
private fun SettingsPage(
    songs: List<Song>, store: ShelfStore, onScan: (List<String>) -> Unit, onWrapped: () -> Unit,
    onStatus: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
        PageTitle("Settings", "Keep your collection yours")
        Text("Themes", style = heading(22))
        palettes.keys.forEach { theme ->
            Row(Modifier.fillMaxWidth().clickable { store.setTheme(theme) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).background(palettes.getValue(theme).accent, RoundedCornerShape(12.dp)))
                Text(theme.replaceFirstChar(Char::uppercase), Modifier.weight(1f).padding(start = 12.dp))
                RadioButton(store.data.theme == theme, onClick = { store.setTheme(theme) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Interface sounds")
                Text("Short chimes that follow the selected theme", color = Muted, fontSize = 12.sp)
            }
            Switch(store.data.sounds, onCheckedChange = store::setSounds)
        }
        HorizontalDivider(color = Line)
        Text("Music folders", style = heading(22), modifier = Modifier.padding(top = 20.dp))
        Text("${store.data.folders.size} folders · ${songs.size} tracks", color = Muted)
        Row {
            Button(onClick = {
                chooseDirectories()?.let { folders ->
                    store.setFolders(folders)
                    onScan(folders)
                }
            }) { Text("Choose folders") }
            TextButton(onClick = { onScan(store.data.folders) }) { Text("Rescan") }
        }
        HorizontalDivider(color = Line)
        Text("Collection", style = heading(22), modifier = Modifier.padding(top = 20.dp))
        OutlinedButton(onClick = onWrapped) { Text("Bastet Wrapped") }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = {
                chooseSaveFile()?.let { path ->
                    runCatching { store.exportBackup(path, songs) }
                        .onSuccess { onStatus("Backup saved to $path") }
                        .onFailure { onStatus("Backup failed: ${it.message}") }
                }
            }) { Text("Export backup") }
            OutlinedButton(onClick = {
                chooseOpenFile()?.let { path ->
                    runCatching { store.restoreBackup(path, songs) }
                        .onSuccess {
                            onScan(store.data.folders)
                            onStatus("Backup restored. Unmatched tracks may not appear in your collection.")
                        }
                        .onFailure { onStatus("Restore failed: ${it.message}") }
                }
            }) { Text("Restore backup") }
        }
        Text("Playback needs mpv. Install it with `sudo dnf install mpv`.", Modifier.padding(vertical = 14.dp), color = Muted)
    }
}

@Composable
private fun WrappedPage(store: ShelfStore, back: () -> Unit) {
    var period by remember { mutableStateOf("Month") }
    val start = when (period) {
        "Year" -> java.time.LocalDate.now().withDayOfYear(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        "All time" -> 0L
        else -> java.time.LocalDate.now().withDayOfMonth(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val listens = store.data.listens.filter { it.playedAt >= start }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
        TextButton(onClick = back, modifier = Modifier.padding(top = 8.dp)) { Text("Back to settings") }
        PageTitle("Bastet Wrapped", "Your listening stays on this device")
        Row { listOf("Month", "Year", "All time").forEach { FilterChip(period == it, { period = it }, label = { Text(it) }) } }
        Text("${listens.sumOf { it.listenedMs } / 60_000} minutes listened", style = heading(28), modifier = Modifier.padding(top = 20.dp))
        ranking("Top artists", listens.groupBy { it.band }.mapValues { e -> e.value.sumOf { it.listenedMs } })
        ranking("Top albums", listens.groupBy { "${it.album} · ${it.band}" }.mapValues { e -> e.value.sumOf { it.listenedMs } })
    }
}

@Composable
private fun AlbumRow(detail: String, album: RecordAlbum, onClick: (RecordAlbum) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick(album) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverTile(album.songs.firstOrNull(), Modifier.size(58.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(album.title, style = heading(18), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SongRow(song: Song, onPlay: () -> Unit, store: ShelfStore, onArtist: (String) -> Unit = {}) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row {
                TextButton(onClick = { onArtist(song.band) }, contentPadding = PaddingValues(0.dp)) {
                    Text(song.band, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(" · ${song.album}", color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        FavoriteControl(song.id in store.data.favoriteSongs) { store.toggleSong(song.id) }
        TextButton(onClick = {
            editText("Song note", store.data.notes["song:${song.id}"].orEmpty())
                ?.let { store.setNote("song:${song.id}", it) }
        }) {
            Text("Note")
        }
    }
}

@Composable
private fun PlayerBar(state: PlaybackState, player: MpvPlayer, palette: Palette, openTimer: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(palette.surface).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(200.dp)) {
            Text(state.song?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(state.song?.band.orEmpty(), color = palette.muted, fontSize = 12.sp, maxLines = 1)
        }
        TextButton(onClick = player::previous) { Text("◀") }
        Button(onClick = player::togglePause) { Text(if (state.playing) "Pause" else "Play") }
        TextButton(onClick = player::next) { Text("▶") }
        Slider(
            value = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f,
            onValueChange = { player.seek((it * state.durationMs).toLong()) },
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
        )
        Text("${clock(state.positionMs)} / ${clock(state.durationMs)}", color = palette.muted, fontSize = 12.sp)
        TextButton(onClick = openTimer) { Text(player.timerLabel()?.let { "Sleep · $it" } ?: "Sleep timer") }
    }
}

@Composable
private fun CoverTile(song: Song?, modifier: Modifier) {
    val image by produceState<BufferedImage?>(null, song?.id) {
        value = withContext(Dispatchers.IO) { song?.let(::readCoverImage) }
    }
    val cover = image
    Box(modifier.aspectRatio(1f).background(Card, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        if (cover == null) Text(song?.album?.firstOrNull()?.uppercase() ?: "♪", style = heading(24), color = Accent)
        else ImageBitmapImage(cover)
    }
}

private fun readCoverImage(song: Song): BufferedImage? {
    val bytes = embeddedCover(song) ?: return null
    val source = runCatching { ImageIO.read(bytes.inputStream()) }.getOrNull() ?: return null
    val scale = minOf(1.0, 512.0 / max(source.width, source.height))
    if (scale == 1.0) return source
    val resized = BufferedImage(
        (source.width * scale).toInt().coerceAtLeast(1),
        (source.height * scale).toInt().coerceAtLeast(1),
        BufferedImage.TYPE_INT_RGB,
    )
    resized.createGraphics().also { graphics ->
        graphics.drawImage(source, 0, 0, resized.width, resized.height, null)
        graphics.dispose()
    }
    return resized
}

@Composable
private fun ImageBitmapImage(image: BufferedImage) {
    androidx.compose.foundation.Image(
        bitmap = remember(image) { image.toComposeImageBitmap() }, contentDescription = null,
        modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop,
    )
}

@Composable
private fun FavoriteControl(favorite: Boolean, toggle: () -> Unit) {
    TextButton(onClick = toggle) { Text(if (favorite) "♥" else "♡", color = if (favorite) Accent else Muted, fontSize = 20.sp) }
}

@Composable
private fun PageTitle(title: String, detail: String) {
    Text(title, style = heading(34), modifier = Modifier.padding(top = 20.dp))
    Text(detail, color = Muted, modifier = Modifier.padding(bottom = 14.dp))
}

@Composable
private fun heading(size: Int) = androidx.compose.ui.text.TextStyle(
    fontSize = size.sp, fontWeight = FontWeight.SemiBold,
    fontFamily = MaterialTheme.typography.headlineMedium.fontFamily,
)
private val Accent @Composable get() = MaterialTheme.colorScheme.primary
private val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val Line @Composable get() = MaterialTheme.colorScheme.outline
private val Card @Composable get() = MaterialTheme.colorScheme.surface

private fun dailyAlbum(albums: List<RecordAlbum>, store: ShelfStore): RecordAlbum? {
    if (albums.isEmpty()) return null
    val monthAgo = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
    val pool = albums.filter { (store.data.lastPlayed[it.key] ?: 0L) < monthAgo }.ifEmpty { albums }
    return pool.sortedBy { it.key }[java.time.LocalDate.now().toEpochDay().mod(pool.size.toLong()).toInt()]
}

@Composable
private fun ranking(title: String, values: Map<String, Long>) {
    @Composable fun Rows() {
        Text(title, style = heading(22), modifier = Modifier.padding(top = 22.dp, bottom = 8.dp))
        values.entries.sortedByDescending { it.value }.take(5).forEachIndexed { index, item ->
            Text("${index + 1}. ${item.key} · ${item.value / 60_000} min", modifier = Modifier.padding(vertical = 4.dp))
        }
    }
    Rows()
}

private fun clock(ms: Long): String {
    val seconds = max(0, ms / 1000)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

private fun editText(title: String, initial: String): String? =
    chooseWithSwing { javax.swing.JOptionPane.showInputDialog(null, title, initial) as? String }

private val soundWorker = Executors.newSingleThreadExecutor()

private fun Modifier.uiSoundEffects(enabled: Boolean, theme: String) = pointerInput(enabled, theme) {
    if (!enabled) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var moved = false
        var released = false
        while (!released) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            if (event.changes.size != 1) moved = true
            val change = event.changes.firstOrNull() ?: break
            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
            released = !change.pressed
        }
        if (!moved && enabled) soundWorker.execute { playChime(theme) }
    }
}

private fun playChime(theme: String) {
    runCatching {
        val (first, second) = when (theme) {
            "grimoire" -> 392.0 to 587.33
            "vinyl" -> 329.63 to 440.0
            else -> 783.99 to 1046.5
        }
        val sampleRate = 22_050
        val length = sampleRate / 8
        val bytes = ByteArray(length * 2)
        for (sample in 0 until length) {
            val time = sample.toDouble() / sampleRate
            val fade = 1.0 - sample.toDouble() / length
            val wave = sin(2 * PI * first * time) + (if (time < 0.025) 0.0 else 0.5) * sin(2 * PI * second * time)
            val value = (wave * fade * fade * 2200).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            bytes[sample * 2] = value.toByte()
            bytes[sample * 2 + 1] = (value.toInt() shr 8).toByte()
        }
        val format = AudioFormat(sampleRate.toFloat(), 16, 1, true, false)
        AudioSystem.getSourceDataLine(format).use { line ->
            line.open(format, bytes.size)
            line.start()
            line.write(bytes, 0, bytes.size)
            line.drain()
        }
    }.onFailure { java.util.logging.Logger.getLogger("Bastet").warning("UI chime unavailable: ${it.message}") }
}

private fun chooseDirectories(): List<String>? = chooseWithSwing {
    val chooser = JFileChooser().apply {
        dialogTitle = "Choose music folders"
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        isMultiSelectionEnabled = true
    }
    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFiles.map { it.absolutePath } else null
}

private fun chooseSaveFile(): Path? = chooseWithSwing {
    val chooser = JFileChooser().apply {
        dialogTitle = "Export Bastet backup"
        selectedFile = File("bastet-backup.json")
        fileFilter = FileNameExtensionFilter("Bastet backup (*.json)", "json")
    }
    if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile.toPath() else null
}

private fun chooseOpenFile(): Path? = chooseWithSwing {
    val chooser = JFileChooser().apply {
        dialogTitle = "Restore Bastet backup"
        fileFilter = FileNameExtensionFilter("Bastet backup (*.json)", "json")
    }
    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile.toPath() else null
}

private fun chooseSong(songs: List<Song>): Song? = chooseWithSwing {
    val selected = javax.swing.JOptionPane.showInputDialog(null, "Choose a track", "Add track to playlist",
        javax.swing.JOptionPane.PLAIN_MESSAGE, null, songs.map { "${it.title} · ${it.band}" }.toTypedArray(), null) as? String
    songs.find { "${it.title} · ${it.band}" == selected }
}

private inline fun <T> chooseWithSwing(crossinline action: () -> T): T {
    if (SwingUtilities.isEventDispatchThread()) return action()
    var result: T? = null
    var failure: Throwable? = null
    SwingUtilities.invokeAndWait {
        try { result = action() } catch (error: Throwable) { failure = error }
    }
    failure?.let { throw it }
    @Suppress("UNCHECKED_CAST")
    return result as T
}
