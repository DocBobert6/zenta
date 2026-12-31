package app.zenta.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.ArtPattern
import app.zenta.Track
import coil3.request.crossfade

// Generated flat-shape typographic artwork, as in the mockup: solid
// colour, one pattern, oversized lowercase glyph bleeding off the edge.
@Composable
fun Artwork(
    art: Color,
    pattern: ArtPattern,
    glyph: String,
    modifier: Modifier = Modifier,
    radius: Dp = ZentaTokens.TileRadius,
    glyphSize: Int = 96,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(radius))
            .background(art),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val dark = Color.Black.copy(alpha = 0.24f)
            val light = Color.White.copy(alpha = 0.17f)
            when (pattern) {
                ArtPattern.Stripes -> {
                    var x = -size.height
                    while (x < size.width) {
                        drawLine(dark, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = size.width / 9f)
                        x += size.width / 4.5f
                    }
                }
                ArtPattern.Ring -> {
                    drawCircle(
                        color = light,
                        radius = size.minDimension * 0.42f,
                        center = Offset(size.width * 0.72f, size.height * 0.30f),
                        style = Stroke(width = size.minDimension * 0.13f),
                    )
                }
                ArtPattern.Dots -> {
                    val step = size.minDimension / 5f
                    var row = 0
                    var y = step / 2f
                    while (y < size.height) {
                        var x = step / 2f + if (row % 2 == 0) 0f else step / 2f
                        while (x < size.width) {
                            drawCircle(dark, radius = step / 5f, center = Offset(x, y))
                            x += step
                        }
                        y += step
                        row++
                    }
                }
                ArtPattern.Check -> {
                    drawCircle(dark, radius = size.minDimension * 0.30f, center = Offset(size.width * 0.26f, size.height * 0.26f))
                    drawCircle(light, radius = size.minDimension * 0.30f, center = Offset(size.width * 0.76f, size.height * 0.76f))
                }
                ArtPattern.Bars -> {
                    val barWidth = size.width / 7f
                    var x = 0f
                    var i = 0
                    while (x < size.width) {
                        if (i % 2 == 0) {
                            drawRect(dark, topLeft = Offset(x, 0f), size = Size(barWidth, size.height))
                        }
                        x += barWidth
                        i++
                    }
                }
                ArtPattern.Split -> {
                    drawRect(
                        dark,
                        topLeft = Offset(size.width * 0.55f, 0f),
                        size = Size(size.width * 0.45f, size.height),
                    )
                    drawCircle(light, radius = size.minDimension * 0.22f, center = Offset(size.width * 0.30f, size.height * 0.68f))
                }
            }
        }
        Text(
            text = glyph,
            color = Color.White.copy(alpha = 0.50f),
            fontFamily = Selawik,
            fontWeight = FontWeight.Light,
            fontSize = glyphSize.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 6.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun SectionLabel(text: String, accent: Color = ZentaTokens.Dim) {
    Text(
        text = text,
        color = accent,
        fontFamily = Selawik,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 1.3.sp,
        modifier = Modifier.padding(top = 34.dp, bottom = 14.dp),
    )
}

@Composable
fun TrackRow(
    track: Track,
    side: String,
    heart: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArtwork(
            track = track,
            modifier = Modifier.size(48.dp),
            radius = ZentaTokens.ThumbRadius,
            glyphSize = 40,
        )
        Spacer(Modifier.width(15.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                color = ZentaTokens.Ink,
                fontFamily = Selawik,
                fontWeight = FontWeight.Normal,
                fontSize = 19.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${track.artist} · ${track.album}",
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (heart) {
            Text("♥", color = ZentaTokens.Magenta, fontSize = 17.sp)
            Spacer(Modifier.width(10.dp))
        }
        if (side.isNotEmpty()) {
            Text(
                side,
                color = if (side.startsWith("●")) ZentaTokens.Magenta else ZentaTokens.Faint,
                fontFamily = Selawik,
                fontSize = 13.sp,
            )
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(ZentaTokens.Line))
}

@Composable
fun PlainRow(
    title: String,
    sub: String,
    side: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = ZentaTokens.Ink,
                fontFamily = Selawik,
                fontWeight = FontWeight.Normal,
                fontSize = 19.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                sub,
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (side.isNotEmpty()) {
            Text(
                side,
                color = when {
                    side.startsWith("●") -> ZentaTokens.Magenta
                    side == "♥" -> ZentaTokens.Magenta
                    else -> ZentaTokens.Faint
                },
                fontFamily = Selawik,
                fontSize = 14.sp,
            )
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(ZentaTokens.Line))
}

// Square tile with marker pill and meta over a bottom scrim.
@Composable
fun SquareTile(
    art: Color,
    pattern: ArtPattern,
    glyph: String,
    title: String,
    sub: String,
    marker: String,
    markerAccent: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    thumbnailUrl: String? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(ZentaTokens.TileRadius))
            .clickable { onClick() },
    ) {
        Artwork(art, pattern, glyph, Modifier.fillMaxSize(), glyphSize = 88)
        if (thumbnailUrl != null) {
            coil3.compose.AsyncImage(
                model = coil3.request.ImageRequest.Builder(
                    androidx.compose.ui.platform.LocalContext.current,
                ).data(thumbnailUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.38f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.46f),
                    ),
                ),
        )
        if (marker.isNotEmpty()) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(if (markerAccent) accent else ZentaTokens.Magenta)
                    .padding(horizontal = 11.dp, vertical = 5.dp),
            ) {
                Text(
                    marker,
                    color = Color.Black,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.3.sp,
                )
            }
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
        ) {
            Text(
                title,
                color = Color.White,
                fontFamily = Selawik,
                fontWeight = FontWeight.Normal,
                fontSize = 21.sp,
                lineHeight = 24.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                sub,
                color = Color.White.copy(alpha = 0.88f),
                fontFamily = Selawik,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun TileGrid(tiles: List<@Composable (Modifier) -> Unit>) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        tiles.chunked(2).forEach { rowTiles ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                rowTiles.forEach { tile -> tile(Modifier.weight(1f)) }
                if (rowTiles.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun PillChip(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (selected) accent else Color.White.copy(alpha = 0.05f))
            .border(
                1.dp,
                if (selected) accent else Color.White.copy(alpha = 0.24f),
                CircleShape,
            )
            .clickable { onClick() }
            .padding(horizontal = 17.dp, vertical = 9.dp),
    ) {
        Text(
            text,
            color = if (selected) Color.Black else ZentaTokens.Ink,
            fontFamily = Selawik,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 15.sp,
        )
    }
}
