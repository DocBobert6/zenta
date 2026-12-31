package app.zenta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.CatalogItem
import app.zenta.ItemKind
import app.zenta.ZentaFormat
import app.zenta.toTrack
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

/** Real artwork for a catalogue item, generated art underneath. */
@Composable
fun CatalogArtwork(
    item: CatalogItem,
    modifier: Modifier = Modifier,
    radius: androidx.compose.ui.unit.Dp = ZentaTokens.TileRadius,
    glyphSize: Int = 88,
) {
    val track = item.toTrack()
    Box(modifier.clip(RoundedCornerShape(radius))) {
        Artwork(track.art, track.pattern, track.glyph, Modifier.fillMaxSize(), radius, glyphSize)
        val url = item.thumbnailUrl
        if (url != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Small text pill action: pin, add, play. Accent when active. */
@Composable
fun ActionPill(
    label: String,
    active: Boolean,
    accent: Color,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (active) accent else Color.White.copy(alpha = 0.07f))
            .border(
                1.dp,
                if (active) accent else Color.White.copy(alpha = 0.20f),
                CircleShape,
            )
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 7.dp)
            .semantics { contentDescription = description },
    ) {
        Text(
            label,
            color = if (active) Color.Black else ZentaTokens.Ink,
            fontFamily = Selawik,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
        )
    }
}

/**
 * One catalogue row with pin and add actions, so pinning and
 * collecting work from anywhere a song, artist, album or playlist
 * appears. Browse links carry no actions.
 */
@Composable
fun CatalogRow(
    item: CatalogItem,
    accent: Color,
    pinned: Boolean,
    collected: Boolean,
    loved: Boolean = false,
    side: String = "",
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleCollected: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CatalogArtwork(
            item,
            Modifier.size(48.dp),
            radius = if (item.kind == ItemKind.Artist) {
                24.dp
            } else {
                ZentaTokens.ThumbRadius
            },
            glyphSize = 40,
        )
        Spacer(Modifier.width(15.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                color = ZentaTokens.Ink,
                fontFamily = Selawik,
                fontWeight = FontWeight.Normal,
                fontSize = 19.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item.subtitle,
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (loved) {
            Text("♥", color = ZentaTokens.Magenta, fontSize = 16.sp)
            Spacer(Modifier.width(8.dp))
        }
        val sideText = side.ifBlank {
            item.durationSeconds?.let { ZentaFormat.formatDuration(it) } ?: ""
        }
        if (sideText.isNotEmpty()) {
            Text(
                sideText,
                color = if (sideText.startsWith("●")) accent else ZentaTokens.Faint,
                fontFamily = Selawik,
                fontSize = 13.sp,
            )
            Spacer(Modifier.width(8.dp))
        }
        if (item.kind != ItemKind.Browse) {
            ActionPill(
                label = if (pinned) "pinned" else "pin",
                active = pinned,
                accent = accent,
                description = if (pinned) {
                    "Unpin ${item.title}"
                } else {
                    "Pin ${item.title} to quickplay"
                },
            ) { onTogglePin() }
            Spacer(Modifier.width(7.dp))
            ActionPill(
                label = if (collected) "added" else "add",
                active = collected,
                accent = accent,
                description = if (collected) {
                    "Remove ${item.title} from collection"
                } else {
                    "Add ${item.title} to collection"
                },
            ) { onToggleCollected() }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(ZentaTokens.Line))
}

/** Honest empty state in the Zune voice: what is missing, how to fill it. */
@Composable
fun EmptyState(title: String, body: String, accent: Color) {
    Column(Modifier.padding(vertical = 18.dp)) {
        Text(
            title,
            color = accent,
            fontFamily = Selawik,
            fontWeight = FontWeight.Light,
            fontSize = 27.sp,
            lineHeight = 31.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            color = ZentaTokens.Dim,
            fontFamily = Selawik,
            fontSize = 15.sp,
            lineHeight = 22.sp,
        )
    }
}
