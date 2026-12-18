// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The brand mark: two brackets in ink and the orange square between them (website/public/assets/mark.svg). */
@Composable
fun Mark(size: Dp, modifier: Modifier = Modifier, ink: Color = Et.c.ink, square: Color = Et.c.accent) {
    Canvas(modifier.size(size)) {
        val u = this.size.width / 32f
        val p = Path().apply {
            moveTo(12 * u, 7.5f * u); lineTo(6 * u, 7.5f * u); lineTo(6 * u, 24.5f * u); lineTo(12 * u, 24.5f * u)
            moveTo(20 * u, 7.5f * u); lineTo(26 * u, 7.5f * u); lineTo(26 * u, 24.5f * u); lineTo(20 * u, 24.5f * u)
        }
        drawPath(p, ink, style = Stroke(width = 3 * u, join = StrokeJoin.Miter, cap = StrokeCap.Butt))
        drawRect(square, topLeft = Offset(13 * u, 13 * u), size = Size(6 * u, 6 * u))
    }
}

@Composable
fun Brand(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Mark(24.dp)
        Spacer(Modifier.width(8.dp))
        Text("ExtraTunnel", style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp))
    }
}

/** A surface card with the hairline border every ExtraTunnel surface uses. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    color: Color = Et.c.surface,
    border: Color = Et.c.line,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    var m = modifier.fillMaxWidth().clip(shape).background(color).border(1.dp, border, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

/** The big switch: 84 x 48 like the Mac panel, the knob orange while off (the brand) and white on green when on. */
@Composable
fun BigSwitch(on: Boolean, busy: Boolean, enabled: Boolean = true, label: String, onToggle: (Boolean) -> Unit) {
    val c = Et.c
    // The site's hero toggle: an ink track with a paper knob and an orange dot when on; grey track, white knob when off.
    val track by animateColorAsState(if (on) (if (busy) c.ink.copy(alpha = .55f) else c.ink) else c.off, tween(300), label = "track")
    val knobColor by animateColorAsState(if (on) c.bg else Color.White, tween(300), label = "knob")
    val x by animateFloatAsState(if (on) 1f else 0f, tween(340, easing = FastOutSlowInEasing), label = "x")
    val spin = rememberInfiniteTransition(label = "spin")
    val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(800, easing = LinearEasing)), label = "angle")
    Box(
        Modifier
            .size(width = 88.dp, height = 50.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(track)
            .alpha(if (enabled) 1f else .5f)
            .clickable(
                enabled = enabled, role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() }, indication = null,
            ) { onToggle(!on) }
            .semantics {
                contentDescription = label
                stateDescription = if (on) "On" else "Off"
                toggleableState = ToggleableState(on)
            },
    ) {
        Box(
            Modifier
                .padding(4.dp)
                .padding(start = (38 * x).dp)
                .size(42.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(knobColor),
            contentAlignment = Alignment.Center,
        ) {
            if (!busy) Box(Modifier.size(14.dp).alpha(x).clip(CircleShape).background(c.accent))
            if (busy) {
                Canvas(Modifier.size(20.dp).rotate(angle)) {
                    drawArc(Color.Black.copy(alpha = .14f), 0f, 360f, false, style = Stroke(2.5.dp.toPx()))
                    drawArc(Color.Black.copy(alpha = .6f), -90f, 90f, false, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Et.c
    Box(
        modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (enabled) c.accent else c.off)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Color.White else c.muted, textAlign = TextAlign.Center)
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Et.c
    Box(
        modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(c.surface2)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) c.ink else c.dim, textAlign = TextAlign.Center)
    }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, color: Color = Et.c.muted, onClick: () -> Unit) {
    Box(
        modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(99.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp), color = color)
    }
}

@Composable
fun Dot(color: Color, size: Dp = 7.dp, hollow: Boolean = false, pulse: Boolean = false) {
    val t = rememberInfiniteTransition(label = "beat")
    val a by t.animateFloat(1f, if (pulse) .3f else 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "a")
    Canvas(Modifier.size(size)) {
        if (hollow) drawCircle(color, radius = this.size.minDimension / 2 - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
        else drawCircle(color.copy(alpha = color.alpha * a))
    }
}

/** A number and what it counts, like the Mac panel's tiles. */
@Composable
fun Stat(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Et.c.surface)
            .border(1.dp, Et.c.line, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(value, color = color, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, letterSpacing = (-0.04).sp),
            maxLines = 1)
        Text(label, color = Et.c.muted, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun StatRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** A plain note; `warn` makes it the orange "needs you" kind. */
@Composable
fun Note(text: String, warn: Boolean = false, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    val c = Et.c
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (warn) c.rawBg else c.surface)
            .border(1.dp, if (warn) Color.Transparent else c.line, shape)
            .then(if (onAction != null) Modifier.clickable(onClick = onAction) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(text, color = if (warn) c.raw else c.muted, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp, lineHeight = 19.sp))
        if (action != null) {
            Spacer(Modifier.height(6.dp))
            Text(action, color = c.ink, style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.5.sp))
        }
    }
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Et.c.dim, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal),
            modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, color = Et.c.muted, style = MaterialTheme.typography.labelSmall)
    }
}

/** A row with a dot, a name and a short state on the right ("Browsers · Sealed"). */
@Composable
fun StateRow(dot: Color, name: String, state: String, stateColor: Color = Et.c.muted, hollow: Boolean = false, detail: String? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(dot, hollow = hollow)
            Spacer(Modifier.width(10.dp))
            Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            Text(state, color = stateColor, style = MaterialTheme.typography.bodySmall)
        }
        if (detail != null) {
            Text(detail, color = Et.c.dim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 17.dp, top = 2.dp))
        }
    }
}
