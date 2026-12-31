package app.zenta

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLogicTest {

    @Test
    fun heartCyclesLoveBrokenNeutral() {
        assertEquals(HeartState.Broken, HeartState.Love.next())
        assertEquals(HeartState.Neutral, HeartState.Broken.next())
        assertEquals(HeartState.Love, HeartState.Neutral.next())
        assertTrue(heartCaption(HeartState.Love).contains("lean in"))
        assertTrue(heartCaption(HeartState.Broken).contains("skip"))
    }

    @Test
    fun queueOrderWrapsAfterCurrent() {
        assertEquals(listOf(1, 2, 3, 4, 5), PlayerLogic.queueOrder(0, 6))
        assertEquals(listOf(4, 5, 0, 1, 2), PlayerLogic.queueOrder(3, 6))
        assertEquals(listOf(0, 1, 2, 3, 4), PlayerLogic.queueOrder(5, 6))
    }

    @Test
    fun nextAndPreviousWrap() {
        assertEquals(0, PlayerLogic.nextIndex(5, 6, shuffle = false, shufflePick = 3))
        assertEquals(3, PlayerLogic.nextIndex(5, 6, shuffle = true, shufflePick = 3))
        assertEquals(5, PlayerLogic.previousIndex(0, 6))
        assertFalse(PlayerLogic.previousRestarts(4f))
        assertTrue(PlayerLogic.previousRestarts(47f))
    }

    @Test
    fun signatureLocksAccentToMagenta() {
        val artworkAccent = Color(0xFFFFB300)
        assertEquals(
            PlayerLogic.SignatureMagenta,
            PlayerLogic.accentFor("signature", artworkAccent),
        )
        assertEquals(artworkAccent, PlayerLogic.accentFor("adaptive", artworkAccent))
    }

    @Test
    fun miniPlayerShowsAsSoonAsTrackExists() {
        // Before the first play there is nothing to show.
        assertFalse(PlayerLogic.miniPlayerVisible(hasTrack = false, nowPlayingOpen = false))
        assertFalse(PlayerLogic.miniPlayerVisible(hasTrack = false, nowPlayingOpen = true))
        // Playback started from search, a detail page or a pivot:
        // the mini-player is present immediately.
        assertTrue(PlayerLogic.miniPlayerVisible(hasTrack = true, nowPlayingOpen = false))
        // The now-playing layer replaces it while open.
        assertFalse(PlayerLogic.miniPlayerVisible(hasTrack = true, nowPlayingOpen = true))
    }
}
