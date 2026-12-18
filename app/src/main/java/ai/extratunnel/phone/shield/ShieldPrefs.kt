// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

/** Everything the shields remember, in the app's private storage. No secrets except the sign-in token. */
class ShieldPrefs(context: Context) {
    private val p: SharedPreferences = context.getSharedPreferences("shield", Context.MODE_PRIVATE)
    private val counters: SharedPreferences = context.getSharedPreferences("counters", Context.MODE_PRIVATE)

    private fun bool(k: String, d: Boolean) = p.getBoolean(k, d)
    private fun setBool(k: String, v: Boolean) = p.edit().putBoolean(k, v).apply()
    private fun str(k: String): String? = p.getString(k, null)
    private fun setStr(k: String, v: String?) = p.edit().apply { if (v == null) remove(k) else putString(k, v) }.apply()
    private fun set(k: String): Set<String> = p.getStringSet(k, emptySet())!!.toSet()
    private fun setSet(k: String, v: Set<String>) = p.edit().putStringSet(k, v).apply()

    // ---- account ----
    var token: String? get() = str("token"); set(v) = setStr("token", v)
    var phone: String? get() = str("phone"); set(v) = setStr("phone", v)
    var name: String? get() = str("name"); set(v) = setStr("name", v)
    var email: String? get() = str("email"); set(v) = setStr("email", v)
    var emailVerified: Boolean get() = bool("email_verified", false); set(v) = setBool("email_verified", v)
    /** The sign-in steps are done (or were finished in demo mode). */
    var signedIn: Boolean get() = bool("signed_in", false); set(v) = setBool("signed_in", v)
    var protectSeen: Boolean get() = bool("protect_seen", false); set(v) = setBool("protect_seen", v)
    var signedInDemo: Boolean get() = bool("signed_in_demo", false); set(v) = setBool("signed_in_demo", v)
    /** Using the app without an account. */
    var localOnly: Boolean get() = bool("local_only", false); set(v) = setBool("local_only", v)

    /** The cloud's id for this phone, and the random install id it is registered under. */
    var deviceId: String? get() = str("device_id"); set(v) = setStr("device_id", v)
    val installId: String get() = str("install_id") ?: java.util.UUID.randomUUID().toString().also { setStr("install_id", it) }
    var postureAt: Long get() = p.getLong("posture_at", 0); set(v) = p.edit().putLong("posture_at", v).apply()

    // ---- demo mode (debug builds only) ----
    var demo: Boolean get() = bool("demo", false); set(v) = setBool("demo", v)

    // ---- calls ----
    var callsOn: Boolean get() = bool("calls_on", true); set(v) = setBool("calls_on", v)
    var silenceUnknown: Boolean get() = bool("silence_unknown", false); set(v) = setBool("silence_unknown", v)
    var blockedNumbers: Set<String> get() = set("blocked_numbers"); set(v) = setSet("blocked_numbers", v)
    /** "Look up unknown callers": send an unknown caller's number to ExtraTunnel for community reports. Off by default. */
    var callerLookup: Boolean get() = bool("caller_lookup", ai.extratunnel.phone.guard.CallerLookup.DEFAULT_ON); set(v) = setBool("caller_lookup", v)
    /** Name this phone after its owner ("Alex's phone") in the account. Off: it is registered as "Android phone". */
    var shareDeviceName: Boolean get() = bool("share_device_name", false); set(v) = setBool("share_device_name", v)

    // ---- messages and notifications ----
    var messagesOn: Boolean get() = bool("messages_on", true); set(v) = setBool("messages_on", v)
    var notifsOn: Boolean get() = bool("notifs_on", true); set(v) = setBool("notifs_on", v)
    /** Remove the original notification when it is a clear scam (it stays in the receipts). */
    var hideScams: Boolean get() = bool("hide_scams", false); set(v) = setBool("hide_scams", v)

