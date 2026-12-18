// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.charts

import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.text.drawText
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Angle of [p] around [center], in degrees clockwise from 12 o'clock (0..360). */
internal fun clockAngle(center: Offset, p: Offset): Float {
    val a = Math.toDegrees(atan2((p.y - center.y).toDouble(), (p.x - center.x).toDouble())).toFloat() + 90f
    return (a + 360f) % 360f
}

internal fun polar(center: Offset, r: Float, deg: Float): Offset {
    val rad = (deg - 90f) / 180f * PI.toFloat()
    return Offset(center.x + r * cos(rad), center.y + r * sin(rad))
}

/** Index of the slice under [deg], given cumulative fractions. */
internal fun sliceAt(fracs: List<Float>, deg: Float): Int {
    var acc = 0f
    fracs.forEachIndexed { i, f -> acc += f; if (deg / 360f <= acc) return i }
    return fracs.lastIndex
}

/**
 * Donut (or pie, with [hole] = 0). Tap a slice: it lifts out and the centre shows its share.
 */
@Composable
fun DonutChart(
    slices: List<Slice>,
    modifier: Modifier = Modifier,
    centerTitle: String = "",
    centerValue: String = "",
    hole: Float = 0.64f,
    size: Dp = 190.dp,
    valueFmt: (Float) -> String = ::compact,
) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(slices, 1200)
    val touch = rememberTouch(slices)
    Spacer(modifier.fillMaxWidth().height(size).chartTouch(touch).drawWithCache {
        val total = slices.sumOf { it.value.toDouble() }.toFloat().takeIf { it > 0f } ?: 1f
        val fracs = slices.map { it.value / total }
        val center = Offset(this.size.width / 2, this.size.height / 2)
        val r = min(this.size.width, this.size.height) / 2 - 8.dp.toPx()
        val thick = if (hole <= 0f) r else r * (1f - hole)
        onDrawBehind {
            val t = touch.value
            val sel = t?.let { p ->
                val d = (p - center).getDistance()
                if (d <= r + 10.dp.toPx() && d >= r - thick - 4.dp.toPx()) sliceAt(fracs, clockAngle(center, p)) else null
            }
            var start = 0f
            val sweepAll = 360f * entry.value
            slices.forEachIndexed { i, s ->
                val sweep = fracs[i] * 360f
                val visible = (sweepAll - start).coerceIn(0f, sweep)
                if (visible > 0f) {
                    val mid = start + sweep / 2
                    val lift = if (sel == i) 6.dp.toPx() else 0f
                    val o = polar(Offset.Zero, lift, mid)
                    val gap = if (slices.size > 1) 1.2f else 0f
                    val col = if (sel == null || sel == i) s.color else s.color.copy(alpha = 0.4f)
                    if (hole <= 0f) {
                        drawArc(col, start - 90f + gap / 2, (visible - gap).coerceAtLeast(0.1f), true,
                            topLeft = Offset(center.x - r + o.x, center.y - r + o.y), size = Size(2 * r, 2 * r))
                    } else {
                        val rr = r - thick / 2
                        drawArc(col, start - 90f + gap / 2, (visible - gap).coerceAtLeast(0.1f), false,
                            topLeft = Offset(center.x - rr + o.x, center.y - rr + o.y), size = Size(2 * rr, 2 * rr), style = Stroke(thick))
                    }
                }
                start += sweep
            }
            if (hole > 0f) {
                val title = sel?.let { slices[it].label } ?: centerTitle
                val value = sel?.let { "${valueFmt(slices[it].value)} · ${pct(fracs[it])}" } ?: centerValue
                label(tm, value, center, InsightsType.title.copy(color = c.ink, fontSize = if (sel != null) 17.sp else 24.sp), alignX = 0.5f, alignY = 0.85f,
                    maxWidth = (2 * (r - thick)).toInt())
                label(tm, title, Offset(center.x, center.y + 4.dp.toPx()), InsightsType.label.copy(color = c.muted), alignX = 0.5f, maxWidth = (2 * (r - thick)).toInt())
            } else if (sel != null) {
                val s = slices[sel]
                var acc = 0f; for (k in 0 until sel) acc += fracs[k]
                drawTip(tm, polar(center, r * 0.6f, (acc + fracs[sel] / 2) * 360f), s.label, listOf(TipLine("${valueFmt(s.value)} · ${pct(fracs[sel])}", s.color)), c)
            }
        }
    })
}

