// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.kit

import ai.extratunnel.phone.ui.Et
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** One thing on the radar: where (degrees clockwise from 12 o'clock), how far out (0 centre .. 1 edge), and if it was a stop. */
data class Blip(val angle: Float, val distance: Float, val hot: Boolean)

/** True when the person turned animations off (Settings → Accessibility → Remove animations). */
@Composable
fun reducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember { runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
}

/**
 * The live radar: ink rings on paper, an orange sweep with a soft tail turning every [periodMs], and a blip for each
 * real event that flashes orange as the sweep passes over it and fades after. It never stops while it is on screen;
 * with reduced motion the sweep rests and the blips stay lit.
 */
@Composable
fun Radar(blips: List<Blip>, modifier: Modifier = Modifier, periodMs: Int = 4000, label: String = "Live radar") {
    val c = Et.c
    val still = reducedMotion()
    val t = rememberInfiniteTransition(label = "radar")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(periodMs, easing = LinearEasing)), label = "sweep")
    val sweep = if (still) 315f else spin
    val tail = 75f
    Canvas(modifier.semantics { contentDescription = "$label, ${blips.size} recent events" }) {
        val center = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2 - 2.dp.toPx()
        val hair = 1.dp.toPx()
        // Rings and cross-hairs.
        for (k in 1..4) drawCircle(if (k == 4) c.line2 else c.line, r * k / 4f, center, style = Stroke(hair))
        drawLine(c.line, Offset(center.x - r, center.y), Offset(center.x + r, center.y), hair)
        drawLine(c.line, Offset(center.x, center.y - r), Offset(center.x, center.y + r), hair)
        drawCircle(c.line, r * .625f, center, style = Stroke(hair, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))))
        // A tick every 10°, longer every 30°.
        for (i in 0 until 36) {
            val a = Math.toRadians(i * 10.0)
            val len = if (i % 3 == 0) 7.dp.toPx() else 3.5.dp.toPx()
            drawLine(c.line2, Offset(center.x + ((r - len) * cos(a)).toFloat(), center.y + ((r - len) * sin(a)).toFloat()),
                Offset(center.x + (r * cos(a)).toFloat(), center.y + (r * sin(a)).toFloat()), hair, StrokeCap.Round)
        }
        // The sweep: canvas angles start at 3 o'clock, ours at 12, so the leading edge sits at sweep - 90.
        val lead = sweep - 90f
        rotate(lead - tail, center) {
            drawArc(
                Brush.sweepGradient(0f to Color.Transparent, tail / 360f to c.accent.copy(alpha = if (c.dark) .30f else .22f), tail / 360f + .001f to Color.Transparent, center = center),
                0f, tail, true, Offset(center.x - r, center.y - r), Size(r * 2, r * 2),
            )
        }
        val la = Math.toRadians(lead.toDouble())
        drawLine(c.accent, center, Offset(center.x + (r * cos(la)).toFloat(), center.y + (r * sin(la)).toFloat()), 1.5.dp.toPx(), StrokeCap.Round)
        // Blips.
        blips.forEach { b ->
            val since = ((sweep - b.angle) % 360f + 360f) % 360f
            val flash = if (still) .6f else (1f - since / 140f).coerceIn(0f, 1f)
            val a = Math.toRadians((b.angle - 90f).toDouble())
            val d = r * b.distance.coerceIn(.08f, .94f)
            val p = Offset(center.x + (d * cos(a)).toFloat(), center.y + (d * sin(a)).toFloat())
            val rest = if (b.hot) c.accent.copy(alpha = .45f) else c.ink.copy(alpha = .35f)
            val col = lerp(rest, c.accent, flash)
            if (flash > 0f) {
                drawCircle(c.accent.copy(alpha = .35f * flash), 4.dp.toPx() + 12.dp.toPx() * (1f - flash), p, style = Stroke(1.5.dp.toPx()))
                drawCircle(c.accent.copy(alpha = .14f * flash), 9.dp.toPx(), p)
            }
            drawCircle(col, (if (b.hot) 4.dp else 3.dp).toPx(), p)
        }
        // This phone at the centre: the brand's ink with an orange core.
        drawCircle(c.surface, 9.dp.toPx(), center)
        drawCircle(c.ink, 7.dp.toPx(), center)
        drawCircle(c.accent, 2.5.dp.toPx(), center)
    }
}
