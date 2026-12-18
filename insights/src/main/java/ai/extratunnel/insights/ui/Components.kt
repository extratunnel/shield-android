// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.ui

import ai.extratunnel.insights.R
import ai.extratunnel.insights.charts.Slice
import ai.extratunnel.insights.charts.Sparkline
import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/** Card surface: radius 16, white on paper, hairline border and a very soft shadow (light only). */
@Composable
fun Modifier.insightsCard(radius: Dp = 16.dp): Modifier {
    val c = ix
    val shape = RoundedCornerShape(radius)
    val base = if (c.isDark) this else this.shadow(2.dp, shape, ambientColor = Color(0x140F0F10), spotColor = Color(0x140F0F10))
    return base.clip(shape).background(c.surface).border(1.dp, c.line, shape)
}

/**
 * The KaDeep card anatomy: title (15/500), one muted subtitle line, the chart, and an optional footer stat.
 * One idea per card.
 */
@Composable
fun ChartCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = ix
    Column(modifier.fillMaxWidth().insightsCard().padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(title, style = InsightsType.card, color = c.ink)
                if (subtitle != null) Text(subtitle, style = InsightsType.tiny, color = c.muted, modifier = Modifier.padding(top = 2.dp))
            }
            trailing?.invoke()
        }
        Spacer(Modifier.height(14.dp))
        content()
        if (footer != null) {
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(1.dp).background(c.line))
            Text(footer, style = InsightsType.label, color = c.muted, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
fun SectionHeader(eyebrow: String, title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    val c = ix
    Row(modifier.fillMaxWidth().padding(top = 28.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(eyebrow, style = InsightsType.eyebrow, color = c.orange)
            Text(title, style = InsightsType.title, color = c.ink, modifier = Modifier.padding(top = 2.dp))
        }
        trailing?.invoke()
    }
}

/** Segmented chips, e.g. 24h / 7d / 30d. */
@Composable
fun <T> Chips(options: List<T>, selected: T, onSelect: (T) -> Unit, label: (T) -> String, modifier: Modifier = Modifier) {
    val c = ix
    Row(modifier.clip(RoundedCornerShape(50)).background(c.surface2).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { o ->
            val on = o == selected
            val bg = animateColorAsState(if (on) c.ink else Color.Transparent, label = "chip").value
            Text(
                label(o), style = InsightsType.tiny.copy(fontWeight = FontWeight.SemiBold), color = if (on) c.bg else c.muted,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).clickable { onSelect(o) }.padding(horizontal = 11.dp, vertical = 5.dp),
            )
        }
    }
}

/** Horizontal scroller of section names that jumps to a section. The current one is an ink pill. */
@Composable
fun SectionTabs(names: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = ix
    Row(modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEachIndexed { i, n ->
            val on = i == selected
            Text(
                n, style = InsightsType.label, color = if (on) c.bg else c.ink,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) c.ink else Color.Transparent)
                    .border(1.dp, if (on) c.ink else c.line2, RoundedCornerShape(50)).clickable { onSelect(i) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/**
 * The site's icon tile: a rounded square in ink with the glyph in the background colour.
 * [needsYou] turns it orange with a white glyph; [ok] adds the small green dot at the top right.
 */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 32.dp, needsYou: Boolean = false, ok: Boolean = false, soft: Boolean = false) {
    val c = ix
    Box(modifier.size(size)) {
        val fill = when { needsYou -> c.orange; soft -> c.surface2; else -> c.ink }
        val glyph = when { needsYou -> Color.White; soft -> c.ink; else -> c.bg }
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(size * 0.25f)).background(fill), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = glyph, modifier = Modifier.size(size * 0.56f))
        }
        if (ok) Box(Modifier.align(Alignment.TopEnd).padding(top = 0.dp).size(8.dp).clip(CircleShape).background(c.surface).padding(1.5.dp).clip(CircleShape).background(c.green))
    }
}

