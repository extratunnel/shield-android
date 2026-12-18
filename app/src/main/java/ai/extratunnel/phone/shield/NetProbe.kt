// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import java.io.File
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URL
import java.security.KeyStore
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import android.net.http.X509TrustManagerExtensions

data class LookAlike(val ssid: String, val bssid: String, val security: String, val why: String)

data class WifiReport(
    val onWifi: Boolean,
    val ssid: String?,
    val bssid: String?,
    val security: String?,
    val frequencyMhz: Int?,
    val signalDbm: Int?,
    val linkMbps: Int?,
    val gateway: String?,
    val gatewayMac: String?,
    val routerChanged: Boolean,
    val captivePortal: Boolean,
    val validated: Boolean,
    val lookAlikes: List<LookAlike>,
    val nearby: Int,
    val locationGranted: Boolean,
    val ipv4: String?,
    val prefix: Int?,
    val dnsServers: List<String>,
    val transport: String,
)

data class DnsStatus(
    val privateDnsMode: String,
    val privateDnsHost: String?,
    val privateDnsActive: Boolean,
    val hijackSuspected: Boolean?,
    val hijackDetail: String,
)

data class TlsProbe(val host: String, val issuer: String, val userCa: Boolean, val unexpectedIssuer: Boolean, val error: String?)

data class VpnStatus(val anyVpn: Boolean, val ours: Boolean, val proxy: String?)

/** Wi-Fi, DNS, VPN and TLS checks. Each reads what Android exposes; what it hides is reported as unknown. */
object NetProbe {
    private fun cm(c: Context) = c.getSystemService(ConnectivityManager::class.java)

    /** The phone's real network (not a VPN): this app is outside its own tunnel, so it sees the underlying one. */
    fun underlying(context: Context): Network? {
        val cm = cm(context)
        val all = cm.allNetworks.mapNotNull { n -> cm.getNetworkCapabilities(n)?.let { n to it } }
            .filter { !it.second.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && it.second.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
        return all.firstOrNull { it.second.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }?.first ?: all.firstOrNull()?.first
    }

    fun transportOf(context: Context, n: Network?): String {
        val caps = n?.let { cm(context).getNetworkCapabilities(it) } ?: return "none"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }
    }

    fun securityName(type: Int): String = when (type) {
        0 -> "Open"; 1 -> "WEP"; 2 -> "WPA2"; 3 -> "WPA2-Enterprise"; 4 -> "WPA3"; 5 -> "WPA3-Enterprise 192"
        6 -> "Enhanced Open"; 7, 8 -> "WAPI"; 9 -> "WPA3-Enterprise"; 11, 12 -> "Passpoint"; 13 -> "Easy Connect"; else -> "Unknown"
    }

    /** From a scan result's capability string, e.g. "[WPA2-PSK-CCMP][RSN-SAE-CCMP][ESS]". */
    fun securityFromCaps(caps: String): String = when {
        caps.contains("SAE") && !caps.contains("PSK") -> "WPA3"
        caps.contains("SAE") -> "WPA2/WPA3"
        caps.contains("EAP") -> "WPA2-Enterprise"
        caps.contains("WPA2") || caps.contains("RSN") -> "WPA2"
        caps.contains("WPA") -> "WPA"
        caps.contains("WEP") -> "WEP"
        caps.contains("OWE") -> "Enhanced Open"
        else -> "Open"
    }

