// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.phone.ai.AiServices
import ai.extratunnel.phone.ai.AiStats
import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.core.Look
import ai.extratunnel.phone.data.AiCallRow
import ai.extratunnel.phone.seal.RestoreResult
import ai.extratunnel.phone.seal.SealResult
import ai.extratunnel.phone.seal.SealStore
import ai.extratunnel.phone.seal.SealVault
import ai.extratunnel.phone.seal.Sealer
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldState
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.icons.EtIcons
import ai.extratunnel.phone.ui.icons.MoreIcons
import ai.extratunnel.phone.ui.kit.Bars
import ai.extratunnel.phone.ui.kit.BigButton
import ai.extratunnel.phone.ui.kit.ButtonKind
import ai.extratunnel.phone.ui.kit.Card
import ai.extratunnel.phone.ui.kit.EmptyState
import ai.extratunnel.phone.ui.kit.EtButton
import ai.extratunnel.phone.ui.kit.EtIcon
import ai.extratunnel.phone.ui.kit.GhostButton
import ai.extratunnel.phone.ui.kit.Hairline
import ai.extratunnel.phone.ui.kit.IconTile
import ai.extratunnel.phone.ui.kit.LiveDot
import ai.extratunnel.phone.ui.kit.LocalUndo
import ai.extratunnel.phone.ui.kit.Meter
import ai.extratunnel.phone.ui.kit.SectionTitle
import ai.extratunnel.phone.ui.kit.StatsRow
import ai.extratunnel.phone.ui.kit.TileState
import ai.extratunnel.phone.ui.kit.ago
import ai.extratunnel.phone.ui.kit.countUp
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * The AI tab: every AI call this phone makes (from the DNS shield), sealing on the phone (the pad here, and
 * "Seal with ExtraTunnel" in any app's text menu and share sheet), and the computer as an optional extra.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiTab(st: ShieldState, grants: Grants) {
    val c = Et.c
    val nav = LocalNav.current
    val p = Shield.prefs
    val demo = st.toggles?.demo == true
    val watching = st.dnsRunning && p.aiWatch
    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now()
    val since7 = remember(today) { AiStats.startOfDay(today.minusDays(6), zone) }
    val sinceToday = remember(today) { AiStats.startOfDay(today, zone) }
    val rowsFlow = remember(since7, demo) { Shield.db.aiCalls().sinceFlow(since7, demo) }
    val rows by rowsFlow.collectAsState(initial = emptyList())
    val feedFlow = remember(demo) { Shield.db.aiCalls().latest(40, demo) }
    val feed by feedFlow.collectAsState(initial = emptyList())
    val sealedTotal by SealStore.total.collectAsState()
    val ctx = LocalContext.current
    remember { SealStore.vault(ctx) }
    var range by rememberSaveable { mutableIntStateOf(0) } // 0 today, 1 seven days
    val since = if (range == 0) sinceToday else since7
    val todayCalls = rows.count { it.ts >= sinceToday }
    val apps = AiStats.byApp(rows, since)
    val services = AiStats.byService(rows, since)

    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        // ---- hero ----
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(EtIcons.Shieldai, size = 56.dp, state = if (watching) TileState.NORMAL else TileState.NEEDS_YOU, dot = watching)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("AI on this phone", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (watching) LiveDot(c.ok, 7.dp) else Box(Modifier.size(7.dp).clip(CircleShape).background(c.accent))
                    Spacer(Modifier.width(7.dp))
                    Text(if (watching) "Watching AI calls" else if (!st.dnsRunning) "AI calls not visible" else "AI watch is off",
                        color = if (watching) c.muted else c.raw, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("${countUp(todayCalls)}", style = MaterialTheme.typography.displayLarge.copy(fontSize = 60.sp, lineHeight = 62.sp))
        Text("AI calls today", color = c.muted, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(16.dp))

        if (!st.dnsRunning) {
            Card(Modifier.fillMaxWidth(), border = c.accent.copy(alpha = .45f)) {
                Text("See which apps talk to AI", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text("The DNS shield notes each time an app looks up an AI service, on this phone; lookups don't go through ExtraTunnel. It uses Android's VPN slot, so a work VPN would turn off.",
                    color = c.muted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(14.dp))
                BigButton("Turn on to see AI calls", Modifier.fillMaxWidth()) { Shield.set { aiWatch = true }; grants.vpn() }
            }
            Spacer(Modifier.height(10.dp))
        } else if (!p.aiWatch) {
            Card(Modifier.fillMaxWidth(), border = c.accent.copy(alpha = .45f)) {
                Text("AI watch is off", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(14.dp))
                BigButton("Turn on to see AI calls", Modifier.fillMaxWidth()) { Shield.set { aiWatch = true } }
            }
            Spacer(Modifier.height(10.dp))
        }

        StatsRow(
            Triple("${countUp(sealedTotal)}", "private details sealed on this phone", c.ink),
            Triple("${AiStats.byApp(rows, sinceToday).size}", "apps used AI today", c.ink),
        )
        Spacer(Modifier.height(18.dp))

        // ---- the seal pad ----
        SectionTitle("Seal before you ask")
        SealPad()
        Spacer(Modifier.height(18.dp))

        // ---- live feed ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Live AI calls", Modifier.weight(1f), trailing = if (feed.isNotEmpty()) "${feed.size}" else null)
        }
        Card(Modifier.fillMaxWidth().animateContentSize(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
            if (feed.isEmpty()) EmptyState(listOf(EtIcons.Apps, EtIcons.Shieldai, EtIcons.Globe),
                if (watching) "Open ChatGPT, Gemini or any AI app. New calls show up here as the phone looks them up." else "Turn on the DNS shield to see AI calls here.")
            val shown = feed.take(12)
            shown.forEachIndexed { i, r ->
                FeedRow(r)
                if (i < shown.lastIndex) Hairline()
            }
        }
        Spacer(Modifier.height(18.dp))

        // ---- counts ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Who talks to AI", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(top = 10.dp, bottom = 8.dp))
            RangeChips(range) { range = it }
        }
        Card(Modifier.fillMaxWidth()) {
            Text("By AI service", style = MaterialTheme.typography.titleSmall)
            Text(if (range == 0) "Today" else "Last 7 days", color = c.muted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            if (services.isEmpty()) Text("No AI calls yet.", color = c.dim, style = MaterialTheme.typography.bodyMedium)
            val maxS = services.maxOfOrNull { it.calls } ?: 1
            services.take(8).forEachIndexed { i, s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ServiceTile(s.serviceId, 30.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text(s.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text("%,d".format(s.calls), style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(5.dp))
                        Meter(s.calls / maxS.toFloat(), c.ink, height = 6.dp)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
            Text("By app", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 4.dp))
            Text("And whether ExtraTunnel sealed anything for it", color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(6.dp))
            if (apps.isEmpty()) Text("No apps yet.", color = c.dim, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(4.dp))
            apps.take(10).forEachIndexed { i, a ->
                val sealed = a.pkg?.let { p.sumDays("seal_app:$it", if (range == 0) 1 else 7) } ?: 0
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(a.pkg, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            a.services.take(4).forEach { sid -> ServiceTile(sid, 16.dp); Spacer(Modifier.width(4.dp)) }
                            Spacer(Modifier.width(2.dp))
                            Text(if (sealed > 0) "$sealed sealed" else "nothing sealed", color = if (sealed > 0) c.ink else c.dim, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Text("%,d".format(a.calls), style = MaterialTheme.typography.titleMedium)
                }
                if (i < apps.take(10).lastIndex) Hairline()
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth()) {
            val week = AiStats.perDay(rows, today, 7, zone)
            Text("AI calls, last 7 days", style = MaterialTheme.typography.titleSmall)
            Text("${week.sum()} in total · today darkest", color = c.muted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            Bars(week.map { it.toFloat() }, c.ink, Modifier.fillMaxWidth().height(96.dp), rest = c.dim)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                (6 downTo 0).forEach { d ->
                    Text(today.minusDays(d.toLong()).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2),
                        color = c.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth(), color = c.surface2, border = c.line) {
            Row(verticalAlignment = Alignment.Top) {
                EtIcon(EtIcons.Eye, size = 18.dp)
                Spacer(Modifier.width(10.dp))
                Text("ExtraTunnel sees which app reaches which AI service, and when. Not what it says: the words go from the app to the service encrypted. Sealing is what keeps your details out.",
                    color = c.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(8.dp))
        Card(Modifier.fillMaxWidth(), padding = PaddingValues(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
            OptionRow("Watch AI calls", if (st.dnsRunning) "Uses the DNS shield. Kept on this phone for 30 days." else "Needs the DNS shield", p.aiWatch) { v -> Shield.set { aiWatch = v } }
        }
        Spacer(Modifier.height(18.dp))

        // ---- use it anywhere ----
        SectionTitle("Seal in any app")
        Card(Modifier.fillMaxWidth()) {
            HowRow(MoreIcons.Seal, "Select text, tap Seal with ExtraTunnel", "In ChatGPT, Gemini or any text box, the selection is swapped for stand-ins in place.")
            Hairline(Modifier.padding(vertical = 6.dp))
            HowRow(EtIcons.Send, "Share, then Seal & share", "Share text or a .txt file to ExtraTunnel; it seals it and opens the share sheet.")
            Hairline(Modifier.padding(vertical = 6.dp))
            HowRow(MoreIcons.Restore, "Select the answer, tap Restore", "Restore with ExtraTunnel puts the real details back, on this phone only.")
        }
        Spacer(Modifier.height(18.dp))

        // ---- the computer: optional ----
        val es by Engine.state.collectAsState()
        SectionTitle("Also protect your computer")
        Card(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(EtIcons.Laptop, size = 44.dp, dot = es.pairing != null && es.look == Look.ON)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (es.pairing != null) "Paired with ${es.gatewayName}" else "Optional", style = MaterialTheme.typography.titleMedium)
                    Text(if (es.pairing != null) es.sub else "Everything above works on this phone alone. Pair ExtraTunnel on your computer to seal its AI apps too.",
                        color = c.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(14.dp))
            GhostButton(if (es.pairing != null) "Open computer link" else "Pair a computer", Modifier.fillMaxWidth(), icon = EtIcons.Laptop) { nav.go("ai") }
        }
        Spacer(Modifier.height(18.dp))
        VaultCard()
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun RangeChips(sel: Int, onSel: (Int) -> Unit) {
    val c = Et.c
    Row(Modifier.clip(RoundedCornerShape(99.dp)).background(c.surface2).padding(3.dp)) {
        listOf("Today", "7 days").forEachIndexed { i, l ->
            Text(l, style = MaterialTheme.typography.labelLarge, color = if (sel == i) c.ink else c.muted,
                modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (sel == i) c.surface else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSel(i) }.heightIn(min = 36.dp).padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
}

private val hhmm = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun FeedRow(r: AiCallRow) {
    val c = Et.c
    val svc = AiServices[r.service]
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        AppAndService(r.pkg, r.service, 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${r.app ?: "Unknown app"} → ${svc?.name ?: r.service}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.domain + if (r.count > 1) " · ${r.count} lookups" else "", color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(java.time.Instant.ofEpochMilli(r.ts).atZone(ZoneId.systemDefault()).format(hhmm), style = MaterialTheme.typography.labelLarge)
            Text(if (r.demo) "Demo" else ago(r.ts), color = c.dim, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun HowRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String) {
    val c = Et.c
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        IconTile(icon, size = 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, color = c.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/**
 * Paste or type, see what would be sealed (highlighted as you type), then copy the sealed text or open it in an AI
 * app. The preview uses a scratch vault; the real stand-ins are made only when the text is used.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SealPad() {
    val c = Et.c
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val undo = LocalUndo.current
    var restoreMode by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var committed by remember { mutableStateOf<SealResult?>(null) }
    var restored by remember { mutableStateOf<RestoreResult?>(null) }
    val preview = remember(text) { if (text.isBlank()) null else Sealer.seal(text, SealVault()) }
    fun commit(pkg: String?): SealResult = committed?.takeIf { it.input == text } ?: SealStore.seal(ctx, text, "seal pad", pkg).also { committed = it }

    Card(Modifier.fillMaxWidth().animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(99.dp)).background(c.surface2).padding(3.dp)) {
                listOf(false to "Seal", true to "Restore").forEach { (m, l) ->
                    Text(l, style = MaterialTheme.typography.labelLarge, color = if (restoreMode == m) c.ink else c.muted,
                        modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (restoreMode == m) c.surface else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { restoreMode = m; restored = null; committed = null }.heightIn(min = 36.dp).padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            SmallPill("Paste", EtIcons.Paste) { clip.getText()?.text?.let { text = it; committed = null; restored = null } }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().heightIn(min = 120.dp).clip(RoundedCornerShape(14.dp)).background(c.surface2).padding(14.dp)) {
            // The hint sits under the field, and the field fills the box, so a tap anywhere in it starts typing.
            if (text.isEmpty()) Text(if (restoreMode) "Paste the AI's answer. Stand-ins like ⟦NAME_1⟧ get their real details back."
                else "Paste or type what you want to ask. Emails, phone and card numbers, IDs, keys, and names after Name:, Dear or Dr. get stand-ins.",
                color = c.dim, style = MaterialTheme.typography.bodyLarge)
            BasicTextField(text, { text = it; committed = null; restored = null }, textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                cursorBrush = SolidColor(c.ink), modifier = Modifier.fillMaxWidth().heightIn(min = 92.dp))
        }
        if (!restoreMode && preview != null) {
            Spacer(Modifier.height(12.dp))
            if (preview.count == 0) {
                Text("Nothing private found. You can send this as it is.", color = c.muted, style = MaterialTheme.typography.bodyMedium)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    preview.summary().forEach { (k, n) ->
                        Text("$n $k${if (n > 1 && !k.endsWith("s")) "s" else ""}", color = c.raw, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(c.rawBg).padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("What leaves the phone", color = c.muted, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                val shown = committed ?: preview
                Text(highlightSealed(shown, c.surface2, c.ink), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, c.line, RoundedCornerShape(12.dp)).padding(12.dp))
            }
            Spacer(Modifier.height(14.dp))
            EtButton(if (preview.count == 0) "Copy" else "Copy sealed", Modifier.fillMaxWidth(), ButtonKind.DARK, icon = MoreIcons.Copy, height = 48.dp) {
                val r = commit(null)
                copyText(ctx, "Sealed text", r.text)
                undo.show(if (r.count > 0) "Copied with ${r.count} stand-in${if (r.count == 1) "" else "s"}" else "Copied", null)
            }
            Spacer(Modifier.height(10.dp))
            Text("Open in", color = c.muted, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                openTargets.mapNotNull { AiServices[it] }.forEach { svc ->
                    SmallPill(svc.name, null, leading = { ServiceTile(svc.id, 22.dp) }) {
                        val r = commit(svc.apps.firstOrNull())
                        undo.show(openIn(ctx, svc, r.text), null)
                    }
                }
            }
        }
        if (restoreMode && text.isNotBlank()) {
            Spacer(Modifier.height(14.dp))
            EtButton("Restore", Modifier.fillMaxWidth(), ButtonKind.DARK, icon = MoreIcons.Restore, height = 48.dp) {
                restored = SealStore.restore(ctx, text)
            }
            restored?.let { r ->
                Spacer(Modifier.height(12.dp))
                Text(if (r.restored > 0) "${r.restored} detail${if (r.restored == 1) "" else "s"} put back" else "No stand-ins from this phone in that text",
                    color = if (r.restored > 0) c.ink else c.muted, style = MaterialTheme.typography.labelLarge)
                if (r.unknown.isNotEmpty()) Text("Not from this phone: ${r.unknown.take(4).joinToString()}", color = c.dim, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                Text(r.text, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, c.line, RoundedCornerShape(12.dp)).padding(12.dp))
                Spacer(Modifier.height(10.dp))
                GhostButton("Copy", Modifier.fillMaxWidth(), icon = MoreIcons.Copy) { copyText(ctx, "Restored answer", r.text, sensitive = true); undo.show("Copied", null) }
            }
        }
    }
}

/** How many stand-ins the phone keeps, and a way to forget them. */
@Composable
private fun VaultCard() {
    val c = Et.c
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var ask by remember { mutableStateOf(false) }
    val total by SealStore.total.collectAsState()
    val size = remember(tick, total) { SealStore.vaultSize(ctx) }
    Card(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(EtIcons.Key, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("$size stand-ins kept", style = MaterialTheme.typography.titleSmall)
                Text("Encrypted with a key in this phone's Keystore, so answers can be restored. ExtraTunnel does not upload it.", color = c.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (size > 0) {
            Spacer(Modifier.height(10.dp))
            Text("Forget them", color = c.raw, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable { ask = true }.padding(vertical = 8.dp, horizontal = 2.dp))
        }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false }, containerColor = c.surface,
        title = { Text("Forget every stand-in?") },
        text = { Text("Answers that use them can't be restored after this. AI call history stays.", color = c.muted) },
        confirmButton = { TextButton(onClick = { scope.launch { SealStore.clear(ctx); tick++; ask = false } }) { Text("Forget", color = c.raw) } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Keep", color = c.ink) } },
    )
}
