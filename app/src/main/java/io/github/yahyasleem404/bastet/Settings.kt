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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(
    name: String, onName: (String) -> Unit, chosenFolders: Int, tracks: List<Track>,
    podcastsEnabled: Boolean, onPodcastsEnabled: (Boolean) -> Unit,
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
            text = { Text("It replaces your current favorites, notes, playlists, history and settings.") },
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
        Text("Save a copy somewhere safe, such as your Drive.", color = Mist, fontSize = 12.sp)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { save.launch("bastet-backup-${LocalDate.now()}.json") }) { Text("Back up") }
            OutlinedButton(onClick = { pick.launch(arrayOf("application/json", "application/octet-stream")) }) { Text("Restore") }
        }

        Text("About", Modifier.padding(top = 24.dp, bottom = 8.dp), style = serif(22))
        Text("Bastet $version")
        Text("Developed by Yahya and Claude", Modifier.padding(bottom = 32.dp), color = Mist)
    }
}
