package app.zenta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.FakeData
import kotlinx.coroutines.launch
import kotlin.math.abs

private val PivotNames = listOf("quickplay", "collection", "discover", "channels", "people")

// One continuous panorama: five pivots at 88 percent width, the next
// header bleeding in cut off, inactive headers at low opacity. The
// pager owns horizontal gestures; each pivot's list owns vertical.
@Composable
fun ZentaApp() {
    var accentMode by remember { mutableStateOf("adaptive") }
    var currentTrack by remember { mutableIntStateOf(0) }
    var showBuildNote by remember { mutableStateOf(false) }
    val accent = if (accentMode == "signature") {
        ZentaTokens.Magenta
    } else {
        FakeData.tracks[currentTrack].accent
    }
    val pagerState = rememberPagerState(pageCount = { PivotNames.size })
    val scope = rememberCoroutineScope()

    Box(
        Modifier
            .fillMaxSize()
            .background(ZentaTokens.Canvas),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val pageWidth = maxWidth * 0.88f
            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(pageWidth),
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val distance = abs(pagerState.getOffsetDistanceInPages(page))
                val headerAlpha = (1f - distance * 0.7f).coerceIn(0.30f, 1f)
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(start = ZentaTokens.PagePadding, end = 10.dp)
                        .statusBarsPadding()
                        .padding(top = 58.dp),
                ) {
                    Text(
                        PivotNames[page],
                        color = ZentaTokens.Ink,
                        fontFamily = Selawik,
                        fontWeight = FontWeight.Light,
                        fontSize = 66.sp,
                        lineHeight = 65.sp,
                        letterSpacing = (-2.5).sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .alpha(headerAlpha)
                            .clickable {
                                scope.launch { pagerState.animateScrollToPage(page) }
                            }
                            .padding(bottom = 20.dp),
                    )
                    when (page) {
                        0 -> QuickplayPivot(accent, currentTrack) { currentTrack = it }
                        1 -> CollectionPivot(accent) { currentTrack = it }
                        2 -> DiscoverPivot(accent) { currentTrack = it }
                        3 -> ChannelsPivot(accent) { currentTrack = it }
                        else -> PeoplePivot(accent, accentMode, currentTrack) { accentMode = it }
                    }
                }
            }
        }

        // Top bar: wordmark and accent state, over a fading scrim.
        Row(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black, Color.Transparent),
                    ),
                )
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(ZentaTokens.Magenta),
            )
            Spacer(Modifier.width(9.dp))
            Text(
                "zenta",
                color = ZentaTokens.Ink,
                fontFamily = Selawik,
                fontWeight = FontWeight.Normal,
                fontSize = 19.sp,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "accent · $accentMode",
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                letterSpacing = 0.3.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0x9E121214))
                    .clickable {
                        accentMode = if (accentMode == "adaptive") "signature" else "adaptive"
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showBuildNote) {
                Text(
                    "now playing arrives in build 2",
                    color = Color.Black,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent)
                        .clickable { showBuildNote = false }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Spacer(Modifier.size(12.dp))
            }
            MiniPlayer(
                track = FakeData.tracks[currentTrack],
                accent = accent,
                onTap = { showBuildNote = !showBuildNote },
            )
        }
    }
}
