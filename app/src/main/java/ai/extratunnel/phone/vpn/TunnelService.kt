// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.vpn

import ai.extratunnel.phone.MainActivity
import ai.extratunnel.phone.R
import ai.extratunnel.phone.core.AppState
import ai.extratunnel.phone.core.Browsers
import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.core.Format
import ai.extratunnel.phone.core.GatewayAddress
import ai.extratunnel.phone.core.Look
import ai.extratunnel.phone.core.Pairing
import ai.extratunnel.phone.core.ProxyMode
import ai.extratunnel.phone.core.TunnelPhase
import ai.extratunnel.phone.scam.Blocklist
import ai.extratunnel.phone.shield.NetProbe
import ai.extratunnel.phone.shield.Shield
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.ConnectivityManager
import android.net.Network
import android.net.ProxyInfo
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.service.quicksettings.TileService
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * The one VPN, carrying two shields (Android allows a single VpnService at a time):
 *
 *  - The DNS shield and firewall. The tunnel's only route is its own DNS address, so only name lookups enter it.
 *    Each lookup is matched against the blocklists and the per-app firewall (the asking app is found with
 *    getConnectionOwnerUid); a blocked one gets NXDOMAIN, the rest are forwarded from a protected socket to the
 *    phone's real DNS servers. No traffic goes through ExtraTunnel's servers.
 *  - The AI shield. When this phone is paired and switched on, the tunnel also carries the system proxy rule
 *    (a PAC file from the paired computer) so AI sites in the browsers are sealed. With the DNS shield off it
 *    covers only the chosen browsers, as before; with it on, every app except the native AI apps, which refuse a
 *    user-installed certificate and must stay outside.
 *
 * When the gateway cannot be reached the proxy rule is dropped, so a sleeping computer never takes the web away.
 */
class TunnelService : VpnService() {
    companion object {
        private const val TAG = "ExtraTunnel"
        const val ACTION_CONNECT = "ai.extratunnel.phone.CONNECT"
        const val ACTION_DISCONNECT = "ai.extratunnel.phone.DISCONNECT"
        private const val CHANNEL = "tunnel"
        private const val NOTIFICATION_ID = 7
        /** Private addresses no real network uses. Only the DNS address is routed. */
        private const val TUN_ADDRESS = "10.233.144.1"
        const val DNS_ADDRESS = "10.233.144.53"
        private const val TUN6_ADDRESS = "fd00:e7e7::1"
        const val DNS6_ADDRESS = "fd00:e7e7::53"

        /** Native AI apps reject user-installed certificates, so the AI shield's proxy must never reach them. */
        val nativeAiApps = listOf("com.openai.chatgpt", "com.anthropic.claude", "com.google.android.apps.bard",
            "com.microsoft.copilot", "ai.perplexity.app.android")

        @Volatile private var running: TunnelService? = null
        private val main = Handler(Looper.getMainLooper())

        fun start(context: Context) {
            running?.let { main.post { it.connect() }; return }
            context.startForegroundService(Intent(context, TunnelService::class.java).setAction(ACTION_CONNECT))
        }

        /** Something was switched off: rebuild with what is still wanted, or stop. */
        fun stop(context: Context) {
            main.post { running?.let { if (it.wanted()) it.connect() else it.shutdown(null) } }
        }

        fun reapply(context: Context) {
            main.post { running?.let { it.establish(Engine.proxyWanted()) } }
        }

        fun isRunning() = running != null
    }

    private var tun: ParcelFileDescriptor? = null
    private var reader: Thread? = null
    private var out: FileOutputStream? = null
    private var scope: CoroutineScope? = null
    private var proxyApplied = false
    private var appliedKey: String? = null
    private var foreground = false
    private var netCallback: ConnectivityManager.NetworkCallback? = null
    private var dnsActive = false
    private val pool = Executors.newFixedThreadPool(6)
    @Volatile private var upstream: List<InetAddress> = emptyList()
    @Volatile private var transport = "wifi"
    private val uidNames = ConcurrentHashMap<Int, Pair<List<String>, String>>()

