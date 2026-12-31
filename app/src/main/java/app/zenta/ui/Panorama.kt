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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.zenta.CatalogItem
import app.zenta.HeartState
import app.zenta.ItemKind
import app.zenta.Library
import app.zenta.LyricsResult
import app.zenta.SignInLogic
import app.zenta.SyncLogic
import app.zenta.account.AccountSync
import app.zenta.PlayerLogic
import app.zenta.playback.PlaybackEngine
import app.zenta.playback.PlaybackService
import kotlinx.coroutines.launch
import kotlin.math.abs

private val PivotNames = listOf("quickplay", "discover", "collection", "channels", "people")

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
        mutableStateOf(SyncLogic.accentModeDefault(prefs.getString("accent-mode", null)))
    }
    val engine by PlaybackEngine.state.collectAsState()
    val library by Library.state.collectAsState()
    val tracks = engine.queue
    val currentTrack = engine.currentIndex
    val track = engine.currentTrack
    val playing = engine.isPlaying
    val elapsedSeconds = engine.positionMs / 1000f
    val durationSeconds = (engine.durationMs / 1000f)
        .takeIf { it > 0f } ?: (track?.durationSeconds ?: 0).toFloat()
    var nowPlayingOpen by remember { mutableStateOf(false) }
    var diagnosticsOpen by remember { mutableStateOf(false) }
    var detailStack by remember { mutableStateOf<List<CatalogItem>>(emptyList()) }
    var npPanel by remember { mutableStateOf("lyrics") }
    var lyrics by remember { mutableStateOf<LyricsResult?>(null) }
    var signInOpen by remember { mutableStateOf(false) }
    var signInCookieFirst by remember { mutableStateOf(false) }
    val account by AccountSync.state.collectAsState()
    var artworkAccent by remember { mutableStateOf<Color?>(null) }
    val hearts = tracks.map { library.hearts[it.videoId] ?: HeartState.Neutral }
    val targetAccent = PlayerLogic.accentFor(
        accentMode,
        artworkAccent ?: track?.accent ?: PlayerLogic.SignatureMagenta,
    )
    val accent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 400),
        label = "accent",
    )
    val keyboard = LocalSoftwareKeyboardController.current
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


    // Adaptive accent follows the real artwork; signature locks it.
    val thumbnailUrl = track?.thumbnailUrl
    LaunchedEffect(thumbnailUrl) {
        artworkAccent = thumbnailUrl?.let { extractAccent(it) }
    }
    // Timed lyrics for the current song, plain honestly labelled.
    val currentVideoId = track?.videoId
    LaunchedEffect(currentVideoId) {
        lyrics = null
        val current = track
        if (currentVideoId != null && current != null) {
            lyrics = PlaybackEngine.lyricsFor(current)
        }
    }

    fun setAccentMode(mode: String) {
        accentMode = mode
        prefs.edit().putString("accent-mode", mode).apply()
    }
    fun cycleHeart() {
        // Hearts apply locally at once and queue as pending votes;
        // account writeback executes the queue in Build 6.
        track?.let { Library.cycleHeart(it.toCatalogItem()) }
    }
    fun jumpToTrack(index: Int) {
        if (tracks.isEmpty()) return
        PlaybackEngine.playQueue(PlayerLogic.wrap(index, tracks.size))
    }
    fun playSongs(
        songs: List<CatalogItem>,
        index: Int,
        openFull: Boolean = false,
    ) {
        // Song-tap rule: a tapped song pops the mini-player, not
        // the full card. Only pinned quickplay tiles open full.
        // Dismiss the search keyboard so it cannot sit over the
        // mini-player.
        keyboard?.hide()
        PlaybackEngine.playSongs(songs, index)
        nowPlayingOpen = SyncLogic.opensFullNowPlaying(openFull)
    }
    fun openItem(
        item: CatalogItem,
        queueContext: List<CatalogItem>,
        fromPinnedTile: Boolean = false,
    ) {
        when (item.kind) {
            ItemKind.Song -> {
                val songs = queueContext
                    .filter { it.kind == ItemKind.Song }
                    .ifEmpty { listOf(item) }
                val index = songs.indexOfFirst { it.id == item.id }
                    .coerceAtLeast(0)
                playSongs(songs, index, openFull = fromPinnedTile)
            }
            ItemKind.Browse -> Unit
            else -> detailStack = detailStack + item
        }
    }
    fun togglePlay() {
        val active = controller
        when {
            engine.error != null -> PlaybackEngine.retryCurrent()
            active == null || active.mediaItemCount == 0 -> {
                if (tracks.isNotEmpty()) PlaybackEngine.playQueue(currentTrack)
            }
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
    BackHandler(enabled = signInOpen) { signInOpen = false }
    BackHandler(enabled = detailStack.isNotEmpty() && !nowPlayingOpen) {
        detailStack = detailStack.dropLast(1)
    }

    val headerDensity = LocalDensity.current
    val headerCutout = WindowInsets.displayCutout
    val headerStatusBar = WindowInsets.statusBars
    val headerTopPadding = with(headerDensity) {
        SignInLogic.pivotHeaderTopPaddingDp(
            cutoutTopDp = headerCutout.getTop(headerDensity).toDp().value.toInt(),
            statusBarTopDp = headerStatusBar.getTop(headerDensity).toDp().value.toInt(),
        ).dp
    }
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
                        .padding(top = headerTopPadding),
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
                            accent = accent,
                            track = track,
                            playing = playing,
                            library = library,
                            onOpenItem = { item, context -> openItem(item, context) },
                            onOpenPinned = { item ->
                                openItem(item, listOf(item), fromPinnedTile = true)
                            },
                            onOpenNowPlaying = { nowPlayingOpen = true },
                            onTogglePin = { Library.togglePin(it) },
                            onToggleCollected = { Library.toggleCollected(it) },
                        )
                        1 -> DiscoverPivot(
                            accent = accent,
                            library = library,
                            onOpenItem = { item, context -> openItem(item, context) },
                            onTogglePin = { Library.togglePin(it) },
                            onToggleCollected = { Library.toggleCollected(it) },
                        )
                        2 -> CollectionPivot(
                            accent = accent,
                            library = library,
                            account = account,
                            onSyncRetry = { AccountSync.syncNow() },
                            onOpenItem = { item, context -> openItem(item, context) },
                            onTogglePin = { Library.togglePin(it) },
                            onToggleCollected = { Library.toggleCollected(it) },
                        )
                        3 -> ChannelsPivot(
                            accent = accent,
                            library = library,
                            onOpenItem = { item, context -> openItem(item, context) },
                            onTogglePin = { Library.togglePin(it) },
                            onToggleCollected = { Library.toggleCollected(it) },
                        )
                        else -> PeoplePivot(
                            accent = accent,
                            accentMode = accentMode,
                            track = track,
                            playing = playing,
                            library = library,
                            account = account,
                            onAccentMode = { setAccentMode(it) },
                            onOpenDiagnostics = { diagnosticsOpen = true },
                            onSignIn = {
                                signInCookieFirst = false
                                signInOpen = true
                            },
                            onCookieImport = {
                                signInCookieFirst = true
                                signInOpen = true
                            },
                            onSignOut = { AccountSync.signOut() },
                            onSyncNow = { AccountSync.syncNow() },
                        )
                    }
                }
            }
        }

        // Top bar: wordmark, clock and battery over a fading
        // scrim, clear of the camera cutout. No accent button
        // here (Robert, alpha.6): accent choice lives in the
        // people pivot, under "accent".
        ZentaTopBar(accent = accent)

        // Detail pages sit under the mini-player and now-playing
        // layer: playing from an artist, album or playlist page
        // must surface both at once, not after a Back press.
        val detailItem = detailStack.lastOrNull()
        if (detailItem != null) {
            DetailOverlay(
                item = detailItem,
                accent = accent,
                library = library,
                onClose = { detailStack = detailStack.dropLast(1) },
                onOpenItem = { item, context -> openItem(item, context) },
                onPlaySongs = { songs, index -> playSongs(songs, index) },
                onTogglePin = { Library.togglePin(it) },
                onToggleCollected = { Library.toggleCollected(it) },
            )
        }

        if (PlayerLogic.miniPlayerVisible(track != null, nowPlayingOpen) && track != null) Column(
            Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .padding(
                    horizontal = 16.dp,
                    vertical = SyncLogic.miniPlayerBottomPaddingDp(
                        immersive = true,
                    ).dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MiniPlayer(
                track = track,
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
            visible = nowPlayingOpen && track != null,
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 520),
                initialOffsetY = { it },
            ),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 420),
                targetOffsetY = { it },
            ) + fadeOut(animationSpec = tween(durationMillis = 420)),
        ) {
            if (track != null) NowPlayingLayer(
                track = track,
                tracks = tracks,
                accent = accent,
                playing = playing,
                buffering = engine.buffering,
                elapsedSeconds = elapsedSeconds,
                durationSeconds = durationSeconds,
                shuffle = engine.shuffle,
                repeatMode = engine.repeatMode,
                heart = library.hearts[track.videoId] ?: HeartState.Neutral,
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
                onHeart = { cycleHeart() },
                onPanel = { npPanel = it },
                onSeek = { fraction -> seekToFraction(fraction) },
                onJumpTrack = { jumpToTrack(it) },
                onRetry = { PlaybackEngine.retryCurrent() },
            )
        }

        if (signInOpen) {
            SignInOverlay(
                accent = accent,
                startWithCookieImport = signInCookieFirst,
                onClose = { signInOpen = false },
            )
        }

        if (diagnosticsOpen) {
            DiagnosticsOverlay(
                diagnostics = engine.diagnostics,
                account = account,
                accent = accent,
                onClose = { diagnosticsOpen = false },
                onRetry = { PlaybackEngine.retryCurrent() },
            )
        }
    }
}

