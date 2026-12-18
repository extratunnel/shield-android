// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights

import ai.extratunnel.insights.model.CheckCatalog
import ai.extratunnel.insights.model.CheckGroup
import ai.extratunnel.insights.model.CheckIds
import ai.extratunnel.insights.model.CheckState
import ai.extratunnel.insights.model.SampleData
import ai.extratunnel.insights.model.SecurityScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreTest {
    private fun all(s: CheckState) = CheckIds.ALL.associateWith { s }

    @Test fun weightsAddUpTo100AndCoverEveryCheck() {
        assertEquals(100, CheckCatalog.all.sumOf { it.weight })
        assertEquals(CheckIds.ALL.toSet(), CheckCatalog.all.map { it.id }.toSet())
    }

    @Test fun allPassIs100AllFailIs0() {
        assertEquals(100, SecurityScore.compute(all(CheckState.PASS)))
        assertEquals(0, SecurityScore.compute(all(CheckState.FAIL)))
        assertEquals(50, SecurityScore.compute(all(CheckState.UNKNOWN)))
    }

    @Test fun emptyOrAllNotApplicableIsZeroNotCrash() {
        assertEquals(0, SecurityScore.compute(emptyMap()))
        assertEquals(0, SecurityScore.compute(all(CheckState.NOT_APPLICABLE)))
    }

    @Test fun failingOneCheckLosesItsWeight() {
        val checks = all(CheckState.PASS) + (CheckIds.SCREEN_LOCK to CheckState.FAIL)
        assertEquals(92, SecurityScore.compute(checks))
        val b = SecurityScore.breakdown(checks)
        assertEquals(1, b.losses.size)
        assertEquals(CheckGroup.DEVICE, b.losses[0].group)
        assertEquals(8f, b.losses[0].lost, 0.001f)
        assertEquals(listOf(CheckIds.SCREEN_LOCK), b.losses[0].failed)
    }

    @Test fun notApplicableIsRescaledAway() {
        // Wi-Fi does not apply on mobile data: remaining 96 points rescale to 100.
        val checks = all(CheckState.PASS) + (CheckIds.WIFI_SECURE to CheckState.NOT_APPLICABLE)
        assertEquals(100, SecurityScore.compute(checks))
        val withFail = checks + (CheckIds.AI_SHIELD_ON to CheckState.FAIL)
        assertEquals(93, SecurityScore.compute(withFail)) // 100 - 7 * 100 / 96 = 92.7
    }

    @Test fun unknownCostsHalf() {
        val checks = all(CheckState.PASS) + (CheckIds.PATCH_RECENT to CheckState.UNKNOWN)
        assertEquals(96.5f, SecurityScore.breakdown(checks).exact, 0.001f)
    }

    @Test fun breakdownLossesSumToTheGap() {
        val checks = SampleData.sampleChecks()
        val b = SecurityScore.breakdown(checks)
        assertEquals(100f - b.exact, b.losses.sumOf { it.lost.toDouble() }.toFloat(), 0.01f)
        assertTrue(b.losses.zipWithNext().all { (a, c) -> a.lost >= c.lost })
    }

    @Test fun groupScoresAreFractions() {
        val g = SecurityScore.groupScores(all(CheckState.PASS) + (CheckIds.AI_SHIELD_ON to CheckState.FAIL))
        assertEquals(0f, g[CheckGroup.AI]!!, 0f)
        assertEquals(1f, g[CheckGroup.DEVICE]!!, 0f)
        assertNull(SecurityScore.groupScores(emptyMap())[CheckGroup.AI])
    }

    @Test fun sampleDataIsDeterministicAndConsistent() {
        val a = SampleData.generate(3, nowMillis = 1_800_000_000_000L)
        val b = SampleData.generate(3, nowMillis = 1_800_000_000_000L)
        assertEquals(a, b)
        assertEquals(SecurityScore.compute(a.checks), a.score)
        assertTrue(a.events.isNotEmpty() && a.events.all { it.timeMillis <= a.nowMillis })
    }
}
