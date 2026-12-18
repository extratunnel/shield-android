// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.charts

import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sqrt

private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

/** GitHub-style calendar: one square per day, columns are weeks (Mon..Sun). Tap a day. */
@Composable
fun CalendarHeatmap(
    counts: Map<LocalDate, Int>,
    end: LocalDate,
    modifier: Modifier = Modifier,
    weeks: Int = 18,
    color: Color = ix.orange,
    unit: String = "threats",
) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(counts, 1400)
    val touch = rememberTouch(counts)
    Spacer(modifier.fillMaxWidth().height(170.dp).chartTouch(touch).drawWithCache {
        val left = 30.dp.toPx(); val top = 20.dp.toPx()
        val gap = 3.dp.toPx()
        val cell = min((size.width - left - (weeks - 1) * gap) / weeks, (size.height - top - 6 * gap - 30.dp.toPx()) / 7)
        val lastMonday = end.with(DayOfWeek.MONDAY)
        val firstMonday = lastMonday.minusWeeks((weeks - 1).toLong())
        val max = (counts.values.maxOrNull() ?: 1).coerceAtLeast(1)
        val min = (counts.values.filter { it > 0 }.minOrNull() ?: 0).coerceAtMost(max - 1)
        fun norm(v: Int) = ((v - min).toFloat() / (max - min)).coerceIn(0f, 1f)
        fun pos(w: Int, d: Int) = Offset(left + w * (cell + gap), top + d * (cell + gap))
        onDrawBehind {
            listOf(0 to "Mon", 2 to "Wed", 4 to "Fri").forEach { (d, s) ->
                label(tm, s, Offset(0f, pos(0, d).y + cell / 2), InsightsType.tiny.copy(color = c.muted), alignY = 0.5f)
            }
            var lastMonth = -1
            var sel: Pair<LocalDate, Offset>? = null
            val t = touch.value
            for (w in 0 until weeks) {
                val monday = firstMonday.plusWeeks(w.toLong())
                if (monday.monthValue != lastMonth) {
                    if (w < weeks - 2) label(tm, monday.month.getDisplayName(JTextStyle.SHORT, Locale.getDefault()), Offset(pos(w, 0).x, 0f), InsightsType.tiny.copy(color = c.muted))
                    lastMonth = monday.monthValue
                }
                for (d in 0 until 7) {
                    val day = monday.plusDays(d.toLong())
                    if (day.isAfter(end)) continue
                    val p = pos(w, d)
                    val v = counts[day] ?: 0
                    val reveal = ((entry.value * 1.5f) - (w + d) / (weeks + 7f) * 0.5f).coerceIn(0f, 1f)
                    val col = if (v == 0) c.surface2 else c.ramp(0.18f + 0.82f * norm(v), color)
                    drawRoundRect(col.copy(alpha = col.alpha * reveal), p, Size(cell, cell), CornerRadius(cell * 0.24f))
                    if (t != null && t.x in p.x..(p.x + cell + gap) && t.y in p.y..(p.y + cell + gap)) sel = day to p
                }
            }
            // legend
            val ly = size.height - 8.dp.toPx()
            label(tm, "Less", Offset(size.width - 5 * (cell * 0.8f + gap) - 33.dp.toPx(), ly), InsightsType.tiny.copy(color = c.muted), alignX = 1f, alignY = 0.5f)
            for (k in 0 until 5) {
                val col = if (k == 0) c.surface2 else c.ramp(0.18f + 0.82f * k / 4f, color)
                drawRoundRect(col, Offset(size.width - (5 - k) * (cell * 0.8f + gap) - 28.dp.toPx(), ly - cell * 0.4f), Size(cell * 0.8f, cell * 0.8f), CornerRadius(cell * 0.2f))
            }
            label(tm, "More", Offset(size.width, ly), InsightsType.tiny.copy(color = c.muted), alignX = 1f, alignY = 0.5f)
            sel?.let { (day, p) ->
                drawRoundRect(c.ink, p, Size(cell, cell), CornerRadius(cell * 0.24f), style = Stroke(1.5.dp.toPx()))
                drawTip(tm, Offset(p.x + cell / 2, p.y), day.format(dayFmt), listOf(TipLine("${counts[day] ?: 0} $unit", color)), c)
            }
        }
    })
}

