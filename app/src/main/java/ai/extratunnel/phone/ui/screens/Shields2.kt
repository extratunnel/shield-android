// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.phone.cloud.Auth
import ai.extratunnel.phone.cloud.PwnedPasswords
import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.core.Look
import ai.extratunnel.phone.scam.Blocklist
import ai.extratunnel.phone.shield.AppFinding
import ai.extratunnel.phone.shield.AppScanner
import ai.extratunnel.phone.shield.CheckState
import ai.extratunnel.phone.shield.Checks
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import ai.extratunnel.phone.shield.ShieldState
import ai.extratunnel.phone.ui.Actions
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.kit.BigButton
import ai.extratunnel.phone.ui.kit.Card
import ai.extratunnel.phone.ui.kit.CheckRow
import ai.extratunnel.phone.ui.kit.EmptyNote
import ai.extratunnel.phone.ui.kit.EtSwitch
import ai.extratunnel.phone.ui.kit.GhostButton
import ai.extratunnel.phone.ui.kit.IconTile
import ai.extratunnel.phone.ui.kit.TileState
import ai.extratunnel.phone.ui.kit.EtIcon
import ai.extratunnel.phone.ui.kit.EmptyState
import ai.extratunnel.phone.ui.kit.LocalUndo
import ai.extratunnel.phone.ui.icons.EtIcons
import ai.extratunnel.phone.ui.kit.Meter
import ai.extratunnel.phone.ui.kit.MiniRing
import ai.extratunnel.phone.ui.kit.Pill
import ai.extratunnel.phone.ui.kit.ScoreRing
import ai.extratunnel.phone.ui.kit.SectionTitle
import ai.extratunnel.phone.ui.kit.Skeleton
import ai.extratunnel.phone.ui.kit.ago
import ai.extratunnel.phone.ui.kit.bytes
import ai.extratunnel.phone.ui.kit.pressable
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---- apps ------------------------------------------------------------------------------------------------------