    fun isWeak(security: String?): Boolean = security == null || security == "Open" || security == "WEP" || security == "WPA"

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun wifi(context: Context, prefs: ShieldPrefs): WifiReport {
        val cm = cm(context)
        val n = underlying(context)
        val caps = n?.let { cm.getNetworkCapabilities(it) }
        val lp = n?.let { cm.getLinkProperties(it) }
        val onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val wm = context.applicationContext.getSystemService(WifiManager::class.java)
        val loc = context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        var info: WifiInfo? = (caps?.transportInfo as? WifiInfo)
        if (info == null || info.ssid == WifiManager.UNKNOWN_SSID) info = runCatching { wm.connectionInfo }.getOrNull() ?: info
        val ssid = info?.ssid?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
        val bssid = info?.bssid?.takeIf { it != "02:00:00:00:00:00" }
        val scans: List<ScanResult> = if (loc) runCatching { wm.scanResults }.getOrDefault(emptyList()) else emptyList()
        var security: String? = null
        if (onWifi && Build.VERSION.SDK_INT >= 31 && info != null) {
            val t = info.currentSecurityType
            if (t >= 0) security = securityName(t)
        }
        if (onWifi && security == null) scans.firstOrNull { it.BSSID == bssid }?.let { security = securityFromCaps(it.capabilities) }
        val lookAlikes = if (ssid == null) emptyList() else scans.filter { it.SSID == ssid && it.BSSID != bssid }.mapNotNull { s ->
            val sec = securityFromCaps(s.capabilities)
            when {
                security != null && sec != security && !(sec.startsWith("WPA") && security!!.startsWith("WPA")) ->
                    LookAlike(s.SSID, s.BSSID, sec, "Same name, different security ($sec)")
                security != null && !isWeak(security) && isWeak(sec) -> LookAlike(s.SSID, s.BSSID, sec, "Same name, but open")
                else -> null
            }
        }
        val gateway = lp?.routes?.firstOrNull { it.isDefaultRoute && it.gateway != null && it.gateway is Inet4Address }?.gateway?.hostAddress
        val gwMac = gateway?.let { arpMac(it) }
        var changed = false
        if (ssid != null && bssid != null) {
            val key = gwMac ?: bssid
            val before = prefs.routerFor(ssid)
            if (before == null) prefs.setRouterFor(ssid, key)
            else if (before.take(8) != key.take(8)) changed = true
        }
        val v4 = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        return WifiReport(
            onWifi = onWifi, ssid = ssid, bssid = bssid, security = security,
            frequencyMhz = info?.frequency?.takeIf { it > 0 }, signalDbm = info?.rssi?.takeIf { it > -127 && it < 0 },
            linkMbps = info?.linkSpeed?.takeIf { it > 0 }, gateway = gateway, gatewayMac = gwMac, routerChanged = changed,
            captivePortal = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true,
            validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            lookAlikes = lookAlikes, nearby = scans.map { it.SSID }.filter { it.isNotBlank() }.distinct().size, locationGranted = loc,
            ipv4 = v4?.address?.hostAddress, prefix = v4?.prefixLength,
            dnsServers = lp?.dnsServers?.mapNotNull { it.hostAddress } ?: emptyList(), transport = transportOf(context, n),
        )
    }

    /** Android 10 and later hide the ARP table from apps; this returns null there (best effort). */
    fun arpMac(ip: String): String? = runCatching {
        File("/proc/net/arp").readLines().drop(1).map { it.split(Regex("\\s+")) }
            .firstOrNull { it.getOrNull(0) == ip }?.getOrNull(3)?.takeIf { it != "00:00:00:00:00:00" }
    }.getOrNull()

    fun dns(context: Context): DnsStatus {
        val cr = context.contentResolver
        val mode = Settings.Global.getString(cr, "private_dns_mode") ?: "opportunistic"
        val host = Settings.Global.getString(cr, "private_dns_specifier")?.ifBlank { null }
        val lp: LinkProperties? = underlying(context)?.let { cm(context).getLinkProperties(it) }
        val active = lp?.isPrivateDnsActive == true
        val (hijack, detail) = hijackTest()
        return DnsStatus(mode, if (mode == "hostname") host ?: lp?.privateDnsServerName else lp?.privateDnsServerName, active, hijack, detail)
    }

