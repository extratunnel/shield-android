// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import kotlin.math.roundToInt

/**
 * The shared check ids. The same strings are used by the Insights module's compliance map and by the cloud,
 * so never rename one. Weights match the Insights module's CheckCatalog and add up to 100.
 */
object Checks {
    const val SCREEN_LOCK = "screen_lock"
    const val ENCRYPTION = "encryption"
    const val PATCH_RECENT = "patch_recent"
    const val NO_ROOT = "no_root"
    const val BOOTLOADER_LOCKED = "bootloader_locked"
    const val PLAY_PROTECT = "play_protect"
    const val USB_DEBUG_OFF = "usb_debug_off"
    const val DEV_OPTIONS_OFF = "dev_options_off"
    const val UNKNOWN_SOURCES_OFF = "unknown_sources_off"
    const val WIFI_SECURE = "wifi_secure"
    const val PRIVATE_DNS = "private_dns"
    const val DNS_SHIELD_ON = "dns_shield_on"
    const val FIREWALL_ON = "firewall_on"
    const val CALL_SCREENING_ON = "call_screening_on"
    const val NOTIF_GUARD_ON = "notif_guard_on"
    const val NO_RISKY_APPS = "no_risky_apps"
    const val NO_SCREEN_SHARE_RUNNING = "no_screen_share_running"
    const val BREACH_CLEAR = "breach_clear"
    const val PASSWORD_SAFE = "password_safe"
    const val AI_SHIELD_ON = "ai_shield_on"
    const val LAN_NO_UNKNOWN = "lan_no_unknown"
    const val NO_OPEN_PORTS = "no_open_ports"
    const val TLS_NOT_INTERCEPTED = "tls_not_intercepted"

    data class Info(val id: String, val title: String, val weight: Int, val shield: ShieldId, val fix: String)

    val all: List<Info> = listOf(
        Info(SCREEN_LOCK, "Screen lock", 8, ShieldId.DEVICE, "Set a screen lock"),
        Info(ENCRYPTION, "Storage encryption", 8, ShieldId.DEVICE, "Turn on encryption"),
        Info(PATCH_RECENT, "Security patch", 7, ShieldId.DEVICE, "Check for updates"),
        Info(NO_ROOT, "Root access", 6, ShieldId.DEVICE, "Remove root"),
        Info(BOOTLOADER_LOCKED, "Bootloader", 4, ShieldId.DEVICE, "Lock the bootloader"),
        Info(PLAY_PROTECT, "Play Protect", 4, ShieldId.DEVICE, "Turn on Play Protect"),
        Info(USB_DEBUG_OFF, "USB debugging", 3, ShieldId.DEVICE, "Turn off USB debugging"),
        Info(DEV_OPTIONS_OFF, "Developer options", 2, ShieldId.DEVICE, "Turn off developer options"),
        Info(UNKNOWN_SOURCES_OFF, "Installs from unknown sources", 4, ShieldId.DEVICE, "Review install permissions"),
        Info(WIFI_SECURE, "Secure Wi-Fi", 4, ShieldId.WIFI, "Review this Wi-Fi"),
        Info(PRIVATE_DNS, "Private DNS", 3, ShieldId.WIFI, "Turn on Private DNS"),
        Info(DNS_SHIELD_ON, "DNS shield", 4, ShieldId.DNS, "Turn on the DNS shield"),
        Info(FIREWALL_ON, "Per-app DNS blocking", 4, ShieldId.DNS, "Turn on per-app DNS blocking"),
        Info(CALL_SCREENING_ON, "Call screening", 3, ShieldId.CALLS, "Screen calls"),
        Info(NOTIF_GUARD_ON, "Notification guard", 3, ShieldId.MESSAGES, "Scan messages"),
        Info(NO_RISKY_APPS, "Risky apps", 6, ShieldId.APPS, "Review risky apps"),
        Info(NO_SCREEN_SHARE_RUNNING, "Screen sharing", 3, ShieldId.APPS, "Stop screen sharing"),
        Info(BREACH_CLEAR, "Data breaches", 4, ShieldId.IDENTITY, "Check your email"),
        Info(PASSWORD_SAFE, "Leaked passwords", 4, ShieldId.IDENTITY, "Check a password"),
        Info(AI_SHIELD_ON, "AI shield", 7, ShieldId.AI, "Turn on AI protection"),
        Info(LAN_NO_UNKNOWN, "Unknown devices on Wi-Fi", 2, ShieldId.WIFI, "Review devices"),
        Info(NO_OPEN_PORTS, "Open ports", 3, ShieldId.WIFI, "Review open ports"),
        Info(TLS_NOT_INTERCEPTED, "Traffic interception", 4, ShieldId.WIFI, "Review certificates"),
    )

    val ALL: List<String> = all.map { it.id }
    private val byId = all.associateBy { it.id }
    operator fun get(id: String): Info? = byId[id]
}

/** The state of one check; [wire] is the lower-case string the compliance map and the cloud use. */
enum class CheckState(val wire: String) { PASS("pass"), FAIL("fail"), UNKNOWN("unknown"), NOT_APPLICABLE("not_applicable") }

/** One measured check: its state and, in a few words, what was seen ("Patch from 5 Nov 2026"). */
data class CheckResult(val id: String, val state: CheckState, val detail: String = "")

