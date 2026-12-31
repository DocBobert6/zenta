package app.zenta.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * In-app clock and battery for the immersive shell: the system
 * bars are hidden, so zenta carries its own, quietly, in the top
 * bar. Clock ticks on the minute boundary; battery follows the
 * sticky ACTION_BATTERY_CHANGED broadcast.
 */
@Composable
fun ClockBattery(accent: Color) {
    val context = LocalContext.current
    var clock by remember { mutableStateOf(formatClock()) }
    var level by remember { mutableIntStateOf(batteryLevel(context)) }
    var charging by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            clock = formatClock()
            val now = System.currentTimeMillis()
            delay(60_000L - (now % 60_000L) + 250L)
        }
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                intent ?: return
                level = levelFrom(intent)
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            }
        }
        val sticky = context.registerReceiver(
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )
        if (sticky != null) {
            level = levelFrom(sticky)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            clock,
            color = ZentaTokens.Dim,
            fontFamily = Selawik,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            letterSpacing = 0.4.sp,
        )
        Spacer(Modifier.width(10.dp))
        BatteryGlyph(level = level, charging = charging, accent = accent)
        Spacer(Modifier.width(5.dp))
        Text(
            if (level >= 0) "$level%" else "—",
            color = ZentaTokens.Dim,
            fontFamily = Selawik,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun BatteryGlyph(level: Int, charging: Boolean, accent: Color) {
    val fill = when {
        charging -> accent
        level in 0..15 -> Color(0xFFFF4A3D)
        else -> ZentaTokens.Dim
    }
    Canvas(Modifier.size(width = 25.dp, height = 12.dp)) {
        val bodyWidth = size.width - 3.dp.toPx()
        drawRoundRect(
            color = ZentaTokens.Faint,
            size = Size(bodyWidth, size.height),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = 1.2.dp.toPx()),
        )
        drawRoundRect(
            color = ZentaTokens.Faint,
            topLeft = androidx.compose.ui.geometry.Offset(
                bodyWidth + 1.dp.toPx(),
                size.height * 0.3f,
            ),
            size = Size(2.dp.toPx(), size.height * 0.4f),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
        )
        val fraction = (level.coerceIn(0, 100)) / 100f
        if (fraction > 0f) {
            drawRoundRect(
                color = fill,
                topLeft = androidx.compose.ui.geometry.Offset(
                    1.8.dp.toPx(),
                    1.8.dp.toPx(),
                ),
                size = Size(
                    (bodyWidth - 3.6.dp.toPx()) * fraction,
                    size.height - 3.6.dp.toPx(),
                ),
                cornerRadius = CornerRadius(1.6.dp.toPx(), 1.6.dp.toPx()),
            )
        }
    }
}

private fun formatClock(): String =
    SimpleDateFormat("h:mm", Locale.getDefault()).format(Date())

private fun levelFrom(intent: Intent): Int {
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    return if (level >= 0 && scale > 0) level * 100 / scale else -1
}

private fun batteryLevel(context: Context): Int {
    val sticky = context.registerReceiver(
        null,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED),
    )
    return sticky?.let { levelFrom(it) } ?: -1
}

/** Small accent pill used for account actions. */
@Composable
fun AccountPill(
    label: String,
    accent: Color,
    filled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) accent else Color.Transparent)
            .border(
                1.dp,
                if (filled) accent else ZentaTokens.Line,
                RoundedCornerShape(50),
            )
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 9.dp),
    ) {
        Text(
            label,
            color = if (filled) Color.Black else ZentaTokens.Ink,
            fontFamily = Selawik,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
        )
    }
}
