// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.model

/** The shared check ids. The host app reports a [CheckState] for each one it can measure. */
object CheckIds {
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

    val ALL: List<String> = listOf(
        SCREEN_LOCK, ENCRYPTION, PATCH_RECENT, NO_ROOT, BOOTLOADER_LOCKED, PLAY_PROTECT, USB_DEBUG_OFF,
        DEV_OPTIONS_OFF, UNKNOWN_SOURCES_OFF, WIFI_SECURE, PRIVATE_DNS, DNS_SHIELD_ON, FIREWALL_ON,
        CALL_SCREENING_ON, NOTIF_GUARD_ON, NO_RISKY_APPS, NO_SCREEN_SHARE_RUNNING, BREACH_CLEAR,
        PASSWORD_SAFE, AI_SHIELD_ON, LAN_NO_UNKNOWN, NO_OPEN_PORTS, TLS_NOT_INTERCEPTED,
    )
}