@Composable
fun PieChart(slices: List<Slice>, modifier: Modifier = Modifier, size: Dp = 180.dp, valueFmt: (Float) -> String = ::compact) =
    DonutChart(slices, modifier, hole = 0f, size = size, valueFmt = valueFmt)

/**
 * The score ring (KaDeep readiness-ring style): a thick surface-2 track and an ink arc (orange under 60).
 * The number sits big in the centre; [caption] and the grade sit below the ring, outside it.
 * Tap for the breakdown in [details].
 */
@Composable
fun ScoreGauge(
    score: Int,
    modifier: Modifier = Modifier,
    max: Int = 100,
    caption: String = "Security score",
    details: List<TipLine> = emptyList(),
    size: Dp = 236.dp,
) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(score, 1500)
    val touch = rememberTouch(score)
    Spacer(modifier.fillMaxWidth().height(size).chartTouch(touch).drawWithCache {
        val below = 46.dp.toPx()
        val r = min(this.size.width / 2, (this.size.height - below) / 2) - 10.dp.toPx()
        val center = Offset(this.size.width / 2, 8.dp.toPx() + r + 2.dp.toPx())
        val stroke = 12.dp.toPx()
        val frac0 = (score.toFloat() / max).coerceIn(0f, 1f)
        val arc = if (score < 60) c.orange else c.ink
        onDrawBehind {
            val p = entry.value
            val frac = frac0 * p
            drawCircle(c.surface2, r, center, style = Stroke(stroke))
            if (frac > 0f) drawArc(arc, -90f, 360f * frac, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(stroke, cap = StrokeCap.Round))
            val shown = (score * p).roundToInt()
            label(tm, "$shown", center, InsightsType.hero.copy(color = c.ink, fontSize = 60.sp, lineHeight = 60.sp), alignX = 0.5f, alignY = 0.56f)
            label(tm, "of $max", Offset(center.x, center.y + 26.dp.toPx()), InsightsType.tiny.copy(color = c.muted), alignX = 0.5f)
            val grade = when { score >= 90 -> "Excellent"; score >= 75 -> "Strong"; score >= 60 -> "Fair"; else -> "At risk" }
            val by = center.y + r + stroke / 2 + 10.dp.toPx()
            val capL = tm.measure(caption, InsightsType.card.copy(color = c.ink))
            val gradeStyle = InsightsType.tiny.copy(color = if (score < 60) c.orange else c.ink, fontWeight = FontWeight.SemiBold)
            val gL = tm.measure(grade, gradeStyle)
            val chipW = gL.size.width + 16.dp.toPx(); val chipH = gL.size.height + 6.dp.toPx()
            val total = capL.size.width + 8.dp.toPx() + chipW
            val x0 = center.x - total / 2
            drawText(capL, topLeft = Offset(x0, by + (chipH - capL.size.height) / 2))
            val cx0 = x0 + capL.size.width + 8.dp.toPx()
            drawRoundRect(if (score < 60) c.orangeSoft else c.surface2, Offset(cx0, by), Size(chipW, chipH), CornerRadius(chipH / 2))
            drawText(gL, topLeft = Offset(cx0 + 8.dp.toPx(), by + 3.dp.toPx()))
            if (touch.value != null && details.isNotEmpty()) drawTip(tm, Offset(center.x, center.y - r * 0.3f), "$score of $max", details, c)
        }
    })
}