/** "▲ 12%" chip: orange when the change is bad, ink when it is good. */
@Composable
fun DeltaChip(delta: Float, goodWhenUp: Boolean, modifier: Modifier = Modifier, suffix: String = "") {
    val c = ix
    val up = delta >= 0f
    val good = up == goodWhenUp
    val col = if (good) c.ink else c.orange
    val pctText = abs(delta * 100).let { if (it >= 999f) "999+" else it.roundToInt().toString() }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text((if (up) "▲ " else "▼ ") + pctText + "%", style = InsightsType.tiny.copy(fontWeight = FontWeight.SemiBold), color = col,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (good) c.surface2 else c.orangeSoft).padding(horizontal = 7.dp, vertical = 2.dp))
        if (suffix.isNotEmpty()) Text(suffix, style = InsightsType.tiny, color = c.muted, modifier = Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * KaDeep stat card: icon tile and label, a big number, a delta chip and a mini sparkline.
 * [goodWhenUp] decides whether a rise is ink (good) or orange (worse).
 */
@Composable
fun KpiTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    delta: Float? = null,
    goodWhenUp: Boolean = true,
    spark: List<Float> = emptyList(),
    accent: Color = ix.ink,
    icon: ImageVector? = null,
    needsYou: Boolean = false,
    hint: String? = null,
    deltaSuffix: String = "",
) {
    val c = ix
    Column(modifier.insightsCard().padding(horizontal = 14.dp, vertical = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) IconTile(icon, size = 28.dp, needsYou = needsYou, soft = !needsYou)
            Text(label, style = InsightsType.tiny, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = if (icon != null) 9.dp else 0.dp))
        }
        Text(value, style = InsightsType.big, color = c.ink, maxLines = 1, modifier = Modifier.padding(top = 10.dp))
        Row(Modifier.padding(top = 6.dp).height(20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (delta != null && delta.isFinite()) DeltaChip(delta, goodWhenUp, suffix = deltaSuffix)
            else if (hint != null) Text(hint, style = InsightsType.tiny, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (spark.size > 1) Sparkline(spark, Modifier.padding(top = 8.dp), color = accent, height = 30.dp)
    }
}

/** Colour key for a chart, only where direct labels will not fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Legend(items: List<Slice>, modifier: Modifier = Modifier, valueFmt: ((Float) -> String)? = null) {
    val c = ix
    FlowRow(modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(s.color))
                Text(s.label + (valueFmt?.let { " " + it(s.value) } ?: ""), style = InsightsType.tiny, color = c.muted, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** A table-style key: swatch, label, value and share. Reads better than a legend under donuts. */
@Composable
fun ValueRows(items: List<Slice>, modifier: Modifier = Modifier, valueFmt: (Float) -> String) {
    val c = ix
    val total = items.sumOf { it.value.toDouble() }.toFloat().takeIf { it > 0f } ?: 1f
    Column(modifier.fillMaxWidth().padding(top = 8.dp)) {
        items.forEach { s ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(s.color))
                Text(s.label, style = InsightsType.label, color = c.ink, modifier = Modifier.padding(start = 9.dp).weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(valueFmt(s.value), style = InsightsType.label.copy(fontWeight = FontWeight.SemiBold), color = c.ink)
                Text("${(100 * s.value / total).roundToInt()}%", style = InsightsType.tiny, color = c.muted, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
            }
        }
    }
}

enum class Mark { TICK, CROSS, PARTIAL, UNKNOWN }

private val InkFixed = Color(0xFF0F0F10)

/**
 * Tick (ink check on white, with a hairline ring), cross (orange), partial (amber) or unknown (grey dot).
 * Drawn, so no icon font is needed.
 */
@Composable
fun StatusMark(mark: Mark, modifier: Modifier = Modifier, size: Dp = 18.dp, ring: Color? = null) {
    val c = ix
    val bg = when (mark) { Mark.TICK -> Color.White; Mark.CROSS -> c.orange; Mark.PARTIAL -> c.amber; Mark.UNKNOWN -> c.surface2 }
    val fg = when (mark) { Mark.TICK -> InkFixed; Mark.UNKNOWN -> c.muted; else -> Color.White }
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2
        if (ring != null) drawCircle(ring, r)
        val inner = r - (if (ring != null) 1.5.dp.toPx() else 0f)
        drawCircle(bg, inner)
        if (mark == Mark.TICK || mark == Mark.UNKNOWN) drawCircle(Color(0x2E0F0F10), inner - 0.5f, style = Stroke(1f))
        val s = Stroke(r * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = this.size.width; val h = this.size.height
        when (mark) {
            Mark.TICK -> drawPath(Path().apply { moveTo(w * 0.3f, h * 0.52f); lineTo(w * 0.44f, h * 0.66f); lineTo(w * 0.71f, h * 0.37f) }, fg, style = s)
            Mark.CROSS -> {
                drawLine(fg, Offset(w * 0.35f, h * 0.35f), Offset(w * 0.65f, h * 0.65f), s.width, StrokeCap.Round)
                drawLine(fg, Offset(w * 0.65f, h * 0.35f), Offset(w * 0.35f, h * 0.65f), s.width, StrokeCap.Round)
            }
            Mark.PARTIAL -> drawLine(fg, Offset(w * 0.33f, h * 0.5f), Offset(w * 0.67f, h * 0.5f), s.width, StrokeCap.Round)
            Mark.UNKNOWN -> drawCircle(fg, r * 0.16f)
        }
    }
}

private fun flagRes(key: String): Int? = when (key.lowercase()) {
    "eu" -> R.drawable.insights_flag_eu; "gb" -> R.drawable.insights_flag_gb; "us", "us-ca" -> R.drawable.insights_flag_us
    "ca" -> R.drawable.insights_flag_ca; "br" -> R.drawable.insights_flag_br; "ae" -> R.drawable.insights_flag_ae
    "in" -> R.drawable.insights_flag_in; "cn" -> R.drawable.insights_flag_cn; "sg" -> R.drawable.insights_flag_sg
    "jp" -> R.drawable.insights_flag_jp; "au" -> R.drawable.insights_flag_au
    else -> null
}

/** Circle flag for a law's jurisdiction; "global" draws the site's globe icon, "global-card" a card, both on an ink tile. */
@Composable
fun CircleFlag(key: String, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    val c = ix
    val res = flagRes(key)
    Box(modifier.size(size).clip(CircleShape).background(if (res == null) c.ink else c.surface2), contentAlignment = Alignment.Center) {
        if (res != null) {
            Image(painterResource(res), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (key.equals("us-ca", true)) {
                Text("CA", style = InsightsType.tiny.copy(fontSize = (size.value * 0.3f).coerceAtLeast(9f).sp, fontWeight = FontWeight.SemiBold, lineHeight = (size.value * 0.34f).sp),
                    color = Color.White,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xD90F0F10)).padding(bottom = 1.dp),
                    textAlign = TextAlign.Center)
            }
        } else {
            Icon(if (key == "global-card") CardIcon else InsightsIcons.globe,
                contentDescription = null, tint = c.bg, modifier = Modifier.size(size * 0.6f))
        }
    }
}

