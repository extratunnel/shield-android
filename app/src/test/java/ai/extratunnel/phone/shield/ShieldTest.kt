// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import ai.extratunnel.phone.cloud.PwnedPasswords
import ai.extratunnel.phone.data.Receipt
import ai.extratunnel.phone.data.ReceiptChain
import ai.extratunnel.phone.guard.CallAction
import ai.extratunnel.phone.guard.CallRules
import ai.extratunnel.phone.guard.CallerLookup
import ai.extratunnel.phone.guard.Intel
import ai.extratunnel.phone.scam.Risk
import ai.extratunnel.phone.scam.ScamRules
import ai.extratunnel.phone.scam.Upi
import ai.extratunnel.phone.vpn.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScamRulesTest {
    @Test fun kycTextWithLinkIsScam() {
        val v = ScamRules.scanText("Dear customer your SBI KYC is pending, account will be blocked today. Update now: http://sbi-kyc-update.top/login")
        assertEquals(Risk.SCAM, v.risk)
        assertEquals("KYC", v.category)
    }

    @Test fun parcelTextIsFlagged() {
        val v = ScamRules.scanText("India Post: your parcel is on hold due to incomplete address. Pay Rs 25 at https://bit.ly/3xYz")
        assertTrue(v.score >= 30)
    }

    @Test fun ordinaryOtpIsSafe() {
        val v = ScamRules.scanText("123456 is your OTP for login. Do not share it with anyone.")
        assertEquals(Risk.SAFE, v.risk)
    }

    @Test fun friendlyChatIsSafe() {
        assertEquals(Risk.SAFE, ScamRules.scanText("See you at 7 for dinner?").risk)
    }

    @Test fun officialDomainIsSafe() {
        assertTrue(ScamRules.checkUrl("https://www.hdfcbank.com/personal").score < 30)
        assertTrue(ScamRules.checkUrl("https://accounts.google.com/").score < 30)
    }

    @Test fun lookAlikesAreCaught() {
        assertTrue(ScamRules.checkUrl("https://paypa1.com/signin").score >= 45)
        assertTrue(ScamRules.checkUrl("https://xn--pypal-4ve.com/").score >= 30)
        assertTrue(ScamRules.checkUrl("https://secure-amazon-verify.xyz/").score >= 60)
    }

    @Test fun blocklistAndNewness() {
        val v = ScamRules.checkUrl("https://phish-test.extratunnel.ai/", blocked = { "test" }, seenBefore = { false })
        assertTrue(v.score >= 80)
        assertTrue(v.reasons.any { it.contains("First time") })
    }

    @Test fun rawIpAndShortener() {
        assertTrue(ScamRules.checkUrl("http://185.22.33.4/pay").score >= 35)
        assertTrue(ScamRules.checkUrl("https://tinyurl.com/abc").score >= 25)
    }

    @Test fun registrableHandlesTwoPartSuffixes() {
        assertEquals("example.co.in", ScamRules.registrable("a.b.example.co.in"))
        assertEquals("example.com", ScamRules.registrable("www.example.com"))
    }
}

class UpiTest {
    @Test fun parsesPayee() {
        val p = Upi.parse("upi://pay?pa=ramesh.kumar@okaxis&pn=Ramesh%20Kumar&cu=INR")
        assertNotNull(p)
        assertEquals("ramesh.kumar@okaxis", p!!.vpa)
        assertEquals("Ramesh Kumar", p.payee)
        assertTrue(p.flags.isEmpty())
    }

    @Test fun flagsAmountAndRefund() {
        val p = Upi.parse("upi://pay?pa=xz8812@ybl&pn=Refund%20Desk&am=4999&tn=cashback")!!
        assertTrue(p.flags.any { it.contains("4999") })
        assertTrue(p.flags.any { it.contains("refund", ignoreCase = true) })
        assertTrue(p.flags.any { it.contains("don't match") })
    }

    @Test fun unknownHandleAndMissingName() {
        val p = Upi.parse("upi://pay?pa=shop@fakebank")!!
        assertTrue(p.flags.any { it.contains("@fakebank") })
        assertTrue(p.flags.any { it.contains("No payee") })
    }

