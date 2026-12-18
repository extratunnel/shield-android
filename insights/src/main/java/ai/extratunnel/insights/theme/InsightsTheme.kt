// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.theme

import ai.extratunnel.insights.R
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Brand colours from brand/APP_DESIGN.md: white, black and one orange. Nothing else carries meaning,
 * except a small green "ok" dot ([green], dots and ticks only, never fills or charts) and [amber], which is
 * used only for the compliance "partial" state.
 *
 * Charts use ink + orange + greys: [series] gives the order.
 */
@Immutable
data class InsightsColors(
    val isDark: Boolean,
    /** Page background (warm paper / neutral black). */
    val bg: Color,
    /** Cards. */
    val surface: Color,
    /** Insets, chips, tracks. */
    val surface2: Color,
    /** Text, icon tiles, primary chart series. */
    val ink: Color,
    /** Secondary text. */
    val muted: Color,
    /** De-emphasised marks (third chart series, inactive things). Not for body text. */
    val dim: Color,
    /** Gridlines. */
    val grid: Color,
    /** Hairlines (card borders, dividers). */
    val line: Color,
    /** A slightly stronger hairline. */
    val line2: Color,
    val tipBg: Color,
    val tipInk: Color,
    /** Fourth chart series. */
    val dim2: Color,
    /** Orange soft fill, for "needs you" chips and rows. */
    val orangeSoft: Color,
    val orange: Color = Color(0xFFFF5A1F),
    val orangePressed: Color = Color(0xFFE8480F),
    /** Small "ok" dots and ticks only. */
    val green: Color,
    /** Compliance "partial" only. */
    val amber: Color = Color(0xFFF2A516),
) {
    /** Categorical order: orange, ink, the two greys, then orange at 45 %. */
    /** Light orange for a secondary "needs you" mark (flagged, other). Solid, so it stays peach on black. */
    val peach: Color get() = Color(0xFFFFAD8A)

    val series: List<Color> get() = listOf(orange, ink, dim, dim2, peach)

    /** Heatmap ramp: surface-2 -> orange. */
    fun heat(t: Float): Color = lerpColor(surface2, orange, t.coerceIn(0f, 1f))

    /** Single-hue ramp, for calendars: surface-2 -> [to]. */
    fun ramp(t: Float, to: Color = orange): Color = lerpColor(surface2, to, t.coerceIn(0f, 1f))

    /** Ink means fine, orange means needs you. */
    fun goodBad(good: Boolean): Color = if (good) ink else orange
}

fun lerpColor(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t,
)

val DarkInsightsColors = InsightsColors(
    isDark = true,
    bg = Color(0xFF0A0A0A), surface = Color(0xFF141414), surface2 = Color(0xFF1E1E1E),
    ink = Color(0xFFF5F4F0), muted = Color(0xFFA1A1A8), dim = Color(0xFF6B6B70), grid = Color(0xFF2A2A2A),
    line = Color(0x1AFFFFFF), line2 = Color(0x2EFFFFFF),
    tipBg = Color(0xFFF5F4F0), tipInk = Color(0xFF0F0F10),
    dim2 = Color(0xFF3A3A3A), orangeSoft = Color(0x29FF5A1F), green = Color(0xFF2FC48A),
)

val LightInsightsColors = InsightsColors(
    isDark = false,
    bg = Color(0xFFF7F5F0), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFEFECE5),
    ink = Color(0xFF0F0F10), muted = Color(0xFF5E5E66), dim = Color(0xFF9A9A9F), grid = Color(0xFFE6E2DA),
    line = Color(0x1A0F0F10), line2 = Color(0x2E0F0F10),
    tipBg = Color(0xFF0F0F10), tipInk = Color(0xFFF7F5F0),
    dim2 = Color(0xFFC9C6BE), orangeSoft = Color(0xFFFFE9DF), green = Color(0xFF0F9D63),
)

/** Inter (SIL Open Font License 1.1, rsms/inter 4.1; licence in assets/licenses/Inter-OFL.txt). Also used by the app. */
val InterSans = FontFamily(
    Font(R.font.insights_inter_400, FontWeight.Normal),
    Font(R.font.insights_inter_500, FontWeight.Medium),
    Font(R.font.insights_inter_600, FontWeight.SemiBold),
)

/** The older name, kept so existing call sites read the same. */
val GeneralSans = InterSans

/** Type scale. Nothing below 12sp. Headlines at 500 with tight tracking, as on the site. */
object InsightsType {
    val hero = TextStyle(fontFamily = GeneralSans, fontWeight = FontWeight.SemiBold, fontSize = 56.sp, lineHeight = 56.sp, letterSpacing = (-2.2).sp)
    val big = TextStyle(fontFamily = GeneralSans, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 32.sp, letterSpacing = (-1.05).sp)
    val title = TextStyle(fontFamily = GeneralSans, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.66).sp)
    /** Card titles: 15 / 500. */
    val card = TextStyle(fontFamily = GeneralSans, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.15).sp)
    val body = TextStyle(fontFamily = GeneralSans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp)
    val label = TextStyle(fontFamily = GeneralSans, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp)
    /** Axis labels, keys and small print: 12sp, the floor. */
    val tiny = TextStyle(fontFamily = GeneralSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 15.sp)
    /** Sentence-case kicker above section titles (orange on the site). */
    val eyebrow = TextStyle(fontFamily = GeneralSans, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 16.sp)
}

val LocalInsightsColors = staticCompositionLocalOf { LightInsightsColors }

/** True inside [InsightsTheme]; lets shared composables (like LiveRadar) theme themselves when used alone. */
val LocalInsightsThemed = staticCompositionLocalOf { false }

/** Shorthand for the current palette inside Insights composables. */
val ix: InsightsColors
    @Composable get() = LocalInsightsColors.current

/** True when the person turned animations off (Settings > Accessibility > Remove animations). */
@Composable
fun rememberReducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

/** Wrap any Insights chart in this when using it outside [ai.extratunnel.insights.ui.InsightsScreen]. Light is the default look. */
@Composable
fun InsightsTheme(dark: Boolean, content: @Composable () -> Unit) {
    val c = if (dark) DarkInsightsColors else LightInsightsColors
    val scheme = if (dark) {
        darkColorScheme(primary = c.orange, onPrimary = Color.White, secondary = c.ink, background = c.bg, surface = c.surface,
            surfaceContainerLow = c.surface, surfaceContainer = c.surface, surfaceContainerHigh = c.surface2,
            onSurface = c.ink, onBackground = c.ink, onSurfaceVariant = c.muted, outline = c.line2, outlineVariant = c.line)
    } else {
        lightColorScheme(primary = c.orange, onPrimary = Color.White, secondary = c.ink, background = c.bg, surface = c.surface,
            surfaceContainerLow = c.surface, surfaceContainer = c.surface, surfaceContainerHigh = c.surface2,
            onSurface = c.ink, onBackground = c.ink, onSurfaceVariant = c.muted, outline = c.line2, outlineVariant = c.line)
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalInsightsColors provides c, LocalInsightsThemed provides true, content = content)
    }
}
