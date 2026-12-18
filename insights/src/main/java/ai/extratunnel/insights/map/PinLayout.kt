// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sign

/**
 * Places map pins so none overlap: each pin starts at its anchor plus a hint, then overlapping pins are pushed
 * apart (along the axis that needs the smaller move) while a weak spring pulls each back toward its start.
 * Pins also keep clear of [obstacles] (zoom buttons, captions) and stay inside [bounds].
 * Positions are footprint centres, in the same units as the inputs. Pure, so it is unit-tested.
 */
internal object PinLayout {

    fun layout(
        anchors: List<Offset>,
        sizes: List<Size>,
        hints: List<Offset>,
        bounds: Rect,
        obstacles: List<Rect> = emptyList(),
        gap: Float = 4f,
        iterations: Int = 400,
    ): List<Offset> {
        val n = anchors.size
        val home = List(n) { anchors[it] + hints.getOrElse(it) { Offset.Zero } }
        val xs = FloatArray(n) { home[it].x }
        val ys = FloatArray(n) { home[it].y }
        fun clamp(i: Int) {
            val hw = sizes[i].width / 2; val hh = sizes[i].height / 2
            xs[i] = xs[i].coerceIn(bounds.left + hw, (bounds.right - hw).coerceAtLeast(bounds.left + hw))
            ys[i] = ys[i].coerceIn(bounds.top + hh, (bounds.bottom - hh).coerceAtLeast(bounds.top + hh))
        }
        for (i in 0 until n) clamp(i)
        repeat(iterations * 2) { iter ->
            // first half: settle near home; second half: separation only, so the result never overlaps
            val k = when { iter < iterations / 2 -> 0.02f; iter < iterations -> 0.005f; else -> 0f }
            for (i in 0 until n) { xs[i] += (home[i].x - xs[i]) * k; ys[i] += (home[i].y - ys[i]) * k }
            for (i in 0 until n) for (j in i + 1 until n) {
                val ox = (sizes[i].width + sizes[j].width) / 2 + gap - abs(xs[i] - xs[j])
                val oy = (sizes[i].height + sizes[j].height) / 2 + gap - abs(ys[i] - ys[j])
                if (ox > 0f && oy > 0f) {
                    val sx = sign(xs[i] - xs[j]).let { if (it == 0f) (if (i % 2 == 0) 1f else -1f) else it }
                    val sy = sign(ys[i] - ys[j]).let { if (it == 0f) (if (i % 2 == 0) 1f else -1f) else it }
                    val saved = floatArrayOf(xs[i], ys[i], xs[j], ys[j])
                    val first = if (ox < oy) 0 else 1
                    var done = false
                    for (axis in listOf(first, 1 - first)) {
                        xs[i] = saved[0]; ys[i] = saved[1]; xs[j] = saved[2]; ys[j] = saved[3]
                        separate(axis, i, j, if (axis == 0) sx else sy, if (axis == 0) ox else oy, xs, ys, sizes, gap, ::clamp)
                        if (overlap(i, j, xs, ys, sizes, gap) <= 0.5f) { done = true; break }
                    }
                    if (!done) {
                        // both axes blocked by walls: keep the smaller remaining overlap
                        xs[i] = saved[0]; ys[i] = saved[1]; xs[j] = saved[2]; ys[j] = saved[3]
                        separate(first, i, j, if (first == 0) sx else sy, if (first == 0) ox else oy, xs, ys, sizes, gap, ::clamp)
                    }
                }
            }
            for (i in 0 until n) {
                obstacles.forEach { o ->
                    val cx = (o.left + o.right) / 2; val cy = (o.top + o.bottom) / 2
                    val ox = (sizes[i].width + o.width) / 2 + gap - abs(xs[i] - cx)
                    val oy = (sizes[i].height + o.height) / 2 + gap - abs(ys[i] - cy)
                    if (ox > 0f && oy > 0f) {
                        if (ox < oy) xs[i] += sign(xs[i] - cx).let { if (it == 0f) -1f else it } * ox
                        else ys[i] += sign(ys[i] - cy).let { if (it == 0f) 1f else it } * oy
                    }
                }
                clamp(i)
            }
        }
        // Final pass: any pin still touching a placed pin or obstacle moves to the nearest free spot (spiral search).
        val done = ArrayList<Int>(n)
        fun free(i: Int, x: Float, y: Float): Boolean {
            val hw = sizes[i].width / 2; val hh = sizes[i].height / 2
            if (x - hw < bounds.left - 0.01f || x + hw > bounds.right + 0.01f || y - hh < bounds.top - 0.01f || y + hh > bounds.bottom + 0.01f) return false
            val r = Rect(x - hw - gap / 2, y - hh - gap / 2, x + hw + gap / 2, y + hh + gap / 2)
            if (obstacles.any { it.overlaps(r) }) return false
            return done.none { j ->
                abs(x - xs[j]) < (sizes[i].width + sizes[j].width) / 2 + gap - 0.01f && abs(y - ys[j]) < (sizes[i].height + sizes[j].height) / 2 + gap - 0.01f
            }
        }
        for (i in 0 until n) {
            if (!free(i, xs[i], ys[i])) {
                var best: Offset? = null
                var step = 1
                while (best == null && step <= 120) {
                    val rad = step * 3f
                    for (k in 0 until 32) {
                        val a = (k / 32f) * 2f * PI.toFloat()
                        val x = xs[i] + rad * cos(a); val y = ys[i] + rad * sin(a)
                        if (free(i, x, y) && (best == null || (Offset(x, y) - home[i]).getDistance() < (best!! - home[i]).getDistance())) best = Offset(x, y)
                    }
                    step++
                }
                best?.let { xs[i] = it.x; ys[i] = it.y }
            }
            done += i
        }
        return List(n) { Offset(xs[it], ys[it]) }
    }

    private fun overlap(i: Int, j: Int, xs: FloatArray, ys: FloatArray, sizes: List<Size>, gap: Float): Float {
        val ox = (sizes[i].width + sizes[j].width) / 2 + gap - abs(xs[i] - xs[j])
        val oy = (sizes[i].height + sizes[j].height) / 2 + gap - abs(ys[i] - ys[j])
        return if (ox > 0f && oy > 0f) minOf(ox, oy) else 0f
    }

    /** Move i and j apart by [amount] on [axis] (0 = x, 1 = y); whatever a wall blocks for one goes to the other. */
    private fun separate(axis: Int, i: Int, j: Int, s: Float, amount: Float, xs: FloatArray, ys: FloatArray, sizes: List<Size>, gap: Float, clamp: (Int) -> Unit) {
        val a = if (axis == 0) xs else ys
        val need = { (if (axis == 0) sizes[i].width + sizes[j].width else sizes[i].height + sizes[j].height) / 2 + gap - abs(a[i] - a[j]) }
        a[i] += s * amount / 2; a[j] -= s * amount / 2; clamp(i); clamp(j)
        var r = need(); if (r > 0f) { a[i] += s * r; clamp(i) }
        r = need(); if (r > 0f) { a[j] -= s * r; clamp(j) }
    }

    /** Footprint rectangles for [centres]; used by tests and hit areas. */
    fun rects(centres: List<Offset>, sizes: List<Size>): List<Rect> =
        centres.mapIndexed { i, c -> Rect(c.x - sizes[i].width / 2, c.y - sizes[i].height / 2, c.x + sizes[i].width / 2, c.y + sizes[i].height / 2) }
}
