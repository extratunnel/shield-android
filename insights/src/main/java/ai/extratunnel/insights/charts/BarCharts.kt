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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Vertical bars. Set [dotMatrix] for the pitch-deck look: each bar is a column of dots. */
@Composable
fun BarChart(
    values: List<Float>,
    xLabels: List<String>,
    modifier: Modifier = Modifier,
    name: String = "Value",
    color: Color = ix.ink,
    colorFor: ((Int, Float) -> Color)? = null,
    height: Dp = 180.dp,
    dotMatrix: Boolean = false,
    valueFmt: (Float) -> String = ::compact,
    labelEvery: Int = 0,
) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(values, 1100)
    val touch = rememberTouch(values)
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val n = values.size
        val top = 14.dp.toPx(); val bottom = size.height - 22.dp.toPx()
        val axis = InsightsType.tiny.copy(color = c.muted)
        val (max, ticks) = if (dotMatrix) ((values.maxOrNull() ?: 1f).coerceAtLeast(1f) to 1) else niceScale(values.maxOrNull() ?: 1f)
        val left = if (dotMatrix) 0f else yGutter(tm, max, ticks, valueFmt, axis) + 8.dp.toPx()
        val right = size.width
        val slot = if (n == 0) 1f else (right - left) / n
        val barW = min(slot * 0.62f, 26.dp.toPx())
        val dotStep = max(slot, 5.dp.toPx()).let { min(it, 9.dp.toPx()) }
        onDrawBehind {
            if (n == 0) return@onDrawBehind
            if (!dotMatrix) for (k in 0..ticks) {
                val gy = bottom - (bottom - top) * k / ticks
                drawLine(if (k == 0) c.line2 else c.grid, Offset(left, gy), Offset(right, gy), 1.dp.toPx())
                label(tm, valueFmt(max * k / ticks), Offset(left - 8.dp.toPx(), gy), axis, alignX = 1f, alignY = 0.5f)
            }
            val t = touch.value
            val sel = t?.let { floor((it.x - left) / slot).toInt().coerceIn(0, n - 1) }
            val every = if (labelEvery > 0) labelEvery else max(1, (n + 4) / 5)
            for (i in 0 until n) {
                val stagger = ((entry.value * 1.4f) - i.toFloat() / n * 0.4f).coerceIn(0f, 1f)
                val v = values[i] / max * stagger
                val cx = left + slot * i + slot / 2
                val base = colorFor?.invoke(i, values[i]) ?: color
                val col = if (sel == null || sel == i) base else base.copy(alpha = 0.35f)
                val h = (bottom - top) * v
                if (dotMatrix) {
                    val r = min(dotStep, slot) * 0.34f
                    val rows = floor((bottom - top) / dotStep).toInt()
                    val lit = (rows * v).toInt()
                    for (k in 0 until rows) {
                        val cy = bottom - k * dotStep - dotStep / 2
                        drawCircle(if (k < lit) col else c.surface2, r, Offset(cx, cy))
                    }
                } else {
                    drawBar(col, cx - barW / 2, bottom - h, barW, h)
                }
                if (i % every == 0 && i < xLabels.size) label(tm, xLabels[i], Offset(cx, bottom + 6.dp.toPx()), axis, alignX = 0.5f,
                    maxWidth = (slot * every - 2.dp.toPx()).toInt())
            }
            if (sel != null && entry.value > 0.98f) {
                val cx = left + slot * sel + slot / 2
                drawTip(tm, Offset(cx, bottom - (bottom - top) * values[sel] / max), xLabels.getOrElse(sel) { "" },
                    listOf(TipLine("$name  ${valueFmt(values[sel])}", colorFor?.invoke(sel, values[sel]) ?: color)), c)
            }
        }
    })
}

/** The pitch deck's dot-matrix columns. */
@Composable
fun DotMatrixBars(values: List<Float>, xLabels: List<String>, modifier: Modifier = Modifier, name: String = "Value", color: Color = ix.orange,
                  height: Dp = 150.dp, valueFmt: (Float) -> String = ::compact) =
    BarChart(values, xLabels, modifier, name, color, null, height, dotMatrix = true, valueFmt = valueFmt)

