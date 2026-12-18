// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.charts

import ai.extratunnel.insights.model.EventKind
import ai.extratunnel.insights.model.LanDevice
import ai.extratunnel.insights.model.SecurityEvent
import ai.extratunnel.insights.model.Severity
import ai.extratunnel.insights.model.Shield
import ai.extratunnel.insights.theme.InsightsColors
import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

fun kindColor(k: EventKind, c: InsightsColors): Color = when (k) {
    EventKind.BLOCKED -> c.orange
    EventKind.FLAGGED -> c.peach
    EventKind.SEALED -> c.ink
    EventKind.FIXED -> c.ink
    EventKind.SCANNED -> c.dim
    EventKind.ALLOWED -> c.dim2
}

fun shieldLabel(s: Shield): String = when (s) {
    Shield.CALLS -> "Calls"; Shield.MESSAGES -> "Texts"; Shield.NOTIFICATIONS -> "Alerts"; Shield.APPS -> "Apps"
    Shield.NETWORK -> "Network"; Shield.DNS -> "DNS"; Shield.FIREWALL -> "Per-app DNS"; Shield.DEVICE -> "Device"
    Shield.IDENTITY -> "Identity"; Shield.AI -> "AI"
}

private val timeFmt = DateTimeFormatter.ofPattern("EEE HH:mm", Locale.getDefault())

/**
 * Event strip: one lane per shield, one dot per event, sized by severity, coloured by what happened.
 * Capped at [maxEvents] (most severe kept) so it stays smooth. Tap or scrub for the nearest event.
 */
@Composable
fun EventTimeline(
    events: List<SecurityEvent>,
    startMillis: Long,
    endMillis: Long,
    modifier: Modifier = Modifier,
    lanes: List<Shield> = Shield.entries,
    maxEvents: Int = 700,
    laneHeight: Dp = 26.dp,
) {
    val c = ix
    val tm = rememberTextMeasurer()
    val shown = remember(events, startMillis, endMillis, lanes) {
        val inRange = events.filter { it.timeMillis in startMillis..endMillis && it.shield in lanes }
        if (inRange.size <= maxEvents) inRange else inRange.sortedByDescending { it.severity.ordinal * 1_000_000L + (it.timeMillis % 1_000_000L) }.take(maxEvents)
    }
    val entry = rememberEntry(shown, 1300)
    val touch = rememberTouch(shown)
    Spacer(modifier.fillMaxWidth().height(laneHeight * lanes.size + 22.dp).chartTouch(touch).drawWithCache {
        val left = 64.dp.toPx(); val right = size.width - 4.dp.toPx()
        val lh = laneHeight.toPx()
        val span = (endMillis - startMillis).coerceAtLeast(1L).toFloat()
        fun x(t: Long) = left + (right - left) * ((t - startMillis) / span)
        val laneIdx = lanes.withIndex().associate { it.value to it.index }
        onDrawBehind {
            lanes.forEachIndexed { i, s ->
                val cy = i * lh + lh / 2
                label(tm, shieldLabel(s), Offset(0f, cy), InsightsType.tiny.copy(color = c.muted), alignY = 0.5f)
                drawLine(c.grid, Offset(left, cy), Offset(right, cy), 1f)
            }
            val rev = entry.value
            val cutoff = startMillis + (span * rev).toLong()
            shown.forEach { e ->
                if (e.timeMillis > cutoff) return@forEach
                val li = laneIdx[e.shield] ?: return@forEach
                val r = (1.6f + e.severity.ordinal * 0.9f).dp.toPx()
                drawCircle(kindColor(e.kind, c).copy(alpha = if (e.severity >= Severity.HIGH) 0.95f else 0.6f), r, Offset(x(e.timeMillis), li * lh + lh / 2))
            }
            val axisY = lanes.size * lh + 3.dp.toPx()
            listOf(0f, 0.5f, 1f).forEach { f ->
                val t = startMillis + (span * f).toLong()
                label(tm, Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(timeFmt), Offset(left + (right - left) * f, axisY),
                    InsightsType.tiny.copy(color = c.muted), alignX = f)
            }
            val t = touch.value
            if (t != null && rev > 0.98f) {
                val lane = (t.y / lh).toInt().coerceIn(0, lanes.lastIndex)
                val near = shown.filter { laneIdx[it.shield] == lane }.minByOrNull { kotlin.math.abs(x(it.timeMillis) - t.x) }
                if (near != null) {
                    val p = Offset(x(near.timeMillis), lane * lh + lh / 2)
                    drawLine(c.ink.copy(alpha = 0.3f), Offset(p.x, 0f), Offset(p.x, lanes.size * lh), 1f)
                    drawCircle(c.ink, 6.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
                    val what = near.kind.name.lowercase().replaceFirstChar { it.uppercase() }
                    drawTip(tm, p, "$what · ${shieldLabel(near.shield)}", listOfNotNull(
                        TipLine(Instant.ofEpochMilli(near.timeMillis).atZone(ZoneId.systemDefault()).format(timeFmt) + " · " + near.severity.name.lowercase(), kindColor(near.kind, c)),
                        near.domain?.let { TipLine(it) }, near.app?.let { TipLine("via $it") }), c)
                }
            }
        }
    })
}

/**
 * LAN map: the router in the middle, devices around it laid out by a few rounds of repulsion.
 * Unknown devices glow orange; this phone is green. Tap a device.
 */
@Composable
fun NetworkGraph(devices: List<LanDevice>, modifier: Modifier = Modifier, height: Dp = 280.dp) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(devices, 1400)
    val touch = rememberTouch(devices)
    val pulse = rememberInfiniteTransition(label = "lan").animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val layout = remember(devices) { forceLayout(devices) }
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val center = Offset(size.width / 2, size.height / 2)
        val scale = min(size.width, size.height) / 2 - 34.dp.toPx()
        val pos = layout.map { (x, y) -> Offset(center.x + x * scale * 1.25f, center.y + y * scale) }
        val gwIndex = devices.indexOfFirst { it.isGateway }
        onDrawBehind {
            val g = entry.value
            for (k in 1..3) drawCircle(c.grid, scale * k / 3f, center, style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 6f))))
            val hub = if (gwIndex >= 0) center else center
            val t = touch.value
            val sel = t?.let { p -> pos.indices.minByOrNull { (pos[it] - p).getDistance() }?.takeIf { (pos[it] - p).getDistance() < 34.dp.toPx() } }
            devices.forEachIndexed { i, d ->
                if (d.isGateway) return@forEachIndexed
                val p = hub + (pos[i] - hub) * g
                val col = deviceColor(d, c)
                drawLine(col.copy(alpha = if (sel == null || sel == i) 0.45f else 0.12f), hub, p, 1.5.dp.toPx())
                // packet dot travelling along the edge
                val ph = (pulse.value + i * 0.137f) % 1f
                drawCircle(col.copy(alpha = 0.9f), 2.dp.toPx(), hub + (p - hub) * ph)
            }
            devices.forEachIndexed { i, d ->
                val p = if (d.isGateway) hub else hub + (pos[i] - hub) * g
                val col = deviceColor(d, c)
                val r = if (d.isGateway) 18.dp.toPx() else 11.dp.toPx()
                if (!d.known && !d.isGateway && !d.isThisDevice) drawCircle(col.copy(alpha = 0.25f * (1f - pulse.value)), r + 12.dp.toPx() * pulse.value, p)
                drawCircle(c.surface, r + 2.dp.toPx(), p)
                drawCircle(col.copy(alpha = if (sel == null || sel == i) 1f else 0.4f), r, p)
                val glyph = when { d.isGateway -> "R"; d.isThisDevice -> "Me"; !d.known -> "?"; else -> (d.vendor ?: "•").take(1) }
                label(tm, glyph, p, InsightsType.tiny.copy(color = if (d.isGateway || d.isThisDevice) c.bg else Color.White, fontWeight = FontWeight.SemiBold), alignX = 0.5f, alignY = 0.5f)
                if (d.isThisDevice) drawCircle(c.green, 3.5.dp.toPx(), p + Offset(r * 0.75f, -r * 0.75f))
                if (!d.isGateway) label(tm, d.hostname ?: d.vendor ?: d.ip, Offset(p.x, p.y + r + 3.dp.toPx()), InsightsType.tiny.copy(color = if (!d.known && !d.isThisDevice) c.orange else c.ink), alignX = 0.5f, maxWidth = 96.dp.toPx().toInt())
            }
            if (sel != null) {
                val d = devices[sel]
                val status = when { d.isGateway -> "Router"; d.isThisDevice -> "This phone"; d.known -> "Known"; else -> "Unknown device" }
                drawTip(tm, pos[sel], d.hostname ?: d.vendor ?: d.ip, listOfNotNull(TipLine(status, deviceColor(d, c)), TipLine(d.ip), d.vendor?.let { TipLine(it) }, d.mac?.let { TipLine(it) }), c)
            }
        }
    })
}

