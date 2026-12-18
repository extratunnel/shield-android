// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.defaults

import ai.extratunnel.phone.browser.ApkCheck
import ai.extratunnel.phone.browser.LinkAction
import ai.extratunnel.phone.browser.SearchEngine
import ai.extratunnel.phone.browser.UrlGuard
import ai.extratunnel.phone.dialer.CallVerdicts
import ai.extratunnel.phone.guard.CallAction
import ai.extratunnel.phone.guard.CallDecision
import ai.extratunnel.phone.guard.CallRules
import ai.extratunnel.phone.guard.Intel
import ai.extratunnel.phone.scam.Risk
import ai.extratunnel.phone.sms.SmsClassifier
import ai.extratunnel.phone.sms.SmsFolder
import ai.extratunnel.phone.sms.WapPdu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlGuardTest {
    private val none: (String) -> String? = { null }
    private val seen: (String) -> Boolean = { true }

    @Test fun typedTextBecomesUrlOrSearch() {
        assertEquals("https://example.com", UrlGuard.toUrl("example.com", SearchEngine.DUCKDUCKGO))
        assertEquals("https://news.ycombinator.com/item?id=1", UrlGuard.toUrl("news.ycombinator.com/item?id=1", SearchEngine.GOOGLE))
        assertEquals("http://example.com", UrlGuard.toUrl("http://example.com", SearchEngine.DUCKDUCKGO))
        assertEquals("https://duckduckgo.com/?q=is+this+a+scam", UrlGuard.toUrl("is this a scam", SearchEngine.DUCKDUCKGO))
        assertEquals("https://www.google.com/search?q=weather", UrlGuard.toUrl("weather", SearchEngine.GOOGLE))
        assertEquals("http://192.168.1.1", UrlGuard.toUrl("192.168.1.1", SearchEngine.DUCKDUCKGO))
        assertEquals("", UrlGuard.toUrl("   ", SearchEngine.DUCKDUCKGO))
        // What people type into the address bar and send with Go or Enter.
        assertEquals("https://example.com", UrlGuard.toUrl("  example.com  ", SearchEngine.DUCKDUCKGO))
        assertEquals("https://en.wikipedia.org/wiki/DNS", UrlGuard.toUrl("en.wikipedia.org/wiki/DNS", SearchEngine.DUCKDUCKGO))
        assertEquals("https://example.co.uk:8443", UrlGuard.toUrl("example.co.uk:8443", SearchEngine.DUCKDUCKGO))
        assertEquals("https://www.google.com/search?q=chatgpt+login", UrlGuard.toUrl("chatgpt login", SearchEngine.GOOGLE))
    }

    @Test fun httpIsUpgradedExceptLocalAndAllowed() {
        assertEquals("https://example.com/a", UrlGuard.httpsUpgrade("http://example.com/a", emptySet()))
        assertNull(UrlGuard.httpsUpgrade("https://example.com", emptySet()))
        assertNull(UrlGuard.httpsUpgrade("http://192.168.0.1/admin", emptySet()))
        assertNull(UrlGuard.httpsUpgrade("http://router.local", emptySet()))
        assertNull(UrlGuard.httpsUpgrade("http://old.example.org", setOf("old.example.org")))
    }

    @Test fun blocklistedPageIsBlocked() {
        val c = UrlGuard.check("https://phish-test.extratunnel.ai/login", blocked = { if (it.endsWith("phish-test.extratunnel.ai")) "test" else null }, seenBefore = seen)
        assertEquals(LinkAction.BLOCK, c.action)
        assertEquals("test", c.category)
        assertEquals("test site", c.kind)
        val p = UrlGuard.check("https://secure-paypa1-login.com", blocked = { if (it == "secure-paypa1-login.com") "phishing" else null }, seenBefore = seen)
        assertEquals(LinkAction.BLOCK, p.action)
        assertEquals("phishing", p.kind)
    }

    @Test fun lookAlikeAndPunycodeAreBlocked() {
        val a = UrlGuard.check("https://paypa1.com/signin", none, seen)
        assertEquals(LinkAction.BLOCK, a.action)
        assertTrue(a.reasons.any { it.startsWith("Pretends to be") })
        val b = UrlGuard.check("https://xn--pypal-4ve.com", none, { false })
        assertTrue(b.action != LinkAction.ALLOW)
        assertTrue(b.reasons.any { it.contains("look-alike") })
    }

    @Test fun ordinarySitesAreAllowed() {
        assertEquals(LinkAction.ALLOW, UrlGuard.check("https://www.wikipedia.org", none, seen).action)
        assertEquals(LinkAction.ALLOW, UrlGuard.check("https://paypal.com/myaccount", none, seen).action)
        // Newly seen alone is a hint, not a block.
        assertEquals(LinkAction.ALLOW, UrlGuard.check("https://some-new-bakery.com", none, { false }).action)
        assertEquals(LinkAction.ALLOW, UrlGuard.check("http://10.0.0.1", none, { false }).action)
    }

    @Test fun thirdPartyMeansAnotherRegistrableDomain() {
        assertFalse(UrlGuard.isThirdParty("static.example.co.uk", "www.example.co.uk"))
        assertTrue(UrlGuard.isThirdParty("ads.doubleclick.net", "news.example.com"))
        assertFalse(UrlGuard.isThirdParty("cdn.example.com", "example.com"))
    }

    @Test fun apkDetectionAndSources() {
        assertTrue(UrlGuard.isApk("https://x.top/app.apk?v=2", null, null))
        assertTrue(UrlGuard.isApk("https://x.top/download", "application/vnd.android.package-archive", null))
        assertTrue(UrlGuard.isApk("https://x.top/d", "application/octet-stream", "attachment; filename=\"KYC-Update.apk\""))
        assertFalse(UrlGuard.isApk("https://x.top/file.pdf", "application/pdf", null))
        assertTrue(UrlGuard.apkSourceTrusted("https://f-droid.org/repo/org.fdroid.apk"))
        assertTrue(UrlGuard.apkSourceTrusted("https://objects.githubusercontent.com/x.apk"))
        assertFalse(UrlGuard.apkSourceTrusted("https://sbi-kyc-update.top/sbi.apk"))
    }

    @Test fun apkRiskScoring() {
        val anydesk = ApkCheck.score("com.anydesk.anydeskandroid", emptyList(), emptyList(), emptyList(), fromTrustedSite = false)
        assertTrue(anydesk.risky)
        val banker = ApkCheck.score("com.fake.bank", listOf("android.permission.RECEIVE_SMS", "android.permission.READ_SMS"),
            listOf("android.permission.BIND_ACCESSIBILITY_SERVICE"), emptyList(), fromTrustedSite = false)
        assertTrue(banker.risky)
        assertTrue(banker.reasons.any { it.contains("read and tap") })
        val plain = ApkCheck.score("org.example.notes", listOf("android.permission.INTERNET"), emptyList(), emptyList(), fromTrustedSite = true)
        assertFalse(plain.risky)
        assertTrue(ApkCheck.score(null, emptyList(), emptyList(), emptyList(), false).risky)
    }
}