    @Test fun phoneNumberIdIsNotAMismatch() {
        assertFalse(Upi.nameMismatch("Sita Devi", "9876543210@paytm"))
    }

    @Test fun notUpi() {
        assertNull(Upi.parse("https://example.com"))
    }
}

class CallRulesTest {
    private fun d(n: String?, blocked: Set<String> = emptySet(), silence: Boolean = false, spoof: Boolean = false, intel: Intel? = null,
                  my: String? = "+1", called: Boolean? = null) =
        CallRules.decide(n, blocked, silence, spoof, intel, my, called)

    @Test fun blockedNumberRejected() = assertEquals(CallAction.REJECT, d("+12025550123", setOf("+12025550123")).action)
    @Test fun wildcardBlock() = assertEquals(CallAction.REJECT, d("+12025550999", setOf("+1202555*")).action)
    @Test fun spoofRejected() = assertEquals(CallAction.REJECT, d("+12025550100", spoof = true).action)
    @Test fun highIntelRejected() = assertEquals(CallAction.REJECT, d("+12025550100", intel = Intel(92, 140, "Scam")).action)
    @Test fun midIntelSilenced() = assertEquals(CallAction.SILENCE, d("+12025550100", intel = Intel(60, 8, null)).action)
    // ---- H9: premium-rate ranges only, not whole countries

    @Test fun internationalPremiumSilenced() {
        val r = d("+882165550123", called = false)
        assertEquals(CallAction.SILENCE, r.action)
        assertEquals("International number you haven't called", r.label)
        assertTrue(r.reason.contains("calling back can cost a lot"))
    }
    @Test fun ituPremiumRangeSilenced() = assertEquals(CallAction.SILENCE, d("+979123456789").action)
    @Test fun labelWithoutCallLogDoesNotClaimHistory() = assertEquals("International premium-rate number", d("+883510001234567").label)
    @Test fun calledBeforeIsNotSilenced() = assertEquals(CallAction.ALLOW, d("+882165550123", called = true).action)
    @Test fun wholeCountriesAreNotPremium() {
        // Latvia, Serbia, Sierra Leone, Tunisia, Ivory Coast, Guinea, Mauritania, Somalia, Comoros: ordinary numbers ring.
        for (n in listOf("+37120000000", "+381111234567", "+23225551234", "+21620123456", "+2250701234567", "+224621234567",
            "+22222123456", "+252612345678", "+2693212345")) {
            assertEquals(n, CallAction.ALLOW, d(n).action)
        }
    }
    @Test fun nationalPremiumAtHome() {
        val r = d("+19005550199", my = "+1")
        assertEquals(CallAction.SILENCE, r.action)
        assertEquals("Premium-rate number", r.label)
    }
    @Test fun nationalPremiumFromAbroad() {
        val r = d("+449012345678", my = "+1", called = false)
        assertEquals(CallAction.SILENCE, r.action)
        assertEquals("International number you haven't called", r.label)
    }
    @Test fun ukOrdinaryNumberRings() = assertEquals(CallAction.ALLOW, d("+442079460000", my = "+1").action)
    @Test fun blockListBeatsPremium() = assertEquals(CallAction.REJECT, d("+19005550199", setOf("+19005550199")).action)
    @Test fun premiumRangeLookup() {
        assertEquals("+979", CallRules.premiumRange("+979123456789")?.first)
        assertNull(CallRules.premiumRange("+12025550123"))
        assertNull(CallRules.premiumRange("+37120000000"))
    }
    @Test fun unknownAllowedByDefault() = assertEquals(CallAction.ALLOW, d("+12025550100").action)
    @Test fun unknownSilencedWhenAsked() = assertEquals(CallAction.SILENCE, d("+12025550100", silence = true).action)
    @Test fun hiddenNumber() = assertEquals(CallAction.ALLOW, d(null).action)
}

