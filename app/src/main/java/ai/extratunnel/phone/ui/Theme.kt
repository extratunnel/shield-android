// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui

import ai.extratunnel.phone.R
import ai.extratunnel.phone.core.ThemeChoice
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The app's tokens, from brand/APP_DESIGN.md and the live site: white, black and one orange. Nothing else carries
 * meaning except a small green "ok" dot. Light (warm paper) is the default; dark is neutral black, never navy.
 *
 * - ink: text, icon tiles, the score arc, primary chart series. "Sealed" and "protected" are ink too.
 * - accent (orange): primary buttons, "needs you", risk, the live/active state. [raw] is the same orange tuned for
 *   small text on paper; [rawBg] its soft fill.
 * - ok (green): dots and ticks only, never fills.
 * - amber: only the compliance "partial" state and the debug-build demo label.
 */
@Immutable
data class Palette(
    val dark: Boolean,
    val bg: Color, val surface: Color, val surface2: Color, val surface3: Color,
    val line: Color, val line2: Color,
    val ink: Color, val muted: Color, val dim: Color,
    val accent: Color, val accentPressed: Color, val rawBg: Color, val raw: Color,
    val ok: Color, val okBg: Color,
    val amber: Color,
    /** The switch track when off, and disabled buttons. */
    val off: Color,
    /** Icon tile fill and the glyph on it (ink tile with a paper glyph; inverted in dark). */
    val tile: Color, val onTile: Color,
    /** Grey series for charts with three or more lines. */
    val grey1: Color, val grey2: Color,
)

val LightPalette = Palette(
    dark = false,
    bg = Color(0xFFF7F5F0), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFEFECE5), surface3 = Color(0xFFE6E2DA),
    line = Color(0xFF0F0F10).copy(alpha = .10f), line2 = Color(0xFF0F0F10).copy(alpha = .18f),
    ink = Color(0xFF0F0F10), muted = Color(0xFF5E5E66), dim = Color(0xFF8C8C93),
    accent = Color(0xFFFF5A1F), accentPressed = Color(0xFFE8480F), rawBg = Color(0xFFFFE9DF), raw = Color(0xFFE8480F),
    ok = Color(0xFF0F9D63), okBg = Color(0xFFEFECE5),
    amber = Color(0xFFB87A00),
    off = Color(0xFFDCD8CF),
    tile = Color(0xFF0F0F10), onTile = Color(0xFFF7F5F0),
    grey1 = Color(0xFF9A9A9F), grey2 = Color(0xFFC9C6BE),
)

val DarkPalette = Palette(
    dark = true,
    bg = Color(0xFF0A0A0A), surface = Color(0xFF141414), surface2 = Color(0xFF1E1E1E), surface3 = Color(0xFF2A2A2A),
    line = Color.White.copy(alpha = .10f), line2 = Color.White.copy(alpha = .18f),
    ink = Color(0xFFF5F4F0), muted = Color(0xFFA1A1A8), dim = Color(0xFF6E6E74),
    accent = Color(0xFFFF5A1F), accentPressed = Color(0xFFE8480F), rawBg = Color(0xFFFF5A1F).copy(alpha = .16f), raw = Color(0xFFFF6A33),
    ok = Color(0xFF2FC48A), okBg = Color(0xFF1E1E1E),
    amber = Color(0xFFF2A516),
    off = Color(0xFF2E2E2E),
    tile = Color(0xFFF5F4F0), onTile = Color(0xFF0A0A0A),
    grey1 = Color(0xFF6B6B70), grey2 = Color(0xFF3A3A3A),
)

/** The site's easing, cubic-bezier(.2,.7,.2,1). */
val EtEase = CubicBezierEasing(.2f, .7f, .2f, 1f)

/**
 * The app's one typeface: Inter (SIL Open Font License 1.1, rsms/inter 4.1), bundled once in the :insights module
 * and shared here. Inter sets slightly wider than the website's General Sans, so the large sizes below are tracked
 * a little tighter than the site's values.
 */
val EtSans = FontFamily(
    Font(ai.extratunnel.insights.R.font.insights_inter_400, FontWeight.Normal),
    Font(ai.extratunnel.insights.R.font.insights_inter_500, FontWeight.Medium),
    Font(ai.extratunnel.insights.R.font.insights_inter_600, FontWeight.SemiBold),
)

/** Kept for the screens written against the older names. */
val GeneralSans = EtSans
val Switzer = EtSans

val LocalPalette = staticCompositionLocalOf { LightPalette }

object Et {
    val c: Palette @Composable get() = LocalPalette.current
}

@Composable
fun isDark(choice: ThemeChoice): Boolean = when (choice) {
    ThemeChoice.SYSTEM -> isSystemInDarkTheme()
    ThemeChoice.DARK -> true
    ThemeChoice.LIGHT -> false
}

@Composable
fun ExtraTunnelTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    val p = if (isDark(choice)) DarkPalette else LightPalette
    val scheme = if (p.dark) darkColorScheme(
        primary = p.ink, onPrimary = p.bg, secondary = p.accent, onSecondary = Color.White, background = p.bg, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink, surfaceVariant = p.surface2, onSurfaceVariant = p.muted, tertiary = p.accent,
        outline = p.line2, outlineVariant = p.line, error = p.accent, surfaceContainer = p.surface, surfaceContainerHigh = p.surface2,
        surfaceContainerLow = p.surface, surfaceContainerHighest = p.surface2, inverseSurface = p.ink, inverseOnSurface = p.bg,
    ) else lightColorScheme(
        primary = p.ink, onPrimary = p.bg, secondary = p.accent, onSecondary = Color.White, background = p.bg, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink, surfaceVariant = p.surface2, onSurfaceVariant = p.muted, tertiary = p.accent,
        outline = p.line2, outlineVariant = p.line, error = p.accent, surfaceContainer = p.surface, surfaceContainerHigh = p.surface2,
        surfaceContainerLow = p.surface, surfaceContainerHighest = p.surface2, inverseSurface = p.ink, inverseOnSurface = p.bg,
    )
    // Headlines at 500 with tight tracking (-0.03em), as on the site. Tabular figures everywhere numbers line up.
    val base = TextStyle(fontFamily = EtSans, color = p.ink, letterSpacing = (-0.008).em, fontFeatureSettings = "tnum")
    val type = Typography(
        displayLarge = base.copy(fontSize = 64.sp, lineHeight = 64.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.046).em),
        displayMedium = base.copy(fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.04).em),
        displaySmall = base.copy(fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.034).em),
        headlineMedium = base.copy(fontSize = 28.sp, lineHeight = 33.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.032).em),
        headlineSmall = base.copy(fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.025).em),
        titleLarge = base.copy(fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.02).em),
        titleMedium = base.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.01).em),
        titleSmall = base.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
        bodyLarge = base.copy(fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = base.copy(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = base.copy(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = base.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
        labelMedium = base.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
        labelSmall = base.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