internal fun deviceColor(d: LanDevice, c: InsightsColors) = when {
    d.isGateway -> c.ink
    d.isThisDevice -> c.ink
    !d.known -> c.orange
    else -> c.dim
}

/** Unit-circle positions: start on a ring by index, then push apart and pull toward ring radius. */
internal fun forceLayout(devices: List<LanDevice>): List<Pair<Float, Float>> {
    val n = devices.size
    val xs = FloatArray(n); val ys = FloatArray(n)
    val others = devices.indices.filter { !devices[it].isGateway }
    others.forEachIndexed { k, i ->
        val a = 2 * PI * k / others.size.coerceAtLeast(1) - PI / 2
        val ring = if (devices[i].known || devices[i].isThisDevice) 0.78f else 0.98f
        xs[i] = (cos(a) * ring).toFloat(); ys[i] = (sin(a) * ring).toFloat()
    }
    repeat(60) {
        for (i in others) for (j in others) if (i < j) {
            val dx = xs[i] - xs[j]; val dy = ys[i] - ys[j]
            val d2 = (dx * dx + dy * dy).coerceAtLeast(0.0004f)
            if (d2 < 0.25f) {
                val f = 0.004f / d2
                val d = sqrt(d2)
                xs[i] += dx / d * f; ys[i] += dy / d * f; xs[j] -= dx / d * f; ys[j] -= dy / d * f
            }
        }
        for (i in others) {
            val target = if (devices[i].known || devices[i].isThisDevice) 0.72f else 0.98f
            val d = sqrt(xs[i] * xs[i] + ys[i] * ys[i]).coerceAtLeast(0.01f)
            val k = 1f + (target - d) * 0.2f / d
            xs[i] *= k; ys[i] *= k
        }
    }
    return devices.indices.map { xs[it] to ys[it] }
}
