// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.kit

import ai.extratunnel.phone.shield.CheckState
import ai.extratunnel.phone.shield.ShieldId
import ai.extratunnel.phone.shield.Verdict
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.EtEase
import ai.extratunnel.phone.ui.Mark
import ai.extratunnel.phone.ui.icons.EtIcons
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// ---- icons -----------------------------------------------------------------------------------------------------

/** Each shield's glyph, from the website's icon set (brand/icons). */
fun ShieldId.icon(): ImageVector = when (this) {
    ShieldId.CALLS -> EtIcons.Call
    ShieldId.MESSAGES -> EtIcons.Sms
    ShieldId.NOTIFS -> EtIcons.Bell
    ShieldId.LINKS -> EtIcons.Qr
    ShieldId.APPS -> EtIcons.Apps
    ShieldId.DEVICE -> EtIcons.Phone
    ShieldId.WIFI -> EtIcons.Wifi
    ShieldId.DNS -> EtIcons.Filter
    ShieldId.IDENTITY -> EtIcons.Fingerprint
    ShieldId.AI -> EtIcons.Shieldai
    ShieldId.SECURE -> EtIcons.Lock
    ShieldId.FAMILY -> EtIcons.Users
}

/** A website line icon at [size], tinted. */
@Composable
fun EtIcon(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = Et.c.ink, size: Dp = 22.dp, contentDescription: String? = null) {
    Icon(icon, contentDescription, tint = tint, modifier = modifier.size(size))
}

enum class TileState { NORMAL, NEEDS_YOU, OFF }

/**
 * The site's icon tile: an ink rounded square with the glyph in paper colour. Orange when it needs you, a quiet
 * surface-2 tile when off. [dot] puts the small green "on" dot at the top-right, like the site's tool tiles.
 */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 40.dp, state: TileState = TileState.NORMAL, dot: Boolean = false) {
    val c = Et.c
    val fill by animateColorAsState(
        when (state) { TileState.NORMAL -> c.tile; TileState.NEEDS_YOU -> c.accent; TileState.OFF -> c.surface2 }, tween(250), label = "tile",
    )
    val glyph = when (state) { TileState.NORMAL -> c.onTile; TileState.NEEDS_YOU -> Color.White; TileState.OFF -> c.muted }
    Box(modifier.size(size)) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(size * .25f)).background(fill), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = glyph, modifier = Modifier.size(size * .5f))
        }
        if (dot) {
            val d = (size * .22f).coerceIn(7.dp, 11.dp)
            Box(Modifier.align(Alignment.TopEnd).offset(d * .35f, -d * .35f).size(d).clip(CircleShape).background(c.surface).padding(1.5.dp).clip(CircleShape).background(c.ok))
        }
    }
}

@Composable
fun stateColor(s: CheckState): Color = when (s) {
    CheckState.PASS -> Et.c.ok
    CheckState.FAIL -> Et.c.raw
    CheckState.UNKNOWN -> Et.c.dim
    CheckState.NOT_APPLICABLE -> Et.c.dim
}

fun stateIcon(s: CheckState): ImageVector = when (s) {
    CheckState.PASS -> EtIcons.Check
    CheckState.FAIL -> EtIcons.Alert
    CheckState.UNKNOWN -> EtIcons.Info
    CheckState.NOT_APPLICABLE -> EtIcons.Minus
}

/** Good is ink, anything that needs the person is orange. */
@Composable
fun verdictColor(v: Verdict): Color = when (v) {
    Verdict.PROTECTED, Verdict.LOOKS_GOOD -> Et.c.ink
    Verdict.NEEDS_YOU, Verdict.AT_RISK -> Et.c.accent
}

fun kindIcon(kind: String): ImageVector = when (kind) {
    "blocked" -> EtIcons.Block
    "flagged" -> EtIcons.Flag
    "sealed" -> EtIcons.Lock
    "scanned" -> EtIcons.Search
    "fixed" -> EtIcons.Check
    else -> EtIcons.Shield
}

// ---- press feel ------------------------------------------------------------------------------------------------

/** A tap with a soft press-in scale, no ripple: every card and tile uses it. */
@Composable
fun Modifier.pressable(enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) .975f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    return this.scale(s).clickable(src, null, enabled = enabled, role = role, onClick = onClick)
}

// ---- surfaces --------------------------------------------------------------------------------------------------

