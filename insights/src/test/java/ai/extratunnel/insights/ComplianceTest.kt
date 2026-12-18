// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights

import ai.extratunnel.insights.compliance.LawControl
import ai.extratunnel.insights.compliance.LawControls
import ai.extratunnel.insights.compliance.LawStatus
import ai.extratunnel.insights.compliance.Readiness
import ai.extratunnel.insights.model.CheckIds
import ai.extratunnel.insights.model.CheckState
import ai.extratunnel.insights.model.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComplianceTest {
    private fun all(s: CheckState) = CheckIds.ALL.associateWith { s }

    @Test fun mappingIsWellFormed() {
        val laws = LawControls.all
        assertEquals(16, laws.size)
        assertEquals(laws.size, laws.map { it.id }.toSet().size)
        laws.forEach { law ->
            assertTrue("${law.id} has too few controls", law.controls.size >= 3)
            assertTrue(law.lat in -90.0..90.0 && law.lon in -180.0..180.0)
            law.controls.forEach { c ->
                assertTrue("${law.id}/${c.title} has no checks", c.checkIds.isNotEmpty())
                c.checkIds.forEach { id -> assertTrue("unknown check $id in ${law.id}", id in CheckIds.ALL) }
                assertTrue(c.citation.isNotBlank())
            }
        }
    }

    @Test fun expectedLawsArePresent() {
        val names = LawControls.all.map { it.shortName }
        listOf("GDPR", "EU AI Act", "UK GDPR", "CCPA / CPRA", "HIPAA", "GLBA", "PIPEDA", "LGPD", "PDPL", "DPDP Act", "PIPL", "PDPA", "APPI",
            "Privacy Act / APPs", "PCI DSS", "SOC 2 / ISO 27001").forEach { assertTrue(it, it in names) }
    }

    @Test fun keyMappingsAreDefensible() {
        val gdpr = LawControls["gdpr"]!!
        assertTrue(gdpr.controls.any { it.citation.contains("Art. 32") && CheckIds.ENCRYPTION in it.checkIds && CheckIds.SCREEN_LOCK in it.checkIds })
        assertTrue(gdpr.controls.any { CheckIds.AI_SHIELD_ON in it.checkIds && it.title.contains("minimisation", true) })
        assertTrue(gdpr.controls.any { CheckIds.AI_SHIELD_ON in it.checkIds && it.title.contains("Transfer", true) })
        assertTrue(LawControls["hipaa"]!!.controls.any { it.citation.startsWith("45 CFR 164.312") && CheckIds.ENCRYPTION in it.checkIds })
        assertTrue(LawControls["pci_dss"]!!.controls.any { it.citation == "PCI DSS Req. 8" && CheckIds.SCREEN_LOCK in it.checkIds })
        // Every law that cites patching maps it to patch_recent.
        LawControls.all.flatMap { it.controls }.filter { it.title.contains("patch", true) || it.title.contains("vulnerab", true) }
            .forEach { assertTrue(it.title, CheckIds.PATCH_RECENT in it.checkIds) }
    }

    @Test fun controlStates() {
        val ctl = LawControl("t", "c", listOf(CheckIds.ENCRYPTION, CheckIds.SCREEN_LOCK))
        assertEquals(CheckState.PASS, Readiness.control(ctl, all(CheckState.PASS)).state)
        val oneFail = Readiness.control(ctl, all(CheckState.PASS) + (CheckIds.SCREEN_LOCK to CheckState.FAIL))
        assertEquals(CheckState.FAIL, oneFail.state)
        assertEquals(CheckIds.SCREEN_LOCK, oneFail.fixCheckId)
        assertEquals("Anyone holding the phone can open it.", oneFail.why)
        assertEquals(CheckState.UNKNOWN, Readiness.control(ctl, mapOf(CheckIds.ENCRYPTION to CheckState.PASS)).state)
        val na = Readiness.control(ctl, mapOf(CheckIds.ENCRYPTION to CheckState.NOT_APPLICABLE, CheckIds.SCREEN_LOCK to CheckState.NOT_APPLICABLE))
        assertEquals(CheckState.NOT_APPLICABLE, na.state)
        assertNull(na.fixCheckId)
        // N/A checks are ignored, the rest decide.
        assertEquals(CheckState.PASS, Readiness.control(ctl, mapOf(CheckIds.ENCRYPTION to CheckState.NOT_APPLICABLE, CheckIds.SCREEN_LOCK to CheckState.PASS)).state)
    }

    @Test fun lawStatuses() {
        Readiness.all(all(CheckState.PASS)).forEach { assertEquals(LawStatus.READY, it.status); assertEquals(100, it.percent) }
        Readiness.all(all(CheckState.FAIL)).forEach { assertEquals(LawStatus.NOT_READY, it.status); assertEquals(0, it.percent) }
        Readiness.all(emptyMap()).forEach { assertEquals(LawStatus.UNKNOWN, it.status) }
        // GDPR: one control of seven failing is partial.
        val gdpr = Readiness.law(LawControls["gdpr"]!!, all(CheckState.PASS) + (CheckIds.BREACH_CLEAR to CheckState.FAIL))
        assertEquals(LawStatus.PARTIAL, gdpr.status)
        assertEquals(6, gdpr.passed)
        assertEquals(7, gdpr.applicable)
    }

    @Test fun sampleChecksGiveAMixedPicture() {
        val r = Readiness.all(SampleData.sampleChecks())
        assertEquals(11, r.count { it.status == LawStatus.READY })
        assertEquals(3, r.count { it.status == LawStatus.PARTIAL })
        assertEquals(2, r.count { it.status == LawStatus.NOT_READY })
    }
}
