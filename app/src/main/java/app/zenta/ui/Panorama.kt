package app.zenta.ui

import android.content.ComponentName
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.zenta.FakeData
import app.zenta.HeartState
import app.zenta.PlayerLogic
import app.zenta.next
import app.zenta.playback.PlaybackEngine
import app.zenta.playback.PlaybackService
import kotlinx.coroutines.launch
import kotlin.math.abs

private val PivotNames = listOf("quickplay", "collection", "discover", "channels", "people")

// One continuous panorama: five pivots at 88 percent width, the next
// header bleeding in cut off, inactive headers at low opacity. The
// pager owns horizontal gestures; each pivot's list owns vertical.
// Playback state is the real player's, observed from the engine;
// transport goes through a MediaController to the session service.
@Composable
fun ZentaApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("zenta-settings", android.content.Context.MODE_PRIVATE)
    }
    var accentMode by remember {
        mutableStateOf(prefs.getString("accent-mode", "adaptive") ?: "adaptive")
    }
    val engine by PlaybackEngine.state.collectAsState()
    val tracks = engine.queue
    val currentTrack = engine.currentIndex.coerceIn(0, tracks.lastIndex)
    val playing = engine.isPlaying
    val elapsedSeconds = engine.positionMs / 1000f
    val durationSeconds = (engine.durationMs / 1000f)
        .takeIf { it > 0f } ?: tracks[currentTrack].durationSeconds.toFloat()
    var nowPlayingOpen by remember { mutableStateOf(false) }
    var diagnosticsOpen by remember { mutableStateOf(false) }
    var npPanel by remember { mutableStateOf("lyrics") }
    var lyrics by remember { mutableStateOf<List<String>?>(null) }
    var artworkAccent by remember { mutableStateOf<Color?>(null) }
    val hearts = remember {
        mutableStateListOf(
            *FakeData.tracks.mapIndexed { index, track ->
                prefs.getString("heart-$index", null)
                    ?.let { runCatching { HeartState.valueOf(it) }.getOrNull() }
                    ?: track.heart
            }.toTypedArray(),
        )
    }
    val targetAccent = PlayerLogic.accentFor(
        accentMode,
        artworkAccent ?: tracks[currentTrack].accent,
    )
    val accent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 400),
        label = "accent",
    )
    val pagerState = rememberPagerState(pageCount = { PivotNames.size })
    val scope = rememberCoroutineScope()

    // MediaController to the playback service: connecting starts the
    // service, and transport below drives the same session the
    // notification and lock screen use.
    var controller by remember { mutableStateOf<MediaController?>(null) }
    DisposableEffect(context) {
        // Robolectric delivers a null component name to the session
        // connection; the startup gate tests the first frame, not
        // session binding, so tests skip connecting entirely.
        if (System.getProperty("zenta.disableNetwork") == "true") {
            return@DisposableEffect onDispose {}
        }
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java),
        )
        runCatching {
            val future = MediaController.Builder(context, token).buildAsync()
            future.addListener(
                { runCatching { controller = future.get() } },
                androidx.core.content.ContextCompat.getMainExecutor(context),
            )
        }
        onDispose {
            controller?.release()
            controller = null
        }
    }

    LaunchedEffect(Unit) { PlaybackEngine.ensureSeedsResolved() }

    // Adaptive accent follows the real artwork; signature locks it.
    val thumbnailUrl = tracks[currentTrack].thumbnailUrl
    LaunchedEffect(thumbnailUrl) {
        artworkAccent = thumbnailUrl?.let { extractAccent(it) }
    }
    // Real plain lyrics for the current song, when they exist.
    val currentVideoId = tracks[currentTrack].videoId
    LaunchedEffect(currentVideoId) {
        lyrics = null
        if (currentVideoId != null) {
            lyrics = PlaybackEngine.lyricsFor(tracks[currentTrack])
        }
    }

    fun setAccentMode(mode: String) {
        accentMode = mode
        prefs.edit().putString("accent-mode", mode).apply()
    }
    fun cycleHeart(index: Int) {
        hearts[index] = hearts[index].next()
        // Hearts are local only in this build; account writeback is a
        // later phase.
        prefs.edit().putString("heart-$index", hearts[index].name).apply()
    }
    fun jumpToTrack(index: Int) {
        PlaybackEngine.playQueue(PlayerLogic.wrap(index, tracks.size))
    }
    fun selectTrack(index: Int) {
        // As in the mockup, tapping any tile or row selects its track
        // and opens the now-playing layer. Now it also plays for real.
        jumpToTrack(index)
        nowPlayingOpen = true
    }
    fun togglePlay() {
        val active = controller
        when {
            engine.error != null -> PlaybackEngine.retryCurrent()
            active == null || active.mediaItemCount == 0 ->
                PlaybackEngine.playQueue(currentTrack)
            active.isPlaying -> active.pause()
            else -> active.play()
        }
    }
    fun nextTrack() {
        val active = controller
        if (active == null || active.mediaItemCount == 0) {
            jumpToTrack(currentTrack + 1)
        } else {
            active.seekToNextMediaItem()
        }
    }
    fun previousTrack() {
        val active = controller
        if (active == null || active.mediaItemCount == 0) {
            jumpToTrack(currentTrack - 1)
        } else if (PlayerLogic.previousRestarts(elapsedSeconds)) {
            active.seekTo(0L)
        } else {
            active.seekToPreviousMediaItem()
        }
    }
    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }
    fun cycleRepeat() {
        controller?.let { active ->
            active.repeatMode = when (active.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }
    fun seekToFraction(fraction: Float) {
        controller?.seekTo((fraction * engine.durationMs).toLong())
    }
    BackHandler(enabled = nowPlayingOpen) { nowPlayingOpen = false }
    BackHandler(enabled = diagnosticsOpen) { diagnosticsOpen = false }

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
                            accent, tracks, currentTrack, playing, hearts,
                            onSelectTrack = { selectTrack(it) },
                            onOpenNowPlaying = { nowPlayingOpen = true },
                        )
                        1 -> CollectionPivot(accent, tracks, hearts) { selectTrack(it) }
                        2 -> DiscoverPivot(accent, tracks) { selectTrack(it) }
                        3 -> ChannelsPivot(accent, tracks) { selectTrack(it) }
                        else -> PeoplePivot(
                            accent, accentMode, tracks, currentTrack,
                            onAccentMode = { setAccentMode(it) },
                            onOpenDiagnostics = { diagnosticsOpen = true },
                        )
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
                track = tracks[currentTrack],
                accent = accent,
                playing = playing,
                buffering = engine.buffering || engine.resolving,
                elapsedSeconds = elapsedSeconds,
                durationSeconds = durationSeconds,
                onTap = { nowPlayingOpen = true },
                onTogglePlay = { togglePlay() },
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
                track = tracks[currentTrack],
                tracks = tracks,
                accent = accent,
                playing = playing,
                buffering = engine.buffering,
                elapsedSeconds = elapsedSeconds,
                durationSeconds = durationSeconds,
                shuffle = engine.shuffle,
                repeatMode = engine.repeatMode,
                heart = hearts[currentTrack],
                hearts = hearts,
                currentTrack = currentTrack,
                panel = npPanel,
                lyrics = lyrics,
                error = engine.error,
                onClose = { nowPlayingOpen = false },
                onTogglePlay = { togglePlay() },
                onNext = { nextTrack() },
                onPrevious = { previousTrack() },
                onShuffle = { toggleShuffle() },
                onRepeat = { cycleRepeat() },
                onHeart = { cycleHeart(currentTrack) },
                onPanel = { npPanel = it },
                onSeek = { fraction -> seekToFraction(fraction) },
                onJumpTrack = { jumpToTrack(it) },
                onRetry = { PlaybackEngine.retryCurrent() },
            )
        }

        if (diagnosticsOpen) {
            DiagnosticsOverlay(
                diagnostics = engine.diagnostics,
                accent = accent,
                onClose = { diagnosticsOpen = false },
                onRetry = { PlaybackEngine.retryCurrent() },
            )
        }
    }
}