/** Concentric progress rings, outermost first. Values are 0..1 fractions. Tap a ring to read it. */
@Composable
fun RadialBarChart(items: List<Slice>, modifier: Modifier = Modifier, size: Dp = 200.dp, centerText: String = "") {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(items, 1300)
    val touch = rememberTouch(items)
    Spacer(modifier.fillMaxWidth().height(size).chartTouch(touch).drawWithCache {
        val center = Offset(this.size.height / 2 + 4.dp.toPx(), this.size.height / 2)
        val outer = this.size.height / 2 - 6.dp.toPx()
        val n = items.size.coerceAtLeast(1)
        val ring = (outer * 0.68f) / n
        val stroke = ring * 0.62f
        onDrawBehind {
            val t = touch.value
            val sel = t?.let { p ->
                val d = (p - center).getDistance()
                val idx = ((outer - d) / ring + 0.5f).toInt()
                if (idx in items.indices) idx else null
            }
            items.forEachIndexed { i, s ->
                val r = outer - i * ring - stroke / 2
                val tl = Offset(center.x - r, center.y - r)
                drawArc(c.surface2, -90f, 360f, false, tl, Size(2 * r, 2 * r), style = Stroke(stroke))
                val g = ((entry.value * 1.3f) - i * 0.08f).coerceIn(0f, 1f)
                val col = if (sel == null || sel == i) s.color else s.color.copy(alpha = 0.35f)
                drawArc(col, -90f, 360f * s.value.coerceIn(0f, 1f) * g, false, tl, Size(2 * r, 2 * r), style = Stroke(stroke, cap = StrokeCap.Round))
                // legend to the right
                val ly = center.y - outer + 6.dp.toPx() + i * 26.dp.toPx()
                val lx = center.x + outer + 18.dp.toPx()
                drawCircle(s.color, 4.dp.toPx(), Offset(lx, ly + 8.dp.toPx()))
                label(tm, s.label, Offset(lx + 10.dp.toPx(), ly), InsightsType.label.copy(color = if (sel == null || sel == i) c.ink else c.dim),
                    maxWidth = (this.size.width - lx - 60.dp.toPx()).toInt())
                label(tm, pct(s.value), Offset(this.size.width, ly), InsightsType.label.copy(color = c.muted, fontWeight = FontWeight.SemiBold), alignX = 1f)
            }
            val inner = outer - n * ring
            if (centerText.isNotEmpty() && inner > 14.dp.toPx())
                label(tm, centerText, center, InsightsType.card.copy(color = c.ink), alignX = 0.5f, alignY = 0.5f)
            if (sel != null) {
                val s = items[sel]
                drawTip(tm, polar(center, outer - sel * ring, 0f), s.label, listOf(TipLine(pct(s.value), s.color)), c)
            }
        }
    })
}

/** Polar area ("rose"): equal angles, radius by value. Tap a petal. */
@Composable
fun RoseChart(items: List<Slice>, modifier: Modifier = Modifier, size: Dp = 220.dp, valueFmt: (Float) -> String = ::compact) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(items, 1300)
    val touch = rememberTouch(items)
    Spacer(modifier.fillMaxWidth().height(size).chartTouch(touch).drawWithCache {
        val center = Offset(this.size.width / 2, this.size.height / 2)
        val rMax = min(this.size.width, this.size.height) / 2 - 22.dp.toPx()
        val max = items.maxOfOrNull { it.value }?.takeIf { it > 0f } ?: 1f
        val step = 360f / items.size.coerceAtLeast(1)
        onDrawBehind {
            for (k in 1..3) drawCircle(c.grid, rMax * k / 3, center, style = Stroke(1f))
            val sel = touch.value?.let { (clockAngle(center, it) / step).toInt().coerceIn(0, items.lastIndex) }
            items.forEachIndexed { i, s ->
                val g = ((entry.value * 1.4f) - i.toFloat() / items.size * 0.4f).coerceIn(0f, 1f)
                val r = rMax * (0.18f + 0.82f * kotlin.math.ln(1f + s.value) / kotlin.math.ln(1f + max)) * g
                val col = if (sel == null || sel == i) s.color else s.color.copy(alpha = 0.35f)
                drawArc(col.copy(alpha = col.alpha * 0.9f), -90f + i * step + 1f, step - 2f, true, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r))
                val lp = polar(center, rMax + 11.dp.toPx(), i * step + step / 2)
                label(tm, s.label, lp, InsightsType.tiny.copy(color = c.muted), alignX = 0.5f, alignY = 0.5f)
            }
            drawCircle(c.surface, 5.dp.toPx(), center)
            if (sel != null) {
                val s = items[sel]
                drawTip(tm, polar(center, rMax * 0.5f, sel * step + step / 2), s.label, listOf(TipLine(valueFmt(s.value), s.color)), c)
            }
        }
    })
}

