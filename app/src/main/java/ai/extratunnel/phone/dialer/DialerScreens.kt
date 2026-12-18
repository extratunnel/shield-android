// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.dialer

import ai.extratunnel.phone.defaults.Avatar
import ai.extratunnel.phone.defaults.Banner
import ai.extratunnel.phone.defaults.Contact
import ai.extratunnel.phone.defaults.Contacts
import ai.extratunnel.phone.defaults.D
import ai.extratunnel.phone.defaults.DCard
import ai.extratunnel.phone.defaults.DSans
import ai.extratunnel.phone.defaults.DTopBar
import ai.extratunnel.phone.defaults.Glyphs
import ai.extratunnel.phone.defaults.IconTile
import ai.extratunnel.phone.defaults.PillButton
import ai.extratunnel.phone.defaults.PillKind
import ai.extratunnel.phone.defaults.RoundIcon
import ai.extratunnel.phone.defaults.VerdictChip
import ai.extratunnel.phone.defaults.VerdictKind
import ai.extratunnel.phone.defaults.shortTime
import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DialerScreen(a: DialerActivity) {
    val c = D.c
    Column(Modifier.fillMaxSize().background(c.bg).navigationBarsPadding()) {
        Box(Modifier.weight(1f)) {
            when (a.tab) {
                DialTab.RECENTS -> Recents(a)
                DialTab.CONTACTS -> ContactsTab(a)
                DialTab.KEYPAD -> Keypad(a)
            }
        }
        BottomNav(a)
    }
}

