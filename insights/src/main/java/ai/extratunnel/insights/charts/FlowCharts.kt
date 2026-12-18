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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

@Immutable
data class SankeyNode(val id: String, val label: String, val column: Int, val color: Color)

@Immutable
data class SankeyLink(val from: String, val to: String, val value: Float)

/** Flow diagram across columns (e.g. source -> shield -> outcome). Tap a node to trace its flows. */
@Composable
fun SankeyChart(nodes: List<SankeyNode>, links: List<SankeyLink>, modifier: Modifier = Modifier, height: Dp = 260.dp, valueFmt: (Float) -> String = ::compact) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(links, 1400)
    val touch = rememberTouch(links)
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val cols = (nodes.maxOfOrNull { it.column } ?: 0) + 1
        val nodeW = 10.dp.toPx()
        val gap = 10.dp.toPx()
        val labelSpace = 0f
        val flowIn = HashMap<String, Float>(); val flowOut = HashMap<String, Float>()
        links.forEach { l -> flowOut[l.from] = (flowOut[l.from] ?: 0f) + l.value; flowIn[l.to] = (flowIn[l.to] ?: 0f) + l.value }
        fun weight(id: String) = max(flowIn[id] ?: 0f, flowOut[id] ?: 0f)
        val byCol = (0 until cols).map { col -> nodes.filter { it.column == col } }
        val scale = byCol.minOf { col ->
            val tot = col.sumOf { weight(it.id).toDouble() }.toFloat()
            if (tot <= 0f) Float.MAX_VALUE else (size.height - gap * (col.size - 1)) / tot
        }.let { if (it == Float.MAX_VALUE) 1f else it }
        val rects = HashMap<String, R4>()
        byCol.forEachIndexed { ci, col ->
            val x = labelSpace + (size.width - nodeW - 2 * labelSpace) * ci / (cols - 1).coerceAtLeast(1)
            val used = col.sumOf { weight(it.id).toDouble() }.toFloat() * scale + gap * (col.size - 1)
            var y = (size.height - used) / 2
            col.forEach { n -> val h = max(2f, weight(n.id) * scale); rects[n.id] = R4(x, y, nodeW, h); y += h + gap }
        }
        val outOff = HashMap<String, Float>(); val inOff = HashMap<String, Float>()
        data class Ribbon(val link: SankeyLink, val path: Path, val color: Color, val mid: Offset)
        val ribbons = links.sortedByDescending { it.value }.mapNotNull { l ->
            val a = rects[l.from] ?: return@mapNotNull null
            val b = rects[l.to] ?: return@mapNotNull null
            val h = l.value * scale
            val ay = a.y + (outOff[l.from] ?: 0f); outOff[l.from] = (outOff[l.from] ?: 0f) + h
            val by = b.y + (inOff[l.to] ?: 0f); inOff[l.to] = (inOff[l.to] ?: 0f) + h
            val x1 = a.x + a.w; val x2 = b.x
            val mx = (x1 + x2) / 2
            val p = Path().apply {
                moveTo(x1, ay); cubicTo(mx, ay, mx, by, x2, by)
                lineTo(x2, by + h); cubicTo(mx, by + h, mx, ay + h, x1, ay + h); close()
            }
            val col = nodes.firstOrNull { it.id == l.to && it.column == cols - 1 }?.color ?: nodes.first { it.id == l.from }.color
            Ribbon(l, p, col, Offset(mx, (ay + by) / 2 + h / 2))
        }
        onDrawBehind {
            val t = touch.value
            val selNode = t?.let { p -> rects.entries.firstOrNull { (_, r) -> p.x in (r.x - 14.dp.toPx())..(r.x + r.w + 14.dp.toPx()) && p.y in r.y..(r.y + r.h) }?.key }
            val reveal = entry.value
            ribbons.forEach { rb ->
                val on = selNode == null || rb.link.from == selNode || rb.link.to == selNode
                drawPath(rb.path, Brush.horizontalGradient(listOf(rb.color.copy(alpha = if (on) 0.18f else 0.05f), rb.color.copy(alpha = if (on) 0.42f else 0.08f))),
                    alpha = reveal)
            }
            nodes.forEach { n ->
                val r = rects[n.id] ?: return@forEach
                drawRoundRect(n.color, Offset(r.x, r.y), Size(r.w, r.h * reveal), CornerRadius(3.dp.toPx()))
                val right = n.column < cols - 1
                val st = InsightsType.tiny.copy(color = if (selNode == null || selNode == n.id) c.ink else c.dim, fontWeight = FontWeight.SemiBold)
                if (r.h > 9.dp.toPx() || selNode == n.id) {
                    if (right) label(tm, n.label, Offset(r.x + r.w + 5.dp.toPx(), r.y + r.h / 2), st, alignY = 0.5f)
                    else label(tm, n.label, Offset(r.x - 5.dp.toPx(), r.y + r.h / 2), st, alignX = 1f, alignY = 0.5f)
                }
            }
            if (selNode != null) {
                val r = rects[selNode]!!
                val n = nodes.first { it.id == selNode }
                val lines = links.filter { it.from == selNode }.sortedByDescending { it.value }.take(4).map { l -> TipLine("→ ${nodes.firstOrNull { it.id == l.to }?.label}  ${valueFmt(l.value)}", nodes.firstOrNull { it.id == l.to }?.color) } +
                    links.filter { it.to == selNode }.sortedByDescending { it.value }.take(4).map { l -> TipLine("← ${nodes.firstOrNull { it.id == l.from }?.label}  ${valueFmt(l.value)}", nodes.firstOrNull { it.id == l.from }?.color) }
                drawTip(tm, Offset(r.x + r.w / 2, r.y + r.h / 2), "${n.label} · ${valueFmt(max(flowIn[selNode] ?: 0f, flowOut[selNode] ?: 0f))}", lines, c)
            }
        }
    })
}

