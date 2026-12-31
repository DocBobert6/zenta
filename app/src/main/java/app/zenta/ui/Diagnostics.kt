package app.zenta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.playback.DiagnosticsState

/**
 * Playback diagnostics, reached from the people pivot. Names the
 * engine versions, the client profile that served the current stream,
 * the last failure class and how many recoveries have run. Tokens,
 * cookies and signed URLs are never shown here or logged.
 */
@Composable
fun DiagnosticsOverlay(
    diagnostics: DiagnosticsState,
    account: app.zenta.account.AccountState,
    accent: Color,
    onClose: () -> Unit,
    onRetry: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(ZentaTokens.Canvas)
            .statusBarsPadding()
            .padding(horizontal = 22.dp, vertical = 18.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "playback diagnostics",
                    color = ZentaTokens.Ink,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Light,
                    fontSize = 34.sp,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .clickable { onClose() }
                        .semantics { contentDescription = "Close diagnostics" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "×",
                        color = ZentaTokens.Ink,
                        fontFamily = Selawik,
                        fontWeight = FontWeight.Light,
                        fontSize = 26.sp,
                    )
                }
            }
            Spacer(Modifier.height(26.dp))
            DiagnosticRow("engine", diagnostics.engineVersion)
            DiagnosticRow("client profile", diagnostics.clientProfile)
            DiagnosticRow("last failure", diagnostics.lastFailure)
            DiagnosticRow("recovery attempts", diagnostics.recoveryAttempts.toString())
            DiagnosticRow(
                "playback cache",
                "${formatBytes(diagnostics.cacheBytes)} of " +
                    formatBytes(diagnostics.cacheBoundBytes),
            )
            DiagnosticRow(
                "account",
                if (account.signedIn) {
                    "signed in" + account.name.ifBlank { "" }
                        .let { if (it.isBlank()) "" else " as ${it.lowercase()}" }
                } else {
                    "anonymous — signed out"
                },
            )
            DiagnosticRow(
                "library sync",
                app.zenta.SyncLogic.staleLabel(
                    signedIn = account.signedIn,
                    lastSyncMs = account.lastSyncMs,
                    nowMs = System.currentTimeMillis(),
                    syncing = account.syncing,
                    failed = account.syncFailed,
                ),
            )
            DiagnosticRow(
                "sync detail",
                account.syncDetail ?: "no sync attempted yet this session",
            )
            Spacer(Modifier.height(30.dp))
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(accent)
                    .clickable { onRetry() }
                    .padding(horizontal = 22.dp, vertical = 12.dp)
                    .semantics { contentDescription = "Retry current track" },
            ) {
                Text(
                    "retry current track",
                    color = Color.Black,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                "recovery is bounded: up to 3 stream renewals per track with " +
                    "rejected client profiles excluded, network retries with " +
                    "backoff, and at most 2 automatic skips before playback " +
                    "stops here with a retry.",
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
    ) {
        Text(
            label,
            color = ZentaTokens.Faint,
            fontFamily = Selawik,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            letterSpacing = 1.2.sp,
        )
        Text(
            value,
            color = ZentaTokens.Ink,
            fontFamily = Selawik,
            fontSize = 19.sp,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(ZentaTokens.Line),
    )
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "${bytes / (1024L * 1024L)} MB"
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}

@Composable
fun DiagnosticsEntryRow(accent: Color, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onOpen() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "playback diagnostics",
                color = ZentaTokens.Ink,
                fontFamily = Selawik,
                fontWeight = FontWeight.Normal,
                fontSize = 19.sp,
            )
            Text(
                "engine, client profile, last failure, cache",
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontSize = 13.5.sp,
            )
        }
        Text("›", color = accent, fontFamily = Selawik, fontSize = 22.sp)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(ZentaTokens.Line),
    )
}