/**
 * Wordmark, clock and battery, relocated clear of the camera
 * cutout (Robert, alpha.6: they sat behind the notch). Top
 * padding comes from the taller of the cutout and status-bar
 * insets, so the row starts below the cutout in immersive;
 * horizontal padding respects the cutout's side insets too.
 * Clock and battery are Selawik, as the rest of the shell.
 */
@Composable
private fun ZentaTopBar(accent: Color) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val cutout = WindowInsets.displayCutout
    val statusBar = WindowInsets.statusBars
    val topPadding = with(density) {
        SignInLogic.topBarTopPaddingDp(
            cutoutTopDp = cutout.getTop(density).toDp().value.toInt(),
            statusBarTopDp = statusBar.getTop(density).toDp().value.toInt(),
        ).dp
    }
    val startPadding = with(density) {
        maxOf(18, cutout.getLeft(density, layoutDirection).toDp().value.toInt() + 6).dp
    }
    val endPadding = with(density) {
        maxOf(18, cutout.getRight(density, layoutDirection).toDp().value.toInt() + 6).dp
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black, Color.Transparent),
                ),
            )
            .padding(
                start = startPadding,
                end = endPadding,
                top = topPadding,
                bottom = 6.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Wordmark dot: adaptive accent in adaptive mode,
        // signature magenta in signature mode (accent is
        // magenta there by definition).
        Box(
            Modifier
                .size(13.dp)
                .clip(CircleShape)
                .background(accent),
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
        ClockBattery(accent)
    }
}
