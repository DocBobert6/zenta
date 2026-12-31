package app.zenta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.LibraryState
import app.zenta.Track

/**
 * People: a music card built from real local listening — plays,
 * hearts and pins the user actually made. Achievements arrive in
 * the people phase; until then the card says so instead of
 * inventing numbers.
 */
@Composable
fun PeoplePivot(
    accent: Color,
    accentMode: String,
    track: Track?,
    playing: Boolean,
    library: LibraryState,
    account: app.zenta.account.AccountState,
    onAccentMode: (String) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onSignIn: () -> Unit,
    onCookieImport: () -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
) {
    val topArtists = library.artistPlays.entries
        .sortedByDescending { it.value }
        .take(4)
    val topCount = topArtists.firstOrNull()?.value ?: 1
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SectionLabel("music card")
            MusicCard(accent, track, playing, library)
            SectionLabel("top artists")
            if (topArtists.isEmpty()) {
                EmptyState(
                    "no top artists yet",
                    "play a few songs and your most-played artists will " +
                        "stand here with real counts.",
                    accent,
                )
            } else {
                topArtists.forEach { entry ->
                    TopArtistBar(
                        entry.key,
                        if (entry.value == 1) "1 play" else "${entry.value} plays",
                        entry.value.toFloat() / topCount.toFloat(),
                        accent,
                    )
                }
            }
            SectionLabel("achievements")
            EmptyState(
                "achievements are counting",
                "your plays, hearts and pins are already being counted " +
                    "on this device. the badges themselves arrive in a " +
                    "later build — no invented numbers until then.",
                accent,
            )
            SectionLabel("accent")
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                PillChip("adaptive", accentMode == "adaptive", accent) { onAccentMode("adaptive") }
                PillChip("signature", accentMode == "signature", ZentaTokens.Magenta) {
                    onAccentMode("signature")
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "adaptive draws the accent from the artwork playing now; signature magenta " +
                    "stays the identity — hearts, live pins, your music card. signature locks " +
                    "every accent to signature magenta, 2009-style — the geometry stays modern either way.",
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            SectionLabel("account")
            AccountSection(
                accent,
                account,
                onSignIn,
                onCookieImport,
                onSignOut,
                onSyncNow,
            )
            SectionLabel("playback")
            DiagnosticsEntryRow(accent, onOpenDiagnostics)
            Spacer(Modifier.height(150.dp))
        }
    }
}

@Composable
private fun MusicCard(
    accent: Color,
    track: Track?,
    playing: Boolean,
    library: LibraryState,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZentaTokens.CardRadius))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.085f),
                        Color.White.copy(alpha = 0.025f),
                    ),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(ZentaTokens.CardRadius))
            .padding(23.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "r",
                    color = Color.Black,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Light,
                    fontSize = 38.sp,
                )
            }
            Spacer(Modifier.width(18.dp))
            Column {
                Text(
                    "robert",
                    color = ZentaTokens.Ink,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Light,
                    fontSize = 36.sp,
                    lineHeight = 38.sp,
                )
                Text(
                    when {
                        track != null && playing ->
                            "● listening now · ${track.title} — ${track.artist}"
                        track != null ->
                            "❚❚ paused · ${track.title} — ${track.artist}"
                        library.history.isNotEmpty() ->
                            "last played · ${library.history.first().item.title}"
                        else -> "nothing played yet — discover is waiting"
                    },
                    color = if (playing) accent else ZentaTokens.Dim,
                    fontFamily = Selawik,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth()) {
            StatBlock(library.totalPlays.toString(), "plays", Modifier.weight(1f))
            StatBlock(library.lovedCount.toString(), "hearts", Modifier.weight(1f))
            StatBlock(library.pins.size.toString(), "pins", Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatBlock(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(
            value,
            color = ZentaTokens.Ink,
            fontFamily = Selawik,
            fontWeight = FontWeight.Light,
            fontSize = 28.sp,
        )
        Text(
            label,
            color = ZentaTokens.Dim,
            fontFamily = Selawik,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            letterSpacing = 1.2.sp,
        )
    }
}

@Composable
private fun TopArtistBar(name: String, plays: String, fraction: Float, accent: Color) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                name,
                color = ZentaTokens.Ink,
                fontFamily = Selawik,
                fontWeight = FontWeight.Normal,
                fontSize = 19.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                plays,
                color = ZentaTokens.Faint,
                fontFamily = Selawik,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(7.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0.04f, 1f))
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}

@Composable
private fun AccountSection(
    accent: Color,
    account: app.zenta.account.AccountState,
    onSignIn: () -> Unit,
    onCookieImport: () -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
) {
    if (!account.signedIn) {
        Text(
            "signed out — anonymous mode. sign in to sync your " +
                "youtube music library, hearts and playlists into " +
                "collection. sync is read-only in this build: " +
                "nothing is written back to your account yet.",
            color = ZentaTokens.Dim,
            fontFamily = Selawik,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(14.dp))
        AccountPill("sign in with google", accent, filled = true) { onSignIn() }
        Spacer(Modifier.height(10.dp))
        AccountPill(
            "paste a session cookie instead (advanced)",
            accent,
            filled = false,
        ) { onCookieImport() }
        Spacer(Modifier.height(10.dp))
        Text(
            "zenta is an unofficial client. using it may violate " +
                "youtube's terms of service; the account risk is " +
                "yours to accept. your session cookie is encrypted " +
                "on this device and never leaves it except to youtube.",
            color = ZentaTokens.Faint,
            fontFamily = Selawik,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
        )
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (account.avatarUrl != null) {
            coil3.compose.AsyncImage(
                model = account.avatarUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape),
            )
            Spacer(Modifier.width(14.dp))
        }
        Column {
            Text(
                account.name.lowercase().ifBlank { "signed in" },
                color = ZentaTokens.Ink,
                fontFamily = Selawik,
                fontWeight = FontWeight.Light,
                fontSize = 26.sp,
            )
            if (account.email != null) {
                Text(
                    account.email,
                    color = ZentaTokens.Dim,
                    fontFamily = Selawik,
                    fontSize = 13.5.sp,
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Text(
        app.zenta.SyncLogic.staleLabel(
            signedIn = true,
            lastSyncMs = account.lastSyncMs,
            nowMs = System.currentTimeMillis(),
            syncing = account.syncing,
            failed = account.syncFailed,
        ) + if (account.pendingVotes > 0) {
            " · ${account.pendingVotes} heart votes queued for writeback"
        } else {
            ""
        },
        color = ZentaTokens.Dim,
        fontFamily = Selawik,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    )
    if (account.syncDetail != null) {
        Spacer(Modifier.height(6.dp))
        Text(
            account.syncDetail,
            color = if (account.syncFailed) Color(0xFFFFB03A) else ZentaTokens.Faint,
            fontFamily = Selawik,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        AccountPill(
            if (account.syncing) "syncing…" else "sync now",
            accent,
            filled = true,
        ) { onSyncNow() }
        AccountPill("sign out", accent, filled = false) { onSignOut() }
    }
    Spacer(Modifier.height(10.dp))
    Text(
        "signing out wipes the encrypted session and the synced " +
            "library from this device. pins, local hearts and " +
            "history stay.",
        color = ZentaTokens.Faint,
        fontFamily = Selawik,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
    )
}