/** A card: radius 16, white on paper, a hairline and a very soft shadow (light); #141414 with a hairline (dark). */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(18.dp),
    color: Color = Et.c.surface,
    border: Color = Et.c.line,
    radius: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Et.c
    val shape = RoundedCornerShape(radius)
    var m = modifier
    if (onClick != null) m = m.pressable(onClick = onClick)
    if (!c.dark && color == c.surface) m = m.shadow(6.dp, shape, ambientColor = Color.Black.copy(alpha = .05f), spotColor = Color.Black.copy(alpha = .07f))
    m = m.clip(shape).background(color).border(1.dp, border, shape)
    Column(m.padding(padding), content = content)
}

/** A small rounded label. [dot] adds a status dot in front (green for ok, orange for needs you). */
@Composable
fun Pill(text: String, color: Color, bg: Color = Et.c.surface2, icon: ImageVector? = null, modifier: Modifier = Modifier, dot: Color? = null) {
    Row(
        modifier.clip(RoundedCornerShape(99.dp)).background(bg).padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) { Box(Modifier.size(7.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(6.dp)) }
        if (icon != null) { Icon(icon, null, tint = color, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(5.dp)) }
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
fun DemoBadge(modifier: Modifier = Modifier) =
    Text("Demo", color = Et.c.dim, style = MaterialTheme.typography.labelSmall, modifier = modifier)

/** The line across the top in demo mode: no screen ever passes sample data off as real. */
@Composable
fun DemoRibbon() {
    val c = Et.c
    Box(Modifier.fillMaxWidth().background(c.surface2).statusBarsPadding().padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(c.accent)); Spacer(Modifier.width(7.dp))
            Text("Demo mode · sample data", color = c.ink, style = MaterialTheme.typography.labelSmall)
        }
    }
}

// ---- the score ring --------------------------------------------------------------------------------------------

/**
 * The health score: a thick 270° gauge that draws in from zero, ink when healthy and orange under 60. The number sits
 * centred and big; the label goes under the ring, never cramped inside it.
 */
@Composable
fun ScoreRing(score: Int, verdict: Verdict, size: Dp = 220.dp, loading: Boolean = false, modifier: Modifier = Modifier, label: String? = null) {
    val c = Et.c
    val target = if (score < 60) c.accent else c.ink
    val col by animateColorAsState(target, tween(600), label = "ringColor")
    val anim = remember { Animatable(0f) }
    LaunchedEffect(score, loading) { if (!loading) anim.animateTo(score / 100f, tween(1300, easing = EtEase)) }
    val spin = rememberInfiniteTransition(label = "spin")
    val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "a")
    Column(modifier.semantics { contentDescription = "Health score $score of 100, ${verdict.label}" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = this.size.minDimension * .085f
                val r = this.size.minDimension / 2 - stroke / 2
                val tl = Offset(center.x - r, center.y - r)
                val sz = Size(r * 2, r * 2)
                drawArc(c.surface2, 135f, 270f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
                if (loading) {
                    rotate(angle) { drawArc(col, 0f, 70f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round)) }
                } else if (anim.value > 0f) {
                    drawArc(col, 135f, 270f * anim.value, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                // Fine ticks inside the ring, like an instrument dial.
                val r1 = r - stroke * 1.15f
                for (i in 0..54) {
                    val a = Math.toRadians(135.0 + i * 270.0 / 54)
                    val long = i % 9 == 0
                    val r2 = r1 - stroke * (if (long) .45f else .25f)
                    drawLine(c.line2, Offset(center.x + (r1 * cos(a)).toFloat(), center.y + (r1 * sin(a)).toFloat()),
                        Offset(center.x + (r2 * cos(a)).toFloat(), center.y + (r2 * sin(a)).toFloat()), 1.dp.toPx(), StrokeCap.Round)
                }
            }
            Text(
                if (loading) "–" else "${(anim.value * 100).toInt()}",
                style = MaterialTheme.typography.displayLarge.copy(fontSize = (size.value * .30f).sp, lineHeight = (size.value * .30f).sp, fontWeight = FontWeight.Medium),
                color = c.ink,
            )
        }
        if (label != null) {
            Text(label, color = c.muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.offset(y = -(size * .1f)))
        }
    }
}

/** A small ring for tiles and cards: value 0..1. */
@Composable
fun MiniRing(value: Float, color: Color, size: Dp = 36.dp, stroke: Dp = 4.dp, label: String? = null) {
    val v by animateFloatAsState(value.coerceIn(0f, 1f), tween(900, easing = EtEase), label = "mini")
    val track = Et.c.surface2
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            drawArc(track, -90f, 360f, false, Offset(s / 2, s / 2), Size(this.size.width - s, this.size.height - s), style = Stroke(s))
            drawArc(color, -90f, 360f * v, false, Offset(s / 2, s / 2), Size(this.size.width - s, this.size.height - s), style = Stroke(s, cap = StrokeCap.Round))
        }
        if (label != null) Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = if (size >= 48.dp) 13.sp else 12.sp), color = Et.c.ink)
    }
}

