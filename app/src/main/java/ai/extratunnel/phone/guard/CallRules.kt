// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.guard

enum class CallAction { ALLOW, SILENCE, REJECT }

data class CallDecision(val action: CallAction, val label: String, val reason: String, val score: Int)

/** Intel for a number from the cloud, when it answered in time. */
data class Intel(val score: Int, val reports: Int, val label: String?)

/**
 * What to do with an incoming call from a number that isn't in your contacts (Android only asks the screening
 * app about those). Pure, so it is unit-tested.
 */
object CallRules {
    /**
     * Premium-rate ranges only, not whole countries. Calling one of these back can cost a lot, which is what
     * one-ring ("wangiri") scams count on. The international ones are ITU shared codes; the national ones are each
     * country's published premium-rate range, in E.164.
     */
    private val internationalPremium = mapOf(
        "+979" to "International premium-rate", "+881" to "Satellite phone", "+882" to "International network",
        "+883" to "International network",
    )
    private val nationalPremium = mapOf(
        "+1900" to "US and Canada premium-rate (900)", "+449" to "UK premium-rate (09)", "+49900" to "Germany premium-rate (0900)",
        "+611900" to "Australia premium-rate (1900)",
    )

    /** The premium-rate range [e164] falls in, or null. */
    fun premiumRange(e164: String): Pair<String, String>? =
        (internationalPremium.entries + nationalPremium.entries).firstOrNull { e164.startsWith(it.key) }?.toPair()

    /**
     * [calledBefore] is true when this phone has called the number (from the call log), false when it hasn't, and
     * null when the app can't read the call log.
     */
    fun decide(
        e164: String?,
        blocked: Set<String>,
        silenceUnknown: Boolean,
        verificationFailed: Boolean,
        intel: Intel?,
        myCountryCode: String?,
        calledBefore: Boolean? = null,
    ): CallDecision {
        if (e164.isNullOrBlank()) {
            return if (silenceUnknown) CallDecision(CallAction.SILENCE, "Hidden number", "No caller ID", 50)
            else CallDecision(CallAction.ALLOW, "Hidden number", "No caller ID", 30)
        }
        for (b in blocked) {
            val hit = if (b.endsWith("*")) e164.startsWith(b.dropLast(1)) else e164 == b
            if (hit) return CallDecision(CallAction.REJECT, "Blocked by you", "On your block list", 100)
        }
        if (verificationFailed) return CallDecision(CallAction.REJECT, "Spoofed number", "The network says the caller ID is fake", 95)
        if (intel != null && intel.score >= 80) return CallDecision(CallAction.REJECT, intel.label ?: "Scam likely", "${intel.reports} reports", intel.score)
        val premium = premiumRange(e164)
        if (premium != null && calledBefore != true) {
            val international = myCountryCode == null || !e164.startsWith(myCountryCode) || premium.first in internationalPremium
            val label = when {
                !international -> "Premium-rate number"
                calledBefore == false -> "International number you haven't called"
                else -> "International premium-rate number"
            }
            return CallDecision(CallAction.SILENCE, label, "${premium.second}: calling back can cost a lot", 75)
        }
        if (e164.startsWith("+91140")) return CallDecision(CallAction.SILENCE, "Telemarketer", "140 series is for promotions", 60)
        if (intel != null && intel.score >= 50) return CallDecision(CallAction.SILENCE, intel.label ?: "Spam likely", "${intel.reports} reports", intel.score)
        if (silenceUnknown) return CallDecision(CallAction.SILENCE, "Unknown caller", "Not in your contacts", 40)
        return CallDecision(CallAction.ALLOW, intel?.label ?: "Unknown caller", if (intel != null) "${intel.reports} reports" else "Not in your contacts", intel?.score ?: 0)
    }
}

/**
 * "Look up unknown callers" (Settings and the Calls shield). Off by default: the lookup sends the calling number to
 * ExtraTunnel (GET api.extratunnel.ai/v1/intel/number/<number>, no account token) while the phone rings, and the
 * server has little to say yet (community report counts appear only once at least 3 people report a number).
 * With it off, calls are judged by your block list and the rules in [CallRules] only, on the phone.
 */
object CallerLookup {
    const val DEFAULT_ON = false

    /** Whether to ask ExtraTunnel about this call. Contacts and hidden numbers are not sent. */
    fun shouldLookUp(enabled: Boolean, e164: String?, demo: Boolean, isContact: Boolean = false): Boolean =
        enabled && !demo && !isContact && !e164.isNullOrBlank()
}
