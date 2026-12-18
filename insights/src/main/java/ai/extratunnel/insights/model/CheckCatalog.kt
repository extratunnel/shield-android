// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.model

/** The area of protection a check belongs to. Used for the radar and the score breakdown. */
enum class CheckGroup(val label: String) {
    DEVICE("Device"),
    NETWORK("Network"),
    APPS("Apps"),
    CALLS("Calls + texts"),
    IDENTITY("Identity"),
    AI("AI shield"),
}

/** Plain-language facts about one check: what it is, how much it weighs, and one line each for pass and fail. */
data class CheckInfo(
    val id: String,
    val title: String,
    val group: CheckGroup,
    /** Share of the 100-point score. All weights add up to 100. */
    val weight: Int,
    val passWhy: String,
    val failWhy: String,
)

object CheckCatalog {
    val all: List<CheckInfo> = listOf(
        CheckInfo(CheckIds.SCREEN_LOCK, "Screen lock", CheckGroup.DEVICE, 8,
            "A PIN, pattern or biometric guards the phone.", "Anyone holding the phone can open it."),
        CheckInfo(CheckIds.ENCRYPTION, "Storage encryption", CheckGroup.DEVICE, 8,
            "Everything stored is encrypted at rest.", "Stored data is readable if the phone is taken."),
        CheckInfo(CheckIds.PATCH_RECENT, "Security patch", CheckGroup.DEVICE, 7,
            "The security patch is less than 90 days old.", "The security patch is over 90 days old."),
        CheckInfo(CheckIds.NO_ROOT, "Not rooted", CheckGroup.DEVICE, 6,
            "Apps cannot get root access.", "Root access lets any app bypass Android's walls."),
        CheckInfo(CheckIds.BOOTLOADER_LOCKED, "Bootloader locked", CheckGroup.DEVICE, 4,
            "Only signed system software can boot.", "Modified system software could boot."),
        CheckInfo(CheckIds.PLAY_PROTECT, "Play Protect", CheckGroup.DEVICE, 4,
            "Google scans apps for malware.", "Built-in malware scanning is off."),
        CheckInfo(CheckIds.USB_DEBUG_OFF, "USB debugging off", CheckGroup.DEVICE, 3,
            "A cable cannot control the phone.", "A computer on the cable can control the phone."),
        CheckInfo(CheckIds.DEV_OPTIONS_OFF, "Developer options off", CheckGroup.DEVICE, 2,
            "Advanced debug switches are hidden.", "Debug switches that weaken security are on."),
        CheckInfo(CheckIds.UNKNOWN_SOURCES_OFF, "Unknown sources off", CheckGroup.DEVICE, 4,
            "Apps only come from trusted stores.", "Apps can be installed from anywhere."),
        CheckInfo(CheckIds.WIFI_SECURE, "Secure Wi-Fi", CheckGroup.NETWORK, 4,
            "This Wi-Fi uses WPA2 or WPA3.", "This Wi-Fi is open or uses weak WEP."),
        CheckInfo(CheckIds.PRIVATE_DNS, "Private DNS", CheckGroup.NETWORK, 3,
            "Name lookups are encrypted.", "Name lookups travel in the clear."),
        CheckInfo(CheckIds.DNS_SHIELD_ON, "DNS shield", CheckGroup.NETWORK, 4,
            "Known bad domains are blocked.", "Known bad domains are not blocked."),
        CheckInfo(CheckIds.FIREWALL_ON, "Per-app DNS blocking", CheckGroup.NETWORK, 4,
            "Per-app DNS rules are on.", "Per-app DNS rules are off."),
        CheckInfo(CheckIds.LAN_NO_UNKNOWN, "No unknown LAN devices", CheckGroup.NETWORK, 2,
            "Every device on this network is known.", "Unknown devices share this network."),
        CheckInfo(CheckIds.NO_OPEN_PORTS, "No open ports", CheckGroup.NETWORK, 3,
            "Nothing on the phone listens for strangers.", "A service on the phone accepts connections."),
        CheckInfo(CheckIds.TLS_NOT_INTERCEPTED, "TLS not intercepted", CheckGroup.NETWORK, 4,
            "Encrypted traffic reaches the real servers.", "Something is reading encrypted traffic."),
        CheckInfo(CheckIds.CALL_SCREENING_ON, "Call screening", CheckGroup.CALLS, 3,
            "Scam and spam calls are screened.", "Scam calls ring straight through."),
        CheckInfo(CheckIds.NOTIF_GUARD_ON, "Notification guard", CheckGroup.CALLS, 3,
            "Phishing links in texts are caught.", "Phishing links in texts are not checked."),
        CheckInfo(CheckIds.NO_RISKY_APPS, "No risky apps", CheckGroup.APPS, 6,
            "No installed app is high risk.", "A high-risk app is installed."),
        CheckInfo(CheckIds.NO_SCREEN_SHARE_RUNNING, "No screen sharing", CheckGroup.APPS, 3,
            "No app is recording or sharing the screen.", "An app can see your screen right now."),
        CheckInfo(CheckIds.BREACH_CLEAR, "No open breaches", CheckGroup.IDENTITY, 4,
            "Your accounts are not in unresolved breaches.", "An account is in a breach you have not acted on."),
        CheckInfo(CheckIds.PASSWORD_SAFE, "Passwords safe", CheckGroup.IDENTITY, 4,
            "No reused or leaked passwords found.", "A reused or leaked password was found."),
        CheckInfo(CheckIds.AI_SHIELD_ON, "AI shield", CheckGroup.AI, 7,
            "Private data is sealed before it reaches AI tools.", "Private data can reach AI tools as is."),
    )

    private val byId = all.associateBy { it.id }

    operator fun get(id: String): CheckInfo? = byId[id]

    fun title(id: String): String = byId[id]?.title ?: id.replace('_', ' ').replaceFirstChar { it.uppercase() }
}
