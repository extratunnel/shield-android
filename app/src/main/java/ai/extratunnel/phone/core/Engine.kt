// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import ai.extratunnel.phone.vpn.TunnelService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.KeyStore
import java.security.cert.X509Certificate

/** The local tunnel, as the VPN service reports it. */
enum class TunnelPhase { OFF, CONNECTING, ON }

/** What the big switch shows. */
enum class Look { OFF, CONNECTING, ON, NEEDS }

data class AppState(
    val pairing: Pairing? = null,
    val phoneName: String = "",
    val status: Status? = null,
    val events: List<Event> = emptyList(),
    val clock: ConnectedClock? = null,
    /** null until the first answer (or failure) since the app started. */
    val reachable: Boolean? = null,
    val failures: Int = 0,
    val problem: String? = null,
    val phase: TunnelPhase = TunnelPhase.OFF,
    val wantOn: Boolean = false,
    val proxyApplied: Boolean = false,
    val proxyMode: ProxyMode = Store.DEFAULT_PROXY_MODE,
    val removedBy: String? = null,
    val certSeenTrusted: Boolean = false,
    val certInstalled: Boolean = false,
    val certSkipped: Boolean = false,
    val certSaved: Boolean = false,
    val lockdown: Boolean = false,
    val theme: ThemeChoice = ThemeChoice.LIGHT,
    val browsers: List<Browsers.App> = emptyList(),
) {
    val gatewayName: String get() = status?.gateway?.name?.takeIf { it.isNotBlank() } ?: pairing?.gatewayName ?: "your computer"

    /** Unreachable is shown only after two misses in a row, so one slow answer does not flash "Needs you". */
    val cannotReach: Boolean get() = reachable == false && failures >= 2

    val certOk: Boolean get() = certSeenTrusted || status?.certificate?.seenTrusted == true

    val look: Look
        get() = when {
            !wantOn && phase == TunnelPhase.OFF -> Look.OFF
            !wantOn -> Look.CONNECTING
            phase != TunnelPhase.ON -> Look.CONNECTING
            cannotReach -> Look.NEEDS
            status?.connected != true -> Look.CONNECTING
            status.state == "needs" -> Look.NEEDS
            else -> Look.ON
        }

    val headline: String
        get() = when (look) {
            Look.OFF -> "Not connected"
            Look.CONNECTING -> "Connecting…"
            Look.NEEDS -> "Needs you"
            Look.ON -> "Connected"
        }

    val sub: String
        get() = when (look) {
            Look.OFF -> "Turn on to seal AI calls from this phone's browsers."
            Look.CONNECTING -> if (cannotReach) "Can't reach $gatewayName. Same Wi-Fi?" else "Reaching $gatewayName…"
            Look.NEEDS -> if (cannotReach) "Can't reach $gatewayName. Same Wi-Fi?"
                else status?.sub?.takeIf { it.isNotBlank() } ?: "Something on this phone needs you."
            Look.ON -> status?.sub?.takeIf { it.isNotBlank() } ?: "AI calls from this phone's browsers are sealed by $gatewayName."
        }
}

/**
 * The one place that talks to the gateway. The screens, the VPN service, the notification and the Quick Settings
 * tile all read [state]. It polls `GET /phone/v1/status` every 5 s while the app is open and every 20 s while
 * only the tunnel is up, and turns `401 unpaired` back into the first screen.
 */
object Engine {
    private const val VISIBLE_MS = 5_000L
    private const val BACKGROUND_MS = 20_000L

    private lateinit var app: Context
    lateinit var store: Store
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val kicks = Channel<Unit>(Channel.CONFLATED)
    private val pollLock = Mutex()
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    @Volatile private var visible = false
    @Volatile private var mustConnect = false
    @Volatile private var started = false

    fun init(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        store = Store(app)
        _state.value = AppState(
            pairing = store.pairing, phoneName = store.phoneName, wantOn = store.wantOn, removedBy = store.removedBy,
            certSeenTrusted = store.certSeenTrusted, certSkipped = store.certSkipped, certSaved = store.certSaved,
            theme = store.theme, proxyMode = store.proxyMode,
        )
        mustConnect = store.wantOn
        refreshLocal()
        scope.launch { loop() }
    }

    // ---- what the screens call -------------------------------------------------------------------------------

    fun setVisible(v: Boolean) {
        visible = v
        if (v) { refreshLocal(); kick() }
    }

    fun kick() { kicks.trySend(Unit) }

