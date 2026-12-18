// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.charts

import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class LineMode { Line, Area, Step, Stacked, Stream }

private const val MAX_POINTS = 160

/** Smooth path through [pts] (horizontal-tangent cubic segments, no overshoot past neighbours). */
internal fun smoothPath(pts: List<Offset>, path: Path = Path(), moveFirst: Boolean = true): Path {
    if (pts.isEmpty()) return path
    if (moveFirst) path.moveTo(pts[0].x, pts[0].y) else path.lineTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) {
        val a = pts[i - 1]; val b = pts[i]
        val mx = (a.x + b.x) / 2
        path.cubicTo(mx, a.y, mx, b.y, b.x, b.y)
    }
    return path
}

internal fun stepPath(pts: List<Offset>): Path {
    val p = Path()
    if (pts.isEmpty()) return p
    p.moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) {
        p.lineTo(pts[i].x, pts[i - 1].y)
        p.lineTo(pts[i].x, pts[i].y)
    }
    return p
}

/** Measured width of the widest y-axis label, so the plot can sit right of it. */
internal fun yGutter(tm: androidx.compose.ui.text.TextMeasurer, max: Float, ticks: Int, fmt: (Float) -> String, style: androidx.compose.ui.text.TextStyle): Int =
    (0..ticks).maxOf { tm.measure(fmt(max * it / ticks), style).size.width }

/** Push label centres apart so none are closer than [minGap]; keeps order. */
internal fun spreadLabels(ys: List<Float>, minGap: Float, top: Float, bottom: Float): List<Float> {
    if (ys.isEmpty()) return ys
    val order = ys.indices.sortedBy { ys[it] }
    val out = FloatArray(ys.size)
    var last = Float.NEGATIVE_INFINITY
    order.forEach { i -> val y = maxOf(ys[i], last + minGap); out[i] = y; last = y }
    val overflow = last - bottom
    if (overflow > 0f) order.forEach { i -> out[i] = maxOf(top, out[i] - overflow) }
    return out.toList()
}

/**
 * The shared x/y chart behind line, multi-line, area, step, stacked-area and stream charts.
 * Y labels sit in a left gutter (12sp). With [directLabels] each series is named at the end of its line,
 * so no legend is needed. Drag sideways for a crosshair with every series' value; tap to pin it.
 */