/** Funnel of stages, widest first. Tap a stage for its conversion from the previous one. */
@Composable
fun FunnelChart(stages: List<Slice>, modifier: Modifier = Modifier, height: Dp = 200.dp) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(stages, 1200)
    val touch = rememberTouch(stages)
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val n = stages.size.coerceAtLeast(1)
        val rowH = size.height / n
        val max = stages.maxOfOrNull { it.value }?.takeIf { it > 0f } ?: 1f
        val maxW = size.width * 0.62f
        val cx = size.width * 0.36f
        onDrawBehind {
            val sel = touch.value?.let { (it.y / rowH).toInt().coerceIn(0, stages.lastIndex) }
            stages.forEachIndexed { i, s ->
                val g = ((entry.value * 1.4f) - i * 0.1f).coerceIn(0f, 1f)
                fun w(v: Float) = maxW * (0.22f + 0.78f * kotlin.math.sqrt(v / max)) * g
                val wTop = w(s.value)
                val wBot = w(stages.getOrNull(i + 1)?.value ?: (s.value * 0.85f))
                val y = i * rowH
                val p = Path().apply {
                    moveTo(cx - wTop / 2, y + 2f); lineTo(cx + wTop / 2, y + 2f)
                    lineTo(cx + wBot / 2, y + rowH - 2f); lineTo(cx - wBot / 2, y + rowH - 2f); close()
                }
                drawPath(p, if (sel == null || sel == i) s.color else s.color.copy(alpha = 0.35f))
                label(tm, compact(s.value), Offset(cx, y + rowH / 2), InsightsType.card.copy(color = if (s.color.luminance() > 0.45f) Color(0xFF0F0F10) else Color.White), alignX = 0.5f, alignY = 0.5f)
                label(tm, s.label, Offset(size.width * 0.72f, y + rowH / 2 - 7.dp.toPx()), InsightsType.label.copy(color = c.ink), alignY = 0.5f)
                if (i > 0) {
                    val conv = s.value / stages[i - 1].value.coerceAtLeast(1f)
                    label(tm, "${pct(conv)} of previous", Offset(size.width * 0.72f, y + rowH / 2 + 8.dp.toPx()), InsightsType.tiny.copy(color = c.muted), alignY = 0.5f)
                } else label(tm, "start", Offset(size.width * 0.72f, y + rowH / 2 + 8.dp.toPx()), InsightsType.tiny.copy(color = c.muted), alignY = 0.5f)
            }
            if (sel != null) {
                val s = stages[sel]
                drawTip(tm, Offset(cx, sel * rowH + rowH * 0.2f), s.label,
                    listOf(TipLine("${compact(s.value)} · ${pct(s.value / stages.first().value.coerceAtLeast(1f))} of all", s.color)), c)
            }
        }
    })
}

