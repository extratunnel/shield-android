// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.map

import ai.extratunnel.insights.charts.TipLine
import ai.extratunnel.insights.charts.chartTouch
import ai.extratunnel.insights.charts.compact
import ai.extratunnel.insights.charts.drawTip
import ai.extratunnel.insights.charts.label
import ai.extratunnel.insights.charts.rememberEntry
import ai.extratunnel.insights.charts.rememberTouch
import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

/** Grid dots of each country, projected to a w x h box. */
internal fun WorldData.dotOffsets(iso: Country, w: Float, h: Float): List<Offset> {
    val out = ArrayList<Offset>(iso.dots.size / 2)
    var i = 0
    while (i < iso.dots.size) {
        val (lon, lat) = dotLonLat(iso.dots[i], iso.dots[i + 1])
        out += project(lon, lat, w, h)
        i += 2
    }
    return out
}

/**
 * Where blocked connections went: a dot-matrix world where each country's dots heat up with its count,
 * plus a bubble per country. Tap a bubble (or a country) to read it.
 */
@Composable
fun WorldMap(
    counts: Map<String, Int>,
    modifier: Modifier = Modifier,
    unit: String = "blocked",
    color: Color = ix.orange,
) {
    val c = ix
    val world = rememberWorldData()
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(counts to (world != null), 1400)
    val touch = rememberTouch(counts)
    Box(modifier.fillMaxWidth().aspectRatio(2.45f)) {
        if (world == null) return@Box
        Spacer(Modifier.fillMaxWidth().aspectRatio(2.45f).chartTouch(touch).drawWithCache {
            val w = size.width; val h = w / world.aspect
            val oy = (size.height - h) / 2
            val max = (counts.values.maxOrNull() ?: 1).coerceAtLeast(1)
            // bucket dots by colour so each bucket is one drawPoints call
            val buckets = HashMap<Int, ArrayList<Offset>>()
            val base = ArrayList<Offset>(9000)
            world.countries.forEach { ct ->
                val v = counts[ct.iso] ?: 0
                val pts = world.dotOffsets(ct, w, h).map { it + Offset(0f, oy) }
                if (v == 0) base += pts else buckets.getOrPut((sqrt(v.toFloat() / max) * 5).toInt().coerceIn(0, 5)) { ArrayList() } += pts
            }
            val dot = w / world.cols * 0.62f
            val bubbles = counts.mapNotNull { (iso, v) ->
                val ct = world.byIso[iso]
                val ll = ct?.let { it.labelLon to it.labelLat } ?: WorldData.extraPoints[iso] ?: return@mapNotNull null
                Triple(iso, world.project(ll.first, ll.second, w, h) + Offset(0f, oy), v)
            }.sortedByDescending { it.third }
            val rMax = 16.dp.toPx()
            onDrawBehind {
                drawPoints(base, PointMode.Points, c.line2, dot, StrokeCap.Round)
                val g = entry.value
                buckets.forEach { (b, pts) -> drawPoints(pts, PointMode.Points, c.ramp(0.35f + 0.13f * b, color).copy(alpha = g), dot, StrokeCap.Round) }
                val t = touch.value
                val sel = t?.let { p -> bubbles.minByOrNull { (it.second - p).getDistance() }?.takeIf { (it.second - p).getDistance() < 28.dp.toPx() } }
                bubbles.forEach { (iso, p, v) ->
                    val r = rMax * sqrt(v.toFloat() / max) * g + 2.dp.toPx()
                    val on = sel == null || sel.first == iso
                    drawCircle(color.copy(alpha = if (on) 0.22f else 0.08f), r, p)
                    drawCircle(color.copy(alpha = if (on) 0.9f else 0.3f), r, p, style = Stroke(1.2.dp.toPx()))
                }
                // Top three get a code label: centred in the bubble, or beside it when that would hit an earlier label.
                val taken = ArrayList<androidx.compose.ui.geometry.Rect>()
                bubbles.take(3).forEach { (iso, p, v) ->
                    val st = InsightsType.tiny.copy(color = c.ink, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                    val m = tm.measure(iso, st); val lw = m.size.width.toFloat(); val lh = m.size.height.toFloat()
                    val r = rMax * sqrt(v.toFloat() / max) * g + 2.dp.toPx(); val gap = 3.dp.toPx()
                    val spot = listOf(Offset(p.x - lw / 2, p.y - lh / 2), Offset(p.x + r + gap, p.y - lh / 2), Offset(p.x - r - gap - lw, p.y - lh / 2),
                        Offset(p.x - lw / 2, p.y + r + gap), Offset(p.x - lw / 2, p.y - r - gap - lh))
                        .map { androidx.compose.ui.geometry.Rect(it, androidx.compose.ui.geometry.Size(lw, lh)) }
                        .firstOrNull { rect -> rect.left >= 0f && rect.right <= size.width && taken.none { it.overlaps(rect) } } ?: return@forEach
                    taken += spot
                    label(tm, iso, spot.topLeft, st)
                }
                if (sel != null) {
                    val name = world.byIso[sel.first]?.name ?: sel.first
                    drawTip(tm, sel.second, name, listOf(TipLine("${compact(sel.third.toFloat())} $unit", color)), c)
                }
            }
        })
    }
}
