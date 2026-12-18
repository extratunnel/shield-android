// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.charts

import ai.extratunnel.insights.theme.InsightsColors
import ai.extratunnel.insights.theme.InsightsType
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** One named series of values. */
@Immutable
data class Series(val name: String, val color: Color, val values: List<Float>)

/** One labelled value, for pies, bars, treemaps and the like. */
@Immutable
data class Slice(val label: String, val value: Float, val color: Color, val key: String = label)

/** One line in a tooltip; a dot of [color] is drawn before it when set. */
@Immutable
data class TipLine(val text: String, val color: Color? = null)

/** The brand ease (cubic-bezier(.2,.7,.2,1) from tokens.css). */
val BrandEase = CubicBezierEasing(0.2f, 0.7f, 0.2f, 1f)

/** Entry animation 0 -> 1, restarted when [key] changes. Read `.value` inside draw code so only drawing reruns. */
@Composable
fun rememberEntry(key: Any? = Unit, durationMs: Int = 1000, delayMs: Int = 60): State<Float> {
    val a = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { a.animateTo(1f, tween(durationMs, delayMs, BrandEase)) }
    return a.asState()
}

/** Where the person last touched a chart, or null. */
@Composable
fun rememberTouch(key: Any? = Unit): MutableState<Offset?> = remember(key) { mutableStateOf(null) }

/**
 * Tap to pick, drag sideways to scrub. Vertical drags are left alone so the page still scrolls.
 * A tap on the same spot again clears the pick.
 */
fun Modifier.chartTouch(state: MutableState<Offset?>): Modifier = pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val slop = viewConfiguration.touchSlop
        var total = Offset.Zero
        var dragging = false
        while (true) {
            val ev = awaitPointerEvent()
            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (!ch.pressed) {
                if (!dragging && total.getDistance() < slop) {
                    val prev = state.value
                    state.value = if (prev != null && (prev - ch.position).getDistance() < 6f) null else ch.position
                }
                break
            }
            if (ch.isConsumed && !dragging) break
            total += ch.positionChange()
            if (!dragging && abs(total.x) > slop && abs(total.x) > abs(total.y) * 1.2f) dragging = true
            if (!dragging && abs(total.y) > slop) break
            if (dragging) {
                ch.consume()
                state.value = ch.position
            }
        }
    }
}

// ---------- drawing helpers ----------

internal fun DrawScope.drawTip(
    tm: TextMeasurer,
    anchor: Offset,
    title: String?,
    lines: List<TipLine>,
    c: InsightsColors,
    preferAbove: Boolean = true,
) {
    if (title == null && lines.isEmpty()) return
    val pad = 10.dp2px(this)
    val dot = 7.dp2px(this)
    val titleStyle = InsightsType.label.copy(color = c.tipInk, fontWeight = FontWeight.SemiBold)
    val lineStyle = InsightsType.label.copy(color = c.tipInk.copy(alpha = 0.86f), fontWeight = FontWeight.Medium)
    val maxW = (size.width * 0.72f).roundToInt().coerceAtLeast(80)
    val tl = title?.let { tm.measure(it, titleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = maxW)) }
    val ls = lines.map { tm.measure(it.text, lineStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = maxW)) }
    val dotSpace = if (lines.any { it.color != null }) dot + 6.dp2px(this) else 0f
    val w = maxOf(tl?.size?.width?.toFloat() ?: 0f, (ls.maxOfOrNull { it.size.width } ?: 0).toFloat() + dotSpace) + pad * 2
    val h = (tl?.size?.height ?: 0) + ls.sumOf { it.size.height } + pad * 2 + (if (tl != null && ls.isNotEmpty()) 3.dp2px(this) else 0f)
    val gap = 12.dp2px(this)
    var x = anchor.x - w / 2
    x = x.coerceIn(0f, (size.width - w).coerceAtLeast(0f))
    var y = if (preferAbove) anchor.y - h - gap else anchor.y + gap
    if (y < 0f) y = anchor.y + gap
    if (y + h > size.height) y = (anchor.y - h - gap).coerceAtLeast(0f)
    drawRoundRect(Color.Black.copy(alpha = if (c.isDark) 0.35f else 0.18f), Offset(x, y + 3f), Size(w, h), CornerRadius(10.dp2px(this)))
    drawRoundRect(c.tipBg, Offset(x, y), Size(w, h), CornerRadius(10.dp2px(this)))
    var cy = y + pad
    if (tl != null) {
        drawText(tl, topLeft = Offset(x + pad, cy))
        cy += tl.size.height + 3.dp2px(this)
    }
    ls.forEachIndexed { i, l ->
        val col = lines[i].color
        if (col != null) drawCircle(col, dot / 2, Offset(x + pad + dot / 2, cy + l.size.height / 2f))
        drawText(l, topLeft = Offset(x + pad + dotSpace, cy))
        cy += l.size.height
    }
}

internal fun Int.dp2px(d: DrawScope): Float = this * d.density

