// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.defaults

import ai.extratunnel.phone.R
import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.core.ThemeChoice
import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * brand/APP_DESIGN.md, as tokens: warm paper, white cards, ink, one orange, and a small green "ok" dot.
 * Dark is neutral black. No blue, no gradients. Kept here so the browser, messages and phone apps look right
 * whichever version of the main app's theme is in place.
 */
@Immutable
data class DPal(
    val dark: Boolean,
    val bg: Color, val surface: Color, val surface2: Color,
    val ink: Color, val muted: Color, val dim: Color, val line: Color,
    val orange: Color = Color(0xFFFF5A1F), val orangePressed: Color = Color(0xFFE8480F), val orangeSoft: Color,
    val green: Color,
)

val DLight = DPal(
    dark = false, bg = Color(0xFFF7F5F0), surface = Color.White, surface2 = Color(0xFFEFECE5),
    ink = Color(0xFF0F0F10), muted = Color(0xFF5E5E66), dim = Color(0xFFE6E2DA), line = Color(0xFF0F0F10).copy(alpha = .10f),
    orangeSoft = Color(0xFFFFE9DF), green = Color(0xFF0F9D63),
)

val DDark = DPal(
    dark = true, bg = Color(0xFF0A0A0A), surface = Color(0xFF141414), surface2 = Color(0xFF1E1E1E),
    ink = Color(0xFFF5F4F0), muted = Color(0xFFA1A1A8), dim = Color(0xFF2A2A2A), line = Color.White.copy(alpha = .10f),
    orangeSoft = Color(0xFFFF5A1F).copy(alpha = .16f), green = Color(0xFF2FC48A),
)

val LocalD = staticCompositionLocalOf { DLight }

object D {
    val c: DPal @Composable get() = LocalD.current
}

/** Inter, the app's typeface (see ui/Theme.kt). */
val DSans = ai.extratunnel.phone.ui.EtSans

@Composable
fun wantsDark(): Boolean {
    val choice = Engine.state.collectAsState().value.theme
    return when (choice) {
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.DARK -> true
        ThemeChoice.LIGHT -> false
    }
}

/** The theme for the browser, messages and phone activities. [forceDark] is for the in-call screen. */
@Composable
fun DefaultsTheme(forceDark: Boolean = false, content: @Composable () -> Unit) {
    val p = if (forceDark || wantsDark()) DDark else DLight
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            val ctl = WindowCompat.getInsetsController(w, view)
            ctl.isAppearanceLightStatusBars = !p.dark
            ctl.isAppearanceLightNavigationBars = !p.dark
        }
    }
    val scheme = if (p.dark) darkColorScheme(
        primary = p.ink, onPrimary = p.bg, secondary = p.orange, onSecondary = Color.White, background = p.bg, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink, surfaceVariant = p.surface2, onSurfaceVariant = p.muted, outline = p.line,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface2, surfaceContainerLow = p.surface, error = p.orange,
        surfaceContainerHighest = p.surface2, surfaceContainerLowest = p.surface,
    ) else lightColorScheme(
        primary = p.ink, onPrimary = p.bg, secondary = p.orange, onSecondary = Color.White, background = p.bg, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink, surfaceVariant = p.surface2, onSurfaceVariant = p.muted, outline = p.line,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface2, surfaceContainerLow = p.surface, error = p.orange,
        surfaceContainerHighest = p.surface2, surfaceContainerLowest = p.surface,
    )
    val base = TextStyle(fontFamily = DSans, color = p.ink)
    val type = Typography(
        headlineMedium = base.copy(fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.03).em),
        headlineSmall = base.copy(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.025).em),
        titleLarge = base.copy(fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.02).em),
        titleMedium = base.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
        titleSmall = base.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
        bodyLarge = base.copy(fontSize = 16.sp, lineHeight = 23.sp),
        bodyMedium = base.copy(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = base.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
        labelLarge = base.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
        labelMedium = base.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
        labelSmall = base.copy(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
    )
    CompositionLocalProvider(LocalD provides p) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}

/** Inside the main app: take light or dark from whatever MaterialTheme is in place. */
@Composable
fun WithDPalette(content: @Composable () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    CompositionLocalProvider(LocalD provides if (dark) DDark else DLight, content = content)
}

// ---- pieces ----------------------------------------------------------------------------------------------------

/** The site's icon tile: a rounded ink square with the glyph in paper colour; orange when it needs you. */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 40.dp, needsYou: Boolean = false, ok: Boolean = false) {
    val c = D.c
    Box(modifier.size(size)) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(if (needsYou) c.orange else c.ink),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (needsYou) Color.White else c.bg, modifier = Modifier.size(size * .5f))
        }
        if (ok) GreenDot(Modifier.align(Alignment.TopEnd).offset(3.dp, (-3).dp), ring = true)
    }
}

@Composable
fun GreenDot(modifier: Modifier = Modifier, size: Dp = 9.dp, ring: Boolean = false) {
    val c = D.c
    Box(
        modifier.size(size + if (ring) 4.dp else 0.dp).clip(CircleShape)
            .background(if (ring) c.bg else Color.Transparent).padding(if (ring) 2.dp else 0.dp)
            .clip(CircleShape).background(c.green),
    )
}

