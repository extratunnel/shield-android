// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import ai.extratunnel.phone.vpn.Dns
import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.Socket
import java.net.SocketTimeoutException

data class LanHost(val ip: String, val name: String?, val kind: String?, val how: String, val isGateway: Boolean, val isSelf: Boolean)

data class PortHit(val host: String, val port: Int, val service: String)

/**
 * The local-network sweep: every address in this phone's /24 gets a ping and a few TCP knocks (a refused
 * connection still proves a device is there), and an mDNS query collects what devices announce about
 * themselves. Android 10+ hides MAC addresses, so devices are known by address and by what they announce.
 */
object LanScan {
    private val knockPorts = intArrayOf(80, 443, 22, 445, 139, 554, 8080, 62078, 7000, 8009, 9100, 5000, 1883, 8443)

    val commonPorts = mapOf(
        21 to "FTP", 22 to "SSH", 23 to "Telnet", 25 to "SMTP", 53 to "DNS", 80 to "HTTP", 110 to "POP3", 135 to "RPC",
        139 to "NetBIOS", 143 to "IMAP", 443 to "HTTPS", 445 to "SMB", 554 to "RTSP", 1080 to "SOCKS", 1194 to "OpenVPN",
        1883 to "MQTT", 2049 to "NFS", 3000 to "Dev server", 3306 to "MySQL", 3389 to "Remote Desktop", 4444 to "Backdoor (common)",
        5000 to "UPnP / dev", 5037 to "ADB server", 5432 to "PostgreSQL", 5555 to "ADB over Wi-Fi", 5900 to "VNC", 6379 to "Redis",
        7000 to "AirPlay", 8000 to "HTTP alt", 8008 to "HTTP alt", 8080 to "HTTP proxy", 8081 to "HTTP alt", 8443 to "HTTPS alt",
        8888 to "HTTP alt", 9000 to "HTTP alt", 9100 to "Printer", 27017 to "MongoDB", 1900 to "SSDP", 6000 to "X11",
        7070 to "AnyDesk", 5938 to "TeamViewer", 6568 to "AnyDesk", 21118 to "RustDesk", 8200 to "Remote app", 4000 to "Dev server",
    )

    fun subnetHosts(ip: String): List<String> {
        val parts = ip.split('.')
        if (parts.size != 4) return emptyList()
        val base = parts.take(3).joinToString(".")
        return (1..254).map { "$base.$it" }
    }

    private fun knock(ip: String, port: Int, timeout: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(ip, port), timeout) }
        true
    } catch (e: ConnectException) {
        true // refused: something answered
    } catch (e: Exception) {
        false
    }

    suspend fun sweep(context: Context, selfIp: String, gateway: String?, onProgress: (Float) -> Unit = {}): List<LanHost> = withContext(Dispatchers.IO) {
        val hosts = subnetHosts(selfIp)
        val gate = Semaphore(48)
        var done = 0
        val mdns = async { mdnsSweep(context) }
        val alive = hosts.map { ip ->
            async {
                gate.withPermit {
                    val up = ip == selfIp || runCatching { InetAddress.getByName(ip).isReachable(350) }.getOrDefault(false) ||
                        knockPorts.any { knock(ip, it, 220) }
                    synchronized(this@LanScan) { done++; onProgress(done / hosts.size.toFloat()) }
                    if (up) ip else null
                }
            }
        }.awaitAll().filterNotNull().toMutableSet()
        val announced = mdns.await()
        alive += announced.keys.filter { it.startsWith(selfIp.substringBeforeLast('.')) }
        alive.sortedBy { it.substringAfterLast('.').toIntOrNull() ?: 0 }.map { ip ->
            val m = announced[ip]
            LanHost(ip, m?.first, m?.second ?: if (ip == gateway) "Router" else null,
                if (m != null) "mDNS" else "ping", ip == gateway, ip == selfIp)
        }
    }

    private val kinds = listOf(
        "_googlecast" to "Chromecast / Google TV", "_airplay" to "Apple TV / AirPlay", "_raop" to "Speaker (AirPlay)",
        "_companion-link" to "Apple device", "_ipp" to "Printer", "_printer" to "Printer", "_pdl-datastream" to "Printer",
        "_spotify-connect" to "Speaker", "_hap" to "HomeKit device", "_matter" to "Smart home (Matter)", "_sonos" to "Sonos",
        "_smb" to "File share", "_afpovertcp" to "Mac file share", "_ssh" to "Computer (SSH)", "_sftp-ssh" to "Computer (SSH)",
        "_amzn-wplay" to "Fire TV", "_androidtvremote" to "Android TV", "_googlezone" to "Google speaker", "_http" to "Web device",
        "_workstation" to "Computer", "_device-info" to "Apple device", "_nvstream" to "Game PC", "_esphomelib" to "ESPHome device",
    )

    /** One mDNS service-discovery query; collects who answered and what they announced, for ~3 seconds. */
    private fun mdnsSweep(context: Context): Map<String, Pair<String?, String?>> {
        val wm = context.applicationContext.getSystemService(WifiManager::class.java)
        val lock = runCatching { wm.createMulticastLock("et-lan").apply { setReferenceCounted(false); acquire() } }.getOrNull()
        val out = mutableMapOf<String, Pair<String?, String?>>()
        try {
            MulticastSocket(null).use { s ->
                s.reuseAddress = true
                s.bind(InetSocketAddress(0))
                s.soTimeout = 400
                val group = InetAddress.getByName("224.0.0.251")
                val types = listOf("_services._dns-sd._udp.local", "_googlecast._tcp.local", "_airplay._tcp.local", "_ipp._tcp.local",
                    "_spotify-connect._tcp.local", "_hap._tcp.local", "_companion-link._tcp.local", "_workstation._tcp.local")
                for ((i, t) in types.withIndex()) {
                    val q = Dns.query(0, t, 12, unicastResponse = true)
                    runCatching { s.send(DatagramPacket(q, q.size, group, 5353)) }
                }
                val buf = ByteArray(9000)
                val until = System.currentTimeMillis() + 3000
                while (System.currentTimeMillis() < until) {
                    val p = DatagramPacket(buf, buf.size)
                    try { s.receive(p) } catch (e: SocketTimeoutException) { continue }
                    val ip = (p.address as? Inet4Address)?.hostAddress ?: continue
                    val ptrs = Dns.ptrAnswers(buf.copyOf(p.length))
                    val kind = ptrs.firstNotNullOfOrNull { ptr -> kinds.firstOrNull { ptr.contains(it.first) }?.second }
                    val name = ptrs.firstOrNull { !it.startsWith("_") }?.substringBefore("._")?.take(40)
                    val prev = out[ip]
                    out[ip] = (prev?.first ?: name) to (prev?.second ?: kind)
                }
            }
        } catch (e: Exception) {
            // Multicast not allowed on this network.
        } finally {
            runCatching { lock?.release() }
        }
        return out
    }

    /** Ports listening on the phone itself, on loopback and on its Wi-Fi address. */
    suspend fun openPorts(selfIp: String?): List<PortHit> = coroutineScope {
        val targets = listOfNotNull("127.0.0.1", selfIp)
        val gate = Semaphore(40)
        targets.flatMap { host ->
            commonPorts.keys.map { port ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        val open = try { Socket().use { it.connect(InetSocketAddress(host, port), 180) }; true } catch (e: Exception) { false }
                        if (open) PortHit(host, port, commonPorts[port] ?: "Unknown") else null
                    }
                }
            }
        }.awaitAll().filterNotNull().distinctBy { it.port } // the same listener answers on loopback and the Wi-Fi address
    }
}