/**
 * Spider chart over named axes; values 0..1. When the values change it morphs to the new snapshot, and with
 * [breathe] it swells very gently so it reads as live (paused under reduced motion). Tap near an axis to read it.
 */
@Composable
fun RadarChart(axes: List<String>, series: List<Series>, modifier: Modifier = Modifier, size: Dp = 250.dp, breathe: Boolean = false) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(Unit, 1300)
    val touch = rememberTouch(axes)
    val reduced = ai.extratunnel.insights.theme.rememberReducedMotion()
    val morph = rememberMorph(series.map { it.values })
    val breath = if (breathe && !reduced) {
        rememberInfiniteTransition(label = "breathe").animateFloat(0f, 1f,
            infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart), label = "b")
    } else null
    Spacer(modifier.fillMaxWidth().height(size).chartTouch(touch).drawWithCache {
        val center = Offset(this.size.width / 2, this.size.height / 2 + 2.dp.toPx())
        val r = min(this.size.width, this.size.height) / 2 - 30.dp.toPx()
        val n = axes.size.coerceAtLeast(3)
        val step = 360f / n
        fun ring(f: Float) = Path().apply {
            for (i in 0 until n) { val p = polar(center, r * f, i * step); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close()
        }
        val rings = listOf(0.25f, 0.5f, 0.75f, 1f).map { ring(it) }
        onDrawBehind {
            rings.forEachIndexed { k, it -> drawPath(it, if (k == 3) c.line2 else c.grid, style = Stroke(1.dp.toPx())) }
            for (i in 0 until n) {
                drawLine(c.grid, center, polar(center, r, i * step), 1.dp.toPx())
                val deg = i * step
                val ax = when { deg < 20f || deg > 340f -> 0.5f; deg < 160f -> 0f; deg <= 200f -> 0.5f; else -> 1f }
                val ay = when { deg < 60f || deg > 300f -> 1f; deg in 120f..240f -> 0f; else -> 0.5f }
                label(tm, axes.getOrElse(i) { "" }, polar(center, r + 8.dp.toPx(), deg), InsightsType.tiny.copy(color = c.muted), alignX = ax, alignY = ay)
            }
            val g = entry.value
            val swell = breath?.let { 1f + 0.025f * kotlin.math.sin(it.value * 2f * PI.toFloat()) } ?: 1f
            val vals = morph.value
            series.forEachIndexed { k, s ->
                val v = vals.getOrNull(k) ?: s.values
                val p = Path()
                for (i in 0 until n) { val pt = polar(center, r * (v.getOrElse(i) { 0f }.coerceIn(0f, 1f)) * g * swell, i * step); if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y) }
                p.close()
                drawPath(p, s.color.copy(alpha = if (k == 0) 0.12f else 0.06f))
                drawPath(p, s.color, style = Stroke(2.2.dp.toPx(), join = StrokeJoin.Round))
                for (i in 0 until n) {
                    val pt = polar(center, r * v.getOrElse(i) { 0f }.coerceIn(0f, 1f) * g * swell, i * step)
                    drawCircle(c.surface, 4.dp.toPx(), pt)
                    drawCircle(s.color, 2.8.dp.toPx(), pt)
                }
            }
            val t = touch.value
            if (t != null) {
                val i = ((clockAngle(center, t) + step / 2) / step).toInt() % n
                drawLine(c.ink.copy(alpha = 0.4f), center, polar(center, r, i * step), 1.5f)
                drawTip(tm, polar(center, r * 0.55f, i * step), axes.getOrElse(i) { "" },
                    series.mapIndexed { k, it -> TipLine("${it.name}  ${pct((vals.getOrNull(k) ?: it.values).getOrElse(i) { 0f })}", it.color) }, c)
            }
        }
    })
}

