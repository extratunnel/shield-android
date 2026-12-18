// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
// Generated from brand/icons/*.svg (24px line icons, stroke 1.7, round caps and joins). Do not edit by hand:
// add or change the SVG in brand/icons, then run scripts/defaults/gen_glyphs.py (see its header).
package ai.extratunnel.phone.defaults

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The website's line icons as Compose vectors, for the browser, messages and phone apps. */
object Glyphs {
    private fun glyph(name: String, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        for (d in paths) b.addPath(
            pathData = addPathNodes(d), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
        return b.build()
    }

    val Handset: ImageVector by lazy { glyph("handset", "M5 3.5h3.3l1.8 4.6 -2.3 1.5a11.5 11.5 0 0 0 5.6 5.6l1.5 -2.3 4.6 1.8V18a2.5 2.5 0 0 1 -2.5 2.5C10 20.5 3.5 14 3.5 6A2.5 2.5 0 0 1 5 3.5z") }
    val CallEnd: ImageVector by lazy { glyph("callend", "M2.5 14.2c5.6 -5 13.4 -5 19 0l-1.8 2.9 -4 -1.2 -.5 -2.8a11.6 11.6 0 0 0 -6.4 0l-.5 2.8 -4 1.2z") }
    val Dialpad: ImageVector by lazy { glyph("dialpad", "M4.7 4.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", "M10.7 4.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", "M16.7 4.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", "M4.7 10a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", "M10.7 10a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", "M16.7 10a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", "M4.7 15.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", "M10.7 15.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", "M16.7 15.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", "M10.7 21a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z") }
    val Sms: ImageVector by lazy { glyph("sms", "M5 4h14a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2h-8l-5 4v-4H5a2 2 0 0 1 -2 -2V6a2 2 0 0 1 2 -2z", "M7.5 8.5h9M7.5 12h5.5") }
    val Browser: ImageVector by lazy { glyph("browser", "M5.5 4h13a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-11a2.5 2.5 0 0 1 2.5 -2.5z", "M3 9h18M6.5 6.5h.01M9.5 6.5h.01") }
    val Tabs: ImageVector by lazy { glyph("tabs", "M10 7.5h8a2.5 2.5 0 0 1 2.5 2.5v8a2.5 2.5 0 0 1 -2.5 2.5h-8a2.5 2.5 0 0 1 -2.5 -2.5v-8a2.5 2.5 0 0 1 2.5 -2.5z", "M4 16V6.5A2.5 2.5 0 0 1 6.5 4H16") }
    val Incognito: ImageVector by lazy { glyph("incognito", "M2.5 11.5h19M6 11.5l1.6 -5.6a1 1 0 0 1 1.3 -.7L12 6.3l3.1 -1.1a1 1 0 0 1 1.3 .7l1.6 5.6M10 17h4", "M5 17a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z", "M14 17a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z") }
    val MicOff: ImageVector by lazy { glyph("micoff", "M9 9V6a3 3 0 0 1 6 0v5M15 14a3 3 0 0 1 -5.6 .5M5 11a7 7 0 0 0 11.6 5.3M19 11c0 .8 -.1 1.5 -.4 2.2M12 18v3M4 4l16 16") }
    val Mic: ImageVector by lazy { glyph("mic", "M12 3h0a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3h0a3 3 0 0 1 -3 -3v-5a3 3 0 0 1 3 -3z", "M5 11a7 7 0 0 0 14 0M12 18v3") }
    val Volume: ImageVector by lazy { glyph("volume", "M4 9.5h3.5L12 5v14l-4.5 -4.5H4z", "M15.5 9a4.2 4.2 0 0 1 0 6M18.2 6.3a8 8 0 0 1 0 11.4") }
    val Pause: ImageVector by lazy { glyph("pause", "M9 6v12M15 6v12") }
    val Block: ImageVector by lazy { glyph("block", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z", "M5.6 5.6l12.8 12.8") }
    val Download: ImageVector by lazy { glyph("download", "M12 4v11M7 10l5 5 5 -5M5 20h14") }
    val Refresh: ImageVector by lazy { glyph("refresh", "M20 12a8 8 0 1 1 -2.3 -5.7L20 8.5M20 4v4.5h-4.5") }
    val Plus: ImageVector by lazy { glyph("plus", "M12 5v14M5 12h14") }
    val More: ImageVector by lazy { glyph("more", "M11 5.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z", "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z", "M11 18.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z") }
    val Backspace: ImageVector by lazy { glyph("backspace", "M9 5h10a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2H9l-6 -7z", "M12 9.5l5 5M17 9.5l-5 5") }
    val Send: ImageVector by lazy { glyph("send", "M4 12l16 -8 -6 16 -2.5 -6.5z", "M11.5 13.5L20 4") }
    val Back: ImageVector by lazy { glyph("back", "M19 12H5M11 6l-6 6 6 6") }
    val User: ImageVector by lazy { glyph("user", "M8.2 8a3.8 3.8 0 1 0 7.6 0a3.8 3.8 0 1 0 -7.6 0z", "M4.5 20c.8 -3.8 3.8 -6.2 7.5 -6.2s6.7 2.4 7.5 6.2") }
    val Users: ImageVector by lazy { glyph("users", "M5.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0z", "M2.5 20c.6 -3.6 3.2 -6 6.5 -6s5.9 2.4 6.5 6M16 4.6a3.5 3.5 0 0 1 0 6.8M18 14.3c2 .8 3.2 2.9 3.5 5.7") }
    val Inbox: ImageVector by lazy { glyph("inbox", "M3 13h5l1.5 3h5l1.5 -3h5", "M5.6 5h12.8L21 13v5a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2v-5z") }
    val CallIn: ImageVector by lazy { glyph("callin", "M17 7L7 17M7 9v8h8") }
    val CallOut: ImageVector by lazy { glyph("callout", "M7 17L17 7M9 7h8v8") }
    val Home: ImageVector by lazy { glyph("home", "M4 11l8 -7 8 7v8a1 1 0 0 1 -1 1h-4.5v-6h-5v6H5a1 1 0 0 1 -1 -1z") }
    val Otp: ImageVector by lazy { glyph("otp", "M5.5 7h13a2.5 2.5 0 0 1 2.5 2.5v5a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-5a2.5 2.5 0 0 1 2.5 -2.5z", "M7 12h.01M10.3 12h.01M13.6 12h.01M17 12h.01") }
    val X: ImageVector by lazy { glyph("x", "M6 6l12 12M18 6L6 18") }
    val Check: ImageVector by lazy { glyph("check", "M5 12.5l4.5 4.5L19 7.5") }
    val Search: ImageVector by lazy { glyph("search", "M4 11a7 7 0 1 0 14 0a7 7 0 1 0 -14 0z", "M20 20l-4 -4") }
    val Lock: ImageVector by lazy { glyph("lock", "M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2z", "M8 11V8a4 4 0 0 1 8 0v3") }
    val Globe: ImageVector by lazy { glyph("globe", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z", "M3 12h18M12 3c2.5 2.6 3.7 5.6 3.7 9s-1.2 6.4 -3.7 9c-2.5 -2.6 -3.7 -5.6 -3.7 -9S9.5 5.6 12 3z") }
    val Shield: ImageVector by lazy { glyph("shield", "M12 3l7 3v6c0 4.4 -3 7.8 -7 9 -4 -1.2 -7 -4.6 -7 -9V6z", "M9 12l2 2 4 -4") }
    val Alert: ImageVector by lazy { glyph("alert", "M12 3L2 20h20z", "M12 10v4M12 17h.01") }
    val Link: ImageVector by lazy { glyph("link", "M10 14a5 5 0 0 0 7 0l3 -3a5 5 0 0 0 -7 -7l-1 1M14 10a5 5 0 0 0 -7 0l-3 3a5 5 0 0 0 7 7l1 -1") }
    val Eye: ImageVector by lazy { glyph("eye", "M2 12s3.6 -7 10 -7 10 7 10 7 -3.6 7 -10 7S2 12 2 12z", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z") }
    val Clock: ImageVector by lazy { glyph("clock", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z", "M12 7v5l3 2") }
    val Image: ImageVector by lazy { glyph("image", "M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2z", "M7 10a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z", "M21 16l-5 -5 -9 9") }
    val Gear: ImageVector by lazy { glyph("gear", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z", "M12 2v3M12 19v3M4.2 4.2l2.1 2.1M17.7 17.7l2.1 2.1M2 12h3M19 12h3M4.2 19.8l2.1 -2.1M17.7 6.3l2.1 -2.1") }
    val Arrow: ImageVector by lazy { glyph("arrow", "M5 12h14M13 6l6 6 -6 6") }
    val Chevron: ImageVector by lazy { glyph("chevron", "M9 6l6 6 -6 6") }
    val Key: ImageVector by lazy { glyph("key", "M4 15a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z", "M11 12l9 -9M17 6l3 3M15 8l2 2") }
    val Trash: ImageVector by lazy { glyph("trash", "M4 7h16M9 7V4h6v3M6 7l1 13h10l1 -13") }
    val Flag: ImageVector by lazy { glyph("flag", "M5 21V4M5 4h11l-2 4 2 4H5") }
    val External: ImageVector by lazy { glyph("external", "M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1 -1 1H5a1 1 0 0 1 -1 -1V7a1 1 0 0 1 1 -1h5") }
    val Info: ImageVector by lazy { glyph("info", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z", "M12 11v5M12 8h.01") }
    val Undo: ImageVector by lazy { glyph("undo", "M9 14L4 9l5 -5", "M4 9h10a6 6 0 0 1 0 12h-3") }
}
