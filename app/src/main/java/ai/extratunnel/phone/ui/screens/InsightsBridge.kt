// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.insights.model.AiActivityStats
import ai.extratunnel.insights.model.AiAppUse
import ai.extratunnel.insights.model.AiCallDay
import ai.extratunnel.insights.model.AiProvider
import ai.extratunnel.insights.model.AiShieldDay
import ai.extratunnel.insights.model.AiShieldStats
import ai.extratunnel.insights.model.AppDataUsage
import ai.extratunnel.phone.ai.AiServices
import ai.extratunnel.phone.ai.AiStats
import ai.extratunnel.phone.data.AiCallDao
import ai.extratunnel.phone.seal.SealType
import ai.extratunnel.insights.model.AppRisk
import ai.extratunnel.insights.model.BlockedDomain
import ai.extratunnel.insights.model.Breach
import ai.extratunnel.insights.model.CallDay
import ai.extratunnel.insights.model.CallStats
import ai.extratunnel.insights.model.DayValue
import ai.extratunnel.insights.model.DeviceInfo
import ai.extratunnel.insights.model.EventKind
import ai.extratunnel.insights.model.InsightsData
import ai.extratunnel.insights.model.LanDevice
import ai.extratunnel.insights.model.MessageDay
import ai.extratunnel.insights.model.MessageStats
import ai.extratunnel.insights.model.NetworkInfo
import ai.extratunnel.insights.model.OpenPort
import ai.extratunnel.insights.model.SampleData
import ai.extratunnel.insights.model.SecurityEvent
import ai.extratunnel.insights.model.Severity
import ai.extratunnel.insights.model.StorageSlice
import ai.extratunnel.phone.data.Receipt
import ai.extratunnel.phone.scam.Blocklist
import ai.extratunnel.phone.shield.CheckState
import ai.extratunnel.phone.shield.DataUsage
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldState
import ai.extratunnel.insights.model.CheckState as ICheckState
import ai.extratunnel.insights.model.Shield as IShield
import kotlinx.coroutines.flow.firstOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Maps what this phone really measured into the Insights module's data classes. In demo mode (debug builds
 * only) the module's own SampleData is shown instead, under the DEMO ribbon.
 */
object InsightsBridge {
    /** The last data built, so the menu and a section screen open without a second wait. */
    @Volatile var cached: InsightsData? = null
        private set

    /** Every name SealStore counts under "seal_kind:<name>". */
    private val sealKinds: List<String> by lazy {
        (SealType.entries.map { it.label } + listOf("IBAN", "SSN", "Aadhaar", "PAN", "National ID", "Tax ID", "token", "private key", "password", "secret", "API key")).distinct()
    }

    fun checks(st: ShieldState): Map<String, ICheckState> = st.checks.mapValues { (_, r) ->
        when (r.state) { CheckState.PASS -> ICheckState.PASS; CheckState.FAIL -> ICheckState.FAIL
            CheckState.UNKNOWN -> ICheckState.UNKNOWN; CheckState.NOT_APPLICABLE -> ICheckState.NOT_APPLICABLE }
    }

    private fun shieldOf(r: Receipt): IShield = when (r.shield) {
        "calls" -> IShield.CALLS; "messages" -> IShield.MESSAGES; "notifications" -> IShield.NOTIFICATIONS
        "apps" -> IShield.APPS; "device" -> IShield.DEVICE; "identity" -> IShield.IDENTITY; "ai" -> IShield.AI
        "dns" -> if (isAppRule(r.title)) IShield.FIREWALL else IShield.DNS
        else -> IShield.NETWORK
    }

    /** A per-app DNS rule's receipt ("Per-app rule stopped …"; "Firewall stopped …" before 1.3.2). */
    private fun isAppRule(title: String) = title.startsWith("Per-app rule") || title.startsWith("Firewall")

