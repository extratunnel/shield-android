// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The website's line icons (the svg files in brand/icons, from site/build.py): 24 grid, stroke 1.7, round caps and joins.
 * Copied here as ImageVectors so :insights has no dependency on the app module. Tint them with Icon/Image.
 * Arc flags are written out in full ("0 0 1", not "001"): Compose's path parser needs the spaces.
 * [apps], [wifi], [radar] and [battery] are not on the site yet; they are drawn in exactly the same style.
 */
object InsightsIcons {
    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun rect(x: Float, y: Float, w: Float, h: Float, rx: Float) =
        "M${x + rx} ${y}h${w - 2 * rx}a$rx $rx 0 0 1 $rx ${rx}v${h - 2 * rx}a$rx $rx 0 0 1 ${-rx} ${rx}h${-(w - 2 * rx)}a$rx $rx 0 0 1 ${-rx} ${-rx}v${-(h - 2 * rx)}a$rx $rx 0 0 1 $rx ${-rx}z"

    private fun icon(name: String, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        paths.forEach { d ->
            b.addPath(addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
        return b.build()
    }

    val shield by lazy { icon("shield", "M12 3l7 3v6c0 4.4-3 7.8-7 9-4-1.2-7-4.6-7-9V6z", "M9 12l2 2 4-4") }
    val shieldAi by lazy { icon("shieldai", "M12 3l7 3v6c0 4.4-3 7.8-7 9-4-1.2-7-4.6-7-9V6z", "M12 8l1 2.5 2.5 1-2.5 1L12 15l-1-2.5L8.5 11.5 11 10.5z") }
    val phone by lazy { icon("phone", rect(6f, 2f, 12f, 20f, 3f), "M11 18h2") }
    val chat by lazy { icon("chat", "M21 12a8 8 0 0 1-11.6 7.1L4 21l1.9-5.4A8 8 0 1 1 21 12z") }
    val globe by lazy { icon("globe", circle(12f, 12f, 9f), "M3 12h18M12 3c2.5 2.6 3.7 5.6 3.7 9s-1.2 6.4-3.7 9c-2.5-2.6-3.7-5.6-3.7-9S9.5 5.6 12 3z") }
    val bot by lazy { icon("bot", rect(4f, 8f, 16f, 12f, 3f), "M12 4v4M9 13v1M15 13v1M2 13v3M22 13v3") }
    val alert by lazy { icon("alert", "M12 3L2 20h20z", "M12 10v4M12 17h.01") }
    val check by lazy { icon("check", "M5 12.5l4.5 4.5L19 7.5") }
    val x by lazy { icon("x", "M6 6l12 12M18 6L6 18") }
    val lock by lazy { icon("lock", rect(5f, 11f, 14f, 10f, 2f), "M8 11V8a4 4 0 0 1 8 0v3") }
    val key by lazy { icon("key", circle(8f, 15f, 4f), "M11 12l9-9M17 6l3 3M15 8l2 2") }
    val eye by lazy { icon("eye", "M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z", circle(12f, 12f, 3f)) }
    val clock by lazy { icon("clock", circle(12f, 12f, 9f), "M12 7v5l3 2") }
    val chart by lazy { icon("chart", "M4 20V10M10 20V4M16 20v-7M22 20H2") }
    val cpu by lazy { icon("cpu", rect(6f, 6f, 12f, 12f, 2f), "M10 10h4v4h-4zM9 2v4M15 2v4M9 18v4M15 18v4M2 9h4M2 15h4M18 9h4M18 15h4") }
    val fingerprint by lazy { icon("fingerprint", "M12 11v3a8 8 0 0 1-1.5 4.5M8 7.5A5 5 0 0 1 17 11v1M6.5 11A5.5 5.5 0 0 1 7 9M17 15a14 14 0 0 1-1 4M8 14a10 10 0 0 1-1.2 4M4 7a10 10 0 0 1 16 0") }
    val law by lazy { icon("law", "M14 3l7 7-3 3-7-7zM10 7l-7 7 3 3 7-7M7 21h10") }
    val map by lazy { icon("map", "M9 4L3 6v14l6-2 6 2 6-2V4l-6 2z", "M9 4v14M15 6v14") }
    val bolt by lazy { icon("bolt", "M13 2L4 14h7l-1 8 9-12h-7z") }
    val link by lazy { icon("link", "M10 14a5 5 0 0 0 7 0l3-3a5 5 0 0 0-7-7l-1 1M14 10a5 5 0 0 0-7 0l-3 3a5 5 0 0 0 7 7l1-1") }
    val mail by lazy { icon("mail", rect(3f, 5f, 18f, 14f, 2f), "M3 7l9 6 9-6") }
    val spark by lazy { icon("spark", "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8zM19 17l.8 2.2L22 20l-2.2.8L19 23l-.8-2.2L16 20l2.2-.8z") }
    val search by lazy { icon("search", circle(11f, 11f, 7f), "M20 20l-4-4") }
    val layers by lazy { icon("layers", "M12 3l9 5-9 5-9-5z", "M3 13l9 5 9-5") }
    val laptop by lazy { icon("laptop", rect(4f, 4f, 16f, 11f, 1.5f), "M2 19h20") }
    val server by lazy { icon("server", rect(3f, 4f, 18f, 7f, 2f), rect(3f, 13f, 18f, 7f, 2f), "M7 7.5h.01M7 16.5h.01") }
    val usb by lazy { icon("usb", rect(7f, 9f, 10f, 13f, 2f), "M9 9V3h6v6M10 5.5h.01M14 5.5h.01") }
    val gear by lazy { icon("gear", circle(12f, 12f, 3f), "M12 2v3M12 19v3M4.2 4.2l2.1 2.1M17.7 17.7l2.1 2.1M2 12h3M19 12h3M4.2 19.8l2.1-2.1M17.7 6.3l2.1-2.1") }

    // Drawn in the site's style (not on the site yet).
    val apps by lazy { icon("apps", rect(4f, 4f, 7f, 7f, 2f), rect(13f, 4f, 7f, 7f, 2f), rect(4f, 13f, 7f, 7f, 2f), rect(13f, 13f, 7f, 7f, 2f)) }
    val wifi by lazy { icon("wifi", "M2.5 9a14 14 0 0 1 19 0M5.5 12.3a9.5 9.5 0 0 1 13 0M8.6 15.5a5 5 0 0 1 6.8 0M12 19h.01") }
    val radar by lazy { icon("radar", circle(12f, 12f, 9f), circle(12f, 12f, 5f), "M12 12l6.4-6.4M12 12h.01") }
    val back by lazy { icon("back", "M19 12H5M11 6l-6 6 6 6") }
    val chevron by lazy { icon("chevron", "M9 6l6 6-6 6") }
    val battery by lazy { icon("battery", rect(3f, 7f, 16f, 10f, 2f), "M22 11v2M7 10v4M10.5 10v4") }
}