    private fun aiWanted() = Engine.store.wantOn && Engine.store.pairing != null
    private fun dnsWanted() = Shield.prefs.dnsOn
    fun wanted() = aiWanted() || dnsWanted()

    override fun onCreate() {
        super.onCreate()
        Engine.init(this)
        Shield.init(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                if (running == null) goForeground()
                Engine.store.wantOn = false
                Engine.turnOff()
                Shield.set { dnsOn = false }
                shutdown(null)
                return START_NOT_STICKY
            }
            SERVICE_INTERFACE -> {
                // Started by the system: Always-on VPN. The DNS shield is the always-on part.
                Log.i(TAG, "started by the system (always-on)")
                if (!wanted()) Shield.set { dnsOn = true }
            }
        }
        if (!wanted()) {
            goForeground()
            shutdown(null)
            return START_NOT_STICKY
        }
        connect()
        return START_STICKY
    }

    fun connect() {
        running = this
        if (aiWanted()) Engine.reportPhase(TunnelPhase.CONNECTING, proxyApplied, lockdownOn())
        val ok = establish(Engine.proxyWanted())
        goForeground()
        if (!ok) {
            shutdown("Android did not let ExtraTunnel start its VPN. Open the app and turn it on again.")
            return
        }
        watch()
        requestTileUpdate()
    }

    /** Builds (or rebuilds) the tunnel. Returns false when Android refused, e.g. the VPN consent was taken back. */
    fun establish(withProxy: Boolean): Boolean {
        val pairing = Engine.store.pairing
        val dns = dnsWanted()
        val ai = aiWanted()
        refreshUpstream()
        val builder = Builder()
            .setSession(if (dns) "ExtraTunnel · DNS shield" else "ExtraTunnel · ${pairing?.gatewayName ?: ""}")
            .addAddress(TUN_ADDRESS, 32)
            .setMtu(1500)
            .setBlocking(false)
            .setMetered(false)
            .setUnderlyingNetworks(null)
            .setConfigureIntent(openAppIntent())
        var proxy = withProxy && ai
        if (dns) {
            builder.addDnsServer(DNS_ADDRESS).addRoute(DNS_ADDRESS, 32)
            runCatching { builder.addAddress(TUN6_ADDRESS, 128).addDnsServer(DNS6_ADDRESS).addRoute(DNS6_ADDRESS, 128) }
            runCatching { builder.addDisallowedApplication(packageName) }
            if (proxy) for (p in nativeAiApps) runCatching { builder.addDisallowedApplication(p) }
        } else {
            var allowed = 0
            for (app in Browsers.chosen(this, Engine.store)) {
                try { builder.addAllowedApplication(app.pkg); allowed++ } catch (e: PackageManager.NameNotFoundException) { /* gone */ }
            }
            if (allowed == 0) { builder.addAllowedApplication(packageName); proxy = false }
        }
        val key = Engine.proxyKey()
        if (proxy && (key == null || pairing == null)) proxy = false
        if (proxy) builder.setHttpProxy(proxyInfo(pairing!!, key!!))
        val fd = try { builder.establish() } catch (e: Exception) { Log.w(TAG, "establish failed", e); null } ?: return false
        val old = tun
        tun = fd
        out = FileOutputStream(fd.fileDescriptor)
        startReader(fd)
        runCatching { old?.close() }
        proxyApplied = proxy
        appliedKey = if (proxy) key else null
        dnsActive = dns
        Shield.dnsRunning(dns)
        Log.i(TAG, "tunnel up: dns=$dns ai=$ai proxy=$proxy upstream=$upstream")
        Engine.reportPhase(if (ai) TunnelPhase.ON else TunnelPhase.OFF, proxyApplied, lockdownOn())
        return true
    }

    private fun proxyInfo(p: Pairing, session: String): ProxyInfo = when (Engine.store.proxyMode) {
        ProxyMode.PAC -> ProxyInfo.buildPacProxy(Uri.parse(p.pacUrl + (if (p.pacUrl.contains('?')) "&" else "?") + "s=" + session))
        ProxyMode.DIRECT -> ProxyInfo.buildDirectProxy(p.proxyHost, p.proxyPort, listOf("localhost", "127.0.0.1", "*.local", GatewayAddress.host(p.base)))
    }

    private fun refreshUpstream() {
        val n = NetProbe.underlying(this)
        transport = NetProbe.transportOf(this, n)
        val lp = n?.let { getSystemService(ConnectivityManager::class.java).getLinkProperties(it) }
        upstream = (lp?.dnsServers ?: emptyList()).ifEmpty { listOf(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("8.8.8.8")) }
    }

    /** Reads what arrives on the tunnel: DNS lookups are answered, anything else is dropped. */
    private fun startReader(fd: ParcelFileDescriptor) {
        reader?.interrupt()
        val t = Thread({
            val input = FileInputStream(fd.fileDescriptor)
            val buf = ByteArray(32 * 1024)
            val pfd = StructPollfd().apply { this.fd = fd.fileDescriptor; events = OsConstants.POLLIN.toShort() }
            try {
                while (!Thread.currentThread().isInterrupted && tun === fd) {
                    if (Os.poll(arrayOf(pfd), 2000) <= 0) continue
                    while (true) {
                        val n = try { input.read(buf) } catch (e: Exception) { -1 }
                        if (n <= 0) break
                        if (!dnsActive) continue
                        val q = Dns.parse(buf, n) ?: continue
                        pool.execute { answer(q, fd) }
                    }
                }
            } catch (e: Exception) {
                // The tunnel was closed.
            }
        }, "tun-reader")
        t.isDaemon = true
        reader = t
        t.start()
    }

    private fun appFor(q: DnsPacket): Pair<List<String>, String>? {
        val uid = runCatching {
            getSystemService(ConnectivityManager::class.java).getConnectionOwnerUid(
                OsConstants.IPPROTO_UDP,
                InetSocketAddress(InetAddress.getByAddress(q.src), q.srcPort),
                InetSocketAddress(InetAddress.getByAddress(q.dst), q.dstPort),
            )
        }.getOrDefault(-1)
        if (uid < 0) return null
        return uidNames.getOrPut(uid) {
            val pkgs = packageManager.getPackagesForUid(uid)?.toList() ?: emptyList()
            val label = pkgs.firstOrNull()?.let { p -> runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString() }.getOrNull() }
                ?: if (uid == 1000) "Android system" else "uid $uid"
            pkgs to label
        }
    }

    private fun answer(q: DnsPacket, fd: ParcelFileDescriptor) {
        val app = appFor(q)
        val p = Shield.prefs
        var blocked: String? = null
        if (p.firewallOn && app != null) {
            val rules = p.firewallRules
            if (app.first.any { "$it|$transport" in rules }) blocked = "firewall"
        }
        if (blocked == null) blocked = Blocklist.match(q.name)
        Shield.onDns(q.name, q.qtype, app?.second, blocked, app?.first)
        val reply = if (blocked != null) Dns.refuse(q.dns) else forward(q.dns) ?: Dns.refuse(q.dns, rcode = 2)
        write(Dns.wrap(q, reply), fd)
    }

    private fun forward(query: ByteArray): ByteArray? {
        for (server in upstream.take(2)) {
            try {
                DatagramSocket().use { s ->
                    protect(s)
                    s.soTimeout = 3500
                    s.send(DatagramPacket(query, query.size, InetSocketAddress(server, 53)))
                    val buf = ByteArray(4096)
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)
                    return buf.copyOf(p.length)
                }
            } catch (e: Exception) {
                // try the next server
            }
        }
        return null
    }

    private fun write(packet: ByteArray, fd: ParcelFileDescriptor) {
        if (tun !== fd) return
        synchronized(this) { runCatching { out?.write(packet) } }
    }

    private fun watch() {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        s.launch {
            Engine.state.map { NotificationKey.of(it) }.distinctUntilChanged().collect {
                if (tun != null) notifyState()
                requestTileUpdate()
            }
        }
        s.launch {
            Shield.state.map { it.dnsBlockedToday / 5 }.distinctUntilChanged().collect { if (tun != null && !aiWanted()) notifyState() }
        }
        s.launch {
            Engine.state.map { Engine.proxyKey(it) }.distinctUntilChanged().collect { key ->
                if (!aiWanted()) return@collect
                val want = key != null
                if (tun != null && (want != proxyApplied || (want && key != appliedKey))) {
                    Log.i(TAG, "proxy rule ${if (want) "on (session $key)" else "off (gateway not connected or unreachable)"}")
                    establish(want)
                }
            }
        }
        val cm = getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { refreshUpstream(); Engine.kick() }
            override fun onLost(network: Network) { refreshUpstream(); Engine.kick() }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }.onSuccess { netCallback = cb }
    }

    fun shutdown(reason: String?) {
        Log.i(TAG, "shutdown: ${reason ?: "user"}")
        scope?.cancel()
        scope = null
        netCallback?.let { cb -> runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(cb) } }
        netCallback = null
        val fd = tun
        tun = null
        reader?.interrupt()
        reader = null
        runCatching { fd?.close() }
        proxyApplied = false
        dnsActive = false
        Shield.dnsRunning(false)
        if (running === this) running = null
        if (reason != null) {
            if (Engine.store.wantOn) Engine.tunnelLost(reason)
            if (Shield.prefs.dnsOn) Shield.set { dnsOn = false }
        } else Engine.reportPhase(TunnelPhase.OFF, false, false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        foreground = false
        stopSelf()
        requestTileUpdate()
    }

    override fun onRevoke() {
        main.post { shutdown("The VPN was turned off in Settings, or another VPN app took over.") }
    }

    override fun onDestroy() {
        if (tun != null) shutdown(null)
        pool.shutdownNow()
        super.onDestroy()
    }

    private fun lockdownOn(): Boolean = runCatching { isLockdownEnabled }.getOrDefault(false)

    // ---- notification -------------------------------------------------------------------------------------

    private data class NotificationKey(val look: Look, val requests: Long, val kept: Long, val since: Long, val sub: String) {
        companion object {
            fun of(s: AppState) = NotificationKey(s.look, s.status?.session?.requests ?: 0, s.status?.session?.kept ?: 0, s.status?.since ?: 0, s.sub)
        }
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Protection", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shows that the DNS shield or the AI shield is on, and what it did."
            setShowBadge(false)
        })
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun build(): Notification {
        val s = Engine.state.value
        val sh = Shield.state.value
        val disconnect = PendingIntent.getService(this, 1, Intent(this, TunnelService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val ai = aiWanted()
        val title = if (ai) "ExtraTunnel · " + (if (s.look == Look.OFF) "Connecting…" else s.headline) else "ExtraTunnel · DNS shield on"
        val dnsLine = "${"%,d".format(sh.dnsBlockedToday)} blocked today · ${"%,d".format(sh.dnsToday)} lookups"
        val text = when {
            ai && s.look == Look.ON -> Format.notificationLine(s.status?.session?.requests ?: 0, s.status?.session?.kept ?: 0) +
                if (dnsWanted()) " · ${sh.dnsBlockedToday} blocked" else ""
            ai -> s.sub
            else -> dnsLine
        }
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_tunnel)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setColor(getColor(R.color.accent))
            .setContentIntent(openAppIntent())
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat_tunnel), "Turn off", disconnect).build())
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        val clock = s.clock
        if (ai && clock != null && s.status?.connected == true) {
            b.setShowWhen(true).setUsesChronometer(true).setWhen(clock.startedAtWallMs(System.currentTimeMillis(), SystemClock.elapsedRealtime()))
        } else b.setShowWhen(false).setUsesChronometer(false)
        return b.build()
    }

    private fun goForeground() {
        val n = build()
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
            } catch (e: Exception) {
                Log.i(TAG, "systemExempted refused (${e.javaClass.simpleName}); using specialUse")
                startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            }
        } else startForeground(NOTIFICATION_ID, n)
        foreground = true
    }

    private fun notifyState() {
        if (!foreground) return
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, build())
    }

    private fun requestTileUpdate() {
        runCatching { TileService.requestListeningState(this, ComponentName(this, TunnelTile::class.java)) }
    }
}