    private fun kindOf(k: String) = when (k) {
        "blocked" -> EventKind.BLOCKED; "flagged" -> EventKind.FLAGGED; "sealed" -> EventKind.SEALED
        "fixed" -> EventKind.FIXED; "allowed" -> EventKind.ALLOWED; else -> EventKind.SCANNED
    }

    private fun sevOf(s: Int) = when (s) { 0 -> Severity.INFO; 1 -> Severity.LOW; 2 -> Severity.MEDIUM; 3 -> Severity.HIGH; else -> Severity.CRITICAL }

    private fun looksLikeDomain(s: String?) = s != null && s.contains('.') && !s.contains(' ') && !s.startsWith("+") && !s.contains('@') &&
        !Regex("""^\d+\.\d+\.\d+\.\d+$""").matches(s) && !s.startsWith("com.")

    /** Built off the main thread: reads Room and Android's usage counters. */
    suspend fun build(st: ShieldState): InsightsData {
        val now = System.currentTimeMillis()
        if (Shield.demo) return SampleData.generate(nowMillis = now).also { cached = it }
        val zone = ZoneId.systemDefault()
        val p = Shield.prefs
        val since = now - 90L * 86_400_000
        val rows = Shield.db.receipts().since(since).filter { !it.demo }
        val events = rows.map { r ->
            // Tracker blocks and the person's own per-app rules are not threats: they stay in the DNS charts as
            // activity, but not in "Threats blocked" and the threat charts (which count blocked and flagged).
            val notThreat = r.shield == "dns" && r.kind == "blocked" && (r.detail.startsWith("tracker") || isAppRule(r.title))
            SecurityEvent(r.ts, shieldOf(r), if (notThreat) EventKind.SCANNED else kindOf(r.kind), if (notThreat) Severity.INFO else sevOf(r.severity),
                r.app, r.subject?.takeIf(::looksLikeDomain), null, r.title)
        }
        val today = LocalDate.now()
        val days = (89 downTo 0).map { today.minusDays(it.toLong()) }
        val scores = runCatching { Shield.db.scores().recent(90).firstOrNull() }.getOrNull() ?: emptyList()
        val history = scores.mapNotNull { s -> runCatching { DayValue(LocalDate.parse(s.day), s.score.toFloat()) }.getOrNull() }.sortedBy { it.day }
        val calls = days.map { d -> CallDay(d, p.count("calls_screened", d), p.count("calls_screened", d), p.count("calls_blocked", d), p.count("calls_blocked", d), 0) }
            .filter { it.total > 0 || it.day >= today.minusDays(29) }
        val msgs = days.map { d ->
            MessageDay(d, p.count("msg_scanned", d) + p.count("notif_scanned", d), p.count("msg_flagged", d) + p.count("notif_flagged", d),
                p.count("links_checked", d), p.count("msg_flagged", d))
        }.filter { it.total > 0 || it.day >= today.minusDays(29) }
        val apps = st.apps?.apps?.map { a ->
            AppRisk(a.pkg, a.label, a.risk, a.reasons, a.permissions, a.installer, a.sizeBytes, a.lastUsed)
        } ?: emptyList()
        val w = st.wifi
        val lanRows = Shield.lanKey(w)?.let { Shield.db.lan().list(it) } ?: emptyList()
        val lan = lanRows.map { r -> LanDevice(r.ip, null, r.kind, r.name, r.firstSeen, r.ip == w?.gateway, r.ip == w?.ipv4, r.known) }
        val blockedDns = rows.filter { it.shield == "dns" && it.kind == "blocked" && it.subject != null }
            .groupBy { it.subject!! }.map { (d, list) ->
                BlockedDomain(d, list.size, when {
                    isAppRule(list.first().title) -> "Per-app rule"
                    list.first().detail.startsWith("phishing") -> "Phishing"
                    list.first().detail.startsWith("tracker") -> "Trackers"
                    else -> "Blocked"
                })
            } + st.dnsLog.filter { it.blocked != null }.groupBy { it.name }.map { (d, l) -> BlockedDomain(d, l.size, Blocklist.label(l.first().blocked!!).replaceFirstChar { it.uppercase() }) }
        val usage = if (st.perms.usageAccess) runCatching { DataUsage.daily(Shield.app, 30) }.getOrDefault(emptyList())
            .map { AppDataUsage(it.pkg, it.label, it.day, it.wifi, it.mobile) } else emptyList()
        val sec = when (w?.security) { null -> null; "Open", "Enhanced Open" -> "OPEN"; "WEP" -> "WEP"; else -> if (w.security.contains("WPA3")) "WPA3" else "WPA2" }
        val network = NetworkInfo(
            ssid = w?.ssid, security = sec, bssid = w?.bssid, gateway = w?.gateway, dnsServers = w?.dnsServers ?: emptyList(),
            privateDns = st.dns?.takeIf { it.privateDnsActive }?.privateDnsHost, vpnActive = st.vpn?.anyVpn == true,
            lanDevices = lan, openPorts = st.ports?.map { OpenPort(it.port, "tcp", it.service, it.host) } ?: emptyList(),
            blockedDomains = blockedDns.groupBy { it.domain }.map { (_, l) -> l.first().copy(count = l.sumOf { it.count }) },
            dataUsage = usage,
        )
        val d = st.device
        val device = DeviceInfo(
            model = d?.model, osVersion = d?.android, patchDate = d?.patch, storageTotalBytes = d?.storageTotal ?: 0,
            storage = if (d != null) listOf(StorageSlice("Used", d.storageTotal - d.storageFree), StorageSlice("Free", d.storageFree)) else emptyList(),
            ramUsedBytes = d?.let { it.ramTotal - it.ramAvail } ?: 0, ramTotalBytes = d?.ramTotal ?: 0,
        )
        val breaches = (st.breaches ?: Shield.savedBreaches() ?: emptyList()).map { b ->
            Breach(b.name, runCatching { LocalDate.parse(b.date.take(10)) }.getOrDefault(today), b.dataClasses, b.accounts)
        }
        // AI: calls seen through the DNS shield, and details sealed on this phone, by day.
        val aiRows = runCatching { Shield.db.aiCalls().since(now - AiCallDao.RETENTION_DAYS * 86_400_000L, false) }.getOrDefault(emptyList())
        val aiDays = AiStats.perDayByService(aiRows, today, 30, zone).map { (day, m) -> AiCallDay(day, m) }
        val sealedFor = { pkg: String? -> pkg?.let { k -> (0..29).sumOf { p.count("seal_app:$k", today.minusDays(it.toLong())) } } ?: 0 }
        val aiApps = AiStats.byApp(aiRows, 0).map { a ->
            AiAppUse(a.pkg, a.label, a.calls, a.services.map { AiServices[it]?.name ?: it }, sealedFor(a.pkg))
        }
        val sealedDays = days.takeLast(30).map { day ->
            AiShieldDay(day, sealKinds.associateWith { p.count("seal_kind:$it", day) }.filterValues { it > 0 })
        }
        val providers = AiStats.byService(aiRows, 0).map { sc ->
            AiProvider(sc.name, sc.calls, AiServices[sc.serviceId]?.apps?.sumOf { sealedFor(it) } ?: 0)
        }
        val aiActivity = if (aiRows.isEmpty() && !p.aiWatch) AiActivityStats() else AiActivityStats(aiDays, aiApps)
        return InsightsData(
            score = st.score, scoreHistory = history, events = events, callStats = CallStats(calls), messageStats = MessageStats(msgs),
            appRisks = apps, network = network, device = device, breaches = breaches, aiShield = AiShieldStats(sealedDays, providers),
            receipts = rows.size, checks = checks(st), nowMillis = now, aiActivity = aiActivity,
        ).also { cached = it }
    }

    fun day(ts: Long): LocalDate = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
}
