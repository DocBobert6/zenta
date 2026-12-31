package app.zenta

import androidx.compose.ui.graphics.Color

// Seed catalogue. The six tracks below are the starter queue: each is
// resolved to a real YouTube Music song anonymously at runtime (search
// by artist and title), so tapping one plays real music with real
// artwork. The generated art, lyrics and bios are sample dressing for
// shelves that become real in later builds; resolved tracks replace
// title, artist, album, duration and artwork with the real values.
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
    val heart: HeartState,
    val lyrics: List<String>,
    val litLyricIndex: Int,
    val bio: String,
    val videoId: String? = null,
    val thumbnailUrl: String? = null,
) {
    val isReal: Boolean get() = videoId != null
    val loved: Boolean get() = heart == HeartState.Love
    val litLyric: String get() = lyrics.getOrElse(litLyricIndex) { lyrics.firstOrNull() ?: "" }
}

object FakeData {
    val tracks = listOf(
        Track(
            "misanthropic drunken loner", "days n daze", "rogue taxidermy", "2013",
            161, Color(0xFFFFB300), Color(0xFFB85C00), ArtPattern.Stripes, "d",
            HeartState.Love,
            listOf(
                "well i woke up on the floor again",
                "with a banjo in my hands",
                "and the whole town singing",
                "like they understand",
                "so pour another round, my friend",
                "we ain't got nowhere to be",
            ),
            2,
            "houston thrashgrass — washboard, banjo and a gutbucket played like punk rock. " +
                "days n daze turned folk instruments into a mosh pit.",
        ),
        Track(
            "i love you like an alcoholic", "the taxpayers", "god, forgive these bastards", "2012",
            187, Color(0xFF00C2A8), Color(0xFF04695C), ArtPattern.Ring, "t",
            HeartState.Love,
            listOf(
                "one, two, one two three four",
                "i love you like an alcoholic",
                "loves his whiskey",
                "like a sailor loves the sea",
                "like a preacher loves the lord above",
            ),
            2,
            "portland folk punk with a horn section's heart. the taxpayers write " +
                "drinking songs that turn into hymns halfway through.",
        ),
        Track(
            "coffee, god, and cigarettes", "mischief brew", "songs from under the sink", "2006",
            203, Color(0xFFFF4A3D), Color(0xFF8F1D14), ArtPattern.Dots, "m",
            HeartState.Neutral,
            listOf(
                "coffee, god, and cigarettes",
                "that's the morning trinity",
                "one to wake, one to pray",
                "one to burn it all away",
                "and the rent is due on friday",
            ),
            1,
            "erik petersen's one-man folk-punk sermon. mischief brew — anarcho-folk " +
                "with a preacher's cadence and a punk's grin.",
        ),
        Track(
            "bill collectors theme song", "apes of the state", "this city isn't big enough", "2016",
            148, Color(0xFF8BD450), Color(0xFF3E6B1F), ArtPattern.Check, "a",
            HeartState.Love,
            listOf(
                "the phone keeps ringing off the hook",
                "and i ain't picking up",
                "tell the bill collector",
                "that the money's all spent",
                "on rent and cheap red wine",
            ),
            1,
            "lancaster, pennsylvania folk punk. apes of the state sing about rent, " +
                "recovery and getting by — loudly, together.",
        ),
        Track(
            "call in the coroner", "days n daze", "crustfall", "2017",
            176, Color(0xFF29B6F6), Color(0xFF0E4D73), ArtPattern.Bars, "d",
            HeartState.Neutral,
            listOf(
                "call in the coroner",
                "call in the priest",
                "call in whoever",
                "puts the dead to sleep",
                "we danced on the table",
                "til the table gave way",
            ),
            1,
            "houston thrashgrass — washboard, banjo and a gutbucket played like punk rock. " +
                "days n daze turned folk instruments into a mosh pit.",
        ),
        Track(
            "some kind of disaster relief", "the taxpayers", "a rhythm in the cages", "2011",
            194, Color(0xFFFF7A45), Color(0xFF8A3B12), ArtPattern.Split, "t",
            HeartState.Broken,
            listOf(
                "some kind of disaster relief",
                "is all i'm asking for",
                "a hand to hold",
                "a floor to sleep on",
                "a song that knows my name",
            ),
            1,
            "portland folk punk with a horn section's heart. the taxpayers write " +
                "drinking songs that turn into hymns halfway through.",
        ),
    )

    data class Artist(val letter: String, val name: String, val meta: String, val trackIndex: Int)

    val artists = listOf(
        Artist("a", "apes of the state", "23 songs · 2 albums", 3),
        Artist("d", "days n daze", "41 songs · 4 albums", 0),
        Artist("m", "mischief brew", "36 songs · 3 albums", 2),
        Artist("t", "the taxpayers", "38 songs · 3 albums", 1),
    )

    // MixView neighbours, as in the mockup. The last two have no sample
    // track yet, so their nodes are present but do not navigate.
    val relatedArtists = listOf(
        "days n daze", "the taxpayers", "mischief brew", "apes of the state",
        "the homeless gospel choir", "pat the bunny",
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