enum class Verdict(val label: String) { PROTECTED("Protected"), LOOKS_GOOD("Looks good so far"), NEEDS_YOU("Needs you"), AT_RISK("At risk") }

/**
 * The 0..100 health score. PASS earns a check's full weight, UNKNOWN half, FAIL none; NOT_APPLICABLE and checks
 * not measured yet leave the total, and what is left is rescaled to 100 (the same rule as the Insights module).
 */
object Score {
    fun compute(states: Map<String, CheckState>): Int {
        var total = 0
        var earned = 0f
        for (info in Checks.all) {
            val s = states[info.id] ?: continue
            if (s == CheckState.NOT_APPLICABLE) continue
            total += info.weight
            earned += when (s) { CheckState.PASS -> info.weight.toFloat(); CheckState.UNKNOWN -> info.weight / 2f; else -> 0f }
        }
        return if (total == 0) 0 else (earned * 100f / total).roundToInt().coerceIn(0, 100)
    }

    /**
     * At risk below 55 or with a critical failure (root, no screen lock, intercepted TLS, screen shared); needs you
     * below 85 or with any failure. Protected only when every check has run: with checks not run yet it is
     * "Looks good so far".
     */
    fun verdict(score: Int, states: Map<String, CheckState>): Verdict {
        val critical = listOf(Checks.NO_ROOT, Checks.SCREEN_LOCK, Checks.TLS_NOT_INTERCEPTED, Checks.NO_SCREEN_SHARE_RUNNING)
            .any { states[it] == CheckState.FAIL }
        return when {
            score < 55 || critical -> Verdict.AT_RISK
            score < 85 || states.values.any { it == CheckState.FAIL } -> Verdict.NEEDS_YOU
            states.values.any { it == CheckState.UNKNOWN } -> Verdict.LOOKS_GOOD
            else -> Verdict.PROTECTED
        }
    }

    /** The failing (then unknown) check worth the most points, skipping ones that need hardware work. */
    fun fixNext(states: Map<String, CheckState>, skip: Set<String> = emptySet()): Checks.Info? {
        val later = setOf(Checks.BOOTLOADER_LOCKED, Checks.NO_ROOT)
        val candidates = Checks.all.filter { it.id !in skip }
        return candidates.filter { states[it.id] == CheckState.FAIL && it.id !in later }.maxByOrNull { it.weight }
            ?: candidates.filter { states[it.id] == CheckState.FAIL }.maxByOrNull { it.weight }
            ?: candidates.filter { states[it.id] == CheckState.UNKNOWN && it.id !in later }.maxByOrNull { it.weight }
    }
}

/**
 * The shields: ten that work today, plus Secure calls & chat and the Family & company console, which are coming.
 * [checks] are the shared checks each one owns. [live] is false for the two that are coming.
 */
enum class ShieldId(val key: String, val title: String, val short: String, val checks: List<String>, val live: Boolean = true) {
    CALLS("calls", "Spam & scam calls", "Calls", listOf(Checks.CALL_SCREENING_ON)),
    MESSAGES("messages", "Scam messages", "Messages", listOf(Checks.NOTIF_GUARD_ON)),
    NOTIFS("notifications", "Notification guard", "Alerts", listOf(Checks.NOTIF_GUARD_ON)),
    LINKS("links", "Safe links & QR", "Links & QR", emptyList()),
    APPS("apps", "Risky apps", "Apps", listOf(Checks.NO_RISKY_APPS, Checks.NO_SCREEN_SHARE_RUNNING)),
    DEVICE("device", "Device health", "Device", listOf(
        Checks.SCREEN_LOCK, Checks.ENCRYPTION, Checks.PATCH_RECENT, Checks.NO_ROOT, Checks.BOOTLOADER_LOCKED,
        Checks.PLAY_PROTECT, Checks.USB_DEBUG_OFF, Checks.DEV_OPTIONS_OFF, Checks.UNKNOWN_SOURCES_OFF,
    )),
    WIFI("wifi", "Wi-Fi & network", "Wi-Fi", listOf(
        Checks.WIFI_SECURE, Checks.PRIVATE_DNS, Checks.LAN_NO_UNKNOWN, Checks.NO_OPEN_PORTS, Checks.TLS_NOT_INTERCEPTED,
    )),
    DNS("dns", "DNS shield & per-app blocking", "DNS", listOf(Checks.DNS_SHIELD_ON, Checks.FIREWALL_ON)),
    IDENTITY("identity", "Identity & breaches", "Identity", listOf(Checks.BREACH_CLEAR, Checks.PASSWORD_SAFE)),
    AI("ai", "AI shield", "AI", listOf(Checks.AI_SHIELD_ON)),
    SECURE("secure", "Secure calls & chat", "Secure", emptyList(), live = false),
    FAMILY("family", "Family & company", "Family", emptyList(), live = false);

    companion object {
        fun of(key: String): ShieldId? = entries.firstOrNull { it.key == key }
        /** The shields that work today, and the ones that are coming (the one count the app shows). */
        val liveCount: Int get() = entries.count { it.live }
        val comingCount: Int get() = entries.count { !it.live }
    }
}
