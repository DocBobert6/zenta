package app.zenta.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.zenta.R

// Design tokens from the approved mockup: black canvas, white type,
// signature magenta identity, adaptive accent drawn from artwork.
object ZentaTokens {
    val Canvas = Color(0xFF000000)
    val Ink = Color(0xFFFFFFFF)
    val Dim = Color(0xFFB8B2B8)
    val Faint = Color(0xFF7A747A)
    val Line = Color(0x26FFFFFF)
    val Magenta = Color(0xFFF10DA2)
    val Acrylic = Color(0xE6141214)
    val AcrylicBorder = Color(0x2EFFFFFF)
    val TileRadius = 24.dp
    val ThumbRadius = 14.dp
    val CardRadius = 28.dp
    val PagePadding = 22.dp
}

// Selawik (SIL OFL 1.1), bundled unmodified; system font is the
// fallback for scripts Selawik does not cover.
val Selawik = FontFamily(
    Font(R.font.selawik_light, FontWeight.Light),
    Font(R.font.selawik_semilight, FontWeight.Normal),
    Font(R.font.selawik_regular, FontWeight.Medium),
    Font(R.font.selawik_semibold, FontWeight.SemiBold),
    Font(R.font.selawik_bold, FontWeight.Bold),
)
