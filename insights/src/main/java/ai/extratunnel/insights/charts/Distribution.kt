// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.charts

import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Frequency of [values] in [bins] equal bins, with the median marked. Tap a bin. */
@Composable
fun Histogram(values: List<Float>, modifier: Modifier = Modifier, bins: Int = 16, color: Color = ix.ink, height: Dp = 170.dp,
              binFmt: (Float) -> String = ::compact, unit: String = "", clipQuantile: Float = 0.95f) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(values, 1100)
    val touch = rememberTouch(values)
    val (counts, lo, hi) = remember(values, bins) {
        val sortedV = values.sorted()
        val mn = sortedV.firstOrNull() ?: 0f
        val mx = if (sortedV.isEmpty()) 1f else sortedV[((sortedV.size - 1) * clipQuantile).toInt()]
        val span = (mx - mn).takeIf { it > 0f } ?: 1f
        val cs = IntArray(bins)
        values.forEach { v -> cs[((v - mn) / span * bins).toInt().coerceIn(0, bins - 1)]++ }
        Triple(cs, mn, mx)
    }
    val median = remember(values) { values.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] } }
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val top = 16.dp.toPx(); val bottom = size.height - 18.dp.toPx()
        val max = niceMax((counts.maxOrNull() ?: 1).toFloat())
        val bw = size.width / bins
        val span = (hi - lo).takeIf { it > 0f } ?: 1f
        onDrawBehind {
            val sel = touch.value?.let { floor(it.x / bw).toInt().coerceIn(0, bins - 1) }
            for (i in 0 until bins) {
                val g = ((entry.value * 1.4f) - i.toFloat() / bins * 0.4f).coerceIn(0f, 1f)
                val h = (bottom - top) * counts[i] / max * g
                drawBar(if (sel == null || sel == i) color else color.copy(alpha = 0.35f), i * bw + 1f, bottom - h, bw - 2f, h)
            }
            drawLine(c.line2, Offset(0f, bottom), Offset(size.width, bottom), 1f)
            val mx = (median - lo) / span * size.width
            drawLine(c.orange, Offset(mx, top - 4.dp.toPx()), Offset(mx, bottom), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
            label(tm, "median ${binFmt(median)}", Offset(mx + 4.dp.toPx(), top - 8.dp.toPx()), InsightsType.tiny.copy(color = c.orange, fontWeight = FontWeight.SemiBold))
            label(tm, binFmt(lo), Offset(0f, bottom + 4.dp.toPx()), InsightsType.tiny.copy(color = c.muted))
            label(tm, binFmt(hi) + "+", Offset(size.width, bottom + 4.dp.toPx()), InsightsType.tiny.copy(color = c.muted), alignX = 1f)
            if (sel != null) {
                val a = lo + span * sel / bins; val b = lo + span * (sel + 1) / bins
                drawTip(tm, Offset(sel * bw + bw / 2, bottom - (bottom - top) * counts[sel] / max), "${binFmt(a)} – ${binFmt(b)}",
                    listOf(TipLine("${counts[sel]} $unit".trim(), color)), c)
            }
        }
    })
}

@Immutable
data class BoxGroup(val label: String, val values: List<Float>, val color: Color)

private fun quantile(sorted: List<Float>, q: Float): Float {
    if (sorted.isEmpty()) return 0f
    val pos = (sorted.size - 1) * q
    val i = pos.toInt(); val f = pos - i
    return sorted[i] + (sorted.getOrElse(i + 1) { sorted[i] } - sorted[i]) * f
}