/** "Look up unknown callers": off by default, and only unknown, visible numbers are ever sent. */
class CallerLookupTest {
    @Test fun offByDefault() = assertFalse(CallerLookup.DEFAULT_ON)
    @Test fun switchOffSendsNothing() = assertFalse(CallerLookup.shouldLookUp(enabled = false, e164 = "+12025550123", demo = false))
    @Test fun switchOnLooksUpUnknownNumber() = assertTrue(CallerLookup.shouldLookUp(enabled = true, e164 = "+12025550123", demo = false))
    @Test fun contactsAreNotLookedUp() = assertFalse(CallerLookup.shouldLookUp(enabled = true, e164 = "+12025550123", demo = false, isContact = true))
    @Test fun hiddenNumbersAreNotLookedUp() {
        assertFalse(CallerLookup.shouldLookUp(enabled = true, e164 = null, demo = false))
        assertFalse(CallerLookup.shouldLookUp(enabled = true, e164 = "", demo = false))
    }
    @Test fun demoModeStaysOffline() = assertFalse(CallerLookup.shouldLookUp(enabled = true, e164 = "+12025550123", demo = true))
    @Test fun withoutLookupRulesStillWork() {
        // With the switch off there is no intel: block list, spoofing and premium ranges still decide.
        assertEquals(CallAction.REJECT, CallRules.decide("+12025550123", setOf("+12025550123"), false, false, null, "+1").action)
        assertEquals(CallAction.SILENCE, CallRules.decide("+979123456789", emptySet(), false, false, null, "+1").action)
        val plain = CallRules.decide("+12025550123", emptySet(), false, false, null, "+1")
        assertEquals(CallAction.ALLOW, plain.action)
        assertEquals("Not in your contacts", plain.reason)
    }
}

class ScoreTest {
    private fun all(s: CheckState) = Checks.all.associate { it.id to s }

    @Test fun weightsSumTo100() = assertEquals(100, Checks.all.sumOf { it.weight })
    @Test fun allPass() {
        val m = all(CheckState.PASS)
        assertEquals(100, Score.compute(m))
        assertEquals(Verdict.PROTECTED, Score.verdict(100, m))
    }
    @Test fun allUnknownIsHalf() = assertEquals(50, Score.compute(all(CheckState.UNKNOWN)))
    @Test fun unknownChecksAreNotProtected() {
        // M10: high score and no failures, but a check hasn't run: "Looks good so far", not "Protected".
        val m = all(CheckState.PASS).toMutableMap()
        m[Checks.PASSWORD_SAFE] = CheckState.UNKNOWN
        assertEquals(Verdict.LOOKS_GOOD, Score.verdict(Score.compute(m), m))
    }
    @Test fun breachCheckLeftOutWhileComing() {
        // M13: a not-applicable breach check neither lowers the score nor shows up in "Fix next".
        val m = all(CheckState.PASS).toMutableMap()
        m[Checks.BREACH_CLEAR] = CheckState.NOT_APPLICABLE
        assertEquals(100, Score.compute(m))
        assertNull(Score.fixNext(m))
    }
    @Test fun notApplicableIsLeftOut() {
        val m = all(CheckState.PASS).toMutableMap()
        m[Checks.WIFI_SECURE] = CheckState.NOT_APPLICABLE
        assertEquals(100, Score.compute(m))
    }
    @Test fun criticalFailIsAtRisk() {
        val m = all(CheckState.PASS).toMutableMap()
        m[Checks.SCREEN_LOCK] = CheckState.FAIL
        assertEquals(Verdict.AT_RISK, Score.verdict(Score.compute(m), m))
    }
    @Test fun anyFailNeedsYou() {
        val m = all(CheckState.PASS).toMutableMap()
        m[Checks.PRIVATE_DNS] = CheckState.FAIL
        assertEquals(Verdict.NEEDS_YOU, Score.verdict(Score.compute(m), m))
    }
    @Test fun fixNextPicksHeaviestFixable() {
        val m = all(CheckState.PASS).toMutableMap()
        m[Checks.PRIVATE_DNS] = CheckState.FAIL
        m[Checks.NO_ROOT] = CheckState.FAIL
        assertEquals(Checks.PRIVATE_DNS, Score.fixNext(m)?.id)
    }
    @Test fun everyShieldCheckExists() {
        ShieldId.entries.flatMap { it.checks }.forEach { assertNotNull(it, Checks[it]) }
    }
}

