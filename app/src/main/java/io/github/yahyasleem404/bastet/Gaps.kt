package io.github.yahyasleem404.bastet

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

/** Albums a band has released that are not on the shelf yet. Typed in by hand. */
@Composable
fun MissingAlbums(band: Band) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("bastet", Context.MODE_PRIVATE) }
    var all by remember { mutableStateOf(prefs.getString("gaps", "{}")!!) }
    val root = runCatching { JSONObject(all) }.getOrDefault(JSONObject())
    val saved = root.optJSONArray(band.name)
    val missing = (0 until (saved?.length() ?: 0)).map { saved!!.getString(it) }
    var adding by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    fun save(next: List<String>) {
        root.put(band.name, JSONArray(next))
        all = root.toString()
        prefs.edit().putString("gaps", all).apply()
    }

    // An entry disappears from view once an album of that name is on the shelf.
    val wanted = missing.filter { name -> band.albums.none { it.title.equals(name, ignoreCase = true) } }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 20.dp),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        color = Slate.copy(alpha = .58f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Line),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("COLLECTION TRACKER", color = Ice, fontSize = 10.sp, letterSpacing = 1.8.sp)
            Text("Missing from your shelf", Modifier.padding(top = 5.dp), style = serif(22))
            wanted.forEach { name ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), color = Mist)
                    TextButton(onClick = { save(missing - name) }) { Text("Remove") }
                }
            }
            TextButton(onClick = { adding = true }) { Text("+ Add an album") }
        }
    }
    if (adding) AlertDialog(
        onDismissRequest = { adding = false },
        title = { Text("Missing album") },
        text = { OutlinedTextField(draft, { draft = it }, singleLine = true, label = { Text("Album title") }) },
        confirmButton = {
            TextButton(onClick = {
                val name = draft.trim()
                if (name.isNotEmpty() && name !in missing) save(missing + name)
                draft = ""
                adding = false
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
    )
}
