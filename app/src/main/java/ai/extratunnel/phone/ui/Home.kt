// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui

import ai.extratunnel.phone.core.AppState
import ai.extratunnel.phone.core.Browsers
import ai.extratunnel.phone.core.Event
import ai.extratunnel.phone.core.Format
import ai.extratunnel.phone.core.GatewayAddress
import ai.extratunnel.phone.core.Look
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(s: AppState, onToggle: (Boolean) -> Unit, onSettings: () -> Unit, onCertificate: () -> Unit) {
    val c = Et.c
    val context = LocalContext.current
    // One tick a second for the timer; the time itself comes from the computer's clock (see ConnectedClock).
    var mono by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { mono = SystemClock.elapsedRealtime(); delay(1000 - mono % 1000) } }
    val connected = s.status?.connected == true && s.clock != null && s.wantOn &&
        s.phase == ai.extratunnel.phone.core.TunnelPhase.ON && (s.look == Look.ON || s.look == Look.NEEDS)
    val timer = if (connected) Format.elapsed(s.clock!!.elapsedAt(mono)) else null
    val look = s.look
    val tone = when (look) { Look.ON -> c.ok; Look.NEEDS -> c.raw; Look.CONNECTING -> c.muted; Look.OFF -> c.dim }
    val aiApps = remember { Browsers.installedAiApps(context) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Brand, live state, settings.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Brand(Modifier.weight(1f))
            Dot(tone, pulse = look == Look.ON)
            Spacer(Modifier.width(6.dp))
            Text(
                if (timer != null && look != Look.OFF) "${s.headline} · $timer" else s.headline,
                color = if (look == Look.OFF) c.dim else tone, style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, fontFeatureSettings = "tnum"),
            )
            QuietButton("Settings", onClick = onSettings)
        }

        RequestPath(look)

        // The switch.
        Panel(padding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(s.headline, style = MaterialTheme.typography.headlineMedium)
                    if (timer != null) {
                        Text(timer, color = tone, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum", fontSize = 17.sp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(s.sub, color = c.muted, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp))
                }
                Spacer(Modifier.width(12.dp))
                BigSwitch(
                    on = s.wantOn, busy = s.wantOn && look == Look.CONNECTING,
                    label = "ExtraTunnel", onToggle = onToggle,
                )
            }
        }

        // What needs the user.
        if (s.problem != null) Note(s.problem, warn = true)
        if (s.lockdown) Note(
            "\"Block connections without VPN\" is on for ExtraTunnel. Apps that don't go through it can't reach the internet. Turn it off in Settings > Network & internet > VPN > ExtraTunnel.",
            warn = true,
        )
        if (!s.certOk && s.pairing != null) {
            val text = when {
                s.certInstalled -> "The certificate is installed. Open ChatGPT, Claude or Gemini in your browser once while connected, and the first sealed call confirms it."
                else -> "Install the certificate so your browser can use sealed AI calls. Until then those sites show a certificate warning while connected."
            }
            Note(text, warn = !s.certInstalled, action = if (s.certInstalled) "Certificate steps" else "Install the certificate", onAction = onCertificate)
        }
        if (s.browsers.isEmpty()) Note("No browser is chosen, so nothing goes through ExtraTunnel. Choose one in Settings.", warn = true)

        // Counts.
        val session = s.status?.session
        val today = s.status?.today
        Caption("This session", trailing = if (connected) "connected for $timer" else null)
        StatRow {
            Stat(Format.number(session?.requests ?: 0), if (session?.requests == 1L) "request sealed" else "requests sealed", c.ink, Modifier.weight(1f))
            Stat(Format.number(session?.kept ?: 0), if (session?.kept == 1L) "detail kept" else "details kept", c.raw, Modifier.weight(1f))
            Stat(Format.number(session?.blocked ?: 0), "blocked", c.ink, Modifier.weight(1f))
        }
        Caption("Today")
        StatRow {
            Stat(Format.number(today?.requests ?: 0), if (today?.requests == 1L) "request sealed" else "requests sealed", c.ink, Modifier.weight(1f))
            Stat(Format.number(today?.kept ?: 0), if (today?.kept == 1L) "detail kept" else "details kept", c.raw, Modifier.weight(1f))
            Stat(Format.number(today?.blocked ?: 0), "blocked", c.ink, Modifier.weight(1f))
        }

        // Newest requests.
        Caption("Newest requests")
        Panel(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
            val events = s.events.takeLast(6).reversed()
            if (events.isEmpty()) {
                Text(
                    if (s.wantOn) "Nothing yet. Open ChatGPT, Claude or Gemini in your browser." else "Nothing yet. Turn ExtraTunnel on, then use AI in your browser.",
                    color = c.dim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            val now = (s.status?.now ?: 0) + ((mono - (s.clock?.fetchedAtMonoMs ?: mono)) / 1000)
            for (e in events) EventRow(e, now)
        }

        // The computer.
        Caption("Paired with")
        Panel {
            val p = s.pairing
            val reach = when {
                s.cannotReach -> Triple(c.raw, "Can't reach ${s.gatewayName}. Same Wi-Fi?", c.raw)
                s.reachable == true -> Triple(c.ok, "Reachable" + (s.status?.gateway?.stanceName?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), c.muted)
                else -> Triple(c.dim, "Checking…", c.muted)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.gatewayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(p?.base?.let { GatewayAddress.host(it) } ?: "", color = c.dim, style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(reach.first)
                Spacer(Modifier.width(8.dp))
                Text(reach.second, color = reach.third, style = MaterialTheme.typography.bodySmall)
            }
            if (s.status?.gateway?.sandbox == true) {
                Spacer(Modifier.height(4.dp))
                Text("The computer is in test mode.", color = c.dim, style = MaterialTheme.typography.bodySmall)
            }
        }

        // What is covered on this phone.
        Caption("On this phone")
        Panel(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
            val names = s.browsers.joinToString(", ") { it.label }.ifEmpty { "None chosen" }
            StateRow(
                dot = if (s.wantOn && look == Look.ON) c.ok else if (s.wantOn) c.raw else c.off,
                name = "Browsers", state = if (s.wantOn) "Sealed" else "Sealed when on", stateColor = if (look == Look.ON) c.ok else c.muted,
                detail = names,
            )
            StateRow(
                dot = c.dim, hollow = true, name = "Android apps", state = "Not sealed · keep working",
                detail = "Android apps don't accept a certificate you add, so ExtraTunnel leaves them alone." +
                    (if (aiApps.isNotEmpty()) " (${aiApps.joinToString(", ")})" else ""),
            )
            for (sk in s.status?.skipped.orEmpty().take(4)) {
                StateRow(dot = c.dim, hollow = true, name = sk.host, state = "Passed through", detail = sk.why)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun EventRow(e: Event, now: Long) {
    val c = Et.c
    val (verdict, color) = when (e.verdict) {
        "sealed" -> "sealed" to c.ok
        "blocked" -> "blocked" to c.raw
        "passed", "skipped", "relayed" -> "passed" to c.muted
        else -> e.verdict to c.muted
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.host, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(e.app.ifBlank { "Browser" } + (if (e.kept > 0) " · " + Format.kept(e.kept) else ""), color = c.dim,
                style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(verdict, color = color, style = MaterialTheme.typography.bodySmall)
            if (now > 0 && e.ts > 0) Text(Format.ago(e.ts, now), color = c.dim, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"))
        }
    }
}