class ReceiptChainTest {
    private fun chain(n: Int): List<Receipt> {
        var prev = ""
        return (0 until n).map { i ->
            val r = Receipt(ts = 1_700_000_000_000L + i, shield = "dns", kind = "blocked", severity = 2, title = "Blocked $i", subject = "bad$i.example")
            val h = ReceiptChain.hash(r, prev)
            r.copy(prevHash = prev, hash = h).also { prev = h }
        }
    }

    @Test fun intactChainVerifies() = assertEquals(-1, ReceiptChain.firstBreak(chain(5)))

    @Test fun editedRowBreaksChain() {
        val c = chain(5).toMutableList()
        c[2] = c[2].copy(title = "Nothing happened")
        assertEquals(2, ReceiptChain.firstBreak(c))
    }

    @Test fun deletedRowBreaksChain() {
        val c = chain(5).toMutableList()
        c.removeAt(1)
        assertEquals(1, ReceiptChain.firstBreak(c))
    }

    @Test fun demoFlagIsInTheHash() {
        val r = Receipt(ts = 1, shield = "dns", kind = "blocked", severity = 1, title = "x")
        assertFalse(ReceiptChain.hash(r, "") == ReceiptChain.hash(r.copy(demo = true), ""))
    }
}

class DnsTest {
    private fun udp4(dns: ByteArray): ByteArray {
        val p = ByteArray(28 + dns.size)
        p[0] = 0x45; p[9] = 17
        val total = p.size
        p[2] = (total shr 8).toByte(); p[3] = total.toByte()
        byteArrayOf(10, 0, 0, 2).copyInto(p, 12)
        byteArrayOf(10, 233.toByte(), 144.toByte(), 53).copyInto(p, 16)
        p[20] = (40000 shr 8).toByte(); p[21] = 40000.toByte(); p[23] = 53
        val ul = 8 + dns.size
        p[24] = (ul shr 8).toByte(); p[25] = ul.toByte()
        dns.copyInto(p, 28)
        return p
    }

    @Test fun parsesQuestion() {
        val q = Dns.parse(udp4(Dns.query(0x1234, "Phish-Test.ExtraTunnel.ai", 1)).let { it }, 28 + Dns.query(0x1234, "phish-test.extratunnel.ai", 1).size)
        assertNotNull(q)
        assertEquals("phish-test.extratunnel.ai", q!!.name)
        assertEquals(1, q.qtype)
        assertEquals(40000, q.srcPort)
    }

    @Test fun refusalIsNxdomainWithSameId() {
        val query = Dns.query(0xBEEF, "bad.example", 1)
        val r = Dns.refuse(query)
        assertEquals(0xBEEF, Dns.u16(r, 0))
        assertEquals(Dns.NXDOMAIN, r[3].toInt() and 0xF)
        assertTrue((r[2].toInt() and 0x80) != 0)
        assertEquals(0, Dns.u16(r, 6))
    }

    @Test fun wrapSwapsAddressesAndChecksums() {
        val query = Dns.query(7, "a.example", 1)
        val q = Dns.parse(udp4(query), 28 + query.size)!!
        val out = Dns.wrap(q, Dns.refuse(query))
        assertEquals(10, out[16].toInt())
        assertEquals(53, Dns.u16(out, 20))
        assertEquals(40000, Dns.u16(out, 22))
        assertEquals(0, Dns.checksum(out, 0, 20, 0)) // a valid IPv4 header sums to zero
    }
}

class PwnedTest {
    @Test fun kAnonymityMatch() {
        val h = PwnedPasswords.sha1Hex("password")
        assertEquals("5BAA61E4C9B93F3F0682250B6CF8331B7EE68FD8", h)
        val body = "003D68EB55068C33ACE09247EE4C639306B:3\r\n1E4C9B93F3F0682250B6CF8331B7EE68FD8:9659365\r\n"
        assertEquals(9659365, PwnedPasswords.match(h, body))
        assertEquals(0, PwnedPasswords.match(PwnedPasswords.sha1Hex("not-in-list"), body))
    }
}
