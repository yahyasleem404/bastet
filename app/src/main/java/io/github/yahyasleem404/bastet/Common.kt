package io.github.yahyasleem404.bastet

import android.graphics.Bitmap
import android.util.Size
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val Night: Color get() = Look.skin.night
val Slate: Color get() = Look.skin.slate
val Line: Color get() = Look.skin.line
val Snow: Color get() = Look.skin.snow
val Mist: Color get() = Look.skin.mist
val Ice: Color get() = Look.skin.accent

fun serif(size: Int) =
    TextStyle(fontFamily = Look.skin.heading, fontWeight = Look.skin.headingWeight, fontSize = size.sp)

fun count(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

fun clock(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun Header(title: String, detail: String, kicker: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 30.dp, bottom = 18.dp)) {
        if (kicker != null) {
            Text(
                kicker.uppercase(),
                color = Ice,
                fontSize = 10.sp,
                letterSpacing = 2.2.sp,
            )
            Spacer(Modifier.height(7.dp))
        }
        Text(title, style = serif(36), lineHeight = 40.sp, color = Snow)
        Text(detail, Modifier.padding(top = 5.dp), color = Mist, fontSize = 12.sp, letterSpacing = .25.sp)
        Spacer(Modifier.height(15.dp))
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Box(Modifier.width(34.dp).height(1.dp).background(Ice.copy(alpha = .9f)))
            Box(Modifier.padding(start = 5.dp).width(5.dp).height(5.dp).background(Ice, RoundedCornerShape(50)))
            Box(Modifier.padding(start = 5.dp).weight(1f).height(1.dp).background(Line))
        }
    }
}

/** A square cover. The caller's modifier sets its width. */
@Composable
fun Cover(albumId: Long, modifier: Modifier, requestedSize: Int = 720) {
    val context = LocalContext.current
    val art by produceState<Bitmap?>(null, albumId, requestedSize) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.loadThumbnail(albumArt(albumId), Size(requestedSize, requestedSize), null)
            }.getOrNull()
        }
    }
    val corner = RoundedCornerShape(Look.skin.corner.coerceAtMost(14.dp))
    val border = Look.skin.coverBorder
    val framed = modifier.aspectRatio(1f).shadow(8.dp, corner).clip(corner)
    val shape = if (border != null) framed.border(2.dp, border, corner) else framed
    Crossfade(targetState = art, label = "album artwork") { bitmap ->
        if (bitmap != null) Image(bitmap.asImageBitmap(), null, shape, contentScale = ContentScale.Crop)
        else Box(shape.background(Line))
    }
}