// ---- charts ----------------------------------------------------------------------------------------------------

/** A smooth line with a flat, faint fill under it and a dot on the last value. */
@Composable
fun Sparkline(values: List<Float>, color: Color, modifier: Modifier = Modifier, min: Float? = null, max: Float? = null, dots: Boolean = false) {
    val prog = remember { Animatable(0f) }
    LaunchedEffect(values) { prog.snapTo(0f); prog.animateTo(1f, tween(1000, easing = EtEase)) }
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val lo = min ?: (values.minOrNull() ?: 0f)
        val hi = max ?: (values.maxOrNull() ?: 1f)
        val span = (hi - lo).takeIf { it > 0f } ?: 1f
        val pad = 6.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        val pts = values.mapIndexed { i, v ->
            Offset(pad + if (values.size == 1) w else w * i / (values.size - 1), pad + h - h * ((v - lo) / span))
        }
        val line = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) {
                val a = pts[i - 1]; val b = pts[i]
                val mx = (a.x + b.x) / 2
                cubicTo(mx, a.y, mx, b.y, b.x, b.y)
            }
        }
        val clipW = pad + w * prog.value
        clipRect(right = clipW + pad) {
            val fill = Path().apply { addPath(line); lineTo(pts.last().x, size.height); lineTo(pts.first().x, size.height); close() }
            drawPath(fill, color.copy(alpha = .08f))
            drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            if (dots) pts.forEach { drawCircle(color.copy(alpha = .35f), 2.5.dp.toPx(), it) }
        }
        if (prog.value >= .99f) {
            drawCircle(color.copy(alpha = .18f), 7.dp.toPx(), pts.last())
            drawCircle(color, 3.5.dp.toPx(), pts.last())
        }
    }
}

/** Vertical bars, one per value, rounded at the top; the last bar is solid. */
@Composable
fun Bars(values: List<Float>, color: Color, modifier: Modifier = Modifier, highlightLast: Boolean = true, rest: Color? = null) {
    val prog = remember { Animatable(0f) }
    val restCol = rest ?: Et.c.surface3
    LaunchedEffect(values) { prog.snapTo(0f); prog.animateTo(1f, tween(900, easing = EtEase)) }
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val hi = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val gap = 8.dp.toPx()
        val bw = (size.width - gap * (values.size - 1)) / values.size
        values.forEachIndexed { i, v ->
            val bh = (size.height * (v / hi) * prog.value).coerceAtLeast(3.dp.toPx())
            val x = i * (bw + gap)
            drawRoundRect(
                if (highlightLast && i == values.lastIndex) color else if (v > 0f) color.copy(alpha = .55f) else restCol,
                Offset(x, size.height - bh), Size(bw, bh), CornerRadius(min(bw / 2, 5.dp.toPx())),
            )
        }
    }
}

/** A horizontal meter, e.g. storage used. */
@Composable
fun Meter(value: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val v by animateFloatAsState(value.coerceIn(0f, 1f), tween(900, easing = EtEase), label = "meter")
    val track = Et.c.surface2
    Canvas(modifier.fillMaxWidth().height(height)) {
        drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
        drawRoundRect(color, size = Size(size.width * v, size.height), cornerRadius = CornerRadius(size.height / 2))
    }
}

// ---- controls --------------------------------------------------------------------------------------------------

