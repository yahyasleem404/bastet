package io.github.yahyasleem404.bastet

import android.graphics.Bitmap
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val Night = Color(0xFF0D1217)
val Slate = Color(0xFF161E26)
val Line = Color(0xFF222D37)
val Snow = Color(0xFFDCE4EA)
val Mist = Color(0xFF8D9DAC)
val Ice = Color(0xFFA9CBE0)

fun serif(size: Int) = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = size.sp)

fun count(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

fun clock(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun Header(title: String, detail: String, kicker: String? = null) {
    Column(Modifier.padding(top = 28.dp, bottom = 16.dp)) {
        if (kicker != null) Text(kicker, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
        Text(title, style = serif(38), lineHeight = 44.sp)
        Text(detail, color = Mist, fontSize = 13.sp)
    }
}

/** A square cover. The caller's modifier sets its width. */
@Composable
fun Cover(albumId: Long, modifier: Modifier) {
    val context = LocalContext.current
    val art by produceState<Bitmap?>(null, albumId) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.loadThumbnail(albumArt(albumId), Size(720, 720), null)
            }.getOrNull()
        }
    }
    val shape = modifier.aspectRatio(1f).clip(RoundedCornerShape(6.dp))
    val bitmap = art
    if (bitmap != null) Image(bitmap.asImageBitmap(), null, shape, contentScale = ContentScale.Crop)
    else Box(shape.background(Color(0xFF2B3A48)))
}
