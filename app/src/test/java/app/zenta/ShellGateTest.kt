package app.zenta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ShellGateTest {

    @Test
    fun fakeCatalogueIsComplete() {
        assertEquals(6, FakeData.tracks.size)
        assertEquals(4, FakeData.artists.size)
        assertTrue(FakeData.tracks.all { it.durationSeconds > 0 })
        assertEquals("2:41", FakeData.formatDuration(161))
    }

    @Test
    fun manifestHasNoInternetPermission() {
        val manifest = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        ).firstOrNull { it.exists() }
        assertTrue("manifest not found from ${File(".").absolutePath}", manifest != null)
        assertFalse(manifest!!.readText().contains("android.permission.INTERNET"))
    }
}