@Composable
fun XYChart(
    series: List<Series>,
    xLabels: List<String>,
    modifier: Modifier = Modifier,
    mode: LineMode = LineMode.Line,
    height: Dp = 200.dp,
    yMax: Float? = null,
    valueFmt: (Float) -> String = ::compact,
    showGrid: Boolean = mode != LineMode.Stream,
    markers: Map<Int, String> = emptyMap(),
    directLabels: Boolean = false,
) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(series)
    val touch = rememberTouch(series)
    val ds = remember(series) { series.map { it.copy(values = downsample(it.values, MAX_POINTS)) } }
    val n = ds.maxOfOrNull { it.values.size } ?: 0
    val labels = remember(xLabels, n) {
        if (xLabels.size <= n || n == 0) xLabels else List(n) { i -> xLabels[(i.toFloat() / (n - 1).coerceAtLeast(1) * (xLabels.size - 1)).toInt()] }
    }
    Spacer(
        modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
            val axis = InsightsType.tiny.copy(color = c.muted)
            val top = 12.dp.toPx()
            val bottom = size.height - 24.dp.toPx()
            val stacked = mode == LineMode.Stacked || mode == LineMode.Stream
            val totals = FloatArray(n) { i -> ds.sumOf { s -> (s.values.getOrElse(i) { 0f }).toDouble() }.toFloat() }
            val rawMax = if (stacked) totals.maxOrNull() ?: 1f else ds.maxOfOrNull { s -> s.values.maxOrNull() ?: 0f } ?: 1f
            val (max, ticks) = if (yMax != null) yMax to 4 else if (mode == LineMode.Stream) rawMax * 1.08f to 1 else niceScale(rawMax)
            val left = if (showGrid) yGutter(tm, max, ticks, valueFmt, axis) + 8.dp.toPx() else 2.dp.toPx()
            val nameStyle = InsightsType.tiny.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            val gutterR = if (directLabels) (ds.maxOfOrNull { tm.measure(it.name, nameStyle).size.width } ?: 0).toFloat()
                .coerceAtMost(size.width * 0.34f) + 10.dp.toPx() else 4.dp.toPx()
            val right = size.width - gutterR
            fun x(i: Int) = if (n <= 1) left else left + (right - left) * i / (n - 1)
            val h = bottom - top
            val lowers = ArrayList<List<Offset>>()
            val uppers = ArrayList<List<Offset>>()
            var acc = FloatArray(n)
            for (s in ds) {
                val lo = ArrayList<Offset>(n); val up = ArrayList<Offset>(n)
                for (i in 0 until n) {
                    val v = s.values.getOrElse(i) { 0f }
                    when (mode) {
                        LineMode.Stacked -> {
                            lo += Offset(x(i), bottom - acc[i] / max * h)
                            up += Offset(x(i), bottom - (acc[i] + v) / max * h)
                        }
                        LineMode.Stream -> {
                            val base = (max - totals[i]) / 2f
                            lo += Offset(x(i), bottom - (base + acc[i]) / max * h)
                            up += Offset(x(i), bottom - (base + acc[i] + v) / max * h)
                        }
                        else -> {
                            lo += Offset(x(i), bottom)
                            up += Offset(x(i), bottom - (v / max).coerceIn(0f, 1.05f) * h)
                        }
                    }
                }
                if (stacked) acc = FloatArray(n) { i -> acc[i] + s.values.getOrElse(i) { 0f } }
                lowers += lo; uppers += up
            }
            val lines = uppers.map { if (mode == LineMode.Step) stepPath(it) else smoothPath(it) }
            val fills = if (mode == LineMode.Line || mode == LineMode.Step) emptyList() else uppers.indices.map { k ->
                val p = smoothPath(uppers[k])
                if (mode == LineMode.Area) {
                    p.lineTo(uppers[k].last().x, bottom); p.lineTo(uppers[k].first().x, bottom); p.close()
                } else {
                    smoothPath(lowers[k].reversed(), p, moveFirst = false); p.close()
                }
                p
            }
            val endYs = if (directLabels && n > 0) spreadLabels(uppers.map { it.last().y }, 16.dp.toPx(), top, bottom) else emptyList()
            val stroke = Stroke(width = if (mode == LineMode.Stream) 0f else 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                if (n == 0) return@onDrawBehind
                if (showGrid) for (i in 0..ticks) {
                    val gy = bottom - h * i / ticks
                    drawLine(if (i == 0) c.line2 else c.grid, Offset(left, gy), Offset(right, gy), 1.dp.toPx())
                    label(tm, valueFmt(max * i / ticks), Offset(left - 8.dp.toPx(), gy), axis, alignX = 1f, alignY = 0.5f)
                }
                // x labels: first, middle, last (3 keeps 12sp labels from colliding on a phone)
                val xs = if (labels.size <= 1) listOf(0) else listOf(0, labels.size / 2, labels.size - 1).distinct()
                xs.forEach { i ->
                    val ax = when (i) { 0 -> 0f; labels.size - 1 -> 1f; else -> 0.5f }
                    label(tm, labels.getOrElse(i) { "" }, Offset(x(i), bottom + 6.dp.toPx()), axis, alignX = ax)
                }
                markers.forEach { (i, text) ->
                    if (i in 0 until n) {
                        drawLine(c.line2, Offset(x(i), top), Offset(x(i), bottom), 1.dp.toPx(),
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
                        label(tm, text, Offset(x(i) + 4.dp.toPx(), top - 2.dp.toPx()), axis)
                    }
                }
                val p = entry.value
                clipRect(left = left - 4.dp.toPx(), right = left + (right - left) * p + 4.dp.toPx()) {
                    fills.forEachIndexed { k, f ->
                        val col = ds[k].color
                        if (mode == LineMode.Area) drawPath(f, Brush.verticalGradient(listOf(col.copy(alpha = 0.16f), col.copy(alpha = 0f)), top, bottom))
                        else drawPath(f, col.copy(alpha = if (mode == LineMode.Stream) 0.9f else 0.85f))
                    }
                    if (mode != LineMode.Stream) lines.forEachIndexed { k, l -> drawPath(l, ds[k].color, style = stroke) }
                }
                if (directLabels && p > 0.98f) ds.forEachIndexed { k, s ->
                    drawCircle(s.color, 3.5.dp.toPx(), uppers[k].last())
                    label(tm, s.name, Offset(right + 8.dp.toPx(), endYs[k]), nameStyle.copy(color = if (kotlin.math.abs(s.color.luminance() - c.surface.luminance()) < 0.12f) c.muted else s.color), alignY = 0.5f,
                        maxWidth = (gutterR - 8.dp.toPx()).toInt())
                }
                val t = touch.value
                if (t != null && p > 0.98f) {
                    val i = nearestIndex(t.x, left, right, n)
                    val cx = x(i)
                    drawLine(c.ink.copy(alpha = 0.35f), Offset(cx, top), Offset(cx, bottom), 1.dp.toPx())
                    uppers.forEachIndexed { k, pts ->
                        val pt = pts[i]
                        drawCircle(c.surface, 6.dp.toPx(), pt)
                        drawCircle(ds[k].color, 4.dp.toPx(), pt)
                    }
                    val tipLines = ds.map { s -> TipLine("${s.name}  ${valueFmt(s.values.getOrElse(i) { 0f })}", s.color) }
                        .let { if (stacked && ds.size > 1) it + TipLine("Total  ${valueFmt(totals[i])}") else it }
                    drawTip(tm, Offset(cx, uppers.minOf { it[i].y }), labels.getOrElse(i) { "" }, tipLines, c)
                }
            }
        },
    )
}