    /** Pairs with a gateway. Returns null when paired, or a sentence saying what went wrong. */
    suspend fun pair(base: String, code: String, expectedFp: String?, fallbackName: String?): String? = withContext(Dispatchers.IO) {
        val api = PhoneApi(base)
        val result = try {
            api.pair(code, store.phoneName, Store.model())
        } catch (e: GatewayError) {
            return@withContext when (e.code) {
                "bad_code" -> "That code is wrong or was used already. Make a new one on the computer."
                "expired" -> "That code is more than 10 minutes old. Make a new one on the computer."
                else -> e.message
            }
        } catch (e: Unreachable) {
            return@withContext "Can't reach ${fallbackName ?: GatewayAddress.host(base)}. Check that this phone is on the same Wi-Fi as the computer, and that ExtraTunnel is open there."
        } catch (e: Exception) {
            return@withContext "The computer's answer did not make sense to this app (${e.javaClass.simpleName})."
        }
        val pemSha = Certificates.pemSha256(result.caPem)
        if (pemSha == null || (result.caSha256.isNotEmpty() && !Fingerprint.same(pemSha, result.caSha256))) {
            return@withContext "The certificate from the computer is damaged. Pair again from the computer."
        }
        if (expectedFp != null && !Fingerprint.same(expectedFp, pemSha)) {
            return@withContext "The certificate at that address is not the one in the QR code, so this phone did not pair. Make sure the phone and the computer are on your own Wi-Fi, then make a new code."
        }
        val pairing = Pairing(
            base = base, deviceId = result.deviceId, token = result.token,
            gatewayName = result.gateway.name.ifBlank { fallbackName ?: GatewayAddress.host(base) },
            gatewayKind = result.gateway.kind, caPem = result.caPem, caSha256 = pemSha,
            pacUrl = PacUrl.resolve(result.pacUrl, base, result.token),
            proxyHost = result.proxyHost.ifBlank { GatewayAddress.host(base) },
            proxyPort = if (result.proxyPort > 0) result.proxyPort else 8790,
        )
        store.pairing = pairing
        store.removedBy = null
        store.certSeenTrusted = false
        _state.update {
            it.copy(pairing = pairing, removedBy = null, status = null, events = emptyList(), clock = null,
                reachable = true, failures = 0, problem = null, certSeenTrusted = false, certSkipped = false, certSaved = false)
        }
        refreshLocal()
        kick()
        null
    }

    /** The switch was turned on and the VPN consent is already given. */
    fun turnOn(startService: Boolean = true) {
        store.wantOn = true
        mustConnect = true
        _state.update { it.copy(wantOn = true, problem = null) }
        if (startService) TunnelService.start(app)
        kick()
    }

    fun turnOff() {
        store.wantOn = false
        _state.update { it.copy(wantOn = false) }
        TunnelService.stop(app)
        kick()
    }

    /** The service stopped on its own (consent revoked, another VPN took over). */
    fun tunnelLost(reason: String?) {
        store.wantOn = false
        _state.update { it.copy(wantOn = false, phase = TunnelPhase.OFF, proxyApplied = false, problem = reason) }
        kick()
    }

    fun reportPhase(phase: TunnelPhase, proxyApplied: Boolean, lockdown: Boolean) {
        _state.update { it.copy(phase = phase, proxyApplied = proxyApplied, lockdown = lockdown) }
    }

    fun reportProblem(problem: String?) = _state.update { it.copy(problem = problem) }

    /** Unpair from this phone: tell the computer if it can be reached, then forget everything. */
    suspend fun unpair() = withContext(Dispatchers.IO) {
        val p = store.pairing
        if (store.wantOn) turnOff()
        if (p != null) runCatching { PhoneApi(p.base, p.token).apply { connectTimeoutMs = 2500 }.unpair() }
        forget(null)
    }

    fun rename(name: String) {
        store.phoneName = name
        _state.update { it.copy(phoneName = store.phoneName) }
        mustConnect = store.wantOn
        kick()
    }

    fun setTheme(t: ThemeChoice) {
        store.theme = t
        _state.update { it.copy(theme = t) }
    }

    fun setBrowsers(pkgs: Set<String>) {
        store.browsers = pkgs
        refreshLocal()
        TunnelService.reapply(app)
    }

    fun setProxyMode(mode: ProxyMode) {
        store.proxyMode = mode
        _state.update { it.copy(proxyMode = mode) }
        TunnelService.reapply(app)
    }

    fun skipCertificate() {
        store.certSkipped = true
        _state.update { it.copy(certSkipped = true) }
    }

    fun clearRemoved() {
        store.removedBy = null
        _state.update { it.copy(removedBy = null) }
    }

    /** Should the tunnel carry the proxy rule right now? Not while the gateway cannot be reached: the phone's
     *  browsers then go direct, so a sleeping computer never takes the phone's web away. */
    fun proxyWanted(s: AppState = _state.value): Boolean = proxyKey(s) != null

