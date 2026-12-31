package app.zenta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ShellGateTest {

    @Test
    fun seedCatalogueIsComplete() {
        assertEquals(6, FakeData.tracks.size)
        assertEquals(4, FakeData.artists.size)
        assertTrue(FakeData.tracks.all { it.durationSeconds > 0 })
        assertEquals("2:41", FakeData.formatDuration(161))
        // Seeds start unresolved; runtime search makes them real.
        assertTrue(FakeData.tracks.none { it.isReal })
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
