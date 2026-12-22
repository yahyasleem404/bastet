package io.github.yahyasleem404.bastet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A listen counts as a play after 30 seconds. */
private const val PLAY_MS = 30_000L

private data class Rank(val name: String, val detail: String, val ms: Long, val plays: Int)

private fun top(listens: List<Listen>, key: (Listen) -> Pair<String, String>) = listens.groupBy(key)
    .map { (k, list) -> Rank(k.first, k.second, list.sumOf { it.ms }, list.count { it.ms >= PLAY_MS }) }
    .filter { it.plays > 0 }
    .sortedWith(compareByDescending<Rank> { it.plays }.thenByDescending { it.ms })
    .take(5)

@Composable
fun RecapScreen(close: () -> Unit) {
    val context = LocalContext.current
    var period by rememberSaveable { mutableIntStateOf(0) }
    val listens by produceState<List<Listen>?>(null, period) {
        value = null
        value = withContext(Dispatchers.IO) {
            val today = LocalDate.now()
            val from = when (period) {
                0 -> today.withDayOfMonth(1)
                1 -> today.withDayOfYear(1)
                else -> null
            }
            StatsDb.get(context).since(from?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: 0)
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)) {
        item {
            TextButton(onClick = close) { Text("Back") }
            Header("Bastet Wrapped", "Counted on this phone, seen only by you")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("This month", "This year", "All time").forEachIndexed { i, label ->
                    FilterChip(selected = period == i, onClick = { period = i }, label = { Text(label) })
                }
            }
        }
        val all = listens
        if (all == null) return@LazyColumn
        val plays = all.count { it.ms >= PLAY_MS }
        if (plays == 0) {
            item { Text("Nothing counted yet. Play some music and come back.", Modifier.padding(top = 24.dp), color = Mist) }
            return@LazyColumn
        }
        item {
            Column(
                Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(Look.skin.corner))
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Look.skin.slate, Look.skin.card))).padding(22.dp),
            ) {
                Text("${all.sumOf { it.ms } / 60_000}", style = serif(60), color = Look.skin.accent, lineHeight = 64.sp)
                Text("MINUTES OF MUSIC", color = Look.skin.cardLabel, fontSize = 10.sp, letterSpacing = 1.8.sp)
                val songs = all.filter { it.ms >= PLAY_MS }.distinctBy { Triple(it.title, it.band, it.album) }.size
                Text(
                    "${count(plays, "play")} · ${count(songs, "different song")}",
                    Modifier.padding(top = 8.dp), color = Look.skin.cardMuted, fontSize = 13.sp,
                )
            }
        }
        val sections = listOf(
            "Top artists" to top(all) { it.band to "" },
            "Top albums" to top(all) { it.album to it.band },
            "Top songs" to top(all) { it.title to it.band },
        )
        sections.forEach { (title, ranks) ->
            item {
                Text(title, Modifier.padding(top = 24.dp, bottom = 8.dp), style = serif(24))
                ranks.forEachIndexed { i, rank ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text("${i + 1}", Modifier.width(32.dp), style = serif(22), color = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text(rank.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val who = if (rank.detail.isEmpty()) "" else "${rank.detail} · "
                            Text(
                                "$who${count(rank.plays, "play")} · ${rank.ms / 60_000} min",
                                color = Mist, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** One record a day from those not heard in the 30 days before today. */
@Composable
fun rememberAlbumOfTheDay(albums: List<Album>): Album? {
    val context = LocalContext.current
    val today = LocalDate.now()
    val pick by produceState<Album?>(null, albums, today) {
        value = withContext(Dispatchers.IO) {
            val start = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val recent = StatsDb.get(context).since(start - 30L * 86_400_000)
                .filter { it.at < start && it.ms >= PLAY_MS }.map { it.band to it.album }.toSet()
            val sorted = albums.sortedBy { it.key }
            val pool = sorted.filter { (it.band to it.title) !in recent }.ifEmpty { sorted }
            if (pool.isEmpty()) null else pool[(today.toEpochDay() % pool.size).toInt()]
        }
    }
    return pick
}
