package io.github.yahyasleem404.bastet

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(
    name: String, onName: (String) -> Unit, chosenFolders: Int, tracks: List<Track>,
    podcastsEnabled: Boolean, onPodcastsEnabled: (Boolean) -> Unit,
    navigationOrder: List<String>, visibleNavigationTabs: Set<String>,
    onNavigationChange: (List<String>, Set<String>) -> Unit,
    homeSectionOrder: List<String>, visibleHomeSections: Set<String>,
    onHomeSectionsChange: (List<String>, Set<String>) -> Unit,
    chooseFolders: () -> Unit, openRecap: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var restoreFrom by remember { mutableStateOf<Uri?>(null) }
    fun say(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { writeBackup(context, uri, tracks) }.isSuccess }
            say(if (ok) "Backup saved" else "The backup could not be saved")
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreFrom = it }
    restoreFrom?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreFrom = null },
            title = { Text("Restore this backup?") },
            text = { Text("It replaces the data included in the selected backup. Version 2 backups also restore podcast subscriptions and saved playback state; older version 1 backups do not. Downloaded podcast audio files are never included and must be downloaded again.") },
            confirmButton = {
                TextButton(onClick = {
                    restoreFrom = null
                    scope.launch {
                        val message = withContext(Dispatchers.IO) {
                            runCatching { restoreBackup(context, uri, tracks) }.getOrNull()
                        }
                        say(message ?: "That file is not a readable Bastet backup")
                        if (message != null) (context as? Activity)?.recreate()
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { restoreFrom = null }) { Text("Cancel") } },
        )
    }
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Header("Settings", "Make it yours")
        OutlinedTextField(
            name, onName, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Your name") },
        )

        Text("Features", Modifier.padding(top = 24.dp, bottom = 4.dp), style = serif(22))
        Row(
            Modifier.fillMaxWidth()
                .toggleable(value = podcastsEnabled, role = Role.Switch, onValueChange = onPodcastsEnabled)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Text("Podcasts")
                Text("Show or hide Podcasts. Your shows and downloads are kept when disabled.", color = Mist, fontSize = 12.sp)
            }
            Switch(checked = podcastsEnabled, onCheckedChange = null)
        }

        Text("Navigation", Modifier.padding(top = 24.dp, bottom = 4.dp), style = serif(22))
        Text(
            "Choose which destinations appear and arrange their order. Home is always available.",
            color = Mist, fontSize = 12.sp,
        )
        val navigationLabels = listOf(
            "home" to "Home",
            "tracks" to "Tracks",
            "artists" to "Artists",
            "albums" to "Albums",
            "favorites" to "Favorites",
            "playlists" to "Playlists",
            "podcasts" to "Podcasts",
        )
        navigationOrder.forEachIndexed { index, id ->
            val label = navigationLabels.firstOrNull { it.first == id }?.second ?: return@forEachIndexed
            val enabled = id != "home" && (id != "podcasts" || podcastsEnabled)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = id == "home" || id in visibleNavigationTabs,
                    onCheckedChange = { checked ->
                        val updated = visibleNavigationTabs.toMutableSet().apply {
                            if (checked) add(id) else remove(id)
                        }
                        onNavigationChange(navigationOrder, updated)
                    },
                    enabled = enabled,
                )
                Column(Modifier.weight(1f).padding(start = 6.dp, end = 8.dp)) {
                    Text(label)
                    if (id == "home") {
                        Text("Your primary destination", color = Mist, fontSize = 11.sp)
                    } else if (id == "podcasts" && !podcastsEnabled) {
                        Text("Enable Podcasts in Features to show it", color = Mist, fontSize = 11.sp)
                    }
                }
                IconButton(
                    onClick = {
                        val updated = navigationOrder.toMutableList()
                        val moved = updated.removeAt(index)
                        updated.add(index - 1, moved)
                        onNavigationChange(updated, visibleNavigationTabs)
                    },
                    enabled = index > 0,
                ) { Text("↑", color = if (index > 0) Snow else Mist) }
                IconButton(
                    onClick = {
                        val updated = navigationOrder.toMutableList()
                        val moved = updated.removeAt(index)
                        updated.add(index + 1, moved)
                        onNavigationChange(updated, visibleNavigationTabs)
                    },
                    enabled = index < navigationOrder.lastIndex,
                ) { Text("↓", color = if (index < navigationOrder.lastIndex) Snow else Mist) }
            }
        }

        Text("Home screen", Modifier.padding(top = 24.dp, bottom = 4.dp), style = serif(22))
        Text("Choose which Home sections appear and arrange their order. The greeting and search stay at the top.", color = Mist, fontSize = 12.sp)
        val homeSectionLabels = listOf(
            "quote" to "Quote",
            "album_of_day" to "Album of the day",
            "continue_listening" to "Continue listening",
            "recently_added" to "Recently added",
            "wrapped" to "Bastet Wrapped",
            "favorite_artists" to "Favorite artists",
        )
        homeSectionOrder.forEachIndexed { index, id ->
            val label = homeSectionLabels.firstOrNull { it.first == id }?.second ?: return@forEachIndexed
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = id in visibleHomeSections, onCheckedChange = { checked ->
                    val updated = visibleHomeSections.toMutableSet().apply { if (checked) add(id) else remove(id) }
                    onHomeSectionsChange(homeSectionOrder, updated)
                })
                Text(label, Modifier.weight(1f).padding(start = 6.dp, end = 8.dp))
                IconButton(onClick = {
                    val updated = homeSectionOrder.toMutableList()
                    val moved = updated.removeAt(index)
                    updated.add(index - 1, moved)
                    onHomeSectionsChange(updated, visibleHomeSections)
                }, enabled = index > 0) { Text("↑", color = if (index > 0) Snow else Mist) }
                IconButton(onClick = {
                    val updated = homeSectionOrder.toMutableList()
                    val moved = updated.removeAt(index)
                    updated.add(index + 1, moved)
                    onHomeSectionsChange(updated, visibleHomeSections)
                }, enabled = index < homeSectionOrder.lastIndex) { Text("↓", color = if (index < homeSectionOrder.lastIndex) Snow else Mist) }
            }
        }
        Text("Theme", Modifier.padding(top = 24.dp, bottom = 4.dp), style = serif(22))
        Skins.forEach { skin ->
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (Look.skin == skin) skin.accent.copy(alpha = .09f) else Color.Transparent)
                    .border(
                        1.dp,
                        if (Look.skin == skin) skin.accent.copy(alpha = .42f) else Color.Transparent,
                        RoundedCornerShape(14.dp),
                    )
                    .selectable(selected = Look.skin == skin, role = Role.RadioButton) { Look.skin = skin }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(36.dp).background(skin.night, CircleShape).border(6.dp, skin.accent, CircleShape))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(skin.label)
                    Text(skin.about, color = Mist, fontSize = 12.sp)
                }
                RadioButton(selected = Look.skin == skin, onClick = null)
            }
        }

        Text("Custom palette", Modifier.padding(top = 20.dp, bottom = 4.dp), style = serif(20))
        Text(
            "Choose a hue on the color wheel or enter an exact HEX value. Changes apply immediately and are saved automatically.",
            color = Mist, fontSize = 12.sp,
        )
        PaletteColorField("Background", Look.skin.night) { color ->
            Look.skin = Look.skin.copy(id = "custom", label = "Custom palette", about = "Your own color palette", night = color)
        }
        PaletteColorField("Surface", Look.skin.slate) { color ->
            Look.skin = Look.skin.copy(id = "custom", label = "Custom palette", about = "Your own color palette", slate = color, card = color)
        }
        PaletteColorField("Borders and dividers", Look.skin.line) { color ->
            Look.skin = Look.skin.copy(id = "custom", label = "Custom palette", about = "Your own color palette", line = color)
        }
        PaletteColorField("Primary text", Look.skin.snow) { color ->
            Look.skin = Look.skin.copy(id = "custom", label = "Custom palette", about = "Your own color palette", snow = color, onCard = color)
        }
        PaletteColorField("Secondary text", Look.skin.mist) { color ->
            Look.skin = Look.skin.copy(id = "custom", label = "Custom palette", about = "Your own color palette", mist = color, cardMuted = color)
        }
        PaletteColorField("Accent", Look.skin.accent) { color ->
            Look.skin = Look.skin.copy(id = "custom", label = "Custom palette", about = "Your own color palette",
                accent = color, cardLabel = color, coverBorder = color)
        }

        Row(
            Modifier.fillMaxWidth()
                .toggleable(value = Look.coverColors, role = Role.Switch) { Look.coverColors = it }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Text("Colors from album covers")
                Text("Turn off to keep the theme's own colors", color = Mist, fontSize = 12.sp)
            }
            Switch(checked = Look.coverColors, onCheckedChange = null)
        }
        Row(
            Modifier.fillMaxWidth()
                .toggleable(value = Look.uiSounds, role = Role.Switch) { Look.uiSounds = it }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Text("Interface sounds")
                Text("Theme-matched chimes for taps and selections", color = Mist, fontSize = 12.sp)
            }
            Switch(checked = Look.uiSounds, onCheckedChange = null)
        }

        HorizontalDivider(color = Line)
        Text("Library", Modifier.padding(top = 20.dp, bottom = 8.dp), style = serif(22))
        OutlinedButton(onClick = chooseFolders) {
            Text(if (chosenFolders == 0) "Music folders: all" else "Music folders: ${count(chosenFolders, "folder")}")
        }

        Text("Listening", Modifier.padding(top = 24.dp, bottom = 8.dp), style = serif(22))
        OutlinedButton(onClick = openRecap) { Text("Bastet Wrapped") }

        Text("Backup", Modifier.padding(top = 24.dp, bottom = 4.dp), style = serif(22))
        Text("Backs up your collection, settings, podcast subscriptions and saved playback state. Music files and downloaded podcast audio are not copied; podcast downloads must be downloaded again after reinstall.", color = Mist, fontSize = 12.sp)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { save.launch("bastet-backup-${LocalDate.now()}.json") }) { Text("Back up") }
            OutlinedButton(onClick = { pick.launch(arrayOf("application/json", "application/octet-stream")) }) { Text("Restore") }
        }

        Text("About", Modifier.padding(top = 24.dp, bottom = 8.dp), style = serif(22))
        Text("Bastet $version")
        Text("Developed by Yahya and Claude", Modifier.padding(bottom = 32.dp), color = Mist)
    }
}


