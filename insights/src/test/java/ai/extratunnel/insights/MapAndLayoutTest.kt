// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights

import ai.extratunnel.insights.charts.downsample
import ai.extratunnel.insights.charts.niceMax
import ai.extratunnel.insights.charts.squarify
import ai.extratunnel.insights.map.WorldData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MapAndLayoutTest {
    @Test fun worldAssetParses() {
        val w = WorldData.parse(File("src/main/assets/world110m.txt").readText())
        assertTrue(w.countries.size > 150)
        listOf("US", "GB", "FR", "DE", "IN", "CN", "BR", "AU", "JP", "CA", "AE", "NO").forEach { assertNotNull(it, w.byIso[it]) }
        assertTrue(w.countries.all { it.dots.isNotEmpty() && it.dots.size % 2 == 0 })
        val p = w.project(0f, w.latTop, 360f, 100f)
        assertEquals(180f, p.x, 0.01f); assertEquals(0f, p.y, 0.01f)
    }

    @Test fun squarifyFillsTheBoxExactly() {
        val vals = listOf(50f, 20f, 12f, 8f, 6f, 4f)
        val rects = squarify(vals, 0f, 0f, 300f, 200f)
        assertEquals(vals.size, rects.size)
        assertEquals(300f * 200f, rects.sumOf { (it.w * it.h).toDouble() }.toFloat(), 1f)
        rects.zip(vals).forEach { (r, v) -> assertEquals(v / 100f * 60000f, r.w * r.h, 1f) }
    }

    @Test fun niceMaxAndDownsample() {
        assertEquals(100f, niceMax(87f), 0f)
        assertEquals(250f, niceMax(210f), 0f)
        assertEquals(1f, niceMax(0f), 0f)
        val d = downsample(List(1000) { it.toFloat() }, 100)
        assertEquals(100, d.size)
        assertEquals(4.5f, d.first(), 0.001f)
    }
}
