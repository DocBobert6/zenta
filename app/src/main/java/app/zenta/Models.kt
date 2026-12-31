package app.zenta

import androidx.compose.ui.graphics.Color

// Real catalogue tracks only. Zenta ships no sample music: every
// track here came from the user's own search, pin, collection or
// history, resolved anonymously through InnerTubeX. The generated
// artwork is a loading and fallback layer under the real artwork.
enum class ArtPattern { Stripes, Ring, Dots, Check, Bars, Split }

data class Track(
    val title: String,
    val artist: String,
    val album: String,
    val year: String = "",
    val durationSeconds: Int = 0,
    val accent: Color = Color(0xFFF10DA2),
    val art: Color = Color(0xFF3A0A2A),
    val pattern: ArtPattern = ArtPattern.Ring,
    val glyph: String = "z",
    val heart: HeartState = HeartState.Neutral,
    val lyrics: List<String> = emptyList(),
    val litLyricIndex: Int = 0,
    val bio: String = "",
    val videoId: String? = null,
    val thumbnailUrl: String? = null,
    val artistId: String? = null,
    val albumId: String? = null,
) {
    val isReal: Boolean get() = videoId != null
    val loved: Boolean get() = heart == HeartState.Love
    val litLyric: String get() = lyrics.getOrElse(litLyricIndex) { "" }

    fun toCatalogItem(): CatalogItem = CatalogItem(
        kind = ItemKind.Song,
        id = videoId ?: "",
        title = title,
        subtitle = listOf(artist, album).filter { it.isNotBlank() }
            .joinToString(" · "),
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds.takeIf { it > 0 },
        artistId = artistId,
        albumId = albumId,
        albumTitle = album,
        artistName = artist,
        year = year,
    )
}

private val FallbackPalette = listOf(
    Color(0xFFB85C00) to Color(0xFFFFB300),
    Color(0xFF04695C) to Color(0xFF00C2A8),
    Color(0xFF8F1D14) to Color(0xFFFF4A3D),
    Color(0xFF3E6B1F) to Color(0xFF8BD450),
    Color(0xFF0E4D73) to Color(0xFF29B6F6),
    Color(0xFF8A3B12) to Color(0xFFFF7A45),
    Color(0xFF5B1B4D) to Color(0xFFF10DA2),
    Color(0xFF24425C) to Color(0xFF7FC4E8),
)

/** A song catalogue item as a playable track. */
fun CatalogItem.toTrack(): Track {
    val hash = (id + title).hashCode()
    val palette = FallbackPalette[((hash % FallbackPalette.size) +
        FallbackPalette.size) % FallbackPalette.size]
    val patterns = ArtPattern.entries
    return Track(
        title = title,
        artist = artistName.ifBlank { subtitle.substringBefore(" · ") },
        album = albumTitle,
        year = year,
        durationSeconds = durationSeconds ?: 0,
        accent = palette.second,
        art = palette.first,
        pattern = patterns[((hash % patterns.size) + patterns.size) % patterns.size],
        glyph = title.trim().firstOrNull()?.lowercase() ?: "z",
        videoId = id.takeIf { kind == ItemKind.Song && it.isNotBlank() },
        thumbnailUrl = thumbnailUrl,
        artistId = artistId,
        albumId = albumId,
    )
}

object ZentaFormat {
    fun formatDuration(seconds: Int): String =
        "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

    /** Honest relative time for history rows. */
    fun relativeTime(thenMs: Long, nowMs: Long): String {
        val minutes = ((nowMs - thenMs) / 60_000L).coerceAtLeast(0L)
        return when {
            minutes < 1L -> "just now"
            minutes < 60L -> "${minutes}m"
            minutes < 60L * 24L -> "${minutes / 60L}h"
            minutes < 60L * 48L -> "yesterday"
            else -> "${minutes / (60L * 24L)}d"
        }
    }
}