/** Horizontal box-and-whisker per group, with every point as a faint dot. Tap a row for the five numbers. */
@Composable
fun BoxPlot(groups: List<BoxGroup>, modifier: Modifier = Modifier, rowHeight: Dp = 38.dp, valueFmt: (Float) -> String = ::compact, max: Float? = null) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(groups, 1100)
    val touch = rememberTouch(groups)
    val stats = remember(groups) { groups.map { g -> g.values.sorted().let { s -> floatArrayOf(s.firstOrNull() ?: 0f, quantile(s, .25f), quantile(s, .5f), quantile(s, .75f), s.lastOrNull() ?: 0f) } } }
    Spacer(modifier.fillMaxWidth().height(rowHeight * groups.size + 16.dp).chartTouch(touch).drawWithCache {
        val left = 84.dp.toPx(); val right = size.width - 6.dp.toPx()
        val rh = rowHeight.toPx()
        val mx = max ?: niceMax(stats.maxOfOrNull { it[4] } ?: 1f)
        fun x(v: Float) = left + (right - left) * (v / mx) * entry.value
        onDrawBehind {
            val sel = touch.value?.let { (it.y / rh).toInt().coerceIn(0, groups.lastIndex) }
            for (k in 0..4) {
                val gx = left + (right - left) * k / 4
                drawLine(c.grid, Offset(gx, 0f), Offset(gx, rh * groups.size), 1f)
                label(tm, valueFmt(mx * k / 4), Offset(gx, rh * groups.size + 2.dp.toPx()), InsightsType.tiny.copy(color = c.muted), alignX = if (k == 4) 1f else 0.5f)
            }
            groups.forEachIndexed { i, g ->
                val s = stats[i]
                val cy = i * rh + rh / 2
                val a = if (sel == null || sel == i) 1f else 0.35f
                label(tm, g.label, Offset(0f, cy), InsightsType.tiny.copy(color = c.ink.copy(alpha = a)), alignY = 0.5f, maxWidth = (left - 8.dp.toPx()).toInt())
                g.values.forEachIndexed { j, v -> drawCircle(g.color.copy(alpha = 0.22f * a), 1.8.dp.toPx(), Offset(x(v), cy + ((j * 7919) % 13 - 6) * 0.9f.dp.toPx())) }
                drawLine(g.color.copy(alpha = a), Offset(x(s[0]), cy), Offset(x(s[4]), cy), 1.5.dp.toPx())
                drawLine(g.color.copy(alpha = a), Offset(x(s[0]), cy - 6.dp.toPx()), Offset(x(s[0]), cy + 6.dp.toPx()), 1.5.dp.toPx())
                drawLine(g.color.copy(alpha = a), Offset(x(s[4]), cy - 6.dp.toPx()), Offset(x(s[4]), cy + 6.dp.toPx()), 1.5.dp.toPx())
                val bh = rh * 0.5f
                drawRoundRect(g.color.copy(alpha = 0.85f * a), Offset(x(s[1]), cy - bh / 2), Size(max(2f, x(s[3]) - x(s[1])), bh), CornerRadius(4.dp.toPx()))
                drawLine(c.surface, Offset(x(s[2]), cy - bh / 2), Offset(x(s[2]), cy + bh / 2), 2.5.dp.toPx())
            }
            if (sel != null) {
                val s = stats[sel]
                drawTip(tm, Offset(x(s[2]), sel * rh + rh * 0.2f), groups[sel].label, listOf(
                    TipLine("median ${valueFmt(s[2])}", groups[sel].color), TipLine("middle half ${valueFmt(s[1])}–${valueFmt(s[3])}"),
                    TipLine("range ${valueFmt(s[0])}–${valueFmt(s[4])}")), c)
            }
        }
    })
}

@Immutable
data class Bullet(val label: String, val value: Float, val target: Float, val max: Float, val good: Boolean = true, val valueText: String? = null)

