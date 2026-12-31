package app.zenta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Pure library, pagination and search-gate tests. No live network.
class LibraryLogicTest {

    private fun song(id: String, artist: String = "days n daze") = CatalogItem(
        kind = ItemKind.Song,
        id = id,
        title = "song $id",
        subtitle = artist,
        artistName = artist,
        durationSeconds = 180,
    )

    @Test
    fun pinTogglesAndOrdersNewestFirst() {
        var state = LibraryState()
        state = LibraryLogic.togglePin(state, song("a"), 1L)
        state = LibraryLogic.togglePin(
            state,
            CatalogItem(ItemKind.Artist, "UC1", "days n daze"),
            2L,
        )
        assertEquals(2, state.pins.size)
        assertEquals("UC1", state.pins.first().id)
        state = LibraryLogic.togglePin(state, song("a"), 3L)
        assertEquals(1, state.pins.size)
        assertFalse(state.isPinned(song("a")))
    }

    @Test
    fun collectionDedupesByKindAndId() {
        var state = LibraryState()
        state = LibraryLogic.ensureCollected(state, song("a"), 1L)
        state = LibraryLogic.ensureCollected(state, song("a"), 2L)
        assertEquals(1, state.collection.size)
        state = LibraryLogic.toggleCollected(state, song("a"), 3L)
        assertTrue(state.collection.isEmpty())
    }

    @Test
    fun lovingCollectsAndCycles() {
        var state = LibraryState()
        state = LibraryLogic.cycleHeart(state, song("a"), 1L)
        assertEquals(HeartState.Love, state.hearts["a"])
        assertTrue(state.isCollected(song("a")))
        assertEquals(1, state.lovedCount)
        state = LibraryLogic.cycleHeart(state, song("a"), 2L)
        assertEquals(HeartState.Broken, state.hearts["a"])
        state = LibraryLogic.cycleHeart(state, song("a"), 3L)
        assertNull(state.hearts["a"])
    }

    @Test
    fun historyCapsAndCountsPlays() {
        var state = LibraryState()
        repeat(LibraryLogic.HISTORY_CAP + 5) { index ->
            state = LibraryLogic.recordPlay(state, song("s$index"), index.toLong())
        }
        assertEquals(LibraryLogic.HISTORY_CAP, state.history.size)
        assertEquals(LibraryLogic.HISTORY_CAP + 5, state.totalPlays)
        assertEquals(
            LibraryLogic.HISTORY_CAP + 5,
            state.artistPlays["days n daze"],
        )
    }

    @Test
    fun codecRoundTripsAwkwardText() {
        val item = CatalogItem(
            kind = ItemKind.Album,
            id = "MPREb_1",
            title = "god, forgive\tthese bastards\n100%",
            subtitle = "the taxpayers · 2012",
            thumbnailUrl = "https://example.com/a=w60-h60",
            artistId = "UC2",
            albumId = "MPREb_1",
            albumTitle = "god, forgive these bastards",
            artistName = "the taxpayers",
            year = "2012",
            addedAtMs = 42L,
        )
        assertEquals(item, LibraryLogic.decodeItem(LibraryLogic.encodeItem(item)))
        val items = listOf(item, song("x"))
        assertEquals(
            items,
            LibraryLogic.decodeItems(LibraryLogic.encodeItems(items)),
        )
        val hearts = mapOf("x" to HeartState.Love, "y" to HeartState.Broken)
        assertEquals(
            hearts,
            LibraryLogic.decodeHearts(LibraryLogic.encodeHearts(hearts)),
        )
        val history = listOf(HistoryEntry(song("x"), 99L))
        assertEquals(
            history,
            LibraryLogic.decodeHistory(LibraryLogic.encodeHistory(history)),
        )
        assertTrue(LibraryLogic.decodeItems("garbage").isEmpty())
        assertTrue(LibraryLogic.decodeItems(null).isEmpty())
    }

    @Test
    fun paginationPreservesDuplicatesByOccurrence() {
        val first = listOf(song("a"), song("b"), song("a"))
        val next = listOf(song("a"), song("c"))
        val merged = Pagination.appendOccurrences(first, next)
        assertEquals(listOf("a", "b", "a", "a", "c"), merged.map { it.id })
        assertNull(Pagination.nextCursor("tok", "tok"))
        assertNull(Pagination.nextCursor("tok", null))
        assertEquals("tok2", Pagination.nextCursor("tok", "tok2"))
    }

    @Test
    fun groupingKeepsOrderAndDropsEmptyGroups() {
        val items = listOf(
            song("a"),
            CatalogItem(ItemKind.Artist, "UC1", "days n daze"),
            song("b"),
            CatalogItem(ItemKind.Album, "MP1", "crustfall"),
        )
        val grouped = groupCatalogItems(items)
        assertEquals(listOf("a", "b"), grouped[ItemKind.Song]?.map { it.id })
        assertEquals(1, grouped[ItemKind.Artist]?.size)
        assertNull(grouped[ItemKind.Playlist])
    }

    @Test
    fun suggestionsAreDebouncedAndCapped() {
        val gate = SearchGate()
        val first = gate.tryAcquire(1_000L, suggestion = true)
        assertTrue(first != null)
        // Within 300 ms: refused.
        assertNull(gate.tryAcquire(1_200L, suggestion = true))
        gate.complete(1_250L, null, false)
        assertTrue(gate.tryAcquire(1_300L, suggestion = true) != null)
        // Two in flight is the cap.
        assertTrue(gate.tryAcquire(1_700L, suggestion = false) != null)
        assertNull(gate.tryAcquire(1_800L, suggestion = false))
    }

    @Test
    fun latestQueryWins() {
        val gate = SearchGate()
        val older = gate.tryAcquire(0L, suggestion = false)!!
        gate.complete(10L, null, false)
        val newer = gate.tryAcquire(20L, suggestion = false)!!
        assertFalse(gate.isLatest(older))
        assertTrue(gate.isLatest(newer))
    }

    @Test
    fun rateLimitPausesWithGrowingBackoff() {
        val gate = SearchGate()
        gate.tryAcquire(0L, suggestion = false)
        gate.complete(0L, 429, false)
        assertEquals(5_000L, gate.pauseRemainingMs(0L))
        assertNull(gate.tryAcquire(4_999L, suggestion = false))
        gate.tryAcquire(5_000L, suggestion = false)
        gate.complete(5_000L, 403, false)
        assertEquals(15_000L, gate.pauseRemainingMs(5_000L))
        // Success clears the strikes.
        gate.tryAcquire(20_000L, suggestion = false)
        gate.complete(20_100L, null, false)
        assertEquals(0L, gate.pauseRemainingMs(20_100L))
        gate.tryAcquire(20_200L, suggestion = false)
        gate.complete(20_200L, 429, false)
        assertEquals(5_000L, gate.pauseRemainingMs(20_200L))
    }

    @Test
    fun transportAndHttpFailuresDiffer() {
        val gate = SearchGate()
        gate.tryAcquire(0L, suggestion = false)
        gate.complete(0L, null, transportFailure = true)
        assertEquals(SearchGate.TRANSPORT_PAUSE_MS, gate.pauseRemainingMs(0L))
        val httpGate = SearchGate()
        httpGate.tryAcquire(0L, suggestion = false)
        httpGate.complete(0L, 500, transportFailure = false)
        assertEquals(0L, httpGate.pauseRemainingMs(0L))
    }
}
