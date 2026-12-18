// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights

import ai.extratunnel.insights.model.AiActivityStats
import ai.extratunnel.insights.model.AiCallDay
import ai.extratunnel.insights.model.CheckIds
import ai.extratunnel.insights.model.CheckState
import ai.extratunnel.insights.model.InsightsData
import ai.extratunnel.insights.model.SampleData
import ai.extratunnel.insights.ui.InsightsMenu
import ai.extratunnel.insights.ui.InsightsSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class MenuTest {
    private val now = 1_797_000_000_000L
    private val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()

    @Test fun oneCardPerSectionPlusLaws() {
        val items = InsightsMenu.items(SampleData.generate(nowMillis = now))
        assertEquals(InsightsSection.entries.size + 1, items.size)
        assertEquals(InsightsSection.entries.toList(), items.mapNotNull { it.section })
        assertNull(items.last().section)
        assertEquals("Law readiness", items.last().title)
        assertEquals(listOf("Overview", "Predict", "Calls & texts", "Apps", "Network", "Device", "Identity", "AI"), items.mapNotNull { it.section?.menuTitle })
    }

    @Test fun emptyDataStillGivesCards() {
        val items = InsightsMenu.items(InsightsData(score = 0, nowMillis = now))
        items.forEach { assertTrue(it.title, it.headline.isNotBlank()) }
        val ai = items.first { it.section == InsightsSection.AI }
        assertEquals("0", ai.headline)
        assertEquals("Details sealed in 7 days", ai.caption)
    }

    @Test fun overviewShowsScore() {
        val d = SampleData.generate(nowMillis = now)
        val o = InsightsMenu.item(d, InsightsSection.OVERVIEW)
        assertEquals("${d.score}", o.headline)
        assertTrue(o.spark.size in 2..30)
    }

    @Test fun aiCardCountsCallsInLastSevenDays() {
        val days = (0 until 10).map { AiCallDay(today.minusDays(it.toLong()), mapOf("ChatGPT" to 2, "Claude" to 1)) }
        val d = InsightsData(score = 80, nowMillis = now, aiActivity = AiActivityStats(days))
        val ai = InsightsMenu.item(d, InsightsSection.AI)
        assertEquals("21", ai.headline)
        assertEquals("AI calls in 7 days", ai.caption)
        assertEquals(InsightsMenu.SPARK_DAYS, ai.spark.size)
        assertEquals(3f, ai.spark.last())
    }

    @Test fun deviceCardNeedsYouOnlyWhenADeviceCheckFails() {
        val pass = InsightsData(score = 90, nowMillis = now, checks = CheckIds.ALL.associateWith { CheckState.PASS })
        assertFalse(InsightsMenu.item(pass, InsightsSection.DEVICE).needsYou)
        val fail = pass.copy(checks = pass.checks + (CheckIds.SCREEN_LOCK to CheckState.FAIL))
        val dev = InsightsMenu.item(fail, InsightsSection.DEVICE)
        assertTrue(dev.needsYou)
        assertTrue(dev.caption, dev.caption.endsWith("1 to fix"))
    }

    @Test fun lawsSplitAddsUp() {
        val d = SampleData.generate(nowMillis = now)
        val laws = InsightsMenu.laws(d)
        assertEquals(3, laws.split.size)
        assertTrue(laws.split.sum() <= ai.extratunnel.insights.compliance.LawControls.all.size)
        assertTrue(laws.headline.endsWith("of ${ai.extratunnel.insights.compliance.LawControls.all.size}"))
    }
}
