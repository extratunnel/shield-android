// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.sms

import ai.extratunnel.phone.scam.Risk
import ai.extratunnel.phone.scam.ScamRules
import ai.extratunnel.phone.scam.UrlVerdict
import ai.extratunnel.phone.scam.riskOf

enum class SmsFolder { INBOX, BLOCKED }

/**
 * What ExtraTunnel Messages decided about one text. [otp] is the code when the text carries one (so the thread
 * can say "Don't share this code"); [badLinks] are the links that stay disabled until tapped twice.
 */
data class SmsVerdict(
    val score: Int,
    val reasons: List<String>,
    val category: String?,
    val otp: String?,
    val urls: List<UrlVerdict>,
) {
    val risk: Risk get() = riskOf(score)
    val folder: SmsFolder get() = if (risk == Risk.SCAM) SmsFolder.BLOCKED else SmsFolder.INBOX
    val badLinks: Set<String> get() = if (risk == Risk.SAFE) urls.filter { it.score >= 30 }.map { it.url }.toSet() else urls.map { it.url }.toSet()

    /** The banner's one line: why it went to Blocked. */
    val why: String get() = reasons.take(3).joinToString(" · ").ifEmpty { "Matches known scam patterns" }
}

/**
 * The text-message pipeline, pure so it is unit-tested: the scam rules and the blocklists ([ScamRules.scanText]),
 * then what only a messages app knows (who sent it, whether they are a contact, what you told it before).
 */
object SmsClassifier {
    private val otpWords = Regex("""(?i)\b(otp|one[- ]?time|verification|verify|security|login|passcode|code|pin|2fa|auth)""")
    private val otpCode = Regex("""(?<![\d₹$.,])(\d{4,8})(?![\d,]|\.\d)""")
    private val g = Regex("""(?i)\bG-(\d{6})\b""")
    private val businessId = Regex("""^[A-Za-z]{2}-[A-Za-z0-9]{3,9}(-[A-Za-z])?$|^[A-Za-z][A-Za-z0-9 ]{2,10}$""")
    private val impersonating = setOf("KYC", "Account", "Bill", "Parcel", "Refund", "Police")

    /** "VM-HDFCBK", "AX-AMAZON", "Google": a registered sender ID, which personal numbers cannot fake in India. */
    fun isBusinessSender(sender: String?): Boolean = sender != null && businessId.matches(sender.trim()) && sender.any { it.isLetter() }

    fun otpOf(body: String): String? {
        g.find(body)?.let { return it.groupValues[1] }
        if (!otpWords.containsMatchIn(body)) return null
        return otpCode.findAll(body).map { it.groupValues[1] }.firstOrNull { !(it.length == 4 && it.toInt() in 1900..2099) }
    }

    fun classify(
        body: String,
        sender: String?,
        inContacts: Boolean,
        blocked: (String) -> String? = { null },
        seenBefore: (String) -> Boolean = { true },
        trustedSender: Boolean = false,
        blockedSender: Boolean = false,
    ): SmsVerdict {
        val v = ScamRules.scanText(body, blocked, seenBefore)
        val reasons = v.reasons.toMutableList()
        var score = v.score
        val otp = otpOf(body)
        if (blockedSender) { score = maxOf(score, 90); reasons.add(0, "You blocked this sender") }
        // A bank, courier or power company texts from a sender ID, not a ten-digit mobile number.
        val digits = sender?.count { it.isDigit() } ?: 0
        if (!inContacts && v.category in impersonating && !isBusinessSender(sender) && digits >= 10) {
            score += 10; reasons += "Sent from a personal number, not a business ID"
        }
        val listed = v.urls.any { u -> u.reasons.any { it.startsWith("On the ") } }
        if (inContacts && !listed) score -= 30
        if (trustedSender && !blockedSender) score = minOf(score, 29)
        return SmsVerdict(score.coerceIn(0, 100), reasons.distinct(), v.category, otp, v.urls)
    }
}