/** Ranked horizontal bars with labels. Tap a row to select it (and open it via [onSelect]). */
@Composable
fun HorizontalBarChart(
    items: List<Slice>,
    modifier: Modifier = Modifier,
    valueFmt: (Float) -> String = ::compact,
    rowHeight: Dp = 42.dp,
    onSelect: ((Slice) -> Unit)? = null,
    detail: ((Slice) -> String)? = null,
) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(items, 1000)
    val touch = rememberTouch(items)
    Spacer(modifier.fillMaxWidth().height(rowHeight * items.size).chartTouch(touch).drawWithCache {
        val rh = rowHeight.toPx()
        val max = items.maxOfOrNull { it.value }?.takeIf { it > 0f } ?: 1f
        val barH = 10.dp.toPx()
        onDrawBehind {
            val sel = touch.value?.let { (it.y / rh).toInt().coerceIn(0, items.lastIndex) }
            items.forEachIndexed { i, s ->
                val y = i * rh
                val dimmed = sel != null && sel != i
                label(tm, s.label, Offset(0f, y + 2.dp.toPx()), InsightsType.label.copy(color = if (dimmed) c.muted else c.ink), maxWidth = (size.width * 0.7f).toInt())
                label(tm, valueFmt(s.value), Offset(size.width, y + 2.dp.toPx()), InsightsType.label.copy(color = if (dimmed) c.muted else c.ink, fontWeight = FontWeight.SemiBold), alignX = 1f)
                val by = y + rh - barH - 8.dp.toPx()
                drawRoundRect(c.surface2, Offset(0f, by), Size(size.width, barH), CornerRadius(barH / 2))
                val stagger = ((entry.value * 1.3f) - i * 0.04f).coerceIn(0f, 1f)
                val w = size.width * (s.value / max).coerceIn(0f, 1f) * stagger
                drawHBar(if (dimmed) s.color.copy(alpha = 0.35f) else s.color, 0f, by, w, barH)
            }
            if (sel != null && detail != null) {
                val s = items[sel]
                drawTip(tm, Offset(size.width * 0.5f, sel * rh + rh), s.label, listOf(TipLine(detail(s), s.color)), c, preferAbove = false)
            }
        }
    })
    // Selection callback: fire on change (cheap, outside draw).
    val sel = touch.value?.let { off -> items.getOrNull((off.y / with(androidx.compose.ui.platform.LocalDensity.current) { rowHeight.toPx() }).toInt()) }
    androidx.compose.runtime.LaunchedEffect(sel) { if (sel != null) onSelect?.invoke(sel) }
}

/** Category x series bars, stacked ([stacked] = true) or side by side. */
@Composable
fun StackedBarChart(categories: List<String>, series: List<Series>, modifier: Modifier = Modifier, height: Dp = 190.dp,
                    stacked: Boolean = true, valueFmt: (Float) -> String = ::compact, labelEvery: Int = 0) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(series, 1100)
    val touch = rememberTouch(series)
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val n = categories.size
        val top = 12.dp.toPx(); val bottom = size.height - 22.dp.toPx(); val right = size.width
        val axis = InsightsType.tiny.copy(color = c.muted)
        val (max, ticks) = niceScale(if (stacked) (0 until n).maxOfOrNull { i -> series.sumOf { it.values.getOrElse(i) { 0f }.toDouble() }.toFloat() } ?: 1f
        else series.maxOfOrNull { it.values.maxOrNull() ?: 0f } ?: 1f)
        val left = yGutter(tm, max, ticks, valueFmt, axis) + 8.dp.toPx()
        val slot = if (n == 0) 1f else (right - left) / n
        val groupW = min(slot * 0.72f, 44.dp.toPx())
        onDrawBehind {
            if (n == 0) return@onDrawBehind
            for (k in 0..ticks) {
                val gy = bottom - (bottom - top) * k / ticks
                drawLine(if (k == 0) c.line2 else c.grid, Offset(left, gy), Offset(right, gy), 1.dp.toPx())
                label(tm, valueFmt(max * k / ticks), Offset(left - 8.dp.toPx(), gy), axis, alignX = 1f, alignY = 0.5f)
            }
            val sel = touch.value?.let { floor((it.x - left) / slot).toInt().coerceIn(0, n - 1) }
            val every = if (labelEvery > 0) labelEvery else max(1, (n + 4) / 5)
            for (i in 0 until n) {
                val cx = left + slot * i + slot / 2
                val grow = ((entry.value * 1.4f) - i.toFloat() / n * 0.4f).coerceIn(0f, 1f)
                var acc = 0f
                val lastK = series.indices.lastOrNull { k -> series[k].values.getOrElse(i) { 0f } > 0f } ?: -1
                series.forEachIndexed { k, s ->
                    val v = s.values.getOrElse(i) { 0f }
                    val h = (bottom - top) * v / max * grow
                    val col = if (sel == null || sel == i) s.color else s.color.copy(alpha = 0.35f)
                    if (stacked) {
                        val y = bottom - acc - h
                        if (k == lastK) drawBar(col, cx - groupW / 2, y, groupW, h)
                        else drawRect(col, Offset(cx - groupW / 2, y + 1.5f), Size(groupW, max(0f, h - 1.5f)))
                        acc += h
                    } else {
                        val bw = groupW / series.size
                        drawBar(col, cx - groupW / 2 + k * bw + 1.5f, bottom - h, bw - 3f, h)
                    }
                }
                if (i % every == 0) label(tm, categories[i], Offset(cx, bottom + 6.dp.toPx()), axis, alignX = 0.5f, maxWidth = (slot * every).toInt())
            }
            if (sel != null && entry.value > 0.98f) {
                val tot = series.sumOf { it.values.getOrElse(sel) { 0f }.toDouble() }.toFloat()
                val lines = series.map { TipLine("${it.name}  ${valueFmt(it.values.getOrElse(sel) { 0f })}", it.color) } +
                    (if (stacked) listOf(TipLine("Total  ${valueFmt(tot)}")) else emptyList())
                drawTip(tm, Offset(left + slot * sel + slot / 2, top + 10.dp.toPx()), categories[sel], lines, c, preferAbove = false)
            }
        }
    })
}

