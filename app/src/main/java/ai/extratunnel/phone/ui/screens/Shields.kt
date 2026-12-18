// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.phone.guard.NotifGuard
import ai.extratunnel.phone.guard.Phones
import ai.extratunnel.phone.scam.Risk
import ai.extratunnel.phone.scam.TextVerdict
import ai.extratunnel.phone.scam.UrlVerdict
import ai.extratunnel.phone.shield.CheckState
import ai.extratunnel.phone.shield.Checks
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import ai.extratunnel.phone.shield.ShieldState
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.icons.EtIcons
import ai.extratunnel.phone.ui.kit.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---- the Shields tab -------------------------------------------------------------------------------------------

@Composable
fun ShieldsTab(st: ShieldState) {
    val c = Et.c
    val counts = dayCounts(1)
    val today = counts.groupBy { it.shield }.mapValues { e -> e.value.sumOf { it.n } }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(8.dp))
        val active = ShieldId.entries.count { id -> id.checks.isNotEmpty() && id.checks.all { st.state(it) == CheckState.PASS } }
        val need = ShieldId.entries.count { id -> id.checks.any { st.state(it) == CheckState.FAIL } }
        Text("Shields", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(14.dp))
        // Browser, messages and phone as protected defaults (packages defaults, browser, sms, dialer).
        ai.extratunnel.phone.defaults.DefaultAppsCard()
        Spacer(Modifier.height(14.dp))
        // A stat row: on, needs you, coming.
        Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeroStat("${countUp(active)}", "fully on", c.ok, Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(40.dp).background(c.line))
                HeroStat("${countUp(need)}", "need you", c.accent, Modifier.weight(1f).padding(start = 16.dp))
                Box(Modifier.width(1.dp).height(40.dp).background(c.line))
                HeroStat("${ShieldId.comingCount}", "coming", c.dim, Modifier.weight(1f).padding(start = 16.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        ShieldId.entries.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { id -> ShieldTile(id, st, today, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun HeroStat(value: String, label: String, dot: Color, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(6.dp))
            Text(label, color = Et.c.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

// ---- one shield's page -----------------------------------------------------------------------------------------

/**
 * Every shield page has the same bones: its icon tile, name and state; one big number; the switch when it has one;
 * a stat row; one primary action; its own list; and its receipts. The first of [stats] is the big number unless
 * [hero] says otherwise.
 */
@Composable
fun ShieldPage(
    id: ShieldId,
    st: ShieldState,
    on: Boolean?,
    onToggle: ((Boolean) -> Unit)?,
    state: String,
    stateColor: Color,
    stats: List<Triple<String, String, Color>>,
    primary: Pair<String, () -> Unit>?,
    showEvents: Boolean = true,
    hero: Pair<String, String>? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Et.c
    val nav = LocalNav.current
    val undo = LocalUndo.current
    val events = receiptsFlow(30, id)
    val big = hero ?: stats.firstOrNull()?.let { it.first to it.second }
    val rest = if (hero == null) stats.drop(1) else stats
    Column(Modifier.fillMaxSize().background(c.bg)) {
        TopBar("", onBack = nav.back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(id.icon(), Modifier.sharedIcon(id.key), size = 56.dp,
                    state = if (stateColor == c.accent) TileState.NEEDS_YOU else if (id.checks.isEmpty() && id == ShieldId.SECURE) TileState.OFF else TileState.NORMAL,
                    dot = stateColor == c.ok)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(id.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(stateColor)); Spacer(Modifier.width(7.dp))
                        Text(state, color = if (stateColor == c.accent) c.raw else c.muted, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (big != null) {
                Spacer(Modifier.height(22.dp))
                Text(big.first, style = MaterialTheme.typography.displayLarge.copy(fontSize = 60.sp, lineHeight = 62.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(big.second, color = c.muted, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(18.dp))
            if (on != null && onToggle != null) {
                Card(Modifier.fillMaxWidth(), padding = PaddingValues(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (on) "On" else "Off", style = MaterialTheme.typography.titleLarge)
                            Text(if (on) "Working on this phone" else "Not protecting right now", color = c.muted, style = MaterialTheme.typography.bodySmall)
                        }
                        EtSwitch(on, { v ->
                            onToggle(v)
                            if (!v) undo.show("${id.short} shield off") { onToggle(true) }
                        }, label = id.title)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            if (rest.isNotEmpty()) { StatsRow(*rest.toTypedArray()); Spacer(Modifier.height(14.dp)) }
            if (primary != null) {
                BigButton(primary.first, Modifier.fillMaxWidth(), onClick = primary.second)
                Spacer(Modifier.height(20.dp))
            }
            content()
            if (showEvents) {
                Spacer(Modifier.height(8.dp))
                SectionTitle("Activity", trailing = if (events.isNotEmpty()) "${events.size}" else null)
                Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                    if (events.isEmpty()) EmptyState(listOf(EtIcons.Receipt, id.icon(), EtIcons.Check), "Nothing yet. Each block or scan lands here, signed.")
                    val shown = events.take(15)
                    shown.forEachIndexed { i, r ->
                        EventRow(r)
                        if (i < shown.lastIndex) Hairline()
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** A setting with a title, a few words and the switch. Turning it off can be undone from the snackbar. */
@Composable
fun OptionRow(title: String, detail: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val c = Et.c
    val undo = LocalUndo.current
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (detail != null) Text(detail, color = c.muted, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(8.dp))
        EtSwitch(on, { v -> onChange(v); if (!v) undo.show("$title off") { onChange(true) } }, label = title)
    }
}

@Composable
fun Divider() = Hairline()

/** A shield's state in a word, and the colour of its dot: green when on, orange when it needs you. */
@Composable
fun shieldState(id: ShieldId, st: ShieldState): Pair<String, Color> {
    val c = Et.c
    val checks = id.checks
    val fail = checks.count { st.state(it) == CheckState.FAIL }
    return when {
        checks.isEmpty() -> "Coming soon" to c.dim
        fail == 0 && checks.all { st.state(it) == CheckState.PASS } -> "Protected" to c.ok
        fail == 0 -> "Partly checked" to c.dim
        else -> "Needs you" to c.accent
    }
}

/** A verdict card for a text or a link: the risk in a word, a meter, and the reasons. */
@Composable
fun VerdictCard(risk: Risk, score: Int, reasons: List<String>, subject: String?) {
    val c = Et.c
    val bad = risk != Risk.SAFE
    val col = if (bad) c.accent else c.ink
    Card(Modifier.fillMaxWidth(), border = if (bad) c.accent.copy(alpha = .45f) else c.line) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(if (bad) EtIcons.Alert else EtIcons.Check, size = 44.dp, state = if (bad) TileState.NEEDS_YOU else TileState.NORMAL, dot = !bad)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(risk.label, style = MaterialTheme.typography.headlineSmall, color = if (bad) c.raw else c.ink)
                if (subject != null) Text(subject, color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("$score", style = MaterialTheme.typography.headlineMedium, color = col)
        }
        Spacer(Modifier.height(12.dp))
        Meter(score / 100f, col, height = 6.dp)
        if (reasons.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            reasons.take(5).forEach { r ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(col)); Spacer(Modifier.width(10.dp))
                    Text(r, style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            Spacer(Modifier.height(10.dp))
            Text("No scam signs found. Still: don't share a code you didn't ask for.", color = c.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Paste a message or a link and see what the rules think, on the phone. */
@Composable
fun PasteChecker(placeholder: String, links: Boolean, shield: ShieldId) {
    val c = Et.c
    val clip = LocalClipboardManager.current
    var text by rememberSaveable { mutableStateOf("") }
    var tv by remember { mutableStateOf<TextVerdict?>(null) }
    var uv by remember { mutableStateOf<UrlVerdict?>(null) }
    fun run() {
        if (text.isBlank()) return
        if (links) {
            val u = NotifGuard.check(text).urls.firstOrNull()
                ?: ai.extratunnel.phone.scam.ScamRules.checkUrl(text.trim(), { ai.extratunnel.phone.scam.Blocklist.match(it)?.let(ai.extratunnel.phone.scam.Blocklist::label) })
            uv = u; Shield.prefs.bump("links_checked")
            Shield.record(shield, if (u.risk == Risk.SAFE) "scanned" else "flagged", if (u.risk == Risk.SCAM) 3 else if (u.risk == Risk.SUSPICIOUS) 2 else 0,
                "Checked ${u.host.ifBlank { "a link" }}", "${u.risk.label} · score ${u.score}", subject = u.host)
        } else {
            val v = NotifGuard.check(text)
            tv = v; Shield.prefs.bump("msg_scanned")
            Shield.record(shield, if (v.risk == Risk.SAFE) "scanned" else "flagged", if (v.risk == Risk.SCAM) 3 else if (v.risk == Risk.SUSPICIOUS) 2 else 0,
                "Checked a pasted message", "${v.risk.label} · ${v.reasons.take(2).joinToString(" · ")}".trimEnd(' ', '·'))
        }
    }
    Card(Modifier.fillMaxWidth().animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (links) "Check a link" else "Check a message", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Row(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(99.dp)).border(1.dp, c.line2, RoundedCornerShape(99.dp))
                .clickable { clip.getText()?.text?.let { text = it; run() } }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                EtIcon(EtIcons.Paste, size = 16.dp); Spacer(Modifier.width(6.dp))
                Text("Paste", style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(12.dp))
        Field(text, { text = it; tv = null; uv = null }, placeholder, if (links) EtIcons.Link else EtIcons.Sms,
            KeyboardOptions(keyboardType = if (links) KeyboardType.Uri else KeyboardType.Text, imeAction = ImeAction.Go), onDone = { run() })
        Spacer(Modifier.height(12.dp))
        EtButton("Check", Modifier.fillMaxWidth(), ButtonKind.DARK, height = 48.dp, enabled = text.isNotBlank()) { run() }
    }
    tv?.let { Spacer(Modifier.height(10.dp)); VerdictCard(it.risk, it.score, it.reasons, it.category) }
    uv?.let { Spacer(Modifier.height(10.dp)); VerdictCard(it.risk, it.score, it.reasons, it.host) }
    Spacer(Modifier.height(14.dp))
}

// ---- calls -----------------------------------------------------------------------------------------------------

@Composable
fun CallsShield(st: ShieldState, grants: Grants) {
    val c = Et.c
    val t = st.toggles ?: return
    val ctx = LocalContext.current
    val p = Shield.prefs
    val (state, col) = shieldState(ShieldId.CALLS, st)
    var add by rememberSaveable { mutableStateOf("") }
    val undo = LocalUndo.current
    ShieldPage(
        ShieldId.CALLS, st, on = t.callsOn && st.perms.callRole,
        onToggle = { if (!st.perms.callRole) grants.callRole() else Shield.set { callsOn = it } },
        state = state, stateColor = col,
        stats = listOf(
            Triple("${p.count("calls_screened")}", "calls screened today", c.ink),
            Triple("${p.count("calls_blocked")}", "stopped today", c.raw),
            Triple("${p.countDays("calls_blocked", 7).sumOf { it.second }}", "stopped this week", c.ink),
        ),
        primary = if (!st.perms.callRole) "Set as call screener" to grants.callRole else null,
    ) {
        Card(Modifier.fillMaxWidth()) {
            OptionRow("Silence unknown callers", "Rings quietly, shows in your log.", t.silenceUnknown) { Shield.set { silenceUnknown = it } }
            Divider()
            OptionRow("Look up unknown callers",
                "Sends the caller's number to ExtraTunnel to check community reports. Off: only your block list and built-in rules are used.",
                p.callerLookup) { Shield.set { callerLookup = it } }
            Divider()
            Text("Flags spoofed caller IDs, premium-rate numbers and numbers you block, on this phone. Community report counts appear once enough people report a number. Only numbers outside your contacts are checked.",
                color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        }
        Spacer(Modifier.height(14.dp))
        SectionTitle("Blocked numbers", trailing = "${t.blockedNumbers.size}")
        Card(Modifier.fillMaxWidth().animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(add, { add = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '*' || ch == ' ' } }, "+1 202 555 0123 or +1900*",
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done), modifier = Modifier.weight(1f),
                    onDone = {})
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(if (add.isBlank()) c.off else c.accent).clickable(enabled = add.isNotBlank()) {
                    val v = add.trim()
                    if (v.isNotEmpty()) {
                        val norm = if (v.endsWith("*")) v.replace(" ", "") else Phones.e164(ctx, v) ?: v
                        Shield.set { blockedNumbers = blockedNumbers + norm }; add = ""
                        undo.show("Blocked $norm") { Shield.set { blockedNumbers = blockedNumbers - norm } }
                    }
                }, contentAlignment = Alignment.Center) { EtIcon(EtIcons.Plus, tint = if (add.isBlank()) c.muted else Color.White, contentDescription = "Block") }
            }
            if (t.blockedNumbers.isEmpty()) EmptyState(listOf(EtIcons.Call, EtIcons.Block, EtIcons.Dialpad), "No numbers blocked. Add one above.")
            t.blockedNumbers.sorted().forEach { n ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(EtIcons.Block, size = 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(n, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable {
                        Shield.set { blockedNumbers = blockedNumbers - n }
                        undo.show("Unblocked $n") { Shield.set { blockedNumbers = blockedNumbers + n } }
                    }, contentAlignment = Alignment.Center) { EtIcon(EtIcons.X, tint = c.muted, size = 18.dp, contentDescription = "Unblock $n") }
                }
            }
        }
    }
}

// ---- messages and notifications --------------------------------------------------------------------------------

@Composable
fun MessagesShield(st: ShieldState, grants: Grants, notifs: Boolean) {
    val c = Et.c
    val t = st.toggles ?: return
    val p = Shield.prefs
    val id = if (notifs) ShieldId.NOTIFS else ShieldId.MESSAGES
    val (state, col) = shieldState(id, st)
    val key = if (notifs) "notif" else "msg"
    ShieldPage(
        id, st, on = (if (notifs) t.notifsOn else t.messagesOn) && st.perms.notifAccess,
        onToggle = { v -> if (!st.perms.notifAccess) grants.notifAccess() else Shield.set { if (notifs) notifsOn = v else messagesOn = v } },
        state = state, stateColor = col,
        stats = listOf(
            Triple("${p.count("${key}_scanned")}", if (notifs) "alerts checked today" else "texts checked today", c.ink),
            Triple("${p.count("${key}_flagged")}", "flagged today", c.raw),
            Triple("${p.count("links_checked")}", "links today", c.ink),
        ),
        primary = if (!st.perms.notifAccess) "Allow notification access" to grants.notifAccess else null,
    ) {
        Card(Modifier.fillMaxWidth()) {
            OptionRow("Hide clear scams", "Removes the alert; it stays in your receipts.", t.hideScams) { Shield.set { hideScams = it } }
            Divider()
            Text(
                if (notifs) "Reads new alerts from chat, mail and shopping apps on the phone. The text isn't sent anywhere; a short note of what was flagged stays in your receipts."
                else "Looks for parcel, bill, prize, code and loan scams, short links and look-alike sites.",
                color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        PasteChecker("Paste a message", links = false, shield = id)
    }
}

// ---- links and QR ----------------------------------------------------------------------------------------------

@Composable
fun LinksShield(st: ShieldState) {
    val c = Et.c
    val nav = LocalNav.current
    val p = Shield.prefs
    ShieldPage(
        ShieldId.LINKS, st, on = null, onToggle = null, state = "Ready", stateColor = c.ok,
        stats = listOf(
            Triple("${p.count("links_checked") + p.count("qr_scanned")}", "links and QR codes checked today", c.ink),
            Triple("${p.count("qr_scanned")}", "QR today", c.ink),
            Triple("%,d".format(ai.extratunnel.phone.scam.Blocklist.threats), "phishing and scam domains on the lists", c.raw),
        ),
        primary = "Scan a QR code" to { nav.go("qr") },
    ) {
        GhostButton("Check a QR from a photo", Modifier.fillMaxWidth(), icon = EtIcons.Image) { nav.go("qr/image") }
        Spacer(Modifier.height(14.dp))
        PasteChecker("https://…", links = true, shield = ShieldId.LINKS)
        Card(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(EtIcons.Qr, size = 40.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("The QR rule", style = MaterialTheme.typography.titleSmall)
                    Text("Scanning a payment QR only sends money. Nobody needs you to scan one to receive money.", color = c.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