/** Weekday x hour grid (7 x 24). [matrix][day][hour], Monday first. Tap a cell. */
@Composable
fun HourWeekHeatmap(matrix: List<IntArray>, modifier: Modifier = Modifier, unit: String = "events", height: Dp = 190.dp) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(matrix, 1300)
    val touch = rememberTouch(matrix)
    val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val left = 34.dp.toPx(); val bottom = 20.dp.toPx()
        val gap = 2.dp.toPx()
        val cw = (size.width - left - 23 * gap) / 24
        val ch = (size.height - bottom - 6 * gap) / 7
        val max = matrix.maxOfOrNull { it.maxOrNull() ?: 0 }?.coerceAtLeast(1) ?: 1
        onDrawBehind {
            var sel: Triple<Int, Int, Offset>? = null
            val t = touch.value
            for (d in 0 until 7) {
                label(tm, days[d], Offset(0f, d * (ch + gap) + ch / 2), InsightsType.tiny.copy(color = c.muted), alignY = 0.5f)
                for (h in 0 until 24) {
                    val v = matrix.getOrNull(d)?.getOrNull(h) ?: 0
                    val p = Offset(left + h * (cw + gap), d * (ch + gap))
                    val reveal = ((entry.value * 1.5f) - h / 24f * 0.5f).coerceIn(0f, 1f)
                    val col = c.heat(v.toFloat() / max)
                    drawRoundRect(col.copy(alpha = reveal), p, Size(cw, ch), CornerRadius(2.5.dp.toPx()))
                    if (t != null && t.x in p.x..(p.x + cw + gap) && t.y in p.y..(p.y + ch + gap)) sel = Triple(d, h, p)
                }
            }
            listOf(0, 6, 12, 18).forEach { h ->
                label(tm, "${h}h", Offset(left + h * (cw + gap) + cw / 2, size.height - bottom + 3.dp.toPx()), InsightsType.tiny.copy(color = c.muted), alignX = 0.5f)
            }
            sel?.let { (d, h, p) ->
                drawRoundRect(c.ink, p, Size(cw, ch), CornerRadius(2.5.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                drawTip(tm, Offset(p.x + cw / 2, p.y), "${days[d]} ${"%02d".format(h)}:00", listOf(TipLine("${matrix[d][h]} $unit", c.heat(matrix[d][h].toFloat() / max))), c)
            }
        }
    })
}

/** Squarified treemap. Tap a tile. */
@Composable
fun Treemap(items: List<Slice>, modifier: Modifier = Modifier, height: Dp = 220.dp, valueFmt: (Float) -> String = ::compact) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(items, 1100)
    val touch = rememberTouch(items)
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val sorted = items.filter { it.value > 0f }.sortedByDescending { it.value }
        val rects = squarify(sorted.map { it.value }, 0f, 0f, size.width, size.height)
        val total = sorted.sumOf { it.value.toDouble() }.toFloat()
        val gap = 2.dp.toPx()
        onDrawBehind {
            val t = touch.value
            var sel = -1
            rects.forEachIndexed { i, r ->
                val (x, y, w, h) = r
                val g = ((entry.value * 1.4f) - i.toFloat() / rects.size * 0.4f).coerceIn(0f, 1f)
                val s = sorted[i]
                val hit = t != null && t.x in x..(x + w) && t.y in y..(y + h)
                if (hit) sel = i
                val cx = x + w / 2; val cy = y + h / 2
                val ww = (w - gap) * g; val hh = (h - gap) * g
                drawRoundRect(if (t == null || hit) s.color else s.color.copy(alpha = 0.45f), Offset(cx - ww / 2, cy - hh / 2), Size(ww.coerceAtLeast(0f), hh.coerceAtLeast(0f)), CornerRadius(6.dp.toPx()))
                if (w > 60.dp.toPx() && h > 42.dp.toPx() && g > 0.9f) {
                    val txt = if (s.color.luminance() > 0.45f) Color(0xFF0F0F10) else Color.White
                    label(tm, s.label, Offset(x + 8.dp.toPx(), y + 7.dp.toPx()), InsightsType.label.copy(color = txt), maxWidth = (w - 14.dp.toPx()).toInt())
                    label(tm, valueFmt(s.value), Offset(x + 8.dp.toPx(), y + 25.dp.toPx()), InsightsType.tiny.copy(color = txt.copy(alpha = 0.8f)), maxWidth = (w - 14.dp.toPx()).toInt())
                }
            }
            if (sel >= 0) {
                val (x, y, w, h) = rects[sel]
                val s = sorted[sel]
                drawTip(tm, Offset(x + w / 2, y + h / 2), s.label, listOf(TipLine("${valueFmt(s.value)} · ${pct(s.value / total)}", s.color)), c)
            }
        }
    })
}

internal data class R4(val x: Float, val y: Float, val w: Float, val h: Float)

/** Squarified treemap layout (Bruls, Huizing, van Wijk). Values must be sorted descending. */
internal fun squarify(values: List<Float>, x0: Float, y0: Float, w0: Float, h0: Float): List<R4> {
    val total = values.sum()
    if (total <= 0f || values.isEmpty()) return emptyList()
    val area = values.map { it / total * w0 * h0 }
    val out = ArrayList<R4>(values.size)
    var x = x0; var y = y0; var w = w0; var h = h0
    var i = 0
    fun worst(row: List<Float>, side: Float): Float {
        val s = row.sum(); val mx = row.max(); val mn = row.min()
        return maxOf(side * side * mx / (s * s), s * s / (side * side * mn))
    }
    while (i < area.size) {
        val side = min(w, h)
        val row = arrayListOf(area[i])
        var j = i + 1
        while (j < area.size && worst(row + area[j], side) <= worst(row, side)) { row += area[j]; j++ }
        val s = row.sum()
        if (w >= h) {
            val cw = s / h
            var cy = y
            row.forEach { a -> val rh = a / cw; out += R4(x, cy, cw, rh); cy += rh }
            x += cw; w -= cw
        } else {
            val rh = s / w
            var cx = x
            row.forEach { a -> val cw = a / rh; out += R4(cx, y, cw, rh); cx += cw }
            y += rh; h -= rh
        }
        i = j
    }
    return out
}