/** The site's toggle: a black track with an orange dot on the knob when on; a quiet grey track when off. Haptic tick. */
@Composable
fun EtSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true, label: String = "") {
    val c = Et.c
    val haptic = LocalHapticFeedback.current
    val track by animateColorAsState(if (checked) c.ink else c.off, tween(220), label = "track")
    val x by animateFloatAsState(if (checked) 1f else 0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "x")
    // A 48dp-tall touch target around the 30dp switch.
    Box(
        Modifier
            .size(width = 60.dp, height = 48.dp)
            .alpha(if (enabled) 1f else .45f)
            .clickable(enabled = enabled, role = Role.Switch, interactionSource = remember { MutableInteractionSource() }, indication = null) {
                haptic.performHapticFeedback(if (!checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                onChange(!checked)
            }
            .semantics { contentDescription = label; stateDescription = if (checked) "On" else "Off" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width = 52.dp, height = 30.dp).clip(RoundedCornerShape(99.dp)).background(track)) {
            Box(
                Modifier.padding(3.dp).padding(start = (22 * x).dp).size(24.dp).clip(CircleShape)
                    .background(if (checked) c.bg else Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(9.dp).alpha(x).clip(CircleShape).background(c.accent))
            }
        }
    }
}

enum class ButtonKind { PRIMARY, SECONDARY, DARK }

/** A pill button: orange (primary, site .btn-o), hairline outline (secondary, .btn-g) or ink (dark, .btn-d). 52dp tall. */
@Composable
fun EtButton(
    text: String,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PRIMARY,
    icon: ImageVector? = null,
    trailingArrow: Boolean = false,
    enabled: Boolean = true,
    busy: Boolean = false,
    height: Dp = 52.dp,
    onClick: () -> Unit,
) {
    val c = Et.c
    val haptic = LocalHapticFeedback.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val bg = when {
        !enabled -> if (kind == ButtonKind.SECONDARY) Color.Transparent else c.off
        kind == ButtonKind.PRIMARY -> if (pressed) c.accentPressed else c.accent
        kind == ButtonKind.DARK -> c.ink
        else -> if (pressed) c.surface2 else Color.Transparent
    }
    val fg = when {
        !enabled -> c.muted
        kind == ButtonKind.PRIMARY -> Color.White
        kind == ButtonKind.DARK -> c.bg
        else -> c.ink
    }
    val s by animateFloatAsState(if (pressed) .98f else 1f, tween(120), label = "btn")
    Row(
        modifier
            .heightIn(min = height)
            .scale(s)
            .clip(RoundedCornerShape(99.dp))
            .background(bg)
            .then(if (kind == ButtonKind.SECONDARY) Modifier.border(1.dp, c.line2, RoundedCornerShape(99.dp)) else Modifier)
            .clickable(src, null, enabled = enabled && !busy, role = Role.Button) { haptic.performHapticFeedback(HapticFeedbackType.ContextClick); onClick() }
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (busy) {
            Spinner(fg, 18.dp)
        } else {
            if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(9.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp), color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (trailingArrow) { Spacer(Modifier.width(8.dp)); Icon(EtIcons.Arrow, null, tint = fg, modifier = Modifier.size(18.dp)) }
        }
    }
}

/** The primary action: an orange pill. Kept as the screens' old name; [color] is ignored unless it asks for ink. */
@Composable
fun BigButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = Et.c.accent,
    @Suppress("UNUSED_PARAMETER") textColor: Color = Color.White,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) = EtButton(text, modifier, if (color == Et.c.ink) ButtonKind.DARK else ButtonKind.PRIMARY, icon, enabled = enabled, busy = busy, onClick = onClick)

/** The secondary action: a hairline outline pill, 48dp. */
@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, @Suppress("UNUSED_PARAMETER") color: Color = Et.c.ink, onClick: () -> Unit) =
    EtButton(text, modifier, ButtonKind.SECONDARY, icon, height = 48.dp, onClick = onClick)

@Composable
fun Spinner(color: Color, size: Dp = 20.dp) {
    val t = rememberInfiniteTransition(label = "sp")
    val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(800, easing = LinearEasing)), label = "a")
    Canvas(Modifier.size(size)) {
        drawArc(color.copy(alpha = .2f), 0f, 360f, false, style = Stroke(2.dp.toPx()))
        drawArc(color, a, 100f, false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** A shimmering placeholder block in surface-2 while something loads. */
@Composable
fun Skeleton(modifier: Modifier = Modifier, radius: Dp = 12.dp) {
    val c = Et.c
    val t = rememberInfiniteTransition(label = "sk")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "x")
    val hi = if (c.dark) Color.White.copy(alpha = .06f) else Color.White.copy(alpha = .7f)
    Box(modifier.clip(RoundedCornerShape(radius)).drawBehind {
        drawRect(c.surface2)
        drawRect(Brush.linearGradient(listOf(Color.Transparent, hi, Color.Transparent),
            start = Offset(size.width * x, 0f), end = Offset(size.width * (x + .6f), size.height)))
    })
}

// ---- text helpers ----------------------------------------------------------------------------------------------

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: String? = null, onTrailing: (() -> Unit)? = null) {
    val c = Et.c
    Row(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Row(
                (if (onTrailing != null) Modifier.clip(RoundedCornerShape(99.dp)).clickable(onClick = onTrailing) else Modifier)
                    .defaultMinSize(minHeight = 40.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(trailing, color = if (onTrailing != null) c.ink else c.muted, style = MaterialTheme.typography.labelLarge)
                if (onTrailing != null) { Spacer(Modifier.width(2.dp)); EtIcon(EtIcons.Chevron, tint = c.muted, size = 16.dp) }
            }
        }
    }
}