class SmsClassifierTest {
    private val blocked: (String) -> String? = { h -> if (h.endsWith("kyc-update-test.extratunnel.ai")) "test" else null }

    @Test fun kycScamWithShortLinkGoesToBlocked() {
        val v = SmsClassifier.classify("Your KYC is pending, update at http://bit.ly/x", "5551234", inContacts = false, seenBefore = { false })
        assertEquals(Risk.SCAM, v.risk)
        assertEquals(SmsFolder.BLOCKED, v.folder)
        assertTrue(v.badLinks.isNotEmpty())
        assertTrue(v.why.isNotBlank())
    }

    @Test fun blocklistedLinkIsBlockedEvenFromAContact() {
        val v = SmsClassifier.classify("hey see this https://kyc-update-test.extratunnel.ai/a", "+12025550100", inContacts = true, blocked = blocked)
        assertEquals(SmsFolder.BLOCKED, v.folder)
    }

    @Test fun otpGetsTheCodeAndStaysInInbox() {
        val v = SmsClassifier.classify("482913 is your verification code for Example. Do not share it with anyone.", "VM-EXMPLE", inContacts = false)
        assertEquals("482913", v.otp)
        assertEquals(SmsFolder.INBOX, v.folder)
        assertEquals("123456", SmsClassifier.otpOf("G-123456 is your Google verification code."))
        assertNull(SmsClassifier.otpOf("See you at 1930 tomorrow"))
        assertNull(SmsClassifier.otpOf("Your code review is ready"))
    }

    @Test fun askingForAnOtpIsAScam() {
        val v = SmsClassifier.classify("Sir I sent OTP by mistake please share the code urgent", "+919812345678", inContacts = false)
        assertTrue(v.risk != Risk.SAFE)
    }

    @Test fun businessSenderIdsAreRecognised() {
        assertTrue(SmsClassifier.isBusinessSender("VM-HDFCBK"))
        assertTrue(SmsClassifier.isBusinessSender("AX-AMAZON-S"))
        assertFalse(SmsClassifier.isBusinessSender("+919812345678"))
        val fromMobile = SmsClassifier.classify("Dear customer your SBI account will be blocked today, update KYC", "+919812345678", inContacts = false)
        assertTrue(fromMobile.reasons.any { it.contains("personal number") })
    }

    @Test fun friendsTextsAreFine() {
        val v = SmsClassifier.classify("Running 10 min late, see you at the cafe", "+12025550100", inContacts = true)
        assertEquals(Risk.SAFE, v.risk)
        assertTrue(v.badLinks.isEmpty())
    }

    @Test fun trustAndBlockOverride() {
        val scam = "Your KYC is pending, update at http://bit.ly/x"
        assertEquals(SmsFolder.INBOX, SmsClassifier.classify(scam, "5551234", false, seenBefore = { false }, trustedSender = true).folder)
        assertEquals(SmsFolder.BLOCKED, SmsClassifier.classify("hello", "5551234", false, blockedSender = true).folder)
    }
}

