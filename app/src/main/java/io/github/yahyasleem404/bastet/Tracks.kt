package io.github.yahyasleem404.bastet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player

private val trackSortLabels = listOf("Title", "Artist", "Album", "Recently added", "Duration")

@Composable
fun TracksScreen(
    tracks: List<Track>,
    query: String,
    onQuery: (String) -> Unit,
    sort: Int,
    onSort: (Int) -> Unit,
    collection: CollectionStore,
    onPlay: (List<Track>, Int, Boolean) -> Unit,
    player: Player?,
) {
    val visible = remember(tracks, query, sort) {
        val search = query.trim()
        val matching = if (search.isEmpty()) tracks else tracks.filter { track ->
            track.title.contains(search, ignoreCase = true) ||
                track.artist.contains(search, ignoreCase = true) ||
                track.band.contains(search, ignoreCase = true) ||
                track.album.contains(search, ignoreCase = true) ||
                track.folder.contains(search, ignoreCase = true)
        }
        when (sort) {
            1 -> matching.sortedWith(compareBy<Track> { it.artist.lowercase() }.thenBy { it.title.lowercase() })
            2 -> matching.sortedWith(compareBy<Track> { it.album.lowercase() }.thenBy { it.number }.thenBy { it.title.lowercase() })
            3 -> matching.sortedByDescending { it.added }
            4 -> matching.sortedByDescending { it.durationMs }
            else -> matching.sortedBy { it.title.lowercase() }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 24.dp)) {
                Header("Tracks", "${count(visible.size, "track")} in your music library")
                OutlinedTextField(
                    value = query,
                    onValueChange = onQuery,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("Search songs, artists or albums") },
                    trailingIcon = {
                        if (query.isNotEmpty()) TextButton(onClick = { onQuery("") }) { Text("Clear") }
                    },
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    trackSortLabels.forEachIndexed { index, label ->
                        FilterChip(
                            selected = sort == index,
                            onClick = { onSort(index) },
                            label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                        )
                    }
                }
                if (visible.isEmpty()) {
                    Text(
                        if (query.isBlank()) "No music tracks found." else "No tracks match your search.",
                        Modifier.padding(vertical = 24.dp),
                        color = Mist,
                    )
                }
            }
        }
        itemsIndexed(visible, key = { _, track -> track.id }) { index, track ->
            Row(
                Modifier.fillMaxWidth()
                    .clickable { onPlay(visible, index, false) }
                    .padding(horizontal = 24.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(track.albumId, Modifier.width(48.dp), requestedSize = 160)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${track.artist} · ${track.album}",
                        color = Mist,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(clock(track.durationMs), color = Mist, fontSize = 11.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FavoriteButton(track.id in collection.data.favoriteSongs, track.title) {
                            collection.toggleSong(track.id)
                        }
                        PlaylistButton(track.id, collection)
                        TrackQueueActions(track, player)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = Line)
        }
    }
}
