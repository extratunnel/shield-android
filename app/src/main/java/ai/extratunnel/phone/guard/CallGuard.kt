// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.guard

import ai.extratunnel.phone.shield.Alerts
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.util.Log
import io.michaelrocks.libphonenumber.android.PhoneNumberUtil
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The call shield. Android hands every incoming call from a number outside your contacts to the app that holds
 * the call-screening role; this one rejects, silences or lets it ring by [CallRules] and labels it in a
 * notification. Only when "Look up unknown callers" is on ([CallerLookup]) does it also send the number to
 * ExtraTunnel and wait up to 2.5 seconds for community reports. Every decision is a receipt on the phone.
 */
class CallGuard : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        Shield.init(this)
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(details, CallResponse.Builder().build()); return
        }
        val raw = details.handle?.schemeSpecificPart
        val e164 = Phones.e164(this, raw)
        val prefs = Shield.prefs
        if (!prefs.callsOn) { respondToCall(details, CallResponse.Builder().build()); return }
        val failed = Build.VERSION.SDK_INT >= 30 && details.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED
        Shield.scope.launch {
            val intel = if (CallerLookup.shouldLookUp(prefs.callerLookup, e164, Shield.demo)) withTimeoutOrNull(2500) {
                runCatching { ai.extratunnel.phone.cloud.CloudApi().apply { connectTimeoutMs = 1500; readTimeoutMs = 2000 }.number(e164!!) }.getOrNull()
                    ?.let { Intel(it.score, it.reports, it.label?.takeIf { l -> l != "unknown" }?.replace("_", " ")?.replaceFirstChar { ch -> ch.uppercase() }) }
            } else null
            val d = CallRules.decide(e164, prefs.blockedNumbers, prefs.silenceUnknown, failed, intel, Phones.myCountryCode(this@CallGuard),
                calledBefore = Phones.calledBefore(this@CallGuard, e164))
            val b = CallResponse.Builder()
            when (d.action) {
                CallAction.REJECT -> b.setDisallowCall(true).setRejectCall(true).setSkipNotification(false).setSkipCallLog(false)
                CallAction.SILENCE -> b.setSilenceCall(true)
                CallAction.ALLOW -> {}
            }
            respondToCall(details, b.build())
            val who = e164 ?: raw ?: "Hidden number"
            Log.i("ExtraTunnel", "call screened: ${d.action} (${d.label})")
            val kind = when (d.action) { CallAction.REJECT -> "blocked"; CallAction.SILENCE -> "flagged"; CallAction.ALLOW -> "scanned" }
            val verb = when (d.action) { CallAction.REJECT -> "Blocked"; CallAction.SILENCE -> "Silenced"; CallAction.ALLOW -> "Screened" }
            Shield.record(ShieldId.CALLS, kind, if (d.action == CallAction.ALLOW) 0 else if (d.score >= 80) 3 else 2,
                "$verb $who", "${d.label} · ${d.reason}", subject = who)
            Shield.prefs.bump("calls_screened")
            if (d.action != CallAction.ALLOW) Shield.prefs.bump("calls_blocked")
            if (d.action != CallAction.ALLOW || d.score >= 30) Alerts.call(this@CallGuard, who, "$verb: ${d.label}", d.reason)
        }
    }
}

object Phones {
    @Volatile private var util: PhoneNumberUtil? = null
    fun util(c: android.content.Context): PhoneNumberUtil = util ?: PhoneNumberUtil.createInstance(c.applicationContext).also { util = it }

    fun region(c: android.content.Context): String {
        val tm = c.getSystemService(android.telephony.TelephonyManager::class.java)
        return (tm?.simCountryIso?.ifBlank { null } ?: tm?.networkCountryIso?.ifBlank { null } ?: java.util.Locale.getDefault().country.ifBlank { "US" }).uppercase()
    }

    /** "+1 202-555-0147" for display. */
    fun pretty(c: android.content.Context, e164: String?): String = e164?.let {
        runCatching { util(c).format(util(c).parse(it, null), PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL) }.getOrDefault(it)
    } ?: ""

    fun myCountryCode(c: android.content.Context): String? = runCatching { "+" + util(c).getCountryCodeForRegion(region(c)) }.getOrNull()

    /**
     * Whether this phone has called [e164] before, from the call log. Null when the app may not read the call log
     * (it can only while it is the default phone app) or the number is hidden.
     */
    fun calledBefore(c: android.content.Context, e164: String?): Boolean? {
        if (e164.isNullOrBlank()) return null
        if (c.checkSelfPermission(android.Manifest.permission.READ_CALL_LOG) != android.content.pm.PackageManager.PERMISSION_GRANTED) return null
        return runCatching {
            c.contentResolver.query(android.provider.CallLog.Calls.CONTENT_URI, arrayOf(android.provider.CallLog.Calls.NUMBER),
                "${android.provider.CallLog.Calls.TYPE} = ?", arrayOf(android.provider.CallLog.Calls.OUTGOING_TYPE.toString()),
                "${android.provider.CallLog.Calls.DATE} DESC")?.use { cur ->
                var found = false
                var n = 0
                while (!found && n++ < 500 && cur.moveToNext()) found = e164(c, cur.getString(0)) == e164
                found
            }
        }.getOrNull()
    }

    fun e164(c: android.content.Context, raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val u = util(c)
            u.format(u.parse(raw, region(c)), PhoneNumberUtil.PhoneNumberFormat.E164)
        }.getOrNull() ?: raw.filter { it.isDigit() || it == '+' }.ifBlank { null }
    }
}
