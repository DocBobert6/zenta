package app.zenta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Pure Build 5 tests: sync merge, complete-response rule, pending
// votes, lyrics timing, shell rules. Fixtures only, no network, no
// credentials.
class SyncLogicTest {

    private fun song(id: String) = CatalogItem(
        kind = ItemKind.Song,
        id = id,
        title = "song $id",
        artistName = "days n daze",
    )

    @Test
    fun incompleteFetchNeverReplacesSnapshot() {
        val previous = listOf(song("a"), song("b"))
        val incomplete = LibraryFetch(listOf(song("a")), complete = false)
        assertEquals(previous, SyncLogic.replaceSnapshot(previous, incomplete))
        val complete = LibraryFetch(listOf(song("c")), complete = true)
        assertEquals(listOf(song("c")), SyncLogic.replaceSnapshot(previous, complete))
        val completeEmpty = LibraryFetch(emptyList(), complete = true)
        assertEquals(
            emptyList<CatalogItem>(),
            SyncLogic.replaceSnapshot(previous, completeEmpty),
        )
    }

    @Test
    fun mergeKeepsLocalOnlyAndDedupesSynced() {
        val local = listOf(song("local"), song("shared"))
        val synced = listOf(song("shared"), song("synced"), song("synced"))
        val merged = SyncLogic.mergeCollection(local, synced)
        assertEquals(listOf("local", "shared", "synced"), merged.map { it.id })
    }

    @Test
    fun mergedHeartsUnionWithoutOverridingLocal() {
        val local = mapOf("a" to HeartState.Broken)
        val merged = SyncLogic.mergedHearts(local, setOf("a", "b"))
        assertEquals(HeartState.Broken, merged["a"])
        assertEquals(HeartState.Love, merged["b"])
    }

    @Test
    fun pendingVotesReplaceClaimAndStayWithTheirAccount() {
        var queue = emptyList<PendingVote>()
        queue = PendingVotes.enqueue(
            queue,
            PendingVote("a", HeartState.Love, null, 1L),
        )
        queue = PendingVotes.enqueue(
            queue,
            PendingVote("a", HeartState.Broken, null, 2L),
        )
        assertEquals(1, queue.size)
        assertEquals(HeartState.Broken, queue.first().state)
        // Guest votes are eligible for the first account, then claimed.
        assertEquals(1, PendingVotes.eligible(queue, "me@example.com").size)
        queue = PendingVotes.claimGuestVotes(queue, "me@example.com")
        assertEquals(1, PendingVotes.eligible(queue, "me@example.com").size)
        assertEquals(0, PendingVotes.eligible(queue, "other@example.com").size)
        assertEquals(0, PendingVotes.eligible(queue, null).size)
    }

    @Test
    fun satisfiedLoveVotesPruneOthersStay() {
        val queue = listOf(
            PendingVote("a", HeartState.Love, "me", 1L),
            PendingVote("b", HeartState.Broken, "me", 2L),
            PendingVote("c", HeartState.Neutral, "me", 3L),
        )
        val kept = PendingVotes.pruneSatisfied(queue, setOf("a", "b"))
        assertEquals(listOf("b", "c"), kept.map { it.videoId })
    }

    @Test
    fun staleLabelIsHonest() {
        assertTrue(
            SyncLogic.staleLabel(false, 0L, 10_000L, false, false)
                .contains("signed out"),
        )
        assertTrue(
            SyncLogic.staleLabel(true, 0L, 10_000L, false, true)
                .contains("failed"),
        )
        assertTrue(
            SyncLogic.staleLabel(true, 0L, 10_000L, true, false)
                .contains("syncing"),
        )
        assertTrue(
            SyncLogic.staleLabel(true, 0L, 10_000L, false, false)
                .contains("not synced yet"),
        )
        assertTrue(
            SyncLogic.staleLabel(true, 1_000L, 3_601_000L, false, false)
                .contains("1h ago"),
        )
    }

    @Test
    fun playCountsAndTypeLabelsAreNotArtists() {
        assertTrue(SyncLogic.isNotAnArtist("600k plays"))
        assertTrue(SyncLogic.isNotAnArtist("1.2M views"))
        assertTrue(SyncLogic.isNotAnArtist("Song"))
        assertFalse(SyncLogic.isNotAnArtist("days n daze"))
        assertEquals(
            "apes of the state",
            SyncLogic.pickArtist(listOf("600k plays", "apes of the state")),
        )
        assertEquals("", SyncLogic.pickArtist(listOf("600k plays")))
    }

    @Test
    fun accentDefaultSignatureStoredChoiceRespected() {
        assertEquals("signature", SyncLogic.accentModeDefault(null))
        assertEquals("adaptive", SyncLogic.accentModeDefault("adaptive"))
        assertEquals("signature", SyncLogic.accentModeDefault("signature"))
        assertEquals("signature", SyncLogic.accentModeDefault("bogus"))
    }

    @Test
    fun songTapMiniPlayerPinnedTileFull() {
        assertFalse(SyncLogic.opensFullNowPlaying(fromPinnedTile = false))
        assertTrue(SyncLogic.opensFullNowPlaying(fromPinnedTile = true))
        assertTrue(
            SyncLogic.miniPlayerBottomPaddingDp(immersive = true) <
                SyncLogic.miniPlayerBottomPaddingDp(immersive = false),
        )
        assertTrue(
            PlayerLogic.miniPlayerVisible(hasTrack = true, nowPlayingOpen = false),
        )
        assertFalse(
            PlayerLogic.miniPlayerVisible(hasTrack = true, nowPlayingOpen = true),
        )
    }