@Composable
fun AppsShield(st: ShieldState, grants: Grants) {
    val c = Et.c
    val ctx = LocalContext.current
    val r = st.apps
    val (state, col) = shieldState(ShieldId.APPS, st)
    var showAll by remember { mutableStateOf(false) }
    ShieldPage(
        ShieldId.APPS, st, on = null, onToggle = null, state = state, stateColor = col,
        stats = listOf(
            Triple(r?.apps?.size?.toString() ?: "–", "apps checked on this phone", c.ink),
            Triple(r?.risky?.size?.toString() ?: "–", "high risk", c.raw),
            Triple(r?.watch?.size?.toString() ?: "–", "to watch", c.ink),
        ),
        primary = (if (st.scanning) "Scanning…" else "Scan apps again") to { Shield.scanAll("apps") },
    ) {
        if (r != null && !r.usageAccess) {
            Card(Modifier.fillMaxWidth().padding(bottom = 12.dp), onClick = grants.usageAccess) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(EtIcons.Eye, size = 40.dp, state = TileState.NEEDS_YOU)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Allow usage access", style = MaterialTheme.typography.titleSmall)
                        Text("To see if a screen-sharing app is running now.", color = c.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    EtIcon(EtIcons.Chevron, tint = c.muted, size = 18.dp)
                }
            }
        }
        st.checks[Checks.NO_SCREEN_SHARE_RUNNING]?.let { CheckRow("Screen sharing", it.detail, it.state) }
        st.checks[Checks.NO_RISKY_APPS]?.let { CheckRow("Risky apps", it.detail, it.state) }
        Spacer(Modifier.height(10.dp))
        SectionTitle("By risk", trailing = if (showAll) "Top 12" else "All", onTrailing = { showAll = !showAll })
        Card(Modifier.fillMaxWidth().animateContentSize(), padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
            if (r == null) repeat(4) { Skeleton(Modifier.fillMaxWidth().height(48.dp).padding(vertical = 6.dp)) }
            else if (r.apps.isEmpty()) EmptyState(listOf(EtIcons.Phone, EtIcons.Apps, EtIcons.Check), "No apps to check.")
            else (if (showAll) r.apps else r.apps.take(12)).forEach { a -> AppRow(a) { ctx.startActivity(AppScanner.appDetailsIntent(a.pkg)) } }
        }
        Text("Scored by where an app came from and what it can do. Tap one to review or uninstall it.",
            color = c.dim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
fun AppRow(a: AppFinding, onClick: () -> Unit) {
    val c = Et.c
    val col = when { a.risk >= 60 -> c.accent; a.risk >= 30 -> c.accent.copy(alpha = .55f); else -> c.ink }
    Row(Modifier.fillMaxWidth().pressable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        MiniRing(a.risk / 100f, col, 40.dp, 4.dp, "${a.risk}")
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (a.running) { Spacer(Modifier.width(6.dp)); Pill("Running", Color.White, c.accent) }
            }
            Text(a.reasons.take(2).joinToString(" · ").ifBlank { a.installer }, color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- device health ---------------------------------------------------------------------------------------------

@Composable
fun DeviceShield(st: ShieldState) {
    val c = Et.c
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val g = rememberGrants()
    val d = st.device
    val (state, col) = shieldState(ShieldId.DEVICE, st)
    val ids = ShieldId.DEVICE.checks
    ShieldPage(
        ShieldId.DEVICE, st, on = null, onToggle = null, state = state, stateColor = col,
        stats = listOf(
            Triple("${ids.count { st.state(it) == CheckState.PASS }}/${ids.size}", "device checks pass", c.ink),
            Triple(d?.patchDays?.let { "${it}d" } ?: "–", "patch age", if ((d?.patchDays ?: 0) > 90) c.raw else c.ink),
            Triple(d?.android?.removePrefix("Android ") ?: "–", "Android", c.ink),
        ),
        primary = "Everything about this phone" to { nav.go("thisphone") },
    ) {
        Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
            ids.forEach { id ->
                val r = st.checks[id]
                if (r == null) Skeleton(Modifier.fillMaxWidth().height(44.dp).padding(vertical = 6.dp))
                else CheckRow(Checks[id]!!.title, r.detail, r.state, onClick = if (r.state == CheckState.FAIL) ({ fixAction(id, ctx, nav, g) }) else null)
            }
        }
        if (d != null) {
            Spacer(Modifier.height(16.dp))
            SectionTitle("Honest numbers")
            Card(Modifier.fillMaxWidth()) {
                ResourceRow(EtIcons.Storage, "Storage", "${bytes(d.storageTotal - d.storageFree)} of ${bytes(d.storageTotal)}", 1f - d.storageFree / d.storageTotal.toFloat(), c.ink)
                ResourceRow(EtIcons.Cpu, "Memory", "${bytes(d.ramTotal - d.ramAvail)} of ${bytes(d.ramTotal)}${if (d.lowRam) " · low" else ""}", 1f - d.ramAvail / d.ramTotal.toFloat(), if (d.lowRam) c.accent else c.ink)
                if (d.batteryPct >= 0) ResourceRow(EtIcons.Battery, "Battery",
                    "${d.batteryPct}%${if (d.charging) " · charging" else ""} · ${d.batteryHealth}${d.batteryTempC?.let { " · %.0f°C".format(it) } ?: ""}${d.batteryCycles?.let { " · $it cycles" } ?: ""}",
                    d.batteryPct / 100f, if (d.batteryPct < 20) c.accent else c.ink)
                Text("No “boost” or “clean” here: Android manages memory itself, and apps that claim to speed it up mostly don't.",
                    color = c.dim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text("${d.model} · ${d.android}${if (d.emulator) " · emulator" else ""}", color = c.dim, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun ResourceRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String, value: Float, color: Color) {
    val c = Et.c
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EtIcon(icon, tint = c.ink, size = 18.dp); Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(detail, color = c.muted, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(8.dp))
        Meter(value, color)
    }
}

// ---- DNS shield and firewall -----------------------------------------------------------------------------------

@Composable
fun DnsShield(st: ShieldState, grants: Grants) {
    val c = Et.c
    val ctx = LocalContext.current
    val t = st.toggles ?: return
    val (state, col) = shieldState(ShieldId.DNS, st)
    val apps = remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    val undo = LocalUndo.current
    var q by rememberSaveable { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        apps.value = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            pm.getInstalledApplications(0).filter { a ->
                a.packageName != ctx.packageName && pm.getLaunchIntentForPackage(a.packageName) != null &&
                    pm.checkPermission(android.Manifest.permission.INTERNET, a.packageName) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }.map { it.packageName to pm.getApplicationLabel(it).toString() }.sortedBy { it.second.lowercase() }
        }
    }
    ShieldPage(
        ShieldId.DNS, st, on = st.dnsRunning,
        onToggle = { v -> if (v) grants.vpn() else Shield.setDns(false) },
        state = if (st.dnsRunning) "Filtering" else "Off", stateColor = if (st.dnsRunning) c.ok else c.accent,
        stats = listOf(
            Triple("%,d".format(st.dnsThreatsToday), "phishing and scam sites blocked today", c.ink),
            Triple("%,d".format(st.dnsTrackersToday), "trackers blocked today", c.ink),
            Triple("%,d".format(st.dnsToday), "lookups today", c.ink),
        ),
        primary = if (!st.dnsRunning) "Turn on the DNS shield" to grants.vpn else "Test it in your browser" to {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("http://phish-test.extratunnel.ai")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        },
    ) {
        Card(Modifier.fillMaxWidth()) {
            OptionRow("Phishing & scams", "${"%,d".format(Blocklist.size(Blocklist.PHISHING))} phishing domains (Phishing.Database, MIT)" +
                (if (Blocklist.size(Blocklist.INTEL) > 0) " + ${"%,d".format(Blocklist.size(Blocklist.INTEL))} from ExtraTunnel's threat list" else ""), t.blockPhishing) { Shield.set { blockPhishing = it } }
            Divider()
            OptionRow("Trackers", if (Blocklist.size(Blocklist.TRACKERS) > 0) "${"%,d".format(Blocklist.size(Blocklist.TRACKERS))} tracker domains from ExtraTunnel's list"
                else "No tracker list yet. It downloads from ExtraTunnel with the next blocklist update.", t.blockTrackers) { Shield.set { blockTrackers = it } }
            Divider()
            OptionRow("Per-app DNS blocking", "${t.fwRules.size} rule${if (t.fwRules.size == 1) "" else "s"}. Stops an app's name lookups on Wi-Fi or mobile data. Apps that use fixed addresses or their own encrypted DNS aren't blocked.", t.firewallOn) { Shield.set { firewallOn = it } }
            Text("Uses Android's VPN slot to filter lookups on this phone; if you use a work VPN, this turns it off. Lookups go to your network's DNS (or Cloudflare and Google if it has none), not through ExtraTunnel.",
                color = c.dim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(14.dp))
        SectionTitle("Live lookups", trailing = if (st.dnsLog.isNotEmpty()) "${st.dnsLog.size}" else null)
        DnsLogCard(st, 12)
        Spacer(Modifier.height(14.dp))
        SectionTitle("Per-app DNS blocking")
        Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
            Field(q, { q = it }, "Find an app", EtIcons.Search)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
                Spacer(Modifier.weight(1f))
                Box(Modifier.width(60.dp), contentAlignment = Alignment.Center) { EtIcon(EtIcons.Wifi, tint = c.muted, size = 18.dp, contentDescription = "Wi-Fi") }
                Box(Modifier.width(60.dp), contentAlignment = Alignment.Center) { EtIcon(EtIcons.Signal, tint = c.muted, size = 18.dp, contentDescription = "Mobile data") }
            }
            val list = apps.value.filter { q.isBlank() || it.second.contains(q, true) }
            if (list.isEmpty()) Skeleton(Modifier.fillMaxWidth().height(40.dp))
            list.take(40).forEach { (pkg, label) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    for (net in listOf("wifi", "mobile")) {
                        val blocked = "$pkg|$net" in t.fwRules
                        Box(Modifier.width(60.dp), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(width = 48.dp, height = 40.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (blocked) c.accent else c.surface2).clickable {
                                    Shield.setFirewallRule(pkg, net, !blocked)
                                    if (!blocked) undo.show("$label blocked on ${if (net == "wifi") "Wi-Fi" else "mobile data"}") { Shield.setFirewallRule(pkg, net, false) }
                                    else undo.show("$label allowed on ${if (net == "wifi") "Wi-Fi" else "mobile data"}") { Shield.setFirewallRule(pkg, net, true) }
                                },
                                contentAlignment = Alignment.Center) {
                                Icon(if (net == "wifi") (if (blocked) EtIcons.Wifioff else EtIcons.Wifi) else (if (blocked) EtIcons.Block else EtIcons.Signal),
                                    if (blocked) "Blocked on $net" else "Allowed on $net", tint = if (blocked) Color.White else c.ink, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DnsLogCard(st: ShieldState, n: Int) {
    val c = Et.c
    Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        if (!st.dnsRunning && st.dnsLog.isEmpty()) EmptyState(listOf(EtIcons.Globe, EtIcons.Filter, EtIcons.Block), "Turn on the DNS shield to see every lookup live.")
        else if (st.dnsLog.isEmpty()) EmptyState(listOf(EtIcons.Globe, EtIcons.Filter, EtIcons.Clock), "Waiting for the first lookup…")
        st.dnsLog.take(n).forEach { e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (e.blocked != null) c.accent else c.ok))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (e.blocked != null) c.raw else c.ink)
                    Text(listOfNotNull(e.app, e.blocked?.let { if (it == "firewall") "per-app rule" else Blocklist.label(it) }).joinToString(" · ").ifBlank { "lookup" },
                        color = c.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                Text(ago(e.ts), color = c.dim, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

// ---- identity --------------------------------------------------------------------------------------------------

@Composable
fun IdentityShield(st: ShieldState) {
    val c = Et.c
    val scope = rememberCoroutineScope()
    val p = Shield.prefs
    val (state, col) = shieldState(ShieldId.IDENTITY, st)
    val breaches = st.breaches ?: Shield.savedBreaches()
    val err: String? = null
    var pw by remember { mutableStateOf("") }
    var pwResult by remember { mutableStateOf<Int?>(null) }
    var pwBusy by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    ShieldPage(
        ShieldId.IDENTITY, st, on = null, onToggle = null, state = state, stateColor = col,
        stats = listOf(
            Triple("${p.passwordsChecked + tick * 0}", "passwords checked", c.ink),
            Triple("${p.passwordsLeaked}", "leaked", if (p.passwordsLeaked > 0) c.raw else c.ink),
        ),
        // The email breach check isn't live yet (no breach provider is connected), so there's no button for it.
        primary = null,
    ) {
        Card(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(EtIcons.Mail, size = 40.dp, state = TileState.OFF)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Email breach check: coming", style = MaterialTheme.typography.titleSmall)
                    Text("A breach provider isn't connected yet, so this phone can't check an email address today. The password check below works now.",
                        color = c.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        err?.let { Text(it, color = c.raw, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 10.dp)) }
        if (breaches != null) {
            Card(Modifier.fillMaxWidth().animateContentSize(), padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                if (breaches.isEmpty()) EmptyState(listOf(EtIcons.Mail, EtIcons.Shield, EtIcons.Key), "Not found in any known breach.")
                breaches.forEach { b ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(EtIcons.Key, size = 36.dp, state = if (p.breachesResolved) TileState.NORMAL else TileState.NEEDS_YOU)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(b.name, style = MaterialTheme.typography.titleSmall)
                            Text(listOf(b.date.take(10), b.dataClasses.take(3).joinToString(", ")).filter { it.isNotBlank() }.joinToString(" · "),
                                color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (breaches.isNotEmpty()) {
                    OptionRow("I changed these passwords", null, p.breachesResolved) { Shield.set { breachesResolved = it } }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        SectionTitle("Is a password leaked?")
        Card(Modifier.fillMaxWidth().animateContentSize()) {
            Field(pw, { pw = it; pwResult = null }, "Type a password", EtIcons.Key,
                KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go))
            Spacer(Modifier.height(10.dp))
            GhostButton(if (pwBusy) "Checking…" else "Check", Modifier.fillMaxWidth()) {
                if (pw.isNotEmpty() && !pwBusy) {
                    pwBusy = true
                    scope.launch {
                        val n = withContext(Dispatchers.IO) { runCatching { PwnedPasswords.count(pw) }.getOrNull() }
                        pwBusy = false
                        if (n == null) { pwResult = -1; return@launch }
                        pwResult = n
                        Shield.set { passwordsChecked += 1; if (n > 0) passwordsLeaked += 1 }
                        Shield.record(ShieldId.IDENTITY, if (n > 0) "flagged" else "scanned", if (n > 0) 3 else 0,
                            if (n > 0) "A password is in $n leaks" else "A password is not in known leaks", "Checked with k-anonymity (5 of 40 hex sent)")
                        pw = ""; tick++
                    }
                }
            }
            pwResult?.let { n ->
                Spacer(Modifier.height(10.dp))
                Text(when { n < 0 -> "Couldn't reach Pwned Passwords."; n == 0 -> "Not found in known leaks."; else -> "Seen ${"%,d".format(n)} times in leaks. Change it everywhere you use it." },
                    color = when { n < 0 -> c.muted; n == 0 -> c.ink; else -> c.raw }, style = MaterialTheme.typography.titleSmall)
            }
            Text("Only the first 5 characters of the password's SHA-1 hash leave the phone, to Have I Been Pwned (k-anonymity). The password isn't stored.",
                color = c.dim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
        }
        Spacer(Modifier.height(10.dp))
    }
}

// ---- AI shield -------------------------------------------------------------------------------------------------

@Composable
fun AiShield(st: ShieldState, @Suppress("UNUSED_PARAMETER") actions: Actions) {
    val c = Et.c
    val nav = LocalNav.current
    val es by Engine.state.collectAsState()
    val p = Shield.prefs
    val paired = es.pairing != null
    val watching = st.toggles?.dnsOn == true && p.aiWatch
    val sealedTotal by ai.extratunnel.phone.seal.SealStore.total.collectAsState()
    ShieldPage(
        ShieldId.AI, st, on = null, onToggle = null,
        state = when {
            watching -> "On this phone · watching AI calls"
            sealedTotal > 0 -> "On this phone · sealing"
            else -> "Not set up on this phone"
        },
        stateColor = if (watching || sealedTotal > 0) c.ok else c.accent,
        stats = listOf(
            Triple("${p.count("ai_calls")}", "AI calls today", c.ink),
            Triple("${p.count("ai_sealed")}", "sealed today", c.ink),
            Triple("$sealedTotal", "sealed on this phone", c.ink),
        ),
        primary = "Open AI" to { nav.go("tab/ai") },
    ) {
        Card(Modifier.fillMaxWidth()) {
            Text("Emails, phone and card numbers, IDs, keys, and names written after Name:, Dear or Dr. get stand-ins on this phone, before you paste a prompt into ChatGPT, Claude or Gemini, and the answer gets them back. Check the preview before sending: other names aren't found. It also shows which apps reach AI services and when.",
                color = c.muted, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            Row { Pill("Real values stay", c.raw, c.rawBg); Spacer(Modifier.width(6.dp)); Pill("Stand-ins leave", c.ink, c.surface2) }
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth(), onClick = { nav.go("ai") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(EtIcons.Laptop, size = 36.dp, dot = paired && es.look == Look.ON); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Also protect your computer", style = MaterialTheme.typography.titleSmall)
                    Text(if (paired) "Paired with ${es.gatewayName} · ${es.sub}" else "Optional. Pair by QR to seal prompts from your laptop too.",
                        color = c.muted, style = MaterialTheme.typography.bodySmall)
                }
                EtIcon(EtIcons.Chevron, tint = c.muted, size = 18.dp)
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

// ---- coming soon -----------------------------------------------------------------------------------------------

@Composable
fun SecureShield(st: ShieldState) {
    val c = Et.c
    val t = st.toggles ?: return
    ShieldPage(ShieldId.SECURE, st, on = null, onToggle = null, state = "Coming soon", stateColor = c.muted, stats = emptyList(), primary = null, showEvents = false) {
        Card(Modifier.fillMaxWidth()) {
            Text("Not built yet.", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text("End-to-end encrypted calls and chat need a relay server and an audited protocol. We won't ship a half version, and nothing on this screen works yet.",
                color = c.muted, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(14.dp))
            listOf(EtIcons.Call to "Encrypted calls between ExtraTunnel users", EtIcons.Chat to "Chat with disappearing messages",
                EtIcons.Key to "Keys made and kept on each phone").forEach { (i, s) ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(i, size = 34.dp, state = TileState.OFF); Spacer(Modifier.width(12.dp)); Text(s, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth()) {
            OptionRow("Tell me when it's ready", if (t.waitSecure) "Saved on this phone. It'll show here first." else null, t.waitSecure) { Shield.set { waitSecure = it } }
        }
    }
}

@Composable
fun FamilyShield(st: ShieldState) {
    val c = Et.c
    val ctx = LocalContext.current
    val t = st.toggles ?: return
    val scope = rememberCoroutineScope()
    ShieldPage(ShieldId.FAMILY, st, on = null, onToggle = null, state = "Console coming · reports work today", stateColor = c.muted, stats = emptyList(),
        primary = "Share a signed report" to { scope.launch { Reports.share(ctx) } }, showEvents = false) {
        Card(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScoreRing(st.score, st.verdict, 84.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(Shield.prefs.name ?: "This phone", style = MaterialTheme.typography.titleMedium)
                    Text(st.device?.model ?: "", color = c.muted, style = MaterialTheme.typography.bodySmall)
                    Text("${st.states.values.count { it == CheckState.FAIL }} need you", color = c.raw, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth()) {
            Text((if (Shield.prefs.token != null) "This phone sends its model, Android version, name (\"${Shield.deviceName()}\") and check results to your account. Not your files, messages, contacts or browsing. "
                else "Without an account nothing about this phone goes to an account. If you sign in, it sends its model, Android version, name and check results. Not your files, messages, contacts or browsing. ") +
                "The console view for families and teams (every phone's score, policies, alerts) is coming. Today you can share this phone's signed report with whoever looks after it.",
                color = c.muted, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            OptionRow("Join the console waitlist", if (t.waitFamily) "Saved on this phone." else null, t.waitFamily) { Shield.set { waitFamily = it } }
        }
        Spacer(Modifier.height(10.dp))
    }
}
