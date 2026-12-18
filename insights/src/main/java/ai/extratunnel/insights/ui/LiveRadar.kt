// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.ui

import ai.extratunnel.insights.charts.TipLine
import ai.extratunnel.insights.charts.chartTouch
import ai.extratunnel.insights.charts.drawTip
import ai.extratunnel.insights.charts.label
import ai.extratunnel.insights.charts.rememberTouch
import ai.extratunnel.insights.model.EventKind
import ai.extratunnel.insights.model.SecurityEvent
import ai.extratunnel.insights.model.Severity
import ai.extratunnel.insights.model.Shield
import ai.extratunnel.insights.theme.InsightsTheme
import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.LocalInsightsThemed
import ai.extratunnel.insights.theme.ix
import ai.extratunnel.insights.theme.rememberReducedMotion
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** The six labelled sectors of the live radar, clockwise from the top. */
enum class RadarSector(val label: String) {
    CALLS("Calls"), MESSAGES("Messages"), APPS("Apps"), NETWORK("Network"), WEB("Web"), AI("AI");

    companion object {
        fun of(s: Shield): RadarSector = when (s) {
            Shield.CALLS -> CALLS
            Shield.MESSAGES, Shield.NOTIFICATIONS -> MESSAGES
            Shield.APPS, Shield.DEVICE, Shield.IDENTITY -> APPS
            Shield.NETWORK, Shield.FIREWALL -> NETWORK
            Shield.DNS -> WEB
            Shield.AI -> AI
        }
    }
}

private const val SWEEP_MS = 4000
private const val TRAIL_DEG = 75f
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

/** Which events show as blips: things a shield stopped, sealed or flagged. */
internal fun isBlip(e: SecurityEvent) = e.kind == EventKind.BLOCKED || e.kind == EventKind.FLAGGED || e.kind == EventKind.SEALED

/** Blip placement, unit-free: angle in degrees clockwise from 12 o'clock, radius 0..1 (centre = newest). */
internal fun blipPolar(e: SecurityEvent, nowMillis: Long, windowMillis: Long): Pair<Float, Float> {
    val sector = RadarSector.of(e.shield)
    val h = ((e.timeMillis xor (e.timeMillis ushr 17)) * 2654435761L).let { abs(it % 1000L) } / 1000f
    val angle = sector.ordinal * 60f + 7f + h * 46f
    val age = ((nowMillis - e.timeMillis).toFloat() / windowMillis).coerceIn(0f, 1f)
    return angle to (0.14f + 0.84f * sqrt(age))
}

/**
 * The always-live threat radar, for Insights and the app's Home screen.
 *
 * Concentric rings and a crosshair in hairline ink; an orange sweep wedge turning once every 4 seconds with a
 * soft trailing falloff; one blip per recent threat, placed by shield sector (Calls, Messages, Apps, Network,
 * Web, AI) and by recency (newest near the centre, rings at 1h, 6h and [windowMillis]). Blips flash orange as
 * the sweep passes and fade back to ink. It never stops while visible; with Remove animations on, the sweep
 * holds still and blips stay static. Tap a blip to read it.
 *
 * Outside [InsightsScreen] it themes itself from [dark].
 */
@Composable
fun LiveRadar(
    events: List<SecurityEvent>,
    modifier: Modifier = Modifier,
    nowMillis: Long = System.currentTimeMillis(),
    windowMillis: Long = DAY_MS,
    dark: Boolean = isSystemInDarkTheme(),
    maxBlips: Int = 60,
) {
    if (!LocalInsightsThemed.current) {
        InsightsTheme(dark) { LiveRadarImpl(events, modifier, nowMillis, windowMillis, maxBlips) }
    } else LiveRadarImpl(events, modifier, nowMillis, windowMillis, maxBlips)
}

private class Blip(val event: SecurityEvent, val angle: Float, val radius: Float)