@Composable
fun BigNumber(value: String, label: String, color: Color = Et.c.ink, modifier: Modifier = Modifier, align: Alignment.Horizontal = Alignment.Start) {
    Column(modifier, horizontalAlignment = align) {
        Text(value, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal), color = Et.c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A row of two to four numbers in one card, split by hairlines. */
@Composable
fun StatsRow(vararg stats: Triple<String, String, Color>) {
    Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            stats.forEachIndexed { i, (v, l, col) ->
                // A zero is never an alarm: orange only for a real count.
                BigNumber(v, l, if (v.trim() == "0") Et.c.ink else col, Modifier.weight(1f))
                if (i < stats.lastIndex) Box(Modifier.padding(horizontal = 10.dp).width(1.dp).height(40.dp).background(Et.c.line))
            }
        }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                EtIcon(EtIcons.Back, contentDescription = "Back")
            }
        } else Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

@Composable
fun BrandRow(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Mark(28.dp)
        Spacer(Modifier.width(6.dp))
        Text("ExtraTunnel", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp))
    }
}

/** A row in a list of checks: state mark, title, a few words, and a Fix pill when it fails. 56dp tall. */
@Composable
fun CheckRow(title: String, detail: String, state: CheckState, onClick: (() -> Unit)? = null) {
    val c = Et.c
    val col = stateColor(state)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (onClick != null) Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(if (state == CheckState.FAIL) c.rawBg else c.surface2), contentAlignment = Alignment.Center) {
            Icon(stateIcon(state), null, tint = col, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) Text(detail, color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (onClick != null && state == CheckState.FAIL) { Spacer(Modifier.width(8.dp)); Pill("Fix", Color.White, c.accent) }
    }
}

@Composable
fun Centered(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) =
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center, content = content)

/**
 * A designed empty state: a little group of icon tiles (the middle one solid, its neighbours quiet) and one line.
 */
@Composable
fun EmptyState(icons: List<ImageVector>, text: String, modifier: Modifier = Modifier) {
    val c = Et.c
    Column(modifier.fillMaxWidth().padding(vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val list = if (icons.size >= 3) icons.take(3) else listOf(EtIcons.Shield) + icons.take(1) + listOf(EtIcons.Check)
            IconTile(list[0], size = 34.dp, state = TileState.OFF, modifier = Modifier.alpha(.8f))
            IconTile(list[1], size = 46.dp, dot = true)
            IconTile(list[2], size = 34.dp, state = TileState.OFF, modifier = Modifier.alpha(.8f))
        }
        Spacer(Modifier.height(12.dp))
        Text(text, color = c.muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp))
    }
}

@Composable
fun EmptyNote(icon: ImageVector, text: String, modifier: Modifier = Modifier) = EmptyState(listOf(icon), text, modifier)

/** A thin hairline between rows. */
@Composable
fun Hairline(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Et.c.line))

fun ago(ts: Long, now: Long = System.currentTimeMillis()): String {
    val s = (now - ts) / 1000
    return when {
        s < 45 -> "now"
        s < 3600 -> "${maxOf(1, s / 60)}m"
        s < 86400 -> "${s / 3600}h"
        s < 7 * 86400 -> "${s / 86400}d"
        else -> java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(ts))
    }
}

fun bytes(b: Long): String = when {
    b >= 1L shl 30 -> "%.1f GB".format(b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%.0f MB".format(b / (1L shl 20).toDouble())
    b >= 1L shl 10 -> "%.0f KB".format(b / (1L shl 10).toDouble())
    else -> "$b B"
}

/** A number that counts up to [target] whenever it changes. */
@Composable
fun countUp(target: Int): Int {
    val v by androidx.compose.animation.core.animateIntAsState(target, tween(900, easing = EtEase), label = "count")
    return v
}

/** A small pulsing dot: the "live" marker. */
@Composable
fun LiveDot(color: Color = Et.c.accent, size: Dp = 8.dp) {
    val t = rememberInfiniteTransition(label = "live")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "p")
    Canvas(Modifier.size(size * 2.2f)) {
        val r = size.toPx() / 2
        drawCircle(color.copy(alpha = (1f - p) * .35f), r + r * 1.2f * p)
        drawCircle(color, r)
    }
}
