package app.zenta

import androidx.compose.ui.graphics.Color

// Fake catalogue for the Phase 0 shell. Same sample content as the
// approved mockup; real library data arrives with the playback phase.
enum class ArtPattern { Stripes, Ring, Dots, Check, Bars, Split }

data class Track(
    val title: String,
    val artist: String,
    val album: String,
    val year: String,
    val durationSeconds: Int,
    val accent: Color,
    val art: Color,
    val pattern: ArtPattern,
    val glyph: String,
    val loved: Boolean,
)

object FakeData {
    val tracks = listOf(
        Track(
            "misanthropic drunken loner", "days n daze", "rogue taxidermy", "2013",
            161, Color(0xFFFFB300), Color(0xFFB85C00), ArtPattern.Stripes, "d", true,
        ),
        Track(
            "i love you like an alcoholic", "the taxpayers", "god, forgive these bastards", "2012",
            187, Color(0xFF00C2A8), Color(0xFF04695C), ArtPattern.Ring, "t", true,
        ),
        Track(
            "coffee, god, and cigarettes", "mischief brew", "songs from under the sink", "2006",
            203, Color(0xFFFF4A3D), Color(0xFF8F1D14), ArtPattern.Dots, "m", false,
        ),
        Track(
            "bill collectors theme song", "apes of the state", "this city isn't big enough", "2016",
            148, Color(0xFF8BD450), Color(0xFF3E6B1F), ArtPattern.Check, "a", true,
        ),
        Track(
            "call in the coroner", "days n daze", "crustfall", "2017",
            176, Color(0xFF29B6F6), Color(0xFF0E4D73), ArtPattern.Bars, "d", false,
        ),
        Track(
            "some kind of disaster relief", "the taxpayers", "a rhythm in the cages", "2011",
            194, Color(0xFFFF7A45), Color(0xFF8A3B12), ArtPattern.Split, "t", false,
        ),
    )

    data class Artist(val letter: String, val name: String, val meta: String, val trackIndex: Int)

    val artists = listOf(
        Artist("a", "apes of the state", "23 songs · 2 albums", 3),
        Artist("d", "days n daze", "41 songs · 4 albums", 0),
        Artist("m", "mischief brew", "36 songs · 3 albums", 2),
        Artist("t", "the taxpayers", "38 songs · 3 albums", 1),
    )

    val moods = listOf(
        "folk punk", "thrashgrass", "singalong", "acoustic",
        "protest", "late night", "banjo", "washboards",
    )

    val genres = listOf(
        "folk punk", "thrashgrass", "anarcho-folk", "americana", "bluegrass", "ska-punk",
    )

    fun formatDuration(seconds: Int): String =
        "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