/** Holds the last shown values and eases to new ones whenever [target] changes. */
@Composable
internal fun rememberMorph(target: List<List<Float>>, durationMs: Int = 900): androidx.compose.runtime.State<List<List<Float>>> {
    val from = remember { androidx.compose.runtime.mutableStateOf(target) }
    val to = remember { androidx.compose.runtime.mutableStateOf(target) }
    val t = remember { androidx.compose.animation.core.Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(target) {
        if (target == to.value) return@LaunchedEffect
        val k = t.value
        from.value = lerpLists(from.value, to.value, k)
        to.value = target
        t.snapTo(0f)
        t.animateTo(1f, tween(durationMs, easing = BrandEase))
    }
    return remember { androidx.compose.runtime.derivedStateOf { lerpLists(from.value, to.value, t.value) } }
}

internal fun lerpLists(a: List<List<Float>>, b: List<List<Float>>, t: Float): List<List<Float>> = b.mapIndexed { k, row ->
    row.mapIndexed { i, v -> val s = a.getOrNull(k)?.getOrNull(i) ?: v; s + (v - s) * t }
}

@Immutable
data class SunNode(val label: String, val color: Color, val children: List<Slice>) {
    val value: Float get() = children.sumOf { it.value.toDouble() }.toFloat()
}

/** Two-ring sunburst: categories inside, their parts outside. Tap either ring. */
@Composable
fun SunburstChart(nodes: List<SunNode>, modifier: Modifier = Modifier, size: Dp = 230.dp, centerTitle: String = "", valueFmt: (Float) -> String = ::compact) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(nodes, 1300)
    val touch = rememberTouch(nodes)
    Spacer(modifier.fillMaxWidth().height(size).chartTouch(touch).drawWithCache {
        val center = Offset(this.size.width / 2, this.size.height / 2)
        val r = min(this.size.width, this.size.height) / 2 - 6.dp.toPx()
        val r1 = r * 0.42f; val r2 = r * 0.7f
        val total = nodes.sumOf { it.value.toDouble() }.toFloat().takeIf { it > 0f } ?: 1f
        onDrawBehind {
            val t = touch.value
            var selLabel: String? = null; var selValue = 0f; var selColor = c.ink
            val deg = t?.let { clockAngle(center, it) }
            val dist = t?.let { (it - center).getDistance() } ?: -1f
            var a = 0f
            val sweepAll = 360f * entry.value
            nodes.forEach { node ->
                val sw = node.value / total * 360f
                val hitInner = deg != null && dist in r1..r2 && deg >= a && deg < a + sw
                arcBand(node.color.copy(alpha = if (hitInner) 1f else 0.92f), center, r1, r2, a, (sweepAll - a).coerceIn(0f, sw))
                if (hitInner) { selLabel = node.label; selValue = node.value; selColor = node.color }
                var b = a
                node.children.forEach { ch ->
                    val csw = ch.value / total * 360f
                    val hitOuter = deg != null && dist in r2..r && deg >= b && deg < b + csw
                    arcBand(ch.color.copy(alpha = if (hitOuter) 1f else 0.7f), center, r2 + 2f, r, b, (sweepAll - b).coerceIn(0f, csw))
                    if (hitOuter) { selLabel = "${node.label} · ${ch.label}"; selValue = ch.value; selColor = ch.color }
                    b += csw
                }
                a += sw
            }
            val title = selLabel
            label(tm, if (title != null) valueFmt(selValue) else valueFmt(total), Offset(center.x, center.y), InsightsType.card.copy(color = c.ink), alignX = 0.5f, alignY = 0.9f)
            label(tm, title ?: centerTitle, Offset(center.x, center.y + 2.dp.toPx()), InsightsType.tiny.copy(color = if (title != null) selColor else c.muted),
                alignX = 0.5f, maxWidth = (r1 * 1.8f).toInt())
        }
    })
}

internal fun DrawScope.arcBand(color: Color, center: Offset, r1: Float, r2: Float, startDeg: Float, sweep: Float) {
    if (sweep <= 0f) return
    val rm = (r1 + r2) / 2
    drawArc(color, startDeg - 90f + 0.6f, (sweep - 1.2f).coerceAtLeast(0.1f), false, Offset(center.x - rm, center.y - rm), Size(2 * rm, 2 * rm), style = Stroke(r2 - r1))
}