    // ---- DNS shield and firewall ----
    var dnsOn: Boolean get() = bool("dns_on", false); set(v) = setBool("dns_on", v)
    var firewallOn: Boolean get() = bool("firewall_on", true); set(v) = setBool("firewall_on", v)
    var blockTrackers: Boolean get() = bool("block_trackers", true); set(v) = setBool("block_trackers", v)
    var blockPhishing: Boolean get() = bool("block_phishing", true); set(v) = setBool("block_phishing", v)
    /** "pkg|wifi" and "pkg|mobile": the networks an app may not use. */
    var firewallRules: Set<String> get() = set("fw_rules"); set(v) = setSet("fw_rules", v)
    var intelRefreshedAt: Long get() = p.getLong("intel_at", 0); set(v) = p.edit().putLong("intel_at", v).apply()
    var intelVersion: String? get() = str("intel_version"); set(v) = setStr("intel_version", v)
    var intelCount: Int get() = p.getInt("intel_n", 0); set(v) = p.edit().putInt("intel_n", v).apply()

    // ---- links ----
    var seenDomains: Set<String> get() = set("seen_domains"); set(v) = setSet("seen_domains", v.take(3000).toSet())

    // ---- identity ----
    var breachCheckedAt: Long get() = p.getLong("breach_at", 0); set(v) = p.edit().putLong("breach_at", v).apply()
    var breachJson: String? get() = str("breach_json"); set(v) = setStr("breach_json", v)
    var breachesResolved: Boolean get() = bool("breach_resolved", false); set(v) = setBool("breach_resolved", v)
    var passwordsChecked: Int get() = p.getInt("pw_checked", 0); set(v) = p.edit().putInt("pw_checked", v).apply()
    var passwordsLeaked: Int get() = p.getInt("pw_leaked", 0); set(v) = p.edit().putInt("pw_leaked", v).apply()

    // ---- AI: the on-phone monitor and sealing ----
    /** Note which apps reach AI services (needs the DNS shield running). On by default. */
    var aiWatch: Boolean get() = bool("ai_watch", true); set(v) = setBool("ai_watch", v)
    /** Private details sealed on this phone, all time. */
    var sealTotal: Int get() = p.getInt("seal_total", 0); set(v) = p.edit().putInt("seal_total", v).apply()
    /** The person has sealed something on this phone at least once (selected text, share or the pad). */
    var sealUsed: Boolean get() = bool("seal_used", false); set(v) = setBool("seal_used", v)

    // ---- waitlists ----
    var waitSecure: Boolean get() = bool("wait_secure", false); set(v) = setBool("wait_secure", v)
    var waitFamily: Boolean get() = bool("wait_family", false); set(v) = setBool("wait_family", v)

    // ---- Wi-Fi memory: the router's radio address per network, to notice a swap ----
    fun routerFor(ssid: String): String? = str("router:$ssid")
    fun setRouterFor(ssid: String, bssid: String) = setStr("router:$ssid", bssid)

    // ---- daily counters ----
    fun bump(name: String, by: Int = 1, day: LocalDate = LocalDate.now()) {
        val k = "$day:$name"
        counters.edit().putInt(k, counters.getInt(k, 0) + by).apply()
    }

    fun count(name: String, day: LocalDate = LocalDate.now()): Int = counters.getInt("$day:$name", 0)

    fun countDays(name: String, days: Int): List<Pair<LocalDate, Int>> {
        val today = LocalDate.now()
        return (days - 1 downTo 0).map { today.minusDays(it.toLong()) }.map { it to count(name, it) }
    }

    /** The sum of a daily counter over the last [days] days, today included. */
    fun sumDays(name: String, days: Int): Int = countDays(name, days).sumOf { it.second }

    fun clearAccount() {
        p.edit().remove("token").remove("phone").remove("name").remove("email").remove("email_verified")
            .remove("signed_in").remove("signed_in_demo").remove("local_only").remove("protect_seen").remove("device_id").remove("posture_at")
            .remove("breach_json").remove("breach_at").apply()
    }
}