@Composable
private fun PaletteColorField(label: String, color: Color, onColorChange: (Color) -> Unit) {
    var hex by remember(color) {
        mutableStateOf("%06X".format(color.value.toLong() and 0xFFFFFF))
    }
    val hsv = remember(color) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }
    }
    var selectedHue by remember(color) { mutableFloatStateOf(hsv[0]) }
    val currentHsv by rememberUpdatedState(hsv)
    val onCurrentColorChange by rememberUpdatedState(onColorChange)
    val wheelColors = remember {
        (0..360 step 30).map { Color.hsv(it.toFloat(), 1f, 1f) }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(
                Modifier.size(112.dp).pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun updateHue(position: Offset) {
                            val dx = position.x - size.width / 2f
                            val dy = position.y - size.height / 2f
                            val hue = ((Math.toDegrees(kotlin.math.atan2(dy, dx).toDouble()) + 360.0) % 360.0).toFloat()
                            selectedHue = hue
                            val saturation = currentHsv[1].coerceAtLeast(.55f)
                            val value = currentHsv[2].coerceAtLeast(.65f)
                            onCurrentColorChange(Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value))))
                        }
                        updateHue(down.position)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            updateHue(change.position)
                            change.consume()
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                }
            ) {
                drawCircle(brush = Brush.sweepGradient(wheelColors))
                drawCircle(
                    color = Color.White.copy(alpha = .95f),
                    radius = size.minDimension * .055f,
                    center = Offset(
                        size.width / 2f + kotlin.math.cos(Math.toRadians(selectedHue.toDouble())).toFloat() * size.minDimension * .39f,
                        size.height / 2f + kotlin.math.sin(Math.toRadians(selectedHue.toDouble())).toFloat() * size.minDimension * .39f,
                    ),
                )
            }
            Box(
                Modifier.padding(start = 12.dp).size(38.dp).clip(CircleShape).background(color)
                    .border(1.dp, Mist.copy(alpha = .5f), CircleShape)
            )
            OutlinedTextField(
                value = hex,
                onValueChange = { input ->
                    val cleaned = input.removePrefix("#")
                        .filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
                        .take(6).uppercase()
                    hex = cleaned
                    if (cleaned.length == 6) {
                        runCatching { Color(android.graphics.Color.parseColor("#$cleaned")) }
                            .onSuccess(onColorChange)
                    }
                },
                modifier = Modifier.weight(1f).padding(start = 12.dp),
                label = { Text("HEX") },
                prefix = { Text("#") },
                singleLine = true,
            )
        }
    }
}