@Composable
fun LineChart(values: List<Float>, xLabels: List<String>, modifier: Modifier = Modifier, name: String = "Value", color: Color = ix.ink,
              height: Dp = 190.dp, yMax: Float? = null, valueFmt: (Float) -> String = ::compact, markers: Map<Int, String> = emptyMap()) =
    XYChart(listOf(Series(name, color, values)), xLabels, modifier, LineMode.Line, height, yMax, valueFmt, markers = markers)

@Composable
fun MultiLineChart(series: List<Series>, xLabels: List<String>, modifier: Modifier = Modifier, height: Dp = 200.dp, valueFmt: (Float) -> String = ::compact,
                   directLabels: Boolean = true) =
    XYChart(series, xLabels, modifier, LineMode.Line, height, valueFmt = valueFmt, directLabels = directLabels)

@Composable
fun AreaChart(values: List<Float>, xLabels: List<String>, modifier: Modifier = Modifier, name: String = "Value", color: Color = ix.ink,
              height: Dp = 190.dp, yMax: Float? = null, valueFmt: (Float) -> String = ::compact, markers: Map<Int, String> = emptyMap()) =
    XYChart(listOf(Series(name, color, values)), xLabels, modifier, LineMode.Area, height, yMax, valueFmt, markers = markers)

@Composable
fun StepLineChart(values: List<Float>, xLabels: List<String>, modifier: Modifier = Modifier, name: String = "Value", color: Color = ix.orange,
                  height: Dp = 170.dp, yMax: Float? = null, valueFmt: (Float) -> String = ::compact) =
    XYChart(listOf(Series(name, color, values)), xLabels, modifier, LineMode.Step, height, yMax, valueFmt)

@Composable
fun StackedAreaChart(series: List<Series>, xLabels: List<String>, modifier: Modifier = Modifier, height: Dp = 200.dp, valueFmt: (Float) -> String = ::compact,
                     directLabels: Boolean = false) =
    XYChart(series, xLabels, modifier, LineMode.Stacked, height, valueFmt = valueFmt, directLabels = directLabels)

@Composable
fun StreamGraph(series: List<Series>, xLabels: List<String>, modifier: Modifier = Modifier, height: Dp = 200.dp, valueFmt: (Float) -> String = ::compact) =
    XYChart(series, xLabels, modifier, LineMode.Stream, height, valueFmt = valueFmt)

/** A tiny trend line for tiles. Tap or drag to read a point. */
@Composable
fun Sparkline(values: List<Float>, modifier: Modifier = Modifier, color: Color = ix.ink, height: Dp = 36.dp, fill: Boolean = true,
              valueFmt: (Float) -> String = ::compact) {
    val entry = rememberEntry(values, 1200)
    val touch = rememberTouch(values)
    val tm = rememberTextMeasurer()
    val c = ix
    val vs = remember(values) { downsample(values, 60) }
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val mn = vs.minOrNull() ?: 0f
        val mx = vs.maxOrNull() ?: 1f
        val span = (mx - mn).takeIf { it > 0f } ?: 1f
        val pad = 3.dp.toPx()
        val pts = vs.mapIndexed { i, v ->
            Offset(pad + (size.width - 2 * pad) * i / (vs.size - 1).coerceAtLeast(1), pad + (size.height - 2 * pad) * (1f - (v - mn) / span))
        }
        val line = smoothPath(pts)
        val area = smoothPath(pts).apply { if (pts.isNotEmpty()) { lineTo(pts.last().x, size.height); lineTo(pts.first().x, size.height); close() } }
        onDrawBehind {
            if (pts.isEmpty()) return@onDrawBehind
            clipRect(right = size.width * entry.value) {
                if (fill) drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.14f), Color.Transparent)))
                drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
            val t = touch.value
            val i = if (t != null) nearestIndex(t.x, pad, size.width - pad, pts.size) else pts.lastIndex
            if (entry.value > 0.98f) {
                drawCircle(c.surface, 3.5.dp.toPx(), pts[i])
                drawCircle(color, 2.5.dp.toPx(), pts[i])
                if (t != null) {
                    drawLine(color.copy(alpha = 0.4f), Offset(pts[i].x, 0f), Offset(pts[i].x, size.height), 1f)
                    val ax = if (pts[i].x > size.width / 2) 1.08f else -0.08f
                    label(tm, valueFmt(vs[i]), Offset(pts[i].x, 0f), InsightsType.tiny.copy(color = c.ink), alignX = ax)
                }
            }
        }
    })
}