class CallVerdictTest {
    private fun d(e164: String?, intel: Intel? = null, blocked: Set<String> = emptySet(), failed: Boolean = false) =
        CallRules.decide(e164, blocked, false, failed, intel, "+1")

    @Test fun contactsAreVerified() {
        val v = CallVerdicts.map(d("+12025550123"), "Mom", networkVerified = false)
        assertEquals(VerdictKind.VERIFIED, v.kind)
        assertFalse(v.caution)
    }

    @Test fun unknownNumberIsUnknownWithCaution() {
        val v = CallVerdicts.map(d("+12025550123"), null, networkVerified = false)
        assertEquals(VerdictKind.UNKNOWN, v.kind)
        assertEquals("Unknown", v.label)
        assertTrue(v.caution)
    }

    @Test fun networkVerifiedNumberIsVerified() {
        assertEquals(VerdictKind.VERIFIED, CallVerdicts.map(d("+12025550123"), null, networkVerified = true).kind)
    }

    @Test fun reportedNumberIsLikelyScam() {
        val v = CallVerdicts.map(d("+12025550123", Intel(92, 40, "Bank impersonation")), null, false)
        assertEquals(VerdictKind.SCAM, v.kind)
        assertEquals("Likely scam", v.label)
        assertEquals("40 reports", v.reason)
    }

    @Test fun premiumRangeAndSpoofing() {
        val premium = CallVerdicts.map(d("+882165550123"), null, false)
        assertEquals(VerdictKind.SCAM, premium.kind)
        assertEquals("International premium-rate number", premium.label)
        // A whole country is not a premium range (H9): Sierra Leone rings as an ordinary unknown number.
        assertEquals(VerdictKind.UNKNOWN, CallVerdicts.map(d("+2322345678"), null, false).kind)
        val spoof = CallVerdicts.map(d("+12025550123", failed = true), "Bank", false)
        assertEquals(VerdictKind.SCAM, spoof.kind)
        assertEquals("Spoofed", spoof.label)
    }

    @Test fun blockedByYouWinsOverContacts() {
        val v = CallVerdicts.map(d("+12025550123", blocked = setOf("+12025550123")), "Ex", false)
        assertEquals(VerdictKind.SCAM, v.kind)
        assertEquals("Blocked", v.label)
    }

    @Test fun hiddenNumber() {
        val v = CallVerdicts.map(d(null), null, false)
        assertEquals(VerdictKind.UNKNOWN, v.kind)
        assertEquals(VerdictKind.UNKNOWN, CallVerdicts.map(null, null, false).kind)
        assertEquals(VerdictKind.SCAM, CallVerdicts.map(CallDecision(CallAction.REJECT, "Scam likely", "9 reports", 85), null, false).kind)
    }
}

class WapPduTest {
    private fun t(s: String) = s.toByteArray() + 0

    @Test fun readsAnMmsNotification() {
        val fromVal = byteArrayOf(0x80.toByte()) + t("+12025550123/TYPE=PLMN")
        val pdu = byteArrayOf(0x8C.toByte(), 0x82.toByte()) +
            byteArrayOf(0x98.toByte()) + t("T12345") +
            byteArrayOf(0x8D.toByte(), 0x92.toByte()) +
            byteArrayOf(0x89.toByte(), fromVal.size.toByte()) + fromVal +
            byteArrayOf(0x8A.toByte(), 0x80.toByte()) +
            byteArrayOf(0x8E.toByte(), 2, 0x30, 0x39) +
            byteArrayOf(0x88.toByte(), 5, 0x81.toByte(), 3, 0x09, 0x3A, 0x80.toByte()) +
            byteArrayOf(0x83.toByte()) + t("http://mmsc.example/abc")
        val n = WapPdu.parseNotification(pdu)
        assertNotNull(n)
        n!!
        assertEquals(0x82, n.messageType)
        assertEquals("T12345", n.transactionId)
        assertEquals("+12025550123", n.from)
        assertEquals(12345L, n.size)
        assertEquals("http://mmsc.example/abc", n.contentLocation)
        assertEquals(604800L, n.expirySeconds)
        assertFalse(n.expiryAbsolute)
    }

    @Test fun skipsTheWapPushHeader() {
        val push = byteArrayOf(0x01, 0x06, 0x04, 0x03, 0xBE.toByte(), 0xAF.toByte(), 0x84.toByte(), 0x8C.toByte(), 0x82.toByte(), 0x98.toByte()) + t("X") +
            byteArrayOf(0x83.toByte()) + t("http://m/1")
        val n = WapPdu.parseNotification(WapPdu.mmsHeaders(push))
        assertEquals("http://m/1", n?.contentLocation)
        assertNull(WapPdu.parseNotification(byteArrayOf(0x01, 0x02)))
    }
}
