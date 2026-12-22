package io.github.yahyasleem404.bastet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(name: String, onName: (String) -> Unit, chosenFolders: Int, chooseFolders: () -> Unit) {
    val context = LocalContext.current
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Header("Settings", "Make it yours")
        OutlinedTextField(
            name, onName, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Your name") },
        )

        Text("Theme", Modifier.padding(top = 24.dp, bottom = 4.dp), style = serif(22))
        Skins.forEach { skin ->
            Row(
                Modifier.fillMaxWidth()
                    .selectable(selected = Look.skin == skin, role = Role.RadioButton) { Look.skin = skin }
                    .padding(vertical = 8.dp),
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

        HorizontalDivider(color = Line)
        Text("Library", Modifier.padding(top = 20.dp, bottom = 8.dp), style = serif(22))
        OutlinedButton(onClick = chooseFolders) {
            Text(if (chosenFolders == 0) "Music folders: all" else "Music folders: ${count(chosenFolders, "folder")}")
        }

        Text("About", Modifier.padding(top = 24.dp, bottom = 8.dp), style = serif(22))
        Text("Bastet $version")
        Text("Developed by Yahya and Claude", Modifier.padding(bottom = 32.dp), color = Mist)
    }
}
