// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.phone.data.LanDeviceRow
import ai.extratunnel.phone.shield.CheckState
import ai.extratunnel.phone.shield.Checks
import ai.extratunnel.phone.shield.LanHost
import ai.extratunnel.phone.shield.NetProbe
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import ai.extratunnel.phone.shield.ShieldState
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.kit.Card
import ai.extratunnel.phone.ui.kit.EmptyNote
import ai.extratunnel.phone.ui.kit.GhostButton
import ai.extratunnel.phone.ui.kit.IconTile
import ai.extratunnel.phone.ui.kit.TileState
import ai.extratunnel.phone.ui.kit.EtIcon
import ai.extratunnel.phone.ui.kit.EmptyState
import ai.extratunnel.phone.ui.kit.LocalUndo
import ai.extratunnel.phone.ui.kit.Radar
import ai.extratunnel.phone.ui.kit.Blip
import ai.extratunnel.phone.ui.kit.Hairline
import ai.extratunnel.phone.ui.icons.EtIcons
import ai.extratunnel.phone.ui.kit.Meter
import ai.extratunnel.phone.ui.kit.Pill
import ai.extratunnel.phone.ui.kit.SectionTitle
import ai.extratunnel.phone.ui.kit.Skeleton
import ai.extratunnel.phone.ui.kit.Spinner
import ai.extratunnel.phone.ui.kit.bytes
import ai.extratunnel.phone.ui.kit.pressable
import ai.extratunnel.phone.ui.kit.stateColor
import ai.extratunnel.phone.ui.kit.stateIcon
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** The Network tab, also the Wi-Fi shield's page body: this network, its checks, the device map, ports, DNS, data. */
@Composable
fun NetworkTab(st: ShieldState, grants: Grants, header: Boolean = true) {
    val c = Et.c
    val w = st.wifi
    Column(Modifier.fillMaxWidth().padding(horizontal = if (header) 18.dp else 0.dp)) {
        if (header) {
            Text("Network", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(14.dp))
        }
        // ---- this network ----
        Card(Modifier.fillMaxWidth()) {
            if (w == null) { Skeleton(Modifier.fillMaxWidth().height(90.dp)) } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(if (w.onWifi) EtIcons.Wifi else EtIcons.Wifioff, size = 52.dp,
                        state = if (w.security != null && NetProbe.isWeak(w.security)) TileState.NEEDS_YOU else if (w.onWifi) TileState.NORMAL else TileState.OFF,
                        dot = w.onWifi && !(w.security != null && NetProbe.isWeak(w.security)))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (w.onWifi) (w.ssid ?: "Wi-Fi") else if (w.transport == "mobile") "Mobile data" else "Offline",
                            style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 6.dp)) {
                            w.security?.let { Pill(it, if (NetProbe.isWeak(it)) c.raw else c.ink, if (NetProbe.isWeak(it)) c.rawBg else c.surface2, dot = if (NetProbe.isWeak(it)) c.accent else c.ok); Spacer(Modifier.width(6.dp)) }
                            if (w.captivePortal) { Pill("Login page", c.raw, c.rawBg); Spacer(Modifier.width(6.dp)) }
                            if (st.vpn?.anyVpn == true) Pill(if (st.dnsRunning) "DNS shield" else "VPN on", c.ink, c.surface2)
                        }
                    }
                    w.signalDbm?.let { SignalBars(it) }
                }
                Spacer(Modifier.height(14.dp))
                Row {
                    Fact("IP", w.ipv4 ?: "–", Modifier.weight(1f))
                    Fact("Router", w.gateway ?: "–", Modifier.weight(1f))
                    Fact("Band", w.frequencyMhz?.let { if (it > 5900) "6 GHz" else if (it > 4900) "5 GHz" else "2.4 GHz" } ?: "–", Modifier.weight(1f))
                }
                if (!w.locationGranted) {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(99.dp)).pressable(onClick = grants.location).background(c.rawBg).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow location to read the Wi-Fi name", color = c.raw, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        EtIcon(EtIcons.Arrow, tint = c.raw, size = 18.dp)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        // ---- the checks, as a grid ----
        val d = st.dns
        val tiles = listOf(
            Triple("Wi-Fi security", st.checks[Checks.WIFI_SECURE]?.let { it.state to it.detail }, EtIcons.Wifi),
            Triple("Look-alikes", w?.let { (if (it.lookAlikes.isEmpty()) CheckState.PASS else CheckState.FAIL) to (if (it.lookAlikes.isEmpty()) "${it.nearby} ${if (it.nearby == 1) "network" else "networks"} nearby, no twins" else it.lookAlikes.first().why) }, EtIcons.Eye),
            Triple("Router", w?.let { (if (it.routerChanged) CheckState.FAIL else if (it.ssid == null) CheckState.UNKNOWN else CheckState.PASS) to (if (it.routerChanged) "Hardware changed" else it.gatewayMac?.let { m -> "MAC $m" } ?: "Same as before (by BSSID)") }, EtIcons.Router),
            Triple("Private DNS", st.checks[Checks.PRIVATE_DNS]?.let { it.state to it.detail }, EtIcons.Lock),
            Triple("DNS honesty", d?.let { (when (it.hijackSuspected) { true -> CheckState.FAIL; false -> CheckState.PASS; null -> CheckState.UNKNOWN }) to it.hijackDetail }, EtIcons.Globe),
            Triple("TLS", st.checks[Checks.TLS_NOT_INTERCEPTED]?.let { it.state to it.detail }, EtIcons.Key),
            Triple("VPN / proxy", st.vpn?.let { (if (it.proxy != null && !it.ours) CheckState.FAIL else CheckState.PASS) to (it.proxy?.let { p -> "Proxy $p" } ?: if (it.anyVpn) (if (it.ours) "ExtraTunnel's VPN" else "Another VPN is on") else "None") }, EtIcons.Shield),
            Triple("Open ports", st.checks[Checks.NO_OPEN_PORTS]?.let { it.state to it.detail }, EtIcons.Port),
        )
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (title, v, icon) ->
                    Card(Modifier.weight(1f).height(128.dp), padding = PaddingValues(14.dp)) {
                        if (v == null) { Skeleton(Modifier.fillMaxWidth().height(90.dp)) } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconTile(icon, size = 34.dp, state = when (v.first) { CheckState.FAIL -> TileState.NEEDS_YOU; CheckState.PASS -> TileState.NORMAL; else -> TileState.OFF },
                                    dot = v.first == CheckState.PASS)
                                Spacer(Modifier.weight(1f))
                                if (v.first == CheckState.FAIL) Text("Fix", color = c.raw, style = MaterialTheme.typography.labelMedium)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(v.second, color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        // ---- LAN map ----
        Spacer(Modifier.height(10.dp))
        LanSection(st)
        // ---- ports ----
        st.ports?.let { ports ->
            Spacer(Modifier.height(14.dp))
            SectionTitle("Ports on this phone", trailing = "${ports.size} open")
            Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                if (ports.isEmpty()) EmptyState(listOf(EtIcons.Port, EtIcons.Lock, EtIcons.Check), "Nothing on this phone accepts connections. ${ai.extratunnel.phone.shield.LanScan.commonPorts.size} ports checked.")
                ports.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${p.port}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium), color = c.raw, modifier = Modifier.width(64.dp))
                        Text(p.service, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(p.host, color = c.dim, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        // ---- DNS live ----
        Spacer(Modifier.height(14.dp))
        SectionTitle("DNS shield · live", trailing = "%,d blocked".format(st.dnsBlockedToday))
        DnsLogCard(st, 8)
        // ---- data usage ----
        Spacer(Modifier.height(14.dp))
        SectionTitle("Data · 7 days")
        Card(Modifier.fillMaxWidth()) {
            val u = st.usage
            when {
                !st.perms.usageAccess -> Row(Modifier.fillMaxWidth().pressable(onClick = grants.usageAccess), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(EtIcons.Chart, size = 36.dp, state = TileState.NEEDS_YOU); Spacer(Modifier.width(12.dp))
                    Text("Allow usage access to see data per app", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    EtIcon(EtIcons.Chevron, tint = c.muted, size = 18.dp)
                }
                u == null -> Skeleton(Modifier.fillMaxWidth().height(80.dp))
                u.isEmpty() -> EmptyState(listOf(EtIcons.Wifi, EtIcons.Chart, EtIcons.Signal), "No data used yet.")
                else -> {
                    val top = u.take(7)
                    val max = top.first().total.toFloat()
                    top.forEach { a ->
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Row {
                                Text(a.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(bytes(a.total), color = c.muted, style = MaterialTheme.typography.labelMedium)
                            }
                            Spacer(Modifier.height(5.dp))
                            Meter(a.total / max, if (a.mobile > a.wifi) c.accent else c.ink, height = 6.dp)
                        }
                    }
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(c.ink)); Spacer(Modifier.width(6.dp))
                        Text("Mostly Wi-Fi", color = c.muted, style = MaterialTheme.typography.labelSmall); Spacer(Modifier.width(14.dp))
                        Box(Modifier.size(8.dp).clip(CircleShape).background(c.accent)); Spacer(Modifier.width(6.dp))
                        Text("Mostly mobile", color = c.muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Et.c.muted, style = MaterialTheme.typography.labelSmall)
        Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SignalBars(dbm: Int) {
    val c = Et.c
    val level = when { dbm >= -55 -> 4; dbm >= -66 -> 3; dbm >= -77 -> 2; dbm >= -88 -> 1; else -> 0 }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 1..4) Box(Modifier.width(5.dp).height((6 + i * 5).dp).clip(CircleShape).background(if (i <= level) c.ink else c.off))
    }
}

@Composable
fun LanSection(st: ShieldState) {
    val c = Et.c
    val key = Shield.lanKey(st.wifi)
    val rows by remember(key) { if (key == null) kotlinx.coroutines.flow.flowOf(emptyList()) else Shield.db.lan().devices(key) }.collectAsState(initial = emptyList())
    val hosts = st.lan
    val undo = LocalUndo.current
    val unknown = rows.count { !it.known }
    SectionTitle("Devices on this Wi-Fi", trailing = if (rows.isNotEmpty()) "${rows.size}" else null)
    Card(Modifier.fillMaxWidth()) {
        if (st.wifi?.onWifi != true) { EmptyState(listOf(EtIcons.Router, EtIcons.Wifioff, EtIcons.Devices), "Join a Wi-Fi network to map its devices."); return@Card }
        LanMap(rows, st.wifi.gateway, st.wifi.ipv4, st.lanProgress)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (rows.isEmpty()) "Not mapped yet" else "${rows.size} devices · $unknown unknown", style = MaterialTheme.typography.titleMedium,
                    color = if (unknown > 0) c.raw else c.ink)
                Text("Ping, TCP knock and mDNS on your /24. The first map sets the baseline. On work Wi-Fi, ask IT first: this looks like a network scan.", color = c.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(12.dp))
        GhostButton(if (st.lanProgress != null) "Mapping… ${((st.lanProgress) * 100).toInt()}%" else if (rows.isEmpty()) "Map devices" else "Map again",
            Modifier.fillMaxWidth(), icon = EtIcons.Radar) { if (st.lanProgress == null) Shield.scanLan() }
        rows.forEach { r ->
            val h = hosts?.firstOrNull { it.ip == r.ip }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(if (r.ip == st.wifi.gateway) EtIcons.Router else if (r.ip == st.wifi.ipv4) EtIcons.Phone else EtIcons.Devices, size = 34.dp,
                    state = if (r.known) TileState.NORMAL else TileState.NEEDS_YOU)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.name ?: r.kind ?: if (r.ip == st.wifi.gateway) "Router" else if (r.ip == st.wifi.ipv4) "This phone" else "Device", style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text("${r.ip}${r.kind?.let { " · $it" } ?: ""}${h?.how?.let { " · $it" } ?: ""}", color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                if (r.ip != st.wifi.ipv4) {
                    val label = r.name ?: r.kind ?: r.ip
                    Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(99.dp)).background(if (r.known) c.surface2 else c.accent)
                        .pressable {
                            Shield.markKnown(r.ip, !r.known)
                            undo.show(if (r.known) "$label marked unknown" else "$label marked known") { Shield.markKnown(r.ip, r.known) }
                        }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text(if (r.known) "Known" else "Mark known", color = if (r.known) c.ink else Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/**
 * The devices on this Wi-Fi as a live radar: this phone in the middle, the router at 12 o'clock, every other device
 * on a ring. Known devices are ink, unknown ones orange; each flashes as the sweep passes. The sweep never stops.
 */
@Composable
fun LanMap(rows: List<LanDeviceRow>, gateway: String?, self: String?, progress: Float?) {
    val c = Et.c
    val others = rows.filter { it.ip != self && it.ip != gateway }
    val blips = others.mapIndexed { i, r ->
        val last = r.ip.substringAfterLast('.').toIntOrNull() ?: i
        Blip(i * 360f / others.size.coerceAtLeast(1) + 25f + last % 17, .42f + (last % 3) * .22f, !r.known)
    } + listOfNotNull(gateway?.let { Blip(0f, .82f, false) })
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Radar(blips, Modifier.fillMaxWidth(.82f).aspectRatio(1f), periodMs = if (progress != null) 2200 else 4000, label = "Devices on this Wi-Fi")
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(c.ink to "Known", c.accent to "Unknown").forEach { (col, s) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(col)); Spacer(Modifier.width(6.dp))
                Text(s, color = c.muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun WifiShield(st: ShieldState, grants: Grants) {
    val c = Et.c
    val (state, col) = shieldState(ShieldId.WIFI, st)
    val ids = ShieldId.WIFI.checks
    ShieldPage(ShieldId.WIFI, st, on = null, onToggle = null, state = state, stateColor = col,
        stats = listOf(
            Triple("${ids.count { st.state(it) == CheckState.PASS }}/${ids.size}", "network checks pass", c.ink),
            Triple(st.wifi?.security ?: "–", "security", c.ink),
            Triple("${st.lan?.size ?: "–"}", "devices", c.ink),
        ),
        primary = "Check the network again" to { Shield.scanAll("wifi") }) {
        NetworkTab(st, grants, header = false)
    }
}