@Composable
fun GroupedBarChart(categories: List<String>, series: List<Series>, modifier: Modifier = Modifier, height: Dp = 190.dp,
                    valueFmt: (Float) -> String = ::compact) =
    StackedBarChart(categories, series, modifier, height, stacked = false, valueFmt = valueFmt)

@Immutable
data class DivergingRow(val label: String, val left: Float, val right: Float)

/** Two-sided bars around a centre line, e.g. mobile data to the left, Wi-Fi to the right. */
@Composable
fun DivergingBarChart(rows: List<DivergingRow>, leftName: String, rightName: String, modifier: Modifier = Modifier,
                      leftColor: Color = ix.orange, rightColor: Color = ix.ink, valueFmt: (Float) -> String = ::compact, rowHeight: Dp = 30.dp) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(rows, 1000)
    val touch = rememberTouch(rows)
    Spacer(modifier.fillMaxWidth().height(rowHeight * rows.size + 22.dp).chartTouch(touch).drawWithCache {
        val rh = rowHeight.toPx()
        val head = 22.dp.toPx()
        val mid = size.width * 0.5f
        val labelW = 0f
        val max = rows.maxOfOrNull { max(it.left, it.right) }?.takeIf { it > 0f } ?: 1f
        val half = mid - 4.dp.toPx() - labelW
        onDrawBehind {
            label(tm, "← $leftName", Offset(mid - 8.dp.toPx(), 0f), InsightsType.tiny.copy(color = leftColor, fontWeight = FontWeight.SemiBold), alignX = 1f)
            label(tm, "$rightName →", Offset(mid + 8.dp.toPx(), 0f), InsightsType.tiny.copy(color = rightColor, fontWeight = FontWeight.SemiBold))
            val sel = touch.value?.let { ((it.y - head) / rh).toInt().coerceIn(0, rows.lastIndex) }
            rows.forEachIndexed { i, r ->
                val y = head + i * rh
                val bh = rh * 0.62f
                val g = ((entry.value * 1.3f) - i * 0.04f).coerceIn(0f, 1f)
                val lw = half * r.left / max * g
                val rw = half * r.right / max * g
                val a = if (sel == null || sel == i) 1f else 0.35f
                val bh2 = min(bh, 14.dp.toPx())
                drawRoundRect(leftColor.copy(alpha = a), Offset(mid - 1f - lw, y + (rh - bh2) / 2), Size(lw, bh2), CornerRadius(bh2 / 2))
                drawRoundRect(rightColor.copy(alpha = a), Offset(mid + 1f, y + (rh - bh2) / 2), Size(rw, bh2), CornerRadius(bh2 / 2))
                // label sits over the shorter side
                val onLeft = r.left < r.right
                val st = InsightsType.tiny.copy(color = if (a < 1f) c.muted.copy(alpha = 0.6f) else c.ink)
                if (onLeft) label(tm, r.label, Offset(mid - lw - 6.dp.toPx(), y + rh / 2), st, alignX = 1f, alignY = 0.5f)
                else label(tm, r.label, Offset(mid + rw + 6.dp.toPx(), y + rh / 2), st, alignY = 0.5f)
            }
            drawLine(c.line2, Offset(mid, head - 4.dp.toPx()), Offset(mid, size.height), 1.dp.toPx())
            if (sel != null) {
                val r = rows[sel]
                drawTip(tm, Offset(mid, head + sel * rh + rh), r.label,
                    listOf(TipLine("$leftName  ${valueFmt(r.left)}", leftColor), TipLine("$rightName  ${valueFmt(r.right)}", rightColor)), c, preferAbove = false)
            }
        }
    })
}

internal fun Rect.containsPt(o: Offset) = o.x >= left && o.x <= right && o.y >= top && o.y <= bottom
internal fun near(a: Float, b: Float, tol: Float) = abs(a - b) <= tol