@Composable
private fun BottomNav(a: DialerActivity) {
    val c = D.c
    Row(Modifier.fillMaxWidth().background(c.surface).border(1.dp, c.line).padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        for (t in DialTab.entries) {
            val sel = a.tab == t
            val icon = when (t) { DialTab.RECENTS -> Glyphs.Clock; DialTab.CONTACTS -> Glyphs.Users; DialTab.KEYPAD -> Glyphs.Dialpad }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Tab) { a.tab = t }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(60.dp).height(32.dp).clip(CircleShape).background(if (sel) c.ink else Color.Transparent), contentAlignment = Alignment.Center) {
                    Icon(icon, t.label, tint = if (sel) c.bg else c.muted, modifier = Modifier.size(21.dp))
                }
                Text(t.label, style = MaterialTheme.typography.labelMedium, color = if (sel) c.ink else c.muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun DefaultHero(a: DialerActivity) {
    val c = D.c
    DCard(Modifier.padding(16.dp, 8.dp), padding = PaddingValues(20.dp)) {
        IconTile(Glyphs.Handset, size = 52.dp, needsYou = true)
        Spacer(Modifier.height(16.dp))
        Text("Make ExtraTunnel your phone app", style = MaterialTheme.typography.headlineSmall, color = c.ink)
        Spacer(Modifier.height(6.dp))
        Text("See who's really calling before you answer, with a warning during risky calls.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        Spacer(Modifier.height(16.dp))
        PillButton("Set as default", { a.askDefault() }, Modifier.fillMaxWidth())
    }
}

// ---- recents -------------------------------------------------------------------------------------------------

@Composable
private fun Recents(a: DialerActivity) {
    val c = D.c
    val ctx = LocalContext.current
    val calls by produceState(emptyList<RecentCall>(), a.perms) { value = withContext(Dispatchers.IO) { DialerActivity.recents(ctx) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { DTopBar("Recents", onBack = null) }
        if (!a.isDefault) item { DefaultHero(a) }
        else if (!a.has(Manifest.permission.READ_CALL_LOG)) item {
            Banner("Allow call history", "To show recent calls with a verdict on each number.", Modifier.padding(16.dp, 4.dp), orange = false, icon = Glyphs.Clock) {
                PillButton("Allow", { a.askPerms() }, kind = PillKind.DARK, compact = true)
            }
        }
        if (calls.isEmpty() && a.isDefault && a.has(Manifest.permission.READ_CALL_LOG)) item {
            Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                IconTile(Glyphs.Clock, size = 52.dp)
                Spacer(Modifier.height(14.dp))
                Text("No calls yet", style = MaterialTheme.typography.titleMedium, color = c.ink)
            }
        }
        items(calls, key = { it.id }) { r -> RecentRow(a, r) }
    }
}

@Composable
private fun RecentRow(a: DialerActivity, r: RecentCall) {
    val c = D.c
    Row(Modifier.fillMaxWidth().clickable { a.place(r.number) }.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(r.name, scam = r.verdict.kind == VerdictKind.SCAM)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text((r.name ?: r.number.ifBlank { "Hidden number" }) + if (r.count > 1) " (${r.count})" else "",
                style = MaterialTheme.typography.titleSmall, color = if (r.missed) c.orange else c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Icon(if (r.outgoing) Glyphs.CallOut else Glyphs.CallIn, null, tint = if (r.missed) c.orange else c.muted, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text((if (r.missed) "Missed · " else "") + shortTime(r.date), style = MaterialTheme.typography.bodySmall, color = c.muted)
                Spacer(Modifier.width(8.dp))
                VerdictChip(r.verdict.kind, r.verdict.label)
            }
        }
        RoundIcon(Glyphs.Sms, "Text", { a.text(r.number) }, tint = c.muted)
        RoundIcon(Glyphs.Handset, "Call", { a.place(r.number) })
    }
}

// ---- contacts ------------------------------------------------------------------------------------------------

@Composable
private fun ContactsTab(a: DialerActivity) {
    val c = D.c
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    val all by produceState(emptyList<Contact>(), a.perms) { value = withContext(Dispatchers.IO) { Contacts.all(ctx) } }
    val shown = if (q.isBlank()) all else all.filter { it.name.contains(q.trim(), true) || it.number.filter(Char::isDigit).contains(q.filter(Char::isDigit).ifEmpty { "\u0000" }) }
    LazyColumn(Modifier.fillMaxSize()) {
        item { DTopBar("Contacts", onBack = null) }
        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().height(48.dp).clip(CircleShape).background(c.surface2).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyphs.Search, null, tint = c.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) Text("Search contacts", color = c.muted, style = MaterialTheme.typography.bodyLarge)
                    BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(fontFamily = DSans, fontSize = 16.sp, color = c.ink),
                        cursorBrush = SolidColor(c.orange), modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (!Contacts.allowed(ctx)) item {
            Banner("Allow contacts", "To call people by name and mark them Verified.", Modifier.padding(16.dp), orange = false, icon = Glyphs.Users) {
                PillButton("Allow", { a.askPerms() }, kind = PillKind.DARK, compact = true)
            }
        }
        var letter: Char? = null
        for (ct in shown) {
            val l = ct.name.firstOrNull()?.uppercaseChar()
            if (l != letter) {
                letter = l
                item(key = "h$l${ct.id}") { Text(l.toString(), style = MaterialTheme.typography.labelLarge, color = c.orange, modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 4.dp)) }
            }
            item(key = "c${ct.id}${ct.number}") {
                Row(Modifier.fillMaxWidth().clickable { a.place(ct.number) }.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(ct.name, size = 40.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ct.name, style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(ct.number, style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    RoundIcon(Glyphs.Handset, "Call ${ct.name}", { a.place(ct.number) })
                }
            }
        }
    }
}

// ---- keypad --------------------------------------------------------------------------------------------------

private val letters = mapOf('2' to "ABC", '3' to "DEF", '4' to "GHI", '5' to "JKL", '6' to "MNO", '7' to "PQRS", '8' to "TUV", '9' to "WXYZ", '0' to "+", '1' to " ")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Keypad(a: DialerActivity) {
    val c = D.c
    val ctx = LocalContext.current
    val name = remember(a.typed, a.perms) { if (a.typed.length >= 3) Contacts.name(ctx, a.typed) else null }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!a.isDefault) DefaultHero(a) else Spacer(Modifier.height(64.dp))
        Spacer(Modifier.weight(1f))
        Text(a.typed.ifEmpty { " " }, fontFamily = DSans, fontWeight = FontWeight.Medium, color = c.ink, textAlign = TextAlign.Center, maxLines = 1,
            fontSize = when { a.typed.length > 14 -> 26.sp; a.typed.length > 10 -> 32.sp; else -> 38.sp }, letterSpacing = (-0.5).sp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
        Text(name ?: " ", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.height(22.dp))
        Spacer(Modifier.height(16.dp))
        for (row in listOf("123", "456", "789", "*0#")) Row(horizontalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            for (k in row) Column(
                Modifier.size(72.dp).clip(CircleShape).background(c.surface2)
                    .combinedClickable(onLongClick = { if (k == '0') a.typed += "+" }, onClick = { a.typed += k }),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(k.toString(), fontFamily = DSans, fontSize = 28.sp, color = c.ink, lineHeight = 30.sp)
                letters[k]?.let { Text(it, fontFamily = DSans, fontSize = 10.sp, color = c.muted, letterSpacing = 1.sp, lineHeight = 11.sp) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Spacer(Modifier.size(72.dp))
            Box(Modifier.size(72.dp).clip(CircleShape).background(c.ink).clickable(role = Role.Button, onClickLabel = "Call") { a.place(a.typed) }, contentAlignment = Alignment.Center) {
                Icon(Glyphs.Handset, "Call", tint = c.bg, modifier = Modifier.size(30.dp))
            }
            Box(Modifier.size(72.dp).clip(CircleShape).combinedClickable(onLongClick = { a.typed = "" }, onClick = { a.typed = a.typed.dropLast(1) }), contentAlignment = Alignment.Center) {
                if (a.typed.isNotEmpty()) Icon(Glyphs.Backspace, "Delete", tint = c.muted, modifier = Modifier.size(26.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}
