package io.github.yahyasleem404.bastet

import android.content.Context
import android.graphics.Bitmap
import android.util.Size
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** accent is for buttons and highlights, wash is a dark background of the same hue. */
data class Tint(val accent: Color, val wash: Color)

private fun tintOf(context: Context, albumId: Long): Tint? = runCatching {
    val art = context.contentResolver.loadThumbnail(albumArt(albumId), Size(160, 160), null)
        .copy(Bitmap.Config.ARGB_8888, false)
    val palette = Palette.from(art).generate()
    val swatch = palette.vibrantSwatch ?: palette.lightVibrantSwatch
        ?: palette.darkVibrantSwatch ?: palette.dominantSwatch
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(swatch!!.rgb, hsl)
    // Black and white covers have no real hue, so they keep the winter colors.
    if (hsl[1] < 0.15f || hsl[2] < 0.08f || hsl[2] > 0.95f) return null
    // Fixed lightness keeps text and icons readable on any cover.
    fun shade(saturation: Float, lightness: Float) =
        Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], saturation, lightness)))
    Tint(shade(hsl[1].coerceAtMost(0.65f), 0.74f), shade(hsl[1].coerceAtMost(0.45f), 0.13f))
}.getOrNull()

@Composable
fun rememberTint(albumId: Long?): Tint {
    val context = LocalContext.current
    val source = albumId.takeIf { Look.coverColors }
    val cover by produceState<Tint?>(null, source) {
        value = source?.let { withContext(Dispatchers.IO) { tintOf(context, it) } }
    }
    // Without a usable cover color, the theme's own colors apply.
    val accent by animateColorAsState(cover?.accent ?: Ice, tween(600), label = "accent")
    val wash by animateColorAsState(cover?.wash ?: Slate, tween(600), label = "wash")
    return Tint(accent, wash)
}

@Composable
fun Tinted(tint: Tint, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme.copy(
        primary = tint.accent,
        secondaryContainer = tint.accent.copy(alpha = 0.28f),
        onSecondaryContainer = Snow,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
