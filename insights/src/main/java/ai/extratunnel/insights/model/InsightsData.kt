// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.model

import java.time.LocalDate

/*
 * The public data contract for the Insights module. The host app maps its real data into these
 * plain, immutable classes; the module never reads system APIs itself. Everything has a default so a
 * host can fill in what it has and leave the rest empty: every chart copes with empty input.
 *
 * Conventions
 *  - Timestamps are epoch milliseconds (UTC). Days are java.time.LocalDate in the device's zone.
 *  - Bytes are Long. Percentages are 0..100. Scores are 0..100.
 *  - Countries are ISO 3166-1 alpha-2, upper case ("US", "DE").
 *  - Lists may be in any order; the module sorts what it needs.
 */

/** State of one device check. See [CheckIds] for the shared ids. */
enum class CheckState { PASS, FAIL, UNKNOWN, NOT_APPLICABLE }

/** The protection layers ("shields") an event can come from. */
enum class Shield { CALLS, MESSAGES, NOTIFICATIONS, APPS, NETWORK, DNS, FIREWALL, DEVICE, IDENTITY, AI }

/** What a shield did. */
enum class EventKind { BLOCKED, SEALED, ALLOWED, FLAGGED, FIXED, SCANNED }

enum class Severity { INFO, LOW, MEDIUM, HIGH, CRITICAL }

/** One value for one day, e.g. a daily score. */
data class DayValue(val day: LocalDate, val value: Float)

/** One thing a shield saw or did. [country] is where a network connection was headed, if known. */
data class SecurityEvent(
    val timeMillis: Long,
    val shield: Shield,
    val kind: EventKind,
    val severity: Severity = Severity.LOW,
    val app: String? = null,
    val domain: String? = null,
    val country: String? = null,
    val title: String? = null,
)

data class CallDay(
    val day: LocalDate,
    val total: Int,
    val screened: Int = 0,
    val blocked: Int = 0,
    val spam: Int = 0,
    val scamLikely: Int = 0,
)

/** [durationsSec]: durations of recent answered calls, used for a histogram. */
data class CallStats(
    val daily: List<CallDay> = emptyList(),
    val durationsSec: List<Int> = emptyList(),
)

data class MessageDay(
    val day: LocalDate,
    val total: Int,
    val flagged: Int = 0,
    val links: Int = 0,
    val blockedLinks: Int = 0,
)

data class MessageStats(val daily: List<MessageDay> = emptyList())

/** One installed app and why it is (or is not) risky. [riskScore] is 0 (fine) .. 100 (dangerous). */
data class AppRisk(
    val packageName: String,
    val label: String,
    val riskScore: Int,
    val reasons: List<String> = emptyList(),
    val permissions: List<String> = emptyList(),
    val installer: String? = null,
    val sizeBytes: Long = 0,
    val lastUsedMillis: Long? = null,
)

data class LanDevice(
    val ip: String,
    val mac: String? = null,
    val vendor: String? = null,
    val hostname: String? = null,
    val firstSeenMillis: Long? = null,
    val isGateway: Boolean = false,
    val isThisDevice: Boolean = false,
    /** True when the person has marked this device as theirs / known. */
    val known: Boolean = false,
)

data class OpenPort(val port: Int, val protocol: String = "tcp", val service: String? = null, val host: String? = null)

data class BlockedDomain(val domain: String, val count: Int, val category: String, val country: String? = null)

/** Data one app used on one day, split by network. */
data class AppDataUsage(
    val packageName: String,
    val label: String,
    val day: LocalDate,
    val wifiBytes: Long,
    val mobileBytes: Long,
)

data class NetworkInfo(
    val ssid: String? = null,
    /** "WPA3", "WPA2", "WEP", "OPEN", or null when not on Wi-Fi. */
    val security: String? = null,
    val bssid: String? = null,
    val gateway: String? = null,
    val dnsServers: List<String> = emptyList(),
    /** Private DNS hostname when set, null when off or automatic. */
    val privateDns: String? = null,
    val vpnActive: Boolean = false,
    val lanDevices: List<LanDevice> = emptyList(),
    val openPorts: List<OpenPort> = emptyList(),
    val blockedDomains: List<BlockedDomain> = emptyList(),
    val dataUsage: List<AppDataUsage> = emptyList(),
)

data class StorageSlice(val category: String, val bytes: Long)

data class BatteryPoint(val timeMillis: Long, val percent: Int, val charging: Boolean = false, val tempC: Float? = null)

data class DeviceInfo(
    val model: String? = null,
    val osVersion: String? = null,
    val patchDate: LocalDate? = null,
    val storageTotalBytes: Long = 0,
    val storage: List<StorageSlice> = emptyList(),
    val ramUsedBytes: Long = 0,
    val ramTotalBytes: Long = 0,
    val batteryHistory: List<BatteryPoint> = emptyList(),
)

data class Breach(val name: String, val date: LocalDate, val dataClasses: List<String> = emptyList(), val accounts: Long? = null)

/** What the AI shield sealed on one day, by data type ("email", "card", "name", ...). */
data class AiShieldDay(val day: LocalDate, val sealedByType: Map<String, Int>)

data class AiProvider(val name: String, val requests: Int, val sealed: Int)

data class AiShieldStats(val daily: List<AiShieldDay> = emptyList(), val providers: List<AiProvider> = emptyList())

/** AI calls seen on one day, by AI service name ("ChatGPT", "Claude", ...). A call is an app reaching the service. */
data class AiCallDay(val day: LocalDate, val byService: Map<String, Int>)

/** One app that reached AI services: how often, which ones, and how many details were sealed for it. */
data class AiAppUse(
    val packageName: String?,
    val label: String,
    val calls: Int,
    val services: List<String> = emptyList(),
    val sealed: Int = 0,
)

/**
 * Which apps talked to which AI services and when. The host sees this from DNS lookups: it knows that an app
 * reached an AI service, not what was said.
 */
data class AiActivityStats(val daily: List<AiCallDay> = emptyList(), val apps: List<AiAppUse> = emptyList())

/** Scan-to-fix funnel. Null in [InsightsData.funnel] means "derive it from events". */
data class FunnelStats(val scanned: Int, val flagged: Int, val reviewed: Int, val fixed: Int)

/** Everything the Insights screen shows. */
data class InsightsData(
    val score: Int,
    val scoreHistory: List<DayValue> = emptyList(),
    val events: List<SecurityEvent> = emptyList(),
    val callStats: CallStats = CallStats(),
    val messageStats: MessageStats = MessageStats(),
    val appRisks: List<AppRisk> = emptyList(),
    val network: NetworkInfo = NetworkInfo(),
    val device: DeviceInfo = DeviceInfo(),
    val breaches: List<Breach> = emptyList(),
    val aiShield: AiShieldStats = AiShieldStats(),
    val receipts: Int = 0,
    val checks: Map<String, CheckState> = emptyMap(),
    val funnel: FunnelStats? = null,
    /** "Now" for every relative range (24h / 7d / 30d). Defaults to the wall clock. */
    val nowMillis: Long = System.currentTimeMillis(),
    /** AI calls seen on the phone. Empty when the host does not watch for them. */
    val aiActivity: AiActivityStats = AiActivityStats(),
)

/** Where the host should go when the person taps through from a chart or card. */
sealed interface Destination {
    data class Check(val checkId: String) : Destination
    data class App(val packageName: String) : Destination
    data class Domain(val domain: String) : Destination
    data class LanHost(val ip: String) : Destination
    data class BreachDetail(val name: String) : Destination
    data object Compliance : Destination
    data object Receipts : Destination
}
