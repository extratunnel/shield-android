// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights

import ai.extratunnel.insights.compliance.LawControls
import ai.extratunnel.insights.map.PinLayout
import ai.extratunnel.insights.map.WorldData
import ai.extratunnel.insights.model.EventKind
import ai.extratunnel.insights.model.SampleData
import ai.extratunnel.insights.model.SecurityEvent
import ai.extratunnel.insights.model.Shield
import ai.extratunnel.insights.predict.Forecast
import ai.extratunnel.insights.ui.RadarSector
import ai.extratunnel.insights.ui.blipPolar
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PredictAndLayoutTest {

    @Test fun holtFollowsALinearTrendAndBandWidens() {
        val ys = List(30) { 10f + it * 2f }
        val f = Forecast.holt(ys, horizon = 7)
        assertEquals(7, f.ahead.size)
        // next value continues upward (damped, so a little under the straight line)
        assertTrue(f.ahead.first().value > ys.last())
        assertTrue(f.ahead.first().value < ys.last() + 4f)
        f.ahead.forEach { assertTrue(it.low <= it.value && it.value <= it.high) }
    }

    @Test fun holtBandWidensWithNoise() {
        val ys = List(30) { 20f + if (it % 2 == 0) 5f else -5f }
        val f = Forecast.holt(ys)
        val w1 = f.ahead.first().let { it.high - it.low }
        val w7 = f.ahead.last().let { it.high - it.low }
        assertTrue(w7 > w1)
        assertEquals(20f, f.ahead.last().value, 4f)
    }

    @Test fun holtClampsAndCopesWithTinyInput() {
        assertEquals(7, Forecast.holt(emptyList()).ahead.size)
        assertEquals(5f, Forecast.holt(listOf(5f)).ahead.first().value, 0f)
        val f = Forecast.holt(List(20) { 95f + it }, min = 0f, max = 100f)
        f.ahead.forEach { assertTrue(it.high <= 100f && it.low >= 0f) }
    }

    @Test fun linearRegressionIsExact() {
        val (m, b) = Forecast.linear(List(10) { 3f * it + 1f })
        assertEquals(3f, m, 1e-4f); assertEquals(1f, b, 1e-4f)
    }

    @Test fun nextThreatsAddUpAndRankByRate() {
        val d = SampleData.generate(7, nowMillis = 1_765_000_000_000L)
        val odds = Forecast.nextThreats(d.events, d.nowMillis)
        assertTrue(odds.size >= 3)
        assertEquals(1f, odds.sumOf { it.share.toDouble() }.toFloat(), 1e-3f)
        assertTrue(odds.zipWithNext().all { (a, b) -> a.perDay >= b.perDay })
        odds.forEach { assertTrue(it.chanceToday in 0f..1f) }
    }

    @Test fun blipsLandInTheirSectorAndNewestNearTheCentre() {
        val now = 1_765_000_000_000L
        Shield.entries.forEach { s ->
            val e = SecurityEvent(now - 3_600_000L * 5, s, EventKind.BLOCKED)
            val (a, r) = blipPolar(e, now, 86_400_000L)
            val sector = RadarSector.of(s).ordinal
            assertTrue("$s angle $a", a >= sector * 60f && a < sector * 60f + 60f)
            assertTrue(r in 0f..1f)
        }
        val newer = blipPolar(SecurityEvent(now - 60_000L, Shield.DNS, EventKind.BLOCKED), now, 86_400_000L).second
        val older = blipPolar(SecurityEvent(now - 20 * 3_600_000L, Shield.DNS, EventKind.BLOCKED), now, 86_400_000L).second
        assertTrue(newer < older)
    }

    @Test fun lawPinsNeverOverlapAtDefaultZoom() {
        val world = WorldData.parse(File("src/main/assets/world110m.txt").readText())
        // a 360dp phone: card ~328 x 330 dp, at density 1 so units are dp
        listOf(328f to 330f, 300f to 330f, 400f to 330f).forEach { (boxW, boxH) ->
            val mapW = boxW * 1.22f
            val mapH = mapW / world.aspect
            val center = Offset(boxW / 2, boxH / 2)
            val origin = center - world.project(13f, 14f, mapW, mapH)
            val laws = LawControls.all
            val anchors = laws.map { world.project(it.lon.toFloat(), it.lat.toFloat(), mapW, mapH) + origin }
            val sizes = laws.map { l -> val n = if (l.shortName.startsWith("SOC")) "SOC 2" else l.shortName.substringBefore(" /"); Size(maxOf(n.length * 7.2f + 10f, 32f), 48f) }
            val hints = laws.map { Offset(it.pinDx, it.pinDy) * 0.55f + Offset(0f, 11f) }
            val obstacles = listOf(Rect(boxW - 48f, 6f, boxW - 6f, 86f), Rect(6f, boxH - 32f, 190f, boxH - 4f))
            val placed = PinLayout.layout(anchors, sizes, hints, Rect(4f, 4f, boxW - 4f, boxH - 4f), obstacles)
            val rects = PinLayout.rects(placed, sizes)
            for (i in rects.indices) for (j in i + 1 until rects.size) {
                assertFalse("${laws[i].id} overlaps ${laws[j].id} at width $boxW: " + laws.indices.joinToString { "${laws[it].id}=${rects[it]}" }, rects[i].deflate(0.5f).overlaps(rects[j].deflate(0.5f)))
            }
            rects.forEach { r -> assertTrue(r.left >= 3.9f && r.right <= boxW - 3.9f && r.top >= 3.9f && r.bottom <= boxH - 3.9f) }
        }
    }
}
