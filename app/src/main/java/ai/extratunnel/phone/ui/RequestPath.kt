// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui

import ai.extratunnel.phone.R
import ai.extratunnel.phone.core.Look
import android.graphics.Paint
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * The request path from the website and the Mac panel, on a phone: characters run out along the top, round the
 * AI provider and home along the bottom. Between Seal and Restore they are ink stand-ins inside brackets; on
 * the phone's side (the lighter zone) they are the orange real values. Off, they drift slowly in grey.
 */
@Composable
fun RequestPath(look: Look, modifier: Modifier = Modifier, height: Int = 150) {
    val c = Et.c
    val context = LocalContext.current
    val density = LocalDensity.current
    val reduce = remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val typeface = remember { runCatching { ResourcesCompat.getFont(context, ai.extratunnel.insights.R.font.insights_inter_500) }.getOrNull() }
    val sim = remember { PathSim() }
    val currentLook by rememberUpdatedState(look)
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(reduce) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                sim.step(if (reduce) 0f else dt, currentLook, reduce)
                frame = now
            }
            if (reduce) break
            kotlinx.coroutines.delay(18) // about 30 frames a second: smooth enough, half the work
        }
    }
    val sealing = look == Look.ON
    val shape = RoundedCornerShape(16.dp)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(shape)
            .background(c.bg)
            .border(1.dp, c.line, shape)
            .semantics { contentDescription = if (sealing) "AI calls leave this phone sealed" else "The path of an AI call" },
    ) {
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        val g = remember(w, h) { Geometry(w, h, density.density) }
        val paint = remember(typeface) { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; this.typeface = typeface } }
        Canvas(Modifier.fillMaxSize()) {
            frame // redraw every frame
            drawRect(c.surface, size = size.copy(width = g.edgeX))
            drawStream(g, sim, paint, c)
        }
        // Labels: your side and theirs, and where sealing happens.
        Label("This phone", "real values", c.raw, g.ax - 20 * density.density, g.ay, alignStart = true)
        Label("AI provider", if (sealing) "sees stand-ins only" else "sees what is sent", if (sealing) c.ink else c.muted,
            g.bx + 20 * density.density, g.ay, alignStart = false)
        Tag("Seal", g.at(g.sSeal).x, g.ay - g.r - 30 * density.density)
        Tag("Restore", g.at(g.sRestore).x, g.ay + g.r + 16 * density.density)
    }
}

@Composable
private fun Label(title: String, sub: String, subColor: Color, x: Float, y: Float, alignStart: Boolean) {
    Column(
        Modifier.layout { m, cons ->
            val p = m.measure(cons.copy(minWidth = 0, minHeight = 0))
            layout(cons.maxWidth, cons.maxHeight) {
                val px = if (alignStart) x else x - p.width
                p.place(IntOffset(px.roundToInt(), (y - p.height / 2f).roundToInt()))
            }
        },
        horizontalAlignment = if (alignStart) Alignment.Start else Alignment.End,
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp), color = Et.c.ink)
        Text(sub, style = MaterialTheme.typography.labelSmall, color = subColor, textAlign = if (alignStart) TextAlign.Start else TextAlign.End)
    }
}

@Composable
private fun Tag(text: String, x: Float, y: Float) {
    Box(
        Modifier.layout { m, cons ->
            val p = m.measure(cons.copy(minWidth = 0, minHeight = 0))
            layout(cons.maxWidth, cons.maxHeight) { p.place(IntOffset((x - p.width / 2f).roundToInt(), y.roundToInt())) }
        },
    ) { Text(text, style = MaterialTheme.typography.labelSmall, color = Et.c.muted) }
}

private const val RAWG = "0123456789ABCDEFGHKLMNPRSTWXYZ$#@%&"
private val SEALG = arrayOf("⟦", "⟧", "_", "N", "A", "M", "E", "1", "I", "D", "2", "=")

private class Geometry(val w: Float, val h: Float, val dp: Float) {
    val r = min(44f * dp, h * 0.30f)
    val ax = r + 22f * dp
    val ay = h * 0.5f
    val bx = w - r - 22f * dp
    val len = bx - ax
    val arc = (PI * r).toFloat()
    val total = 2 * len + 2 * arc
    val sSeal = len * 0.30f
    val sEdge = len * 0.62f
    val sRestore = len + arc + len * 0.52f
    val edgeX get() = at(sEdge).x

    data class P(val x: Float, val y: Float, val nx: Float, val ny: Float)

    fun mod(s: Float): Float = ((s % total) + total) % total