@Immutable
data class WaterfallStep(val label: String, val delta: Float, val isTotal: Boolean = false)

/** Running total from a start value: gains in grey, losses in orange, totals in ink. Tap a bar. */
@Composable
fun WaterfallChart(steps: List<WaterfallStep>, modifier: Modifier = Modifier, height: Dp = 220.dp, valueFmt: (Float) -> String = ::compact,
                   yMax: Float? = null, yMin: Float = 0f) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(steps, 1300)
    val touch = rememberTouch(steps)
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val top = 18.dp.toPx(); val bottom = size.height - 34.dp.toPx()
        val n = steps.size.coerceAtLeast(1)
        val slot = size.width / n
        val bw = min(slot * 0.66f, 40.dp.toPx())
        // compute running
        var run = 0f
        val spans = steps.map { s ->
            if (s.isTotal) { val a = 0f; val b = if (s.delta != 0f) s.delta else run; run = b; a to b }
            else { val a = run; run += s.delta; a to run }
        }
        val max = yMax ?: niceMax(spans.maxOf { max(it.first, it.second) })
        fun y(v: Float) = bottom - (bottom - top) * ((v.coerceAtLeast(yMin) - yMin) / (max - yMin))
        onDrawBehind {
            drawLine(c.line2, Offset(0f, bottom), Offset(size.width, bottom), 1f)
            if (yMin > 0f) label(tm, "axis from ${valueFmt(yMin)}", Offset(size.width, 0f), InsightsType.tiny.copy(color = c.muted), alignX = 1f)
            val sel = touch.value?.let { floor(it.x / slot).toInt().coerceIn(0, steps.lastIndex) }
            steps.forEachIndexed { i, s ->
                val (a, b) = spans[i]
                val g = ((entry.value * 1.5f) - i.toFloat() / n * 0.5f).coerceIn(0f, 1f)
                val col = when { s.isTotal -> c.ink; b >= a -> c.dim; else -> c.orange }
                val cx = slot * i + slot / 2
                val y1 = y(min(a, b)); val y0 = y(max(a, b))
                val hh = (y1 - y0) * g
                val ytop = if (s.isTotal || b >= a) y1 - hh else y0
                drawRoundRect(if (sel == null || sel == i) col else col.copy(alpha = 0.35f), Offset(cx - bw / 2, ytop), Size(bw, max(hh, 2f)), CornerRadius(min(6.dp.toPx(), bw / 2)))
                if (i < steps.lastIndex && g >= 1f) {
                    drawLine(c.line2, Offset(cx + bw / 2, y(b)), Offset(cx + slot - bw / 2, y(b)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
                }
                val txt = if (s.isTotal) valueFmt(b) else (if (s.delta >= 0) "+" else "−") + valueFmt(abs(s.delta))
                if (g >= 1f) label(tm, txt, Offset(cx, y0 - 3.dp.toPx()), InsightsType.tiny.copy(color = if (s.isTotal) c.ink else col, fontWeight = FontWeight.SemiBold), alignX = 0.5f, alignY = 1f)
                label(tm, s.label, Offset(cx, bottom + 6.dp.toPx()), InsightsType.tiny.copy(color = c.muted), alignX = 0.5f, maxWidth = (slot - 2).toInt())
            }
            if (sel != null) {
                val s = steps[sel]; val (a, b) = spans[sel]
                drawTip(tm, Offset(slot * sel + slot / 2, y(max(a, b))), s.label,
                    listOf(if (s.isTotal) TipLine("Total ${valueFmt(b)}") else TipLine("${valueFmt(a)} → ${valueFmt(b)}", if (b >= a) c.ink else c.orange)), c)
            }
        }
    })
}

