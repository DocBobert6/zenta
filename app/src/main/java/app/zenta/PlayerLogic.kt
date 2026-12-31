package app.zenta

import androidx.compose.ui.graphics.Color

// Pure player logic for the fake-data now-playing layer. Kept free of
// Compose state so the heart cycle, queue order and accent mode are
// unit-testable without a device. Real playback replaces the ticker
// in the playback phase; these rules carry over.
enum class HeartState { Love, Broken, Neutral }

fun HeartState.next(): HeartState = when (this) {
    HeartState.Love -> HeartState.Broken
    HeartState.Broken -> HeartState.Neutral
    HeartState.Neutral -> HeartState.Love
}

fun heartCaption(state: HeartState): String = when (state) {
    HeartState.Love -> "loved — smart dj will lean in"
    HeartState.Broken -> "broken heart — smart dj will skip this"
    HeartState.Neutral -> "no rating — tap to love it"
}

object PlayerLogic {
    val SignatureMagenta = Color(0xFFF10DA2)

    // Signature locks every accent to magenta; adaptive follows the
    // artwork of the track playing now.
    fun accentFor(mode: String, trackAccent: Color): Color =
        if (mode == "signature") SignatureMagenta else trackAccent

    fun wrap(index: Int, size: Int): Int = ((index % size) + size) % size

    // Up-next order: the rest of the queue after the current track,
    // wrapping around, as the mockup shows it.
    fun queueOrder(current: Int, size: Int): List<Int> =
        (1 until size).map { wrap(current + it, size) }

    fun nextIndex(current: Int, size: Int, shuffle: Boolean, shufflePick: Int): Int =
        if (shuffle) wrap(shufflePick, size) else wrap(current + 1, size)

    // Previous restarts the track once it is properly under way,
    // otherwise steps back, matching the mockup.
    fun previousRestarts(elapsedSeconds: Float): Boolean = elapsedSeconds > 4f

    fun previousIndex(current: Int, size: Int): Int = wrap(current - 1, size)

    // The mini-player appears the moment a track exists, on every
    // surface except the now-playing layer itself, which carries
    // its own transport. No track yet, no mini-player.
    fun miniPlayerVisible(hasTrack: Boolean, nowPlayingOpen: Boolean): Boolean =
        hasTrack && !nowPlayingOpen
}