    fun at(s0: Float): P {
        var d = mod(s0)
        if (d < len) return P(ax + d, ay - r, 0f, -1f)
        d -= len
        if (d < arc) { val f = d / r; val c = cos(f); val sn = sin(f); return P(bx + r * sn, ay - r * c, sn, -c) }
        d -= arc
        if (d < len) return P(bx - d, ay + r, 0f, 1f)
        d -= len
        val f = d / r; val c = cos(f); val sn = sin(f)
        return P(ax - r * sn, ay + r * c, -sn, c)
    }

    fun between(s: Float): Boolean { val d = mod(s); return d >= sSeal && d < sRestore }
    fun near(s: Float, p: Float, span: Float): Boolean = abs(mod(s) - p) < span
}

private class Part(val s: Float, val o: Float, val a: Float, val z: Float, val c: Int, val ph: Float)

private class PathSim {
    var pos = 0f
    var speed = 6f
    var sealMix = 0f
    var t = 0f
    var parts: List<Part> = emptyList()
    var builtFor = 0f

    fun step(dt: Float, look: Look, reduce: Boolean) {
        t += dt
        val target = when (look) { Look.OFF -> 6f; Look.ON -> 58f; else -> 30f }
        speed += (target - speed) * min(1f, dt * 2.5f)
        val want = if (look == Look.ON) 1f else 0f
        sealMix += (want - sealMix) * min(1f, dt * 3.2f)
        if (reduce) { sealMix = want; speed = 0f }
        pos += speed * dt
    }

    fun ensure(g: Geometry) {
        if (builtFor == g.total) return
        builtFor = g.total
        val rnd = Random(7)
        val out = ArrayList<Part>()
        for ((lane, alpha, size) in listOf(Triple(-10f, .5f, 10f), Triple(0f, 1f, 12f), Triple(10f, .5f, 10f))) {
            var s = 0f
            while (s < g.total) {
                out += Part(s + rnd.nextFloat() * 5 * g.dp, (lane + (rnd.nextFloat() - .5f) * 3) * g.dp, alpha * (.7f + rnd.nextFloat() * .3f),
                    size, rnd.nextInt(997), rnd.nextFloat() * 6.28f)
                s += 11f * g.dp
            }
        }
        parts = out
    }
}

private fun DrawScope.drawStream(g: Geometry, sim: PathSim, paint: Paint, c: Palette) {
    sim.ensure(g)
    val idle = sim.speed < 12f && sim.sealMix < .05f
    val raw = c.raw.toArgb()
    val seal = c.ink.toArgb()
    val dim = c.dim.toArgb()
    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        for (p in sim.parts) {
            val s = p.s + sim.pos * g.dp
            val pt = g.at(s)
            val x = pt.x + pt.nx * p.o
            val y = pt.y + pt.ny * p.o
            val inSeal = g.between(s) && sim.sealMix > .5f
            val glyph = if (inSeal) SEALG[p.c % SEALG.size] else RAWG[(p.c + (s / (40 * g.dp)).toInt()) % RAWG.length].toString()
            val base = if (idle) dim else if (inSeal) seal else raw
            val flicker = .85f + .15f * sin(sim.t * 2f + p.ph)
            val alpha = (p.a * flicker * (if (idle) .55f else 1f) * 255).toInt().coerceIn(0, 255)
            paint.color = base
            paint.alpha = alpha
            paint.textSize = p.z * g.dp
            nc.drawText(glyph, x, y + p.z * g.dp * .35f, paint)
        }
    }
    if (sim.sealMix > .05f) {
        brackets(g, g.sSeal, c.ink.copy(alpha = sim.sealMix))
        brackets(g, g.sRestore, c.ink.copy(alpha = sim.sealMix))
    }
}

private fun DrawScope.brackets(g: Geometry, s: Float, color: Color) {
    val p = g.at(s)
    val tx = -p.ny
    val ty = p.nx
    val h = 18f * g.dp
    val gap = 11f * g.dp
    val serif = 6f * g.dp
    val w = 2f * g.dp
    for (sd in listOf(-1f, 1f)) {
        val cx = p.x + tx * gap * sd
        val cy = p.y + ty * gap * sd
        val sx = -tx * serif * sd
        val sy = -ty * serif * sd
        val a = Offset(cx + p.nx * h + sx, cy + p.ny * h + sy)
        val b = Offset(cx + p.nx * h, cy + p.ny * h)
        val d = Offset(cx - p.nx * h, cy - p.ny * h)
        val e = Offset(cx - p.nx * h + sx, cy - p.ny * h + sy)
        drawLine(color, a, b, w); drawLine(color, b, d, w); drawLine(color, d, e, w)
    }
}