    @Test
    fun litLineFromTimestamps() {
        val lines = listOf(
            TimedLine("one", 1_000L, 3_000L),
            TimedLine("two", 3_000L, 5_000L),
            TimedLine("three", 5_000L, 8_000L),
        )
        assertEquals(-1, LyricsLogic.litIndex(lines, 500L))
        assertEquals(0, LyricsLogic.litIndex(lines, 1_000L))
        assertEquals(1, LyricsLogic.litIndex(lines, 4_999L))
        assertEquals(2, LyricsLogic.litIndex(lines, 60_000L))
        assertEquals(0, LyricsLogic.litIndex(lines, 3_500L, offsetMs = 1_000L))
    }

    @Test
    fun lrcParsing() {
        val lines = LyricsLogic.parseLrc(
            "[00:17.12] first line\n[01:02.5] second\nnot a lyric\n[03:20.31]",
        )
        assertEquals(3, lines.size)
        assertEquals(17_120L, lines[0].startMs)
        assertEquals("first line", lines[0].text)
        assertEquals(62_500L, lines[1].startMs)
        assertEquals("♪", lines[2].text)
        assertEquals(lines[1].startMs, lines[0].endMs)
    }

    @Test
    fun lrclibMatchGuard() {
        assertTrue(
            LyricsLogic.lrclibAcceptable("days n daze", 180, "Days N Daze", 181),
        )
        assertFalse(
            LyricsLogic.lrclibAcceptable("days n daze", 180, "Days N Daze", 240),
        )
        assertFalse(
            LyricsLogic.lrclibAcceptable("days n daze", 180, "someone else", 180),
        )
    }

    @Test
    fun lyricsSourceLabelsHonest() {
        assertTrue(
            LyricsResult(LyricsSource.YouTubeMusicPlain, plain = listOf("x"))
                .sourceLabel().contains("not timed"),
        )
        assertTrue(
            LyricsResult(LyricsSource.None).sourceLabel().contains("no lyrics"),
        )
    }

    @Test
    fun librarySurfacesMatchCompleteLibrarySet() {
        // The five signed-in library surfaces, no extra params,
        // matched to Metrolist's complete-library set.
        assertEquals(
            listOf(
                "hearts" to "FEmusic_liked_videos",
                "artists" to "FEmusic_library_corpus_artists",
                "albums" to "FEmusic_liked_albums",
                "playlists" to "FEmusic_liked_playlists",
                "songs" to "FEmusic_library_privately_owned_tracks",
            ),
            SyncLogic.librarySurfaces,
        )
    }

    @Test
    fun syncFailureClassificationNamesClassAndStatus() {
        assertEquals(
            SyncFailureClass.AuthRefused,
            SyncLogic.classifyFailure("InnerTubeHttpException", 403).failureClass,
        )
        assertEquals(
            "session refused (http 401)",
            SyncLogic.classifyFailure(null, 401).describe(),
        )
        assertEquals(
            SyncFailureClass.RateLimited,
            SyncLogic.classifyFailure(null, 429).failureClass,
        )
        assertEquals("http 500", SyncLogic.classifyFailure(null, 500).describe())
        assertEquals(
            SyncFailureClass.Transport,
            SyncLogic.classifyFailure("UnknownHostException", null).failureClass,
        )
        assertEquals(
            SyncFailureClass.SessionChanged,
            SyncLogic.classifyFailure("CancellationException", null).failureClass,
        )
        // The alpha.7 root cause class: request-body transformation
        // with no JSON content negotiation on the authenticated
        // client. It must classify as Parse, never silent unknown.
        val transform = SyncLogic.classifyFailure(
            "NoTransformationFoundException",
            null,
        )
        assertEquals(SyncFailureClass.Parse, transform.failureClass)
        assertTrue(transform.describe().contains("NoTransformationFoundException"))
        assertEquals(
            SyncFailureClass.Unknown,
            SyncLogic.classifyFailure("IllegalStateException", null).failureClass,
        )
    }

    @Test
    fun syncReportShowsPartialSuccessPerSection() {
        val report = SyncLogic.syncReport(
            listOf(
                SectionSyncOutcome("hearts", 123, complete = true),
                SectionSyncOutcome(
                    "artists",
                    0,
                    complete = false,
                    failure = SyncLogic.classifyFailure(null, 403),
                ),
                SectionSyncOutcome("albums", 7, complete = true),
            ),
        )
        assertEquals(
            "hearts 123 · artists failed: session refused (http 403) · albums 7",
            report,
        )
    }

    @Test
    fun emptyResponseFailureNeverReadsComplete() {
        val fetch = LibraryFetch(
            emptyList(),
            complete = false,
            failure = SyncFailure(SyncFailureClass.EmptyResponse),
        )
        val previous = listOf(song("a"))
        assertEquals(previous, SyncLogic.replaceSnapshot(previous, fetch))
        assertTrue(fetch.failure!!.describe().contains("empty response"))
    }
}