/** Bullet bars: value against a target over poor / ok / good bands. Tap a row. */
@Composable
fun BulletChart(items: List<Bullet>, modifier: Modifier = Modifier, rowHeight: Dp = 48.dp) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(items, 1100)
    val touch = rememberTouch(items)
    Spacer(modifier.fillMaxWidth().height(rowHeight * items.size).chartTouch(touch).drawWithCache {
        val rh = rowHeight.toPx()
        onDrawBehind {
            val sel = touch.value?.let { (it.y / rh).toInt().coerceIn(0, items.lastIndex) }
            items.forEachIndexed { i, b ->
                val y = i * rh
                label(tm, b.label, Offset(0f, y), InsightsType.label.copy(color = c.ink))
                label(tm, b.valueText ?: compact(b.value), Offset(size.width, y), InsightsType.label.copy(color = if ((b.value >= b.target) == b.good) c.ink else c.orange, fontWeight = FontWeight.SemiBold), alignX = 1f)
                val by = y + 22.dp.toPx(); val bh = 10.dp.toPx()
                val w = size.width
                // three bands
                drawRoundRect(c.surface2, Offset(0f, by), Size(w, bh), CornerRadius(bh / 2))
                val frac = (b.value / b.max).coerceIn(0f, 1f) * entry.value
                val over = b.value >= b.target
                val col = if (over == b.good) c.ink else c.orange
                drawHBar(if (sel == null || sel == i) col else col.copy(alpha = 0.4f), 0f, by, w * frac, bh)
                val tx = w * (b.target / b.max).coerceIn(0f, 1f)
                drawLine(c.muted, Offset(tx, by - 4.dp.toPx()), Offset(tx, by + bh + 4.dp.toPx()), 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            if (sel != null) {
                val b = items[sel]
                drawTip(tm, Offset(size.width * (b.value / b.max).coerceIn(0f, 1f), sel * rh + 20.dp.toPx()), b.label,
                    listOf(TipLine("now ${b.valueText ?: compact(b.value)}"), TipLine("target ${compact(b.target)}")), c)
            }
        }
    })
}

private fun circleHitsRect(c: Offset, r: Float, rect: androidx.compose.ui.geometry.Rect): Boolean {
    val dx = c.x - c.x.coerceIn(rect.left, rect.right); val dy = c.y - c.y.coerceIn(rect.top, rect.bottom)
    return dx * dx + dy * dy < r * r
}

@Immutable
data class Bubble(val x: Float, val y: Float, val size: Float, val color: Color, val label: String, val key: String = label, val detail: String = "")

/** Scatter / bubble plot with a shaded "danger" corner (high x, high y). Tap the nearest bubble. */
@Composable
fun BubbleChart(points: List<Bubble>, xName: String, yName: String, modifier: Modifier = Modifier, height: Dp = 260.dp,
                xMax: Float? = null, yMax: Float? = null, dangerX: Float? = null, dangerY: Float? = null) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(points, 1300)
    val touch = rememberTouch(points)
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val left = 30.dp.toPx(); val bottom = size.height - 24.dp.toPx(); val top = 8.dp.toPx(); val right = size.width - 8.dp.toPx()
        val mx = xMax ?: niceMax(points.maxOfOrNull { it.x } ?: 1f)
        val my = yMax ?: niceMax(points.maxOfOrNull { it.y } ?: 1f)
        val smax = points.maxOfOrNull { it.size }?.takeIf { it > 0f } ?: 1f
        fun px(v: Float) = left + (right - left) * v / mx
        fun py(v: Float) = bottom - (bottom - top) * v / my
        fun pr(s: Float) = 4.dp.toPx() + 18.dp.toPx() * sqrt(s / smax)
        val order = points.indices.sortedByDescending { points[it].size }
        onDrawBehind {
            if (dangerX != null && dangerY != null) {
                drawRect(c.orangeSoft.copy(alpha = if (c.isDark) 0.6f else 0.7f), Offset(px(dangerX), top), Size(right - px(dangerX), py(dangerY) - top))
                label(tm, "Danger zone", Offset(right - 6.dp.toPx(), top + 4.dp.toPx()), InsightsType.tiny.copy(color = c.orange, fontWeight = FontWeight.SemiBold), alignX = 1f)
            }
            for (k in 0..4) {
                val gy = top + (bottom - top) * k / 4
                drawLine(c.grid, Offset(left, gy), Offset(right, gy), 1f)
                label(tm, compact(my * (4 - k) / 4), Offset(left - 4.dp.toPx(), gy), InsightsType.tiny.copy(color = c.muted), alignX = 1f, alignY = 0.5f)
            }
            label(tm, "$xName →", Offset(right, bottom + 5.dp.toPx()), InsightsType.tiny.copy(color = c.muted), alignX = 1f)
            label(tm, compact(0f), Offset(left, bottom + 5.dp.toPx()), InsightsType.tiny.copy(color = c.muted))
            label(tm, "↑ $yName", Offset(left + 4.dp.toPx(), top), InsightsType.tiny.copy(color = c.muted))
            val t = touch.value
            val sel = t?.let { p -> points.indices.minByOrNull { (Offset(px(points[it].x), py(points[it].y)) - p).getDistance() } }
                ?.takeIf { (Offset(px(points[it].x), py(points[it].y)) - t).getDistance() < 40.dp.toPx() }
            val placed = ArrayList<androidx.compose.ui.geometry.Rect>()
            if (dangerX != null && dangerY != null) {
                val dz = tm.measure("Danger zone", InsightsType.tiny)
                placed += androidx.compose.ui.geometry.Rect(right - 6.dp.toPx() - dz.size.width, top, right, top + 4.dp.toPx() + dz.size.height)
            }
            placed += androidx.compose.ui.geometry.Rect(left, top, left + 4.dp.toPx() + tm.measure("↑ $yName", InsightsType.tiny).size.width, top + 18.dp.toPx())
            val circles = order.map { i -> Offset(px(points[i].x), py(points[i].y)) to pr(points[i].size) * ((entry.value * 1.5f) - order.indexOf(i).toFloat() / points.size * 0.5f).coerceIn(0f, 1f) }
            order.forEachIndexed { rank, i ->
                val b = points[i]
                val (ctr, r) = circles[rank]
                val a = if (sel == null || sel == i) 1f else 0.3f
                drawCircle(b.color.copy(alpha = 0.18f * a), r, ctr)
                drawCircle(b.color.copy(alpha = a), r, ctr, style = Stroke(2.dp.toPx()))
            }
            // Labels after every circle, riskiest first, so none is painted over. Each tries above, right, left, below
            // and is dropped when every spot would cover another label or another bubble.
            val labelOrder = order.indices.sortedByDescending { points[order[it]].y }
            for (rank in labelOrder) {
                val i = order[rank]; val b = points[i]
                val (ctr, r) = circles[rank]
                if (r < pr(b.size) - 0.5f || !(r > 13.dp.toPx() || b.y / my > 0.55f)) continue
                val a = if (sel == null || sel == i) 1f else 0.3f
                val st = InsightsType.tiny.copy(color = c.ink.copy(alpha = a))
                val m = tm.measure(b.label, st); val lw = m.size.width.toFloat(); val lh = m.size.height.toFloat()
                val gap = 3.dp.toPx()
                val spots = listOf(
                    Offset(ctr.x - lw / 2, ctr.y - r - gap - lh), Offset(ctr.x + r + gap, ctr.y - lh / 2),
                    Offset(ctr.x - r - gap - lw, ctr.y - lh / 2), Offset(ctr.x - lw / 2, ctr.y + r + gap))
                val spot = spots.map { androidx.compose.ui.geometry.Rect(it, Size(lw, lh)) }.firstOrNull { rect ->
                    rect.left >= left && rect.right <= right + 2.dp.toPx() && rect.top >= top && rect.bottom <= bottom &&
                        placed.none { it.overlaps(rect) } &&
                        circles.withIndex().none { (k, cr) -> k != rank && cr.second > 0f && circleHitsRect(cr.first, cr.second, rect) }
                } ?: continue
                placed += spot
                label(tm, b.label, spot.topLeft, st)
            }
            if (sel != null) {
                val b = points[sel]
                drawTip(tm, Offset(px(b.x), py(b.y) - pr(b.size)), b.label,
                    listOf(TipLine("$yName ${compact(b.y)} · $xName ${compact(b.x)}", b.color)) + (if (b.detail.isNotEmpty()) listOf(TipLine(b.detail)) else emptyList()), c)
            }
        }
    })
}