/** A bar with a fully rounded top end and a square base, the way the site draws bars. */
internal fun DrawScope.drawBar(color: Color, left: Float, top: Float, width: Float, height: Float, roundBottom: Boolean = false) {
    if (height <= 0f || width <= 0f) return
    val r = minOf(width / 2, height)
    val path = androidx.compose.ui.graphics.Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(left, top, left + width, top + height,
            topLeftCornerRadius = CornerRadius(r), topRightCornerRadius = CornerRadius(r),
            bottomLeftCornerRadius = if (roundBottom) CornerRadius(r) else CornerRadius.Zero,
            bottomRightCornerRadius = if (roundBottom) CornerRadius(r) else CornerRadius.Zero))
    }
    drawPath(path, color)
}

/** A horizontal bar with fully rounded ends. */
internal fun DrawScope.drawHBar(color: Color, left: Float, top: Float, width: Float, height: Float) {
    if (width <= 0f) return
    drawRoundRect(color, Offset(left, top), Size(maxOf(width, height), height), CornerRadius(height / 2))
}
internal fun Float.dp2px(d: DrawScope): Float = this * d.density

internal fun DrawScope.label(
    tm: TextMeasurer,
    text: String,
    at: Offset,
    style: TextStyle,
    alignX: Float = 0f,
    alignY: Float = 0f,
    maxWidth: Int = Int.MAX_VALUE,
) {
    val l = tm.measure(text, style, maxLines = 1, overflow = TextOverflow.Ellipsis,
        constraints = if (maxWidth == Int.MAX_VALUE) Constraints() else Constraints(maxWidth = maxWidth.coerceAtLeast(1)))
    drawText(l, topLeft = Offset(at.x - l.size.width * alignX, at.y - l.size.height * alignY))
}

/** Dashed-free hairline grid with y labels at "nice" ticks. Returns the chart's plot left inset. */
internal fun DrawScope.yGrid(tm: TextMeasurer, c: InsightsColors, top: Float, bottom: Float, left: Float, right: Float, max: Float, ticks: Int = 3, fmt: (Float) -> String = ::compact) {
    val style = InsightsType.tiny.copy(color = c.muted)
    for (i in 0..ticks) {
        val v = max * i / ticks
        val y = bottom - (bottom - top) * i / ticks
        drawLine(if (i == 0) c.line2 else c.grid, Offset(left, y), Offset(right, y), strokeWidth = 1.dp2px(this))
        label(tm, fmt(v), Offset(right, y - 2f), style, alignX = 1f, alignY = 1f)
    }
}

/** Round [v] up to 1, 2, 2.5, 5 or 10 times a power of ten. */
fun niceMax(v: Float): Float {
    if (v <= 0f) return 1f
    val exp = floor(log10(v.toDouble()))
    val f = v / 10.0.pow(exp)
    val nf = when { f <= 1.0 -> 1.0; f <= 2.0 -> 2.0; f <= 2.5 -> 2.5; f <= 5.0 -> 5.0; else -> 10.0 }
    return (nf * 10.0.pow(exp)).toFloat()
}

/** A round axis maximum and tick count for data up to [raw], e.g. 57 -> (60, 4) and 1.8k -> (2000, 4). */
fun niceScale(raw: Float, target: Int = 4): Pair<Float, Int> {
    if (raw <= 0f) return 1f to 1
    val rough = raw / target
    val exp = floor(log10(rough.toDouble()))
    val f = rough / 10.0.pow(exp)
    val nf = when { f <= 1.0 -> 1.0; f <= 2.0 -> 2.0; f <= 2.5 -> 2.5; f <= 5.0 -> 5.0; else -> 10.0 }
    val step = (nf * 10.0.pow(exp)).toFloat()
    val ticks = ceil(raw / step - 1e-4f).toInt().coerceAtLeast(1)
    return step * ticks to ticks
}

fun compact(v: Float): String {
    val a = abs(v)
    return when {
        a >= 1_000_000f -> trim(v / 1_000_000f) + "M"
        a >= 1_000f -> trim(v / 1_000f) + "k"
        a >= 10f || v == floor(v) -> v.roundToInt().toString()
        else -> "%.1f".format(v)
    }
}

private fun trim(v: Float): String = if (abs(v) >= 10f || v == floor(v)) v.roundToInt().toString() else "%.1f".format(v)

fun bytes(b: Long): String {
    val v = b.toDouble()
    return when {
        v >= 1_073_741_824.0 -> trim((v / 1_073_741_824.0).toFloat()) + " GB"
        v >= 1_048_576.0 -> trim((v / 1_048_576.0).toFloat()) + " MB"
        v >= 1024.0 -> (v / 1024.0).roundToInt().toString() + " KB"
        else -> "$b B"
    }
}

fun pct(f: Float): String = "${(f * 100).roundToInt()}%"

/** Index of the nearest of [n] evenly spaced slots across [left]..[right] to [x]. */
internal fun nearestIndex(x: Float, left: Float, right: Float, n: Int): Int {
    if (n <= 1) return 0
    val t = ((x - left) / (right - left)).coerceIn(0f, 1f)
    return (t * (n - 1)).roundToInt().coerceIn(0, n - 1)
}

/** Keep charts fast on big inputs: average down to at most [max] points. */
fun downsample(values: List<Float>, max: Int): List<Float> {
    if (values.size <= max) return values
    val bucket = values.size.toFloat() / max
    return List(max) { i ->
        val a = floor(i * bucket).toInt()
        val b = ceil((i + 1) * bucket).toInt().coerceAtMost(values.size)
        var s = 0f
        for (j in a until b) s += values[j]
        s / (b - a)
    }
}