    /**
     * Two names with answers that never change (one.one.one.one is always 1.1.1.1 / 1.0.0.1, dns.google always
     * 8.8.8.8 / 8.8.4.4) and one name that cannot exist. A resolver that rewrites any of them is tampering.
     */
    fun hijackTest(): Pair<Boolean?, String> {
        fun ips(name: String) = runCatching { InetAddress.getAllByName(name).filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }.toSet() }.getOrNull()
        val one = ips("one.one.one.one")
        val goog = ips("dns.google")
        if (one == null && goog == null) return null to "Couldn't resolve test names (offline?)"
        val bad = mutableListOf<String>()
        if (one != null && one.isNotEmpty() && one.none { it == "1.1.1.1" || it == "1.0.0.1" }) bad += "one.one.one.one → ${one.first()}"
        if (goog != null && goog.isNotEmpty() && goog.none { it == "8.8.8.8" || it == "8.8.4.4" }) bad += "dns.google → ${goog.first()}"
        val fake = "et-${(100000..999999).random()}-nx.example.com"
        val nx = ips(fake)
        if (!nx.isNullOrEmpty()) bad += "A name that doesn't exist got ${nx.first()}"
        return if (bad.isEmpty()) false to "3 lookups answered truthfully" else true to bad.joinToString("; ")
    }

    private val expectedIssuers = mapOf(
        "www.google.com" to listOf("Google Trust Services"),
        "one.one.one.one" to listOf("SSL.com", "SSL Corp", "DigiCert", "Cloudflare"),
        "api.extratunnel.ai" to listOf("Google Trust Services", "Let's Encrypt", "Cloudflare", "DigiCert", "Sectigo", "SSL.com"),
    )

    /** Opens TLS to three hosts and checks who signed what came back. A user-added root means something is in the middle. */
    fun tls(): List<TlsProbe> {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(null as KeyStore?) }
        val tm = tmf.trustManagers.filterIsInstance<X509TrustManager>().first()
        val ext = X509TrustManagerExtensions(tm)
        return expectedIssuers.map { (host, issuers) ->
            runCatching {
                val c = URL("https://$host/").openConnection() as HttpsURLConnection
                c.connectTimeout = 5000; c.readTimeout = 5000; c.requestMethod = "HEAD"; c.instanceFollowRedirects = false
                c.connect()
                val chain = c.serverCertificates.filterIsInstance<X509Certificate>().toTypedArray()
                c.disconnect()
                val trusted = ext.checkServerTrusted(chain, "RSA", host)
                val anchor = trusted.last()
                val issuerDn = chain.first().issuerX500Principal.name
                val org = Regex("O=([^,]+)").find(issuerDn)?.groupValues?.get(1)?.trim('"') ?: issuerDn
                // Only real signs of interception count: a root someone added to this phone. Which public CA signed
                // a site changes over time (Cloudflare moved to SSL.com), so an unfamiliar issuer is shown, not failed.
                TlsProbe(host, org, ext.isUserAddedCertificate(anchor), false, null)
            }.getOrElse { e ->
                // A certificate the phone refuses, on a host that always has a valid one, is the other sign.
                val untrusted = e is javax.net.ssl.SSLHandshakeException || e is javax.net.ssl.SSLPeerUnverifiedException ||
                    e is java.security.cert.CertificateException
                TlsProbe(host, if (untrusted) "a certificate this phone doesn't trust" else "", false, untrusted, e.javaClass.simpleName)
            }
        }
    }

    fun vpn(context: Context, ours: Boolean): VpnStatus {
        val cm = cm(context)
        val any = cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
        val proxy = runCatching { cm.getLinkProperties(cm.activeNetwork)?.httpProxy?.let { p -> p.pacFileUrl?.takeIf { it != android.net.Uri.EMPTY }?.toString() ?: "${p.host}:${p.port}" } }.getOrNull()
            ?: Settings.Global.getString(context.contentResolver, Settings.Global.HTTP_PROXY)?.takeIf { it.isNotBlank() && it != ":0" }
        return VpnStatus(any, ours, proxy)
    }

    fun ping(host: String): Long? = runCatching {
        val t = System.nanoTime()
        val c = URL("https://$host/").openConnection() as HttpURLConnection
        c.connectTimeout = 3000; c.readTimeout = 3000; c.requestMethod = "HEAD"
        c.responseCode; c.disconnect()
        (System.nanoTime() - t) / 1_000_000
    }.getOrNull()
}
