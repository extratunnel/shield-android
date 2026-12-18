// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.dialer

import ai.extratunnel.phone.defaults.VerdictKind
import ai.extratunnel.phone.guard.CallAction
import ai.extratunnel.phone.guard.CallDecision

/** The chip on a call: Verified, Unknown or Likely scam, with the one-line reason. */
data class CallVerdict(val kind: VerdictKind, val label: String, val reason: String, val score: Int) {
    /** Unknown and scam calls get the calm "real banks don't ask" line during the call. */
    val caution: Boolean get() = kind != VerdictKind.VERIFIED
}

/**
 * Maps [ai.extratunnel.phone.guard.CallRules]' decision (with the cloud's number intel when it answered), the
 * contacts and the network's caller-ID check to the chip. Pure, so it is unit-tested.
 */
object CallVerdicts {
    private val hardStops = setOf("Blocked by you", "Spoofed number")

    fun map(decision: CallDecision?, contactName: String?, networkVerified: Boolean): CallVerdict {
        val score = decision?.score ?: 0
        if (decision != null && decision.label in hardStops) {
            return CallVerdict(VerdictKind.SCAM, if (decision.label == "Blocked by you") "Blocked" else "Spoofed", decision.reason, score)
        }
        if (contactName != null) return CallVerdict(VerdictKind.VERIFIED, "Verified", "In your contacts", score)
        if (decision != null && (decision.action == CallAction.REJECT || score >= 60)) {
            val label = if (score >= 80 || decision.action == CallAction.REJECT) "Likely scam" else decision.label
            return CallVerdict(VerdictKind.SCAM, label, decision.reason, score)
        }
        if (networkVerified && score < 30) return CallVerdict(VerdictKind.VERIFIED, "Verified", "The network checked this number", score)
        if (decision == null) return CallVerdict(VerdictKind.UNKNOWN, "Unknown", "Hidden number", 30)
        return CallVerdict(VerdictKind.UNKNOWN, if (score >= 30) "Be careful" else "Unknown",
            if (decision.reason == "No reports") "Not in your contacts" else decision.reason, score)
    }
}