@Composable
private fun LiveRadarImpl(events: List<SecurityEvent>, modifier: Modifier, nowMillis: Long, windowMillis: Long, maxBlips: Int) {
    val c = ix
    val tm = rememberTextMeasurer()
    val reduced = rememberReducedMotion()
    val touch = rememberTouch(events)
    val blips = remember(events, nowMillis, windowMillis, maxBlips) {
        events.asSequence().filter { isBlip(it) && it.timeMillis in (nowMillis - windowMillis)..nowMillis }
            .sortedWith(compareByDescending<SecurityEvent> { it.severity.ordinal }.thenByDescending { it.timeMillis })
            .take(maxBlips).map { e -> val (a, r) = blipPolar(e, nowMillis, windowMillis); Blip(e, a, r) }.toList()
    }
    val counts = remember(blips) { RadarSector.entries.associateWith { s -> blips.count { RadarSector.of(it.event.shield) == s } } }
    val sweep: State<Float> = if (reduced) remember { mutableStateOf(40f) } else
        rememberInfiniteTransition(label = "radar").animateFloat(0f, 360f, infiniteRepeatable(tween(SWEEP_MS, easing = LinearEasing), RepeatMode.Restart), label = "sweep")
    Spacer(modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f).chartTouch(touch).drawWithCache {
        val center = Offset(size.width / 2, size.height / 2)
        val rMax = min(size.width, size.height) / 2 - 36.dp.toPx()
        val ringFr = listOf(0.14f + 0.84f * sqrt(1f / 24f), 0.14f + 0.84f * sqrt(6f / 24f), 0.98f)
        val ringNames = listOf("1h", "6h", if (windowMillis == DAY_MS) "24h" else "${windowMillis / HOUR_MS}h")
        val wedge = Brush.sweepGradient(
            0f to c.orange.copy(alpha = 0f), (360f - TRAIL_DEG) / 360f to c.orange.copy(alpha = 0f), 1f to c.orange.copy(alpha = if (c.isDark) 0.34f else 0.26f),
            center = center,
        )
        val hair = c.ink.copy(alpha = if (c.isDark) 0.14f else 0.12f)
        onDrawBehind {
            // rings and crosshair
            drawCircle(c.surface2.copy(alpha = 0.5f), rMax, center)
            ringFr.forEach { f -> drawCircle(hair, rMax * f, center, style = Stroke(1.dp.toPx())) }
            drawCircle(c.ink.copy(alpha = 0.22f), rMax, center, style = Stroke(1.2.dp.toPx()))
            drawLine(hair, Offset(center.x - rMax, center.y), Offset(center.x + rMax, center.y), 1.dp.toPx())
            drawLine(hair, Offset(center.x, center.y - rMax), Offset(center.x, center.y + rMax), 1.dp.toPx())
            // sector ticks at the rim
            for (k in 0 until 6) {
                val a = polarAt(center, rMax, k * 60f + 30f); val b = polarAt(center, rMax - 7.dp.toPx(), k * 60f + 30f)
                drawLine(c.ink.copy(alpha = 0.3f), a, b, 1.2.dp.toPx())
            }
            // ring labels along the 45° diagonal, small and muted
            ringFr.forEachIndexed { i, f ->
                label(tm, ringNames[i], polarAt(center, rMax * f, 135f) + Offset(4.dp.toPx(), 2.dp.toPx()), InsightsType.tiny.copy(color = c.muted))
            }
            // sector labels outside the rim, with counts
            RadarSector.entries.forEach { s ->
                val mid = s.ordinal * 60f
                // side sectors sit above / below their rim point, centred, so long names never leave the card
                val p = polarAt(center, rMax + 10.dp.toPx(), mid)
                val ax = when { mid == 0f || mid == 180f -> 0.5f; mid < 180f -> 0.35f; else -> 0.65f }
                val ay = when { mid == 0f || mid == 60f || mid == 300f -> 1f; else -> 0f }
                val n = counts[s] ?: 0
                label(tm, if (n > 0) "${s.label} $n" else s.label, p, InsightsType.tiny.copy(color = if (n > 0) c.ink else c.muted, fontWeight = FontWeight.SemiBold), alignX = ax, alignY = ay)
            }
            // the sweep
            val sw = sweep.value
            rotate(sw - 90f, center) {
                drawArc(wedge, -TRAIL_DEG, TRAIL_DEG, true, Offset(center.x - rMax, center.y - rMax), Size(2 * rMax, 2 * rMax))
            }
            drawLine(c.orange, center, polarAt(center, rMax, sw), 2.dp.toPx())
            // blips
            val t = touch.value
            var sel: Blip? = null
            var selD = 26.dp.toPx()
            blips.forEach { b ->
                val p = polarAt(center, rMax * b.radius, b.angle)
                val behind = ((sw - b.angle) % 360f + 360f) % 360f
                // orange holds for a third of a turn, then fades quickly back to ink (no muddy in-between)
                val flash = if (reduced) 0f else if (behind < 110f) 1f else exp(-(behind - 110f) / 18f)
                val base = (2.4f + b.event.severity.ordinal * 0.7f).dp.toPx()
                val col = if (flash > 0.5f) c.orange else c.ink.copy(alpha = 0.8f)
                if (flash > 0.05f) drawCircle(c.orange.copy(alpha = 0.22f * flash), base * (1.8f + 1.6f * (behind / 110f).coerceAtMost(1f)), p)
                drawCircle(c.surface.copy(alpha = 0.9f), base + 1.2.dp.toPx(), p)
                drawCircle(col, base * (1f + 0.35f * flash), p)
                if (b.event.severity >= Severity.HIGH) drawCircle(col, base + 3.dp.toPx(), p, style = Stroke(1.dp.toPx()))
                if (t != null) { val d = (t - p).getDistance(); if (d < selD) { selD = d; sel = b } }
            }
            drawCircle(c.ink, 3.dp.toPx(), center)
            sel?.let { b ->
                val p = polarAt(center, rMax * b.radius, b.angle)
                drawCircle(c.ink, 8.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
                val e = b.event
                val what = when (e.kind) { EventKind.BLOCKED -> "Blocked"; EventKind.SEALED -> "Sealed"; else -> "Flagged" }
                drawTip(tm, p, "$what · ${RadarSector.of(e.shield).label}", listOfNotNull(
                    TipLine(Instant.ofEpochMilli(e.timeMillis).atZone(ZoneId.systemDefault()).format(timeFmt) + " · " + e.severity.name.lowercase(), c.orange),
                    (e.title ?: e.domain)?.let { TipLine(it) }, e.app?.let { TipLine("via $it") }), c)
            }
        }
    })
}

private fun polarAt(center: Offset, r: Float, deg: Float): Offset {
    val rad = (deg - 90f) / 180f * PI.toFloat()
    return Offset(center.x + r * cos(rad), center.y + r * sin(rad))
}