enum class PillKind { PRIMARY, SECONDARY, DARK, ON_ORANGE }

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: PillKind = PillKind.PRIMARY,
    icon: ImageVector? = null,
    compact: Boolean = false,
) {
    val c = D.c
    val (bg, fg, border) = when (kind) {
        PillKind.PRIMARY -> Triple(c.orange, Color.White, null)
        PillKind.SECONDARY -> Triple(Color.Transparent, c.ink, BorderStroke(1.dp, c.line.copy(alpha = if (c.dark) .22f else .2f)))
        PillKind.DARK -> Triple(c.ink, c.bg, null)
        PillKind.ON_ORANGE -> Triple(Color.White, c.orange, null)
    }
    Row(
        modifier.heightIn(min = if (compact) 36.dp else 48.dp).clip(CircleShape).background(bg)
            .then(if (border != null) Modifier.border(border, CircleShape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 14.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun FilterChipD(text: String, selected: Boolean, onClick: () -> Unit, count: Int? = null, alert: Boolean = false) {
    val c = D.c
    Row(
        Modifier.heightIn(min = 36.dp).clip(CircleShape)
            .background(if (selected) c.ink else c.surface)
            .border(1.dp, if (selected) Color.Transparent else c.line, CircleShape)
            .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = if (selected) c.bg else c.ink, style = MaterialTheme.typography.labelLarge)
        if (count != null && count > 0) {
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.clip(CircleShape).background(if (alert) c.orange else if (selected) c.bg.copy(alpha = .2f) else c.surface2)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text("$count", color = if (alert) Color.White else if (selected) c.bg else c.ink, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

enum class VerdictKind { VERIFIED, UNKNOWN, SCAM }

@Composable
fun VerdictChip(kind: VerdictKind, label: String = defaultLabel(kind), modifier: Modifier = Modifier, onDark: Boolean = false) {
    val c = D.c
    val bg = when (kind) {
        VerdictKind.SCAM -> c.orange
        VerdictKind.VERIFIED -> if (onDark) Color.White.copy(alpha = .1f) else c.surface
        VerdictKind.UNKNOWN -> if (onDark) Color.White.copy(alpha = .1f) else c.surface2
    }
    val fg = if (kind == VerdictKind.SCAM) Color.White else if (onDark) Color.White else c.ink
    Row(
        modifier.clip(CircleShape).background(bg)
            .then(if (kind == VerdictKind.VERIFIED && !onDark) Modifier.border(1.dp, c.line, CircleShape) else Modifier)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (kind) {
            VerdictKind.VERIFIED -> { GreenDot(size = 7.dp); Spacer(Modifier.width(6.dp)) }
            VerdictKind.SCAM -> { Icon(Glyphs.Alert, null, tint = Color.White, modifier = Modifier.size(13.dp)); Spacer(Modifier.width(5.dp)) }
            VerdictKind.UNKNOWN -> {}
        }
        Text(label, color = fg, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

fun defaultLabel(k: VerdictKind) = when (k) {
    VerdictKind.VERIFIED -> "Verified"
    VerdictKind.UNKNOWN -> "Unknown"
    VerdictKind.SCAM -> "Likely scam"
}

@Composable
fun DCard(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(16.dp), content: @Composable ColumnScope.() -> Unit) {
    val c = D.c
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth()
            .then(if (!c.dark) Modifier.shadow(1.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x14000000)) else Modifier)
            .clip(shape).background(c.surface).border(1.dp, c.line, shape).padding(padding),
        content = content,
    )
}

@Composable
fun RoundIcon(icon: ImageVector, desc: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = D.c.ink, bg: Color = Color.Transparent, size: Dp = 48.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(bg).clickable(role = Role.Button, onClickLabel = desc, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = tint, modifier = Modifier.size(22.dp)) }
}

/** A round avatar: the first letter on surface-2, or an orange alert tile for a scam sender. */
@Composable
fun Avatar(name: String?, modifier: Modifier = Modifier, size: Dp = 44.dp, scam: Boolean = false, dark: Boolean = false) {
    val c = D.c
    val letter = name?.trim()?.firstOrNull { it.isLetter() }?.uppercaseChar()
    Box(
        modifier.size(size).clip(CircleShape).background(if (scam) c.orange else if (dark) Color.White.copy(alpha = .1f) else c.surface2),
        contentAlignment = Alignment.Center,
    ) {
        when {
            scam -> Icon(Glyphs.Alert, null, tint = Color.White, modifier = Modifier.size(size * .45f))
            letter != null -> Text(letter.toString(), color = if (dark) Color.White else c.ink, fontFamily = DSans, fontWeight = FontWeight.Medium, fontSize = (size.value * .4f).sp)
            else -> Icon(Glyphs.User, null, tint = if (dark) Color.White else c.muted, modifier = Modifier.size(size * .5f))
        }
    }
}

@Composable
fun DTopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val c = D.c
    Row(
        modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) RoundIcon(Glyphs.Back, "Back", onBack) else Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

/** The orange "needs you" banner, or a calm one on surface-2. */
@Composable
fun Banner(title: String, body: String?, modifier: Modifier = Modifier, orange: Boolean = true, icon: ImageVector = Glyphs.Alert, actions: (@Composable RowScope.() -> Unit)? = null) {
    val c = D.c
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (orange) c.orangeSoft else c.surface2).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            IconTile(icon, size = 32.dp, needsYou = orange)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink)
                if (body != null) Text(body, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (actions != null) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(D.c.line))

// ---- time ------------------------------------------------------------------------------------------------------

/** "14:05" today, "Mon" this week, "12 Dec" this year, else "12/12/25". */
fun shortTime(ts: Long, now: Long = System.currentTimeMillis()): String {
    if (ts <= 0) return ""
    val a = Calendar.getInstance().apply { timeInMillis = ts }
    val b = Calendar.getInstance().apply { timeInMillis = now }
    val sameDay = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    val pattern = when {
        sameDay -> "HH:mm"
        now - ts < 6 * 86_400_000L -> "EEE"
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) -> "d MMM"
        else -> "d/M/yy"
    }
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ts))
}

fun clock(seconds: Long): String = if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    else "%02d:%02d".format(seconds / 60, seconds % 60)
