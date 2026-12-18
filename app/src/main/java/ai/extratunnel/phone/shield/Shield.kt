// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import ai.extratunnel.phone.BuildConfig
import ai.extratunnel.phone.cloud.BreachHit
import ai.extratunnel.phone.cloud.CloudApi
import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.core.Look
import ai.extratunnel.phone.data.Receipt
import ai.extratunnel.phone.data.ReceiptSigner
import ai.extratunnel.phone.data.ReceiptWriter
import ai.extratunnel.phone.data.ScoreDay
import ai.extratunnel.phone.data.ShieldDb
import ai.extratunnel.phone.data.LanDeviceRow
import ai.extratunnel.phone.scam.Blocklist
import ai.extratunnel.phone.vpn.TunnelService
import android.Manifest
import android.app.AppOpsManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class Perms(
    val callRole: Boolean = false,
    val notifAccess: Boolean = false,
    val usageAccess: Boolean = false,
    val vpnConsent: Boolean = false,
    val location: Boolean = false,
    val notifications: Boolean = false,
) {
    val granted: Int get() = listOf(callRole, notifAccess, usageAccess, vpnConsent, location, notifications).count { it }
}

data class Toggles(
    val callsOn: Boolean, val silenceUnknown: Boolean, val messagesOn: Boolean, val notifsOn: Boolean, val hideScams: Boolean,
    val dnsOn: Boolean, val firewallOn: Boolean, val blockTrackers: Boolean, val blockPhishing: Boolean,
    val fwRules: Set<String>, val blockedNumbers: Set<String>, val waitSecure: Boolean, val waitFamily: Boolean, val demo: Boolean,
)

data class DnsEntry(val ts: Long, val name: String, val qtype: Int, val app: String?, val blocked: String?)

data class ShieldState(
    val ready: Boolean = false,
    val perms: Perms = Perms(),
    val toggles: Toggles? = null,
    val checks: Map<String, CheckResult> = emptyMap(),
    val score: Int = 0,
    val verdict: Verdict = Verdict.NEEDS_YOU,
    val device: DeviceReport? = null,
    val apps: AppReport? = null,
    val wifi: WifiReport? = null,
    val dns: DnsStatus? = null,
    val tls: List<TlsProbe>? = null,
    val vpn: VpnStatus? = null,
    val ports: List<PortHit>? = null,
    val lan: List<LanHost>? = null,
    val lanProgress: Float? = null,
    val scanning: Boolean = false,
    val lastScan: Long = 0,
    val dnsRunning: Boolean = false,
    val dnsLog: List<DnsEntry> = emptyList(),
    val dnsToday: Int = 0,
    val dnsBlockedToday: Int = 0,
    /** Of today's blocks: phishing, scam and malware domains (threats), and trackers. The rest are firewall rules. */
    val dnsThreatsToday: Int = 0,
    val dnsTrackersToday: Int = 0,
    val usage: List<AppUsage>? = null,
    val breaches: List<BreachHit>? = null,
    val signerLabel: String = "",
    val blocklistSize: Int = 0,
) {
    val states: Map<String, CheckState> get() = checks.mapValues { it.value.state }
    fun state(id: String): CheckState = checks[id]?.state ?: CheckState.UNKNOWN
}

/**
 * The security side of the app: the 23 checks, the score, the shields' switches and the receipts. The screens,
 * the call screener, the notification guard and the VPN's DNS shield all go through here.
 */
object Shield {
    private const val TAG = "ExtraTunnel"
    lateinit var app: Context
        private set
    lateinit var prefs: ShieldPrefs
        private set
    lateinit var db: ShieldDb
        private set
    lateinit var signer: ReceiptSigner
        private set
    lateinit var receipts: ReceiptWriter
        private set
    val cloud: CloudApi by lazy { CloudApi(token = { prefs.token }) }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(ShieldState())
    val state: StateFlow<ShieldState> = _state.asStateFlow()
    @Volatile private var started = false
    private var scanJob: Job? = null

