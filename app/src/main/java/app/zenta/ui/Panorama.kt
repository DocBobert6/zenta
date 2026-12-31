package app.zenta.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.FakeData
import app.zenta.PlayerLogic
import app.zenta.next
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private val PivotNames = listOf("quickplay", "collection", "discover", "channels", "people")

// One continuous panorama: five pivots at 88 percent width, the next
// header bleeding in cut off, inactive headers at low opacity. The
// pager owns horizontal gestures; each pivot's list owns vertical.
@Composable
fun ZentaApp() {
    val context = LocalContext.current
    // Accent choice persists across restarts. SharedPreferences keeps
    // this build dependency-free; settings storage is revisited when
    // real settings arrive.
    val prefs = remember {
        context.getSharedPreferences("zenta-settings", android.content.Context.MODE_PRIVATE)
    }
    var accentMode by remember {
        mutableStateOf(prefs.getString("accent-mode", "adaptive") ?: "adaptive")
    }
    var currentTrack by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(true) }
    var elapsedSeconds by remember { mutableFloatStateOf(47f) }
    var shuffle by remember { mutableStateOf(false) }
    var nowPlayingOpen by remember { mutableStateOf(false) }
    var npPanel by remember { mutableStateOf("lyrics") }
    val hearts = remember {
        mutableStateListOf(*FakeData.tracks.map { it.heart }.toTypedArray())
    }
    val targetAccent = PlayerLogic.accentFor(
        accentMode,
        FakeData.tracks[currentTrack].accent,
    )
    val accent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 400),
        label = "accent",
    )
    val pagerState = rememberPagerState(pageCount = { PivotNames.size })
    val scope = rememberCoroutineScope()

    fun setAccentMode(mode: String) {
        accentMode = mode
        prefs.edit().putString("accent-mode", mode).apply()
    }
    fun jumpToTrack(index: Int) {
        currentTrack = PlayerLogic.wrap(index, FakeData.tracks.size)
        elapsedSeconds = 0f
        playing = true
    }
    fun selectTrack(index: Int) {
        // As in the mockup, tapping any tile or row selects its track
        // and opens the now-playing layer.
        jumpToTrack(index)
        nowPlayingOpen = true
    }
    fun nextTrack() {
        val pick = (0 until FakeData.tracks.size).random()
        jumpToTrack(
            PlayerLogic.nextIndex(currentTrack, FakeData.tracks.size, shuffle, pick),
        )
    }
    fun previousTrack() {
        if (PlayerLogic.previousRestarts(elapsedSeconds)) {
            elapsedSeconds = 0f
        } else {
            jumpToTrack(PlayerLogic.previousIndex(currentTrack, FakeData.tracks.size))
        }
    }

    // Simulated playback clock on sample data: progress advances while
    // playing and rolls into the next track at the end. No audio yet.
    LaunchedEffect(playing, currentTrack) {
        while (playing) {
            delay(500)
            elapsedSeconds += 0.5f
            if (elapsedSeconds >= FakeData.tracks[currentTrack].durationSeconds) {
                nextTrack()
                break
            }
        }
    }
    BackHandler(enabled = nowPlayingOpen) { nowPlayingOpen = false }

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
                        0 -> QuickplayPivot(
                            accent, currentTrack, playing, hearts,
                            onSelectTrack = { selectTrack(it) },
                            onOpenNowPlaying = { nowPlayingOpen = true },
                        )
                        1 -> CollectionPivot(accent, hearts) { selectTrack(it) }
                        2 -> DiscoverPivot(accent) { selectTrack(it) }
                        3 -> ChannelsPivot(accent) { selectTrack(it) }
                        else -> PeoplePivot(accent, accentMode, currentTrack) {
                            setAccentMode(it)
                        }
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
                        setAccentMode(
                            if (accentMode == "adaptive") "signature" else "adaptive",
                        )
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
            MiniPlayer(
                track = FakeData.tracks[currentTrack],
                accent = accent,
                playing = playing,
                elapsedSeconds = elapsedSeconds,
                onTap = { nowPlayingOpen = true },
                onTogglePlay = { playing = !playing },
            )
        }

        AnimatedVisibility(
            visible = nowPlayingOpen,
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 520),
                initialOffsetY = { it },
            ),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 420),
                targetOffsetY = { it },
            ) + fadeOut(animationSpec = tween(durationMillis = 420)),
        ) {
            NowPlayingLayer(
                track = FakeData.tracks[currentTrack],
                accent = accent,
                playing = playing,
                elapsedSeconds = elapsedSeconds,
                shuffle = shuffle,
                heart = hearts[currentTrack],
                hearts = hearts,
                currentTrack = currentTrack,
                panel = npPanel,
                onClose = { nowPlayingOpen = false },
                onTogglePlay = { playing = !playing },
                onNext = { nextTrack() },
                onPrevious = { previousTrack() },
                onShuffle = { shuffle = !shuffle },
                onHeart = { hearts[currentTrack] = hearts[currentTrack].next() },
                onPanel = { npPanel = it },
                onSeek = { fraction ->
                    elapsedSeconds =
                        fraction * FakeData.tracks[currentTrack].durationSeconds
                },
                onJumpTrack = { jumpToTrack(it) },
            )
        }
    }
}
