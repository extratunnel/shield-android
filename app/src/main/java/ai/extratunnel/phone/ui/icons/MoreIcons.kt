// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Glyphs the site's icon set doesn't have yet, drawn in exactly its style (24 grid, 1.7 stroke, round caps and
 * joins, no fills). To share them with the desktop app and the site, copy them as SVG files into brand/icons and rerun
 * scripts/gen_icons.py; then these move into EtIcons.
 */
object MoreIcons {
    /** Two overlapping sheets. */
    val Copy: ImageVector by lazy { glyph("copy", "M 10 8 H 18 A 2 2 0 0 1 20 10 V 19 A 2 2 0 0 1 18 21 H 10 A 2 2 0 0 1 8 19 V 10 A 2 2 0 0 1 10 8 z", "M 16 8 V 5 a 2 2 0 0 0 -2 -2 H 6 a 2 2 0 0 0 -2 2 v 9 a 2 2 0 0 0 2 2 h 2") }
    /** A SIM card with its chip. */
    val Sim: ImageVector by lazy { glyph("sim", "M 7 2 h 7.5 L 19 6.5 V 20 a 2 2 0 0 1 -2 2 H 7 a 2 2 0 0 1 -2 -2 V 4 a 2 2 0 0 1 2 -2 z", "M 9 11 h 6 v 7 H 9 z M 12 11 v 7 M 9 14.5 h 6") }
    /** A sealed text: lines with a lock. */
    val Seal: ImageVector by lazy { glyph("seal", "M 4 6 h 12 M 4 10 h 8 M 4 14 h 5", "M 14 15 H 20 A 1.5 1.5 0 0 1 21.5 16.5 V 20 A 1.5 1.5 0 0 1 20 21.5 H 14 A 1.5 1.5 0 0 1 12.5 20 V 16.5 A 1.5 1.5 0 0 1 14 15 z", "M 15 15 v -1.5 a 2 2 0 0 1 4 0 V 15") }
    /** Text with an arrow back: put the real details back in. */
    val Restore: ImageVector by lazy { glyph("restore", "M 4 6 h 12 M 4 10 h 8 M 4 14 h 5", "M 21 18 h -7 M 16.5 15.5 L 14 18 l 2.5 2.5") }
}

private fun glyph(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach {
            addPath(addPathNodes(it), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
    }.build()