    val demoAllowed: Boolean get() = BuildConfig.DEMO_ALLOWED
    val demo: Boolean get() = demoAllowed && prefs.demo

    fun init(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        prefs = ShieldPrefs(app)
        db = ShieldDb.get(app)
        signer = ReceiptSigner(app)
        receipts = ReceiptWriter(db.receipts(), signer)
        applyBlocklistChoices()
        _state.update { it.copy(toggles = toggles(), perms = perms(), ready = true) }
        scope.launch {
            Blocklist.load(app)
            _state.update { it.copy(blocklistSize = Blocklist.total, signerLabel = signer.label) }
        }
        // The AI shield's state feeds one check.
        scope.launch {
            Engine.state.map { it.pairing != null to it.look }.distinctUntilChanged().collect { recompute() }
        }
        scope.launch { flushLoop() }
        recompute()
    }

    // ---- permissions ----------------------------------------------------------------------------------------

    fun perms(): Perms {
        val c = app
        val role = runCatching { c.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_CALL_SCREENING) }.getOrDefault(false)
        val listeners = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: ""
        val notif = listeners.split(':').any { ComponentName.unflattenFromString(it)?.packageName == c.packageName }
        val usage = AppScanner.hasUsageAccess(c)
        val vpn = runCatching { VpnService.prepare(c) == null }.getOrDefault(false)
        val loc = c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val post = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return Perms(role, notif, usage, vpn, loc, post)
    }

    fun refreshPerms() {
        _state.update { it.copy(perms = perms()) }
        ai.extratunnel.phone.defaults.DefaultRoles.syncLaunchers(app)
        recompute()
    }

    // ---- switches -------------------------------------------------------------------------------------------

    fun toggles() = Toggles(
        prefs.callsOn, prefs.silenceUnknown, prefs.messagesOn, prefs.notifsOn, prefs.hideScams, prefs.dnsOn, prefs.firewallOn,
        prefs.blockTrackers, prefs.blockPhishing, prefs.firewallRules, prefs.blockedNumbers, prefs.waitSecure, prefs.waitFamily, demo,
    )

    fun set(change: ShieldPrefs.() -> Unit) {
        prefs.change()
        applyBlocklistChoices()
        _state.update { it.copy(toggles = toggles()) }
        recompute()
    }

    private fun applyBlocklistChoices() {
        Blocklist.enabled = buildSet {
            add(Blocklist.TEST); add(Blocklist.INTEL)
            if (prefs.blockTrackers) add(Blocklist.TRACKERS)
            if (prefs.blockPhishing) add(Blocklist.PHISHING)
        }
    }

    /** The DNS shield's switch. The VPN consent must already be given (the activity asks for it). */
    fun setDns(on: Boolean) {
        set { dnsOn = on }
        if (on) TunnelService.start(app) else TunnelService.stop(app)
    }

    fun setFirewallRule(pkg: String, network: String, blocked: Boolean) {
        set {
            val k = "$pkg|$network"
            firewallRules = if (blocked) firewallRules + k else firewallRules - k
        }
        TunnelService.reapply(app)
    }

    fun setDemo(on: Boolean) {
        if (!demoAllowed) return
        set { demo = on }
        scope.launch {
            if (on) { Demo.seed(); ai.extratunnel.phone.ai.AiWatch.seedDemo() } else { db.receipts().deleteDemo(); db.aiCalls().deleteDemo() }
        }
    }

    // ---- what the VPN reports -------------------------------------------------------------------------------

    private val dnsLog = ArrayDeque<DnsEntry>()
    private val dnsQ = AtomicInteger(0)
    private val dnsB = AtomicInteger(0)
    private val dnsThreat = AtomicInteger(0)
    private val dnsTracker = AtomicInteger(0)
    private val recentBlocks = ConcurrentHashMap<String, Long>()
    @Volatile private var logDirty = false

    fun dnsRunning(on: Boolean) {
        _state.update { it.copy(dnsRunning = on) }
        recompute()
    }

    fun onDns(name: String, qtype: Int, app: String?, blocked: String?, pkgs: List<String>? = null) {
        if (blocked == null) ai.extratunnel.phone.ai.AiWatch.onLookup(name, pkgs, app)
        synchronized(dnsLog) {
            dnsLog.addFirst(DnsEntry(System.currentTimeMillis(), name, qtype, app, blocked))
            while (dnsLog.size > 300) dnsLog.removeLast()
        }
        dnsQ.incrementAndGet()
        if (blocked != null) {
            dnsB.incrementAndGet()
            when (blocked) {
                Blocklist.TRACKERS -> dnsTracker.incrementAndGet()
                Blocklist.PHISHING, Blocklist.INTEL, Blocklist.TEST -> dnsThreat.incrementAndGet()
            }
            val now = System.currentTimeMillis()
            val last = recentBlocks[name]
            if (last == null || now - last > 10 * 60_000) {
                recentBlocks[name] = now
                val fw = blocked == "firewall"
                record(
                    ShieldId.DNS, "blocked", if (blocked == Blocklist.PHISHING || blocked == Blocklist.INTEL) 3 else if (blocked == Blocklist.TRACKERS) 0 else 1,
                    if (fw) "Per-app rule stopped ${app ?: "an app"}" else "Blocked $name",
                    if (fw) "$name on this network" else "${Blocklist.label(blocked)} · ${app ?: "unknown app"}",
                    subject = name, app = app,
                )
            }
        }
        logDirty = true
    }

    private suspend fun flushLoop() {
        while (true) {
            delay(700)
            if (logDirty) {
                logDirty = false
                val q = dnsQ.getAndSet(0); val b = dnsB.getAndSet(0)
                val th = dnsThreat.getAndSet(0); val tr = dnsTracker.getAndSet(0)
                if (q > 0) prefs.bump("dns_q", q)
                if (b > 0) prefs.bump("dns_blocked", b)
                if (th > 0) prefs.bump("dns_threats", th)
                if (tr > 0) prefs.bump("dns_trackers", tr)
                val snapshot = synchronized(dnsLog) { dnsLog.toList() }
                _state.update { it.copy(dnsLog = snapshot, dnsToday = prefs.count("dns_q"), dnsBlockedToday = prefs.count("dns_blocked"),
                    dnsThreatsToday = prefs.count("dns_threats"), dnsTrackersToday = prefs.count("dns_trackers")) }
            }
        }
    }

    // ---- receipts -------------------------------------------------------------------------------------------

    fun record(shield: ShieldId, kind: String, severity: Int, title: String, detail: String = "", subject: String? = null, app: String? = null) {
        scope.launch {
            runCatching {
                receipts.write(Receipt(ts = System.currentTimeMillis(), shield = shield.key, kind = kind, severity = severity,
                    title = title, detail = detail, subject = subject, app = app))
            }.onFailure { Log.w(TAG, "receipt failed", it) }
        }
    }

    // ---- scans ----------------------------------------------------------------------------------------------

    /** Runs every on-device check (not the LAN sweep, which is slower and runs on its own). */
    fun scanAll(reason: String = "manual") {
        if (scanJob?.isActive == true) return
        scanJob = scope.launch {
            _state.update { it.copy(scanning = true, perms = perms()) }
            val device = runCatching { DeviceProbe.run(app) }.getOrNull()
            _state.update { it.copy(device = device) }
            recompute()
            val apps = runCatching { AppScanner.scan(app) }.onFailure { Log.w(TAG, "app scan", it) }.getOrNull()
            _state.update { it.copy(apps = apps) }
            recompute()
            val wifi = runCatching { NetProbe.wifi(app, prefs) }.getOrNull()
            val vpn = runCatching { NetProbe.vpn(app, TunnelService.isRunning()) }.getOrNull()
            _state.update { it.copy(wifi = wifi, vpn = vpn) }
            val dns = runCatching { NetProbe.dns(app) }.getOrNull()
            val tls = runCatching { NetProbe.tls() }.getOrNull()
            val ports = runCatching { LanScan.openPorts(wifi?.ipv4) }.getOrNull()
            val usage = if (state.value.perms.usageAccess) runCatching { DataUsage.perApp(app) }.getOrNull() else null
            _state.update { it.copy(dns = dns, tls = tls, ports = ports, usage = usage, scanning = false, lastScan = System.currentTimeMillis()) }
            recompute()
            val s = state.value
            val fails = s.checks.values.count { it.state == CheckState.FAIL }
            record(ShieldId.DEVICE, "scanned", 0, "Checked this phone", "${s.checks.size} checks · ${fails} need you · score ${s.score}")
            apps?.risky?.forEach { a ->
                record(ShieldId.APPS, "flagged", 3, "${a.label} is high risk", a.reasons.take(2).joinToString(" · "), subject = a.pkg, app = a.label)
            }
            if (wifi?.lookAlikes?.isNotEmpty() == true) record(ShieldId.WIFI, "flagged", 3, "Look-alike hotspot near you",
                "${wifi.lookAlikes.first().ssid}: ${wifi.lookAlikes.first().why}", subject = wifi.lookAlikes.first().bssid)
            if (wifi?.routerChanged == true) record(ShieldId.WIFI, "flagged", 2, "Router changed on ${wifi.ssid}", "Its hardware address is new. Could be a new router, or a fake one.")
            if (dns?.hijackSuspected == true) record(ShieldId.WIFI, "flagged", 4, "DNS answers are being changed", dns.hijackDetail)
            tls?.filter { it.userCa || it.unexpectedIssuer }?.forEach { record(ShieldId.WIFI, "flagged", 4, "TLS to ${it.host} is intercepted", "Signed by ${it.issuer}") }
            Log.i(TAG, "scan done ($reason): score ${s.score}")
        }
    }

    fun lanKey(w: WifiReport?): String? = w?.let { (it.ssid ?: "net") + "|" + (it.gateway ?: "") }

    fun scanLan() {
        scope.launch {
            val w = state.value.wifi ?: runCatching { NetProbe.wifi(app, prefs) }.getOrNull()
            val ip = w?.ipv4 ?: return@launch
            val key = lanKey(w)!!
            _state.update { it.copy(lanProgress = 0f, wifi = w) }
            val hosts = LanScan.sweep(app, ip, w.gateway) { p -> _state.update { it.copy(lanProgress = p) } }
            val dao = db.lan()
            val before = dao.list(key).associateBy { it.ip }
            val first = before.isEmpty()
            val now = System.currentTimeMillis()
            val rows = hosts.map { h ->
                val old = before[h.ip]
                LanDeviceRow(key, h.ip, h.name ?: old?.name, h.kind ?: old?.kind, old?.firstSeen ?: now, now,
                    known = old?.known ?: (first || h.isSelf || h.isGateway))
            }
            dao.upsert(rows)
            val fresh = rows.filter { before[it.ip] == null && !first }
            fresh.forEach { d ->
                record(ShieldId.WIFI, "flagged", 2, "New device on ${w.ssid ?: "this network"}", "${d.ip}${d.kind?.let { " · $it" } ?: ""}", subject = d.ip)
                Alerts.newDevice(app, w.ssid, d.ip, d.kind)
            }
            record(ShieldId.WIFI, "scanned", 0, "Mapped ${w.ssid ?: "this network"}", "${hosts.size} devices${if (first) " · baseline set" else ""}")
            _state.update { it.copy(lan = hosts, lanProgress = null) }
            recompute()
        }
    }

    fun markKnown(ip: String, known: Boolean) {
        val key = lanKey(state.value.wifi) ?: return
        scope.launch { db.lan().setKnown(key, ip, known); recompute() }
    }

    // ---- identity -------------------------------------------------------------------------------------------

    fun savedBreaches(): List<BreachHit>? = prefs.breachJson?.let { s ->
        runCatching {
            val a = JSONArray(s)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                val dc = o.optJSONArray("dc") ?: JSONArray()
                BreachHit(o.getString("n"), o.optString("d"), (0 until dc.length()).map { dc.getString(it) }, if (o.has("a")) o.getLong("a") else null)
            }
        }.getOrNull()
    }

    fun saveBreaches(list: List<BreachHit>) {
        val a = JSONArray()
        list.forEach { b -> a.put(JSONObject().put("n", b.name).put("d", b.date).put("dc", JSONArray(b.dataClasses)).apply { b.accounts?.let { put("a", it) } }) }
        prefs.breachJson = a.toString()
        prefs.breachCheckedAt = System.currentTimeMillis()
        prefs.breachesResolved = list.isEmpty()
        _state.update { it.copy(breaches = list) }
        recompute()
    }

    // ---- the checks and the score ---------------------------------------------------------------------------

    fun recompute() {
        if (!started) return
        val s = _state.value
        val t = toggles()
        val p = s.perms
        val m = LinkedHashMap<String, CheckResult>()
        s.device?.checks?.forEach { m[it.id] = it }
        s.apps?.checks?.forEach { m[it.id] = it }
        val w = s.wifi
        if (w != null) {
            m[Checks.WIFI_SECURE] = when {
                !w.onWifi -> CheckResult(Checks.WIFI_SECURE, CheckState.NOT_APPLICABLE, "Not on Wi-Fi")
                w.lookAlikes.isNotEmpty() -> CheckResult(Checks.WIFI_SECURE, CheckState.FAIL, "Look-alike hotspot nearby")
                w.security == null -> CheckResult(Checks.WIFI_SECURE, CheckState.UNKNOWN, if (!w.locationGranted) "Needs location to read Wi-Fi" else "Security not reported")
                NetProbe.isWeak(w.security) -> CheckResult(Checks.WIFI_SECURE, CheckState.FAIL, "${w.security} Wi-Fi")
                w.captivePortal -> CheckResult(Checks.WIFI_SECURE, CheckState.FAIL, "Captive portal (public Wi-Fi)")
                else -> CheckResult(Checks.WIFI_SECURE, CheckState.PASS, "${w.security} · ${w.ssid ?: "Wi-Fi"}")
            }
        }
        s.dns?.let { d ->
            m[Checks.PRIVATE_DNS] = when {
                // The DNS shield answers lookups itself; a Private DNS hostname would send them around it.
                s.dnsRunning -> CheckResult(Checks.PRIVATE_DNS, CheckState.NOT_APPLICABLE,
                    if (d.privateDnsActive) "Private DNS may send lookups around the DNS shield" else "The DNS shield handles lookups. Turning on Private DNS would bypass it.")
                d.privateDnsActive -> CheckResult(Checks.PRIVATE_DNS, CheckState.PASS, d.privateDnsHost ?: "Encrypted lookups on")
                else -> CheckResult(Checks.PRIVATE_DNS, CheckState.FAIL, if (d.privateDnsMode == "off") "Private DNS is off" else "Not encrypted on this network")
            }
        }
        m[Checks.DNS_SHIELD_ON] = CheckResult(Checks.DNS_SHIELD_ON, if (s.dnsRunning) CheckState.PASS else CheckState.FAIL,
            if (s.dnsRunning) "On · ${"%,d".format(Blocklist.total)} domains on the lists" else "DNS shield is off")
        m[Checks.FIREWALL_ON] = CheckResult(Checks.FIREWALL_ON, if (s.dnsRunning && t.firewallOn) CheckState.PASS else CheckState.FAIL,
            when { !s.dnsRunning -> "Needs the DNS shield"; !t.firewallOn -> "Per-app DNS blocking is off"; else -> "${t.fwRules.size} app rule${if (t.fwRules.size == 1) "" else "s"}" })
        m[Checks.CALL_SCREENING_ON] = CheckResult(Checks.CALL_SCREENING_ON, if (p.callRole && t.callsOn) CheckState.PASS else CheckState.FAIL,
            when { !p.callRole -> "Not set as call screener"; !t.callsOn -> "Call shield is off"; else -> "Screening calls from numbers not in your contacts" })
        m[Checks.NOTIF_GUARD_ON] = CheckResult(Checks.NOTIF_GUARD_ON, if (p.notifAccess && (t.messagesOn || t.notifsOn)) CheckState.PASS else CheckState.FAIL,
            if (!p.notifAccess) "No notification access" else "Scanning texts and alerts")
        val breaches = s.breaches ?: savedBreaches()
        m[Checks.BREACH_CLEAR] = when {
            // The email breach check isn't live (no provider connected), so it is left out of the score and "Fix next".
            breaches == null -> CheckResult(Checks.BREACH_CLEAR, CheckState.NOT_APPLICABLE, "Email breach check is coming")
            breaches.isEmpty() || prefs.breachesResolved -> CheckResult(Checks.BREACH_CLEAR, CheckState.PASS,
                if (breaches.isEmpty()) "Not in a known breach" else "${breaches.size} breaches, passwords changed")
            else -> CheckResult(Checks.BREACH_CLEAR, CheckState.FAIL, "In ${breaches.size} breach${if (breaches.size == 1) "" else "es"}")
        }
        m[Checks.PASSWORD_SAFE] = when {
            prefs.passwordsChecked == 0 -> CheckResult(Checks.PASSWORD_SAFE, CheckState.UNKNOWN, "No password checked yet")
            prefs.passwordsLeaked > 0 -> CheckResult(Checks.PASSWORD_SAFE, CheckState.FAIL, "${prefs.passwordsLeaked} leaked password${if (prefs.passwordsLeaked == 1) "" else "s"}")
            else -> CheckResult(Checks.PASSWORD_SAFE, CheckState.PASS, "${prefs.passwordsChecked} checked, none leaked")
        }
        val es = runCatching { Engine.state.value }.getOrNull()
        m[Checks.AI_SHIELD_ON] = aiCheck(s.dnsRunning && prefs.aiWatch, prefs.sealUsed, prefs.sealTotal, es?.pairing != null && es.look == Look.ON, es?.gatewayName)
        val lan = s.lan
        if (lan != null) {
            scope.launch {
                val key = lanKey(w) ?: return@launch
                val unknown = db.lan().list(key).count { !it.known }
                val r = CheckResult(Checks.LAN_NO_UNKNOWN, if (unknown == 0) CheckState.PASS else CheckState.FAIL,
                    if (unknown == 0) "${lan.size} devices, all known" else "$unknown unknown device${if (unknown == 1) "" else "s"}")
                if (_state.value.checks[Checks.LAN_NO_UNKNOWN] != r) publish(_state.value.checks + (Checks.LAN_NO_UNKNOWN to r))
            }
            s.checks[Checks.LAN_NO_UNKNOWN]?.let { m[Checks.LAN_NO_UNKNOWN] = it }
        } else if (w != null && !w.onWifi) {
            m[Checks.LAN_NO_UNKNOWN] = CheckResult(Checks.LAN_NO_UNKNOWN, CheckState.NOT_APPLICABLE, "Not on Wi-Fi")
        }
        s.ports?.let { ports ->
            val risky = ports.filter { it.port != 53 }
            m[Checks.NO_OPEN_PORTS] = CheckResult(Checks.NO_OPEN_PORTS, if (risky.isEmpty()) CheckState.PASS else CheckState.FAIL,
                if (risky.isEmpty()) "${LanScan.commonPorts.size} ports closed" else risky.take(3).joinToString { "${it.port} ${it.service}" })
        }
        s.tls?.let { t2 ->
            val bad = t2.filter { it.userCa || it.unexpectedIssuer }
            val ok = t2.count { it.error == null }
            m[Checks.TLS_NOT_INTERCEPTED] = when {
                bad.isNotEmpty() -> CheckResult(Checks.TLS_NOT_INTERCEPTED, CheckState.FAIL, "${bad.first().host} signed by ${bad.first().issuer}")
                ok == 0 -> CheckResult(Checks.TLS_NOT_INTERCEPTED, CheckState.UNKNOWN, "Couldn't reach the test hosts")
                else -> CheckResult(Checks.TLS_NOT_INTERCEPTED, CheckState.PASS, "$ok hosts, real certificates")
            }
        }
        publish(m)
    }

    /**
     * The AI shield check passes when something is sealed: sealing has been used on this phone, or a paired
     * computer is sealing. Watching which apps reach AI services (DNS shield on) is shown, but doesn't pass the
     * check on its own: watching isn't protecting.
     */
    fun aiCheck(watching: Boolean, sealUsed: Boolean, sealTotal: Int, computerOn: Boolean, computer: String?): CheckResult = when {
        watching && sealUsed -> CheckResult(Checks.AI_SHIELD_ON, CheckState.PASS, "Watching AI calls · $sealTotal sealed on this phone")
        sealUsed -> CheckResult(Checks.AI_SHIELD_ON, CheckState.PASS, "$sealTotal sealed on this phone")
        computerOn -> CheckResult(Checks.AI_SHIELD_ON, CheckState.PASS, "Sealing via ${computer ?: "your computer"}")
        watching -> CheckResult(Checks.AI_SHIELD_ON, CheckState.FAIL, "Watching AI calls · nothing sealed yet")
        else -> CheckResult(Checks.AI_SHIELD_ON, CheckState.FAIL, "Not set up on this phone")
    }

    private fun publish(m: Map<String, CheckResult>) {
        val states = m.mapValues { it.value.state }
        val score = Score.compute(states)
        _state.update { it.copy(checks = m, score = score, verdict = Score.verdict(score, states), toggles = toggles()) }
        if (m.size >= 8) scope.launch {
            runCatching { db.scores().put(ScoreDay(LocalDate.now().toString(), score, System.currentTimeMillis())) }
            reportPosture(states, score)
        }
    }

    /**
     * Signed in only: registers this phone with the account (maker and model, Android version, app version, a
     * random install id and a name) and then sends pass / fail / unknown per check id and the score, at most once
     * an hour. The name is "Android phone" unless the person turns on "Use my name for this phone".
     */
    private fun reportPosture(states: Map<String, CheckState>, score: Int, force: Boolean = false) {
        if (demo || !prefs.signedIn || prefs.token == null) return
        if (!force && System.currentTimeMillis() - prefs.postureAt < 60 * 60_000L) return
        prefs.postureAt = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            try {
                val id = prefs.deviceId ?: cloud.registerDevice(
                    model = "${Build.MANUFACTURER} ${Build.MODEL}".trim(), os = "Android ${Build.VERSION.RELEASE}",
                    appVersion = BuildConfig.VERSION_NAME, name = deviceName(),
                    installId = prefs.installId,
                ).id.also { prefs.deviceId = it }
                val wire = states.mapValues { (_, v) -> if (v == CheckState.NOT_APPLICABLE) "n_a" else v.wire }
                cloud.posture(id, wire, score)
                Log.i("ExtraTunnel", "posture sent: score $score, ${wire.size} checks")
            } catch (e: Exception) {
                Log.i("ExtraTunnel", "posture not sent: ${e.message}")
                if (e is ai.extratunnel.phone.cloud.CloudError && e.status == 404 && e.code != "not_found") prefs.deviceId = null
                prefs.postureAt = 0
            }
        }
    }

    /** What the account calls this phone: generic unless the person opted in to their name. */
    fun deviceName(): String = prefs.name?.trim()?.substringBefore(' ')?.takeIf { prefs.shareDeviceName && it.isNotBlank() }
        ?.let { "$it's phone" } ?: "Android phone"

    /** After the name switch changes: register again under the new name (the server finds this phone by install id). */
    fun renameDevice() {
        if (prefs.token == null) return
        prefs.deviceId = null
        reportPostureNow()
    }

    fun reportPostureNow() {
        val st = _state.value
        reportPosture(st.checks.mapValues { it.value.state }, st.score, force = true)
    }

    suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }
}