    /**
     * What the proxy rule is for: null for no rule, else the session it belongs to. The gateway's PAC file says
     * DIRECT until this phone is connected, so the rule goes on only once the gateway says so, and a new session
     * gets a fresh PAC address (`&s=<since>`) so Android and the browser fetch it again instead of reusing a stale one.
     */
    fun proxyKey(s: AppState = _state.value): String? {
        val st = s.status ?: return null
        if (!s.wantOn || s.pairing == null || s.cannotReach || !st.connected) return null
        return st.since.toString()
    }

    /** Saves the certificate to Downloads (MediaStore, no storage permission). Returns the file name, or null. */
    suspend fun saveCertificate(): String? = withContext(Dispatchers.IO) {
        val p = store.pairing ?: return@withContext null
        val name = "ExtraTunnel certificate.crt"
        val resolver = app.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        runCatching {
            resolver.delete(collection, "${MediaStore.MediaColumns.DISPLAY_NAME} = ?", arrayOf(name))
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/x-x509-ca-cert")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri: Uri = resolver.insert(collection, values) ?: return@withContext null
        try {
            resolver.openOutputStream(uri)?.use { it.write(p.caPem.toByteArray(Charsets.US_ASCII)) }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            return@withContext null
        }
        store.certSaved = true
        _state.update { it.copy(certSaved = true) }
        name
    }

    /** Things only this phone knows: is the certificate installed, which browsers are chosen. */
    fun refreshLocal() {
        scope.launch {
            val installed = isCertificateInstalled()
            val browsers = runCatching { Browsers.chosen(app, store) }.getOrDefault(emptyList())
            _state.update { it.copy(certInstalled = installed, browsers = browsers) }
        }
    }

    fun isCertificateInstalled(): Boolean {
        val want = store.pairing?.caSha256 ?: return false
        return try {
            val ks = KeyStore.getInstance("AndroidCAStore")
            ks.load(null)
            ks.aliases().toList().filter { it.startsWith("user:") }.any { alias ->
                val cert = ks.getCertificate(alias) as? X509Certificate
                cert != null && Fingerprint.same(Certificates.sha256Hex(cert.encoded), want)
            }
        } catch (e: Exception) { false }
    }

    // ---- polling ------------------------------------------------------------------------------------------

    private suspend fun loop() {
        while (true) {
            val s = _state.value
            if (s.pairing != null && (visible || s.wantOn || s.status?.connected == true)) {
                runCatching { pollOnce() }
            }
            withTimeoutOrNull(if (visible) VISIBLE_MS else BACKGROUND_MS) { kicks.receive() }
        }
    }

    suspend fun pollOnce() = pollLock.withLock {
        val s = _state.value
        val p = s.pairing ?: return@withLock
        val api = PhoneApi(p.base, p.token)
        try {
            val status = when {
                s.wantOn && (mustConnect || s.status?.connected != true) -> api.connect(store.phoneName).also { mustConnect = false }
                !s.wantOn && s.status?.connected == true -> api.disconnect()
                else -> api.status(if (s.status == null) 0 else s.status.last)
            }
            onStatus(status)
        } catch (e: GatewayError) {
            if (e.unpaired) forget(_state.value.gatewayName)
            else _state.update { it.copy(reachable = true, failures = 0, problem = e.message) }
        } catch (e: Exception) {
            _state.update { it.copy(reachable = false, failures = it.failures + 1) }
        }
    }

    private fun onStatus(st: Status) {
        val mono = SystemClock.elapsedRealtime()
        if (st.certificate.seenTrusted && !store.certSeenTrusted) store.certSeenTrusted = true
        _state.update { old ->
            val events = st.mergeEvents(old.events)
            old.copy(
                status = st.copy(last = maxOf(st.last, old.status?.last ?: 0)),
                events = events,
                clock = if (st.connected && st.since > 0) ConnectedClock.from(st.since, if (st.now > 0) st.now else st.since, mono) else null,
                reachable = true, failures = 0, problem = null,
                certSeenTrusted = old.certSeenTrusted || st.certificate.seenTrusted,
            )
        }
    }

    /** The computer forgot this phone (or the user unpaired): back to the first screen. */
    private fun forget(removedBy: String?) {
        store.wantOn = false
        TunnelService.stop(app)
        store.pairing = null
        store.certSeenTrusted = false
        store.removedBy = removedBy
        _state.update {
            AppState(phoneName = store.phoneName, removedBy = removedBy, theme = store.theme, proxyMode = store.proxyMode,
                browsers = it.browsers, phase = it.phase)
        }
    }

    fun openApp(context: Context): Intent =
        context.packageManager.getLaunchIntentForPackage(context.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
