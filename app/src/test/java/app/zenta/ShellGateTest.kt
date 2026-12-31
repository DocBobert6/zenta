package app.zenta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ShellGateTest {

    @Test
    fun noSampleMusicShips() {
        // Build 4 removed every seed track: the library starts empty
        // and the queue starts empty. Music is the user's own.
        val library = LibraryState()
        assertTrue(library.pins.isEmpty())
        assertTrue(library.collection.isEmpty())
        assertTrue(library.history.isEmpty())
        assertEquals(0, library.totalPlays)
        assertEquals("2:41", ZentaFormat.formatDuration(161))
        assertEquals("just now", ZentaFormat.relativeTime(1_000L, 2_000L))
    }

    @Test
    fun manifestDeclaresPlaybackServiceAndPermissions() {
        val manifest = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        ).firstOrNull { it.exists() }
        assertTrue("manifest not found from ${File(".").absolutePath}", manifest != null)
        val text = manifest!!.readText()
        assertTrue(text.contains("android.permission.INTERNET"))
        assertTrue(text.contains("FOREGROUND_SERVICE_MEDIA_PLAYBACK"))
        assertTrue(text.contains(".playback.PlaybackService"))
        assertTrue(text.contains("mediaPlayback"))
    }
}
