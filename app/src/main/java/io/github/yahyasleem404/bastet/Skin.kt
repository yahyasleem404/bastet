package io.github.yahyasleem404.bastet

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int) = FontFamily(
    Font(res, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600)))
)

/** Everything that differs between themes. */
data class Skin(
    val id: String, val label: String, val about: String,
    val night: Color, val slate: Color, val line: Color, val snow: Color, val mist: Color, val accent: Color,
    val card: Color, val onCard: Color, val cardMuted: Color, val cardLabel: Color,
    val corner: Dp, val coverBorder: Color?, val heading: FontFamily, val headingWeight: FontWeight,
    val continueLabel: String, val recentLabel: String, val forgottenLabel: String,
    val texture: String = id,
)

val WinterSkin = Skin(
    "winter", "Winter", "Snow, mountains and frosted cards",
    Color(0xFF0D1217), Color(0xFF161E26), Color(0xFF222D37), Color(0xFFDCE4EA), Color(0xFF8D9DAC), Color(0xFFA9CBE0),
    Color(0x1AA9CBE0), Color(0xFFDCE4EA), Color(0xFF8D9DAC), Color(0xFFA9CBE0),
    14.dp, null, variable(R.font.cormorant), FontWeight.SemiBold,
    "Continue listening", "Recently added", "Under the snow",
)

val GrimoireSkin = Skin(
    "grimoire", "Grimoire", "Black, parchment and old-book type",
    Color(0xFF0E0A08), Color(0xFF1C130E), Color(0xFF3A2C1C), Color(0xFFE6D8B8), Color(0xFFA8946C), Color(0xFFD9B36C),
    Color(0xFFE6D8B8), Color(0xFF241A10), Color(0xFF5A4A30), Color(0xFF6E2A1E),
    0.dp, Color(0xFFB08D57), FontFamily(Font(R.font.fell)), FontWeight.Normal,
    "Where you left off", "Newly inscribed", "Forgotten pages",
)

val VinylSkin = Skin(
    "vinyl", "Vinyl shelf", "Warm wood, record spines and a turntable",
    Color(0xFF2A1A10), Color(0xFF4A2F1C), Color(0xFF5A3D28), Color(0xFFF3E3C6), Color(0xFFC3A983), Color(0xFFD9A441),
    Color(0xFF3A2517), Color(0xFFF3E3C6), Color(0xFFC3A983), Color(0xFFD9A441),
    8.dp, null, variable(R.font.fraunces), FontWeight.SemiBold,
    "On the turntable", "New in the crate", "Gathering dust",
)

val ObservatorySkin = Skin(
    "observatory", "The Observatory", "Emerald instrumentation and quiet listening",
    Color(0xFF080D0B), Color(0xFF0D1511), Color(0xFF20372A), Color(0xFFE2EEE6), Color(0xFF91A99A), Color(0xFF7DF0A7),
    Color(0xFF101B15), Color(0xFFE2EEE6), Color(0xFF91A99A), Color(0xFF7DF0A7),
    8.dp, Color(0xFF3C9A65), FontFamily.Monospace, FontWeight.Medium,
    "Return to the signal", "Recently discovered", "Beyond the archive",
    texture = "observatory",
)

val GoldenSkin = Skin(
    "golden", "The Golden Edition", "Charcoal, warm ivory and antique gold",
    Color(0xFF100E0B), Color(0xFF211B12), Color(0xFF3A2D1C), Color(0xFFF2E6CF), Color(0xFFB7A789), Color(0xFFD5AA55),
    Color(0xFF2B2114), Color(0xFFF2E6CF), Color(0xFFC5B28F), Color(0xFFD5AA55),
    18.dp, Color(0xFF9C783D), variable(R.font.cormorant), FontWeight.SemiBold,
    "Continue the listening", "Recently collected", "Out of rotation",
)

val SilversForestSkin = Skin(
    "silvers_forest", "Silver's Forest", "Deep evergreen, moss and moonlit silver",
    Color(0xFF08130F), Color(0xFF10231A), Color(0xFF294536), Color(0xFFE0EAE2), Color(0xFF9AAFA0), Color(0xFF83B98D),
    Color(0xFF193426), Color(0xFFE0EAE2), Color(0xFF9AAFA0), Color(0xFF9BC9A2),
    16.dp, Color(0xFF547B60), variable(R.font.cormorant), FontWeight.SemiBold,
    "Among the evergreens", "Freshly gathered", "Lost in the woods",
)

val Skins = listOf(GoldenSkin, WinterSkin, GrimoireSkin, VinylSkin, SilversForestSkin, ObservatorySkin)

object Look {
    var skin by mutableStateOf(GoldenSkin)
    var coverColors by mutableStateOf(true)
    var uiSounds by mutableStateOf(true)
}