/** Payment card, drawn in the site's icon style. */
internal val CardIcon: ImageVector by lazy {
    val b = ImageVector.Builder("card", 24.dp, 24.dp, 24f, 24f)
    listOf("M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", "M3 10h18M7 15h4").forEach { d ->
        b.addPath(androidx.compose.ui.graphics.vector.addPathNodes(d), stroke = androidx.compose.ui.graphics.SolidColor(Color.Black), strokeLineWidth = 1.7f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }
    b.build()
}

/** A thin bar split by share, e.g. ready / partial / not ready. */
@Composable
fun SplitBar(parts: List<Slice>, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val c = ix
    val total = parts.sumOf { it.value.toDouble() }.toFloat().takeIf { it > 0f } ?: 1f
    Row(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(c.surface2), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        parts.filter { it.value > 0f }.forEach { p -> Box(Modifier.weight(p.value / total).fillMaxSize().clip(RoundedCornerShape(50)).background(p.color)) }
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, dot: Color? = null) {
    val c = ix
    Row(modifier.clip(RoundedCornerShape(50)).border(1.dp, c.line2, RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) Box(Modifier.padding(end = 6.dp).size(7.dp).clip(CircleShape).background(dot))
        Text(text, style = InsightsType.tiny.copy(fontWeight = FontWeight.SemiBold), color = color)
    }
}

/** Primary action: the site's orange pill with white text. */
@Composable
fun FixButton(text: String = "Fix", onClick: () -> Unit) {
    val c = ix
    Text(text, style = InsightsType.label.copy(fontWeight = FontWeight.SemiBold), color = Color.White,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(c.orange).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp))
}
