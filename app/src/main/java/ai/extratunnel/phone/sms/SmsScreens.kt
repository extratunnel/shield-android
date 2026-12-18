// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.sms

import ai.extratunnel.phone.defaults.Avatar
import ai.extratunnel.phone.defaults.Banner
import ai.extratunnel.phone.defaults.Contact
import ai.extratunnel.phone.defaults.Contacts
import ai.extratunnel.phone.defaults.D
import ai.extratunnel.phone.defaults.DCard
import ai.extratunnel.phone.defaults.DSans
import ai.extratunnel.phone.defaults.DTopBar
import ai.extratunnel.phone.defaults.FilterChipD
import ai.extratunnel.phone.defaults.Glyphs
import ai.extratunnel.phone.defaults.IconTile
import ai.extratunnel.phone.defaults.PillButton
import ai.extratunnel.phone.defaults.PillKind
import ai.extratunnel.phone.defaults.RoundIcon
import ai.extratunnel.phone.defaults.VerdictChip
import ai.extratunnel.phone.defaults.VerdictKind
import ai.extratunnel.phone.defaults.shortTime
import ai.extratunnel.phone.scam.Risk
import ai.extratunnel.phone.scam.ScamRules
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.Telephony
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SmsFilter(val label: String) { ALL("All"), UNKNOWN("Unknown"), SPAM("Scam/Spam"), BLOCKED("Blocked") }

@Composable
fun SmsApp(a: SmsActivity) {
    val c = D.c
    Box(Modifier.fillMaxSize().background(c.bg)) {
        when (val r = a.route) {
            SmsRoute.List -> ThreadList(a)
            is SmsRoute.Thread -> ThreadScreen(a, r)
            SmsRoute.New -> NewChat(a)
        }
    }
}

// ---- conversation list ---------------------------------------------------------------------------------------

@Composable
private fun ThreadList(a: SmsActivity) {
    val c = D.c
    val ctx = LocalContext.current
    var filter by remember { mutableStateOf(SmsFilter.ALL) }
    val tick by SmsEvents.changed.collectAsState()
    // Null until the first read, so the empty state never flashes before the list.
    val loaded by produceState<List<SmsThread>?>(null, tick, a.isDefault, a.contactsOk) {
        value = withContext(Dispatchers.IO) { SmsRepo.threads(ctx) }
    }
    val threads = loaded.orEmpty()
    val blocked = threads.count { it.blocked }
    val shown = when (filter) {
        SmsFilter.ALL -> threads.filter { !it.blocked }
        SmsFilter.UNKNOWN -> threads.filter { !it.blocked && it.name == null }
        SmsFilter.SPAM -> threads.filter { it.flagged }
        SmsFilter.BLOCKED -> threads.filter { it.blocked }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            DTopBar("Messages", onBack = null)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                if (!a.isDefault) item { DefaultHero(a) }
                else if (!a.contactsOk) item {
                    Banner("Show names, not numbers", "Contacts also help tell friends from scammers.", Modifier.padding(16.dp, 4.dp), orange = false, icon = Glyphs.Users) {
                        PillButton("Allow contacts", { a.askContacts() }, kind = PillKind.DARK, compact = true)
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (f in SmsFilter.entries) FilterChipD(
                            f.label, filter == f, { filter = f },
                            count = when (f) { SmsFilter.BLOCKED -> blocked; SmsFilter.SPAM -> threads.count { it.flagged }; else -> null },
                            alert = f == SmsFilter.BLOCKED,
                        )
                    }
                }
                if (filter == SmsFilter.BLOCKED && shown.isNotEmpty()) item {
                    Text("Scam texts land here. Links in them stay off until you tap twice.", style = MaterialTheme.typography.bodySmall, color = c.muted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                }
                items(shown, key = { it.threadId }) { t -> ThreadRow(t) { a.route = SmsRoute.Thread(t.threadId, t.address) } }
                if (shown.isEmpty() && a.isDefault && loaded != null) item { EmptyFolder(filter, if (filter == SmsFilter.ALL) blocked else 0) }
            }
        }
        if (a.isDefault) PillButton("Start chat", { a.route = SmsRoute.New }, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp), icon = Glyphs.Sms)
    }
}

@Composable
private fun DefaultHero(a: SmsActivity) {
    val c = D.c
    DCard(Modifier.padding(16.dp, 8.dp), padding = PaddingValues(20.dp)) {
        IconTile(Glyphs.Sms, size = 52.dp, needsYou = true)
        Spacer(Modifier.height(16.dp))
        Text("Make ExtraTunnel your messages app", style = MaterialTheme.typography.headlineSmall, color = c.ink)
        Spacer(Modifier.height(6.dp))
        Text("Scam texts go to Blocked before you see them. Codes get a warning. Links are checked.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        Spacer(Modifier.height(16.dp))
        PillButton("Set as default", { a.askDefault() }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun EmptyFolder(f: SmsFilter, blockedCount: Int = 0) {
    val c = D.c
    Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconTile(if (f == SmsFilter.BLOCKED || f == SmsFilter.SPAM) Glyphs.Shield else Glyphs.Inbox, size = 52.dp, ok = f == SmsFilter.BLOCKED || f == SmsFilter.SPAM)
        Spacer(Modifier.height(14.dp))
        Text(when (f) {
            SmsFilter.BLOCKED -> "No scam texts"
            SmsFilter.SPAM -> "Nothing suspicious"
            SmsFilter.UNKNOWN -> "No unknown senders"
            SmsFilter.ALL -> if (blockedCount > 0) "Inbox clear" else "No messages yet"
        }, style = MaterialTheme.typography.titleMedium, color = c.ink)
        if (blockedCount > 0) Text("$blockedCount scam text${if (blockedCount == 1) "" else "s"} kept out, in Blocked", style = MaterialTheme.typography.bodySmall, color = c.muted)
    }
}

@Composable
private fun ThreadRow(t: SmsThread, onClick: () -> Unit) {
    val c = D.c
    val unread = t.unread > 0
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(t.name ?: t.address.takeIf { a -> a.any { it.isLetter() } }, scam = t.blocked)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Medium),
                    color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (t.blocked) { Spacer(Modifier.width(8.dp)); VerdictChip(VerdictKind.SCAM) }
                else if (t.flagged) { Spacer(Modifier.width(8.dp)); VerdictChip(VerdictKind.UNKNOWN, "Be careful") }
            }
            Text(t.snippet.replace('\n', ' '), style = MaterialTheme.typography.bodyMedium, color = if (unread) c.ink else c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(shortTime(t.date), style = MaterialTheme.typography.labelSmall, color = if (unread) c.ink else c.muted)
            if (unread) Box(Modifier.padding(top = 6.dp).size(9.dp).clip(CircleShape).background(c.orange))
        }
    }
}

// ---- thread --------------------------------------------------------------------------------------------------

@Composable
private fun ThreadScreen(a: SmsActivity, r: SmsRoute.Thread) {
    val c = D.c
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler { a.route = SmsRoute.List }
    val tick by SmsEvents.changed.collectAsState()
    val msgs by produceState(emptyList<SmsMessage>(), tick, r.threadId) {
        value = withContext(Dispatchers.IO) {
            SmsRepo.markRead(ctx, r.threadId)
            SmsNotifier.cancel(ctx, r.threadId)
            SmsRepo.messages(ctx, r.threadId)
        }
    }
    val name = remember(r.address, a.contactsOk) { Contacts.name(ctx, r.address) }
    val verdicts = remember(msgs, tick) { msgs.associate { m -> m.id to if (m.incoming && !m.mms) SmsRepo.verdict(ctx, m.id, m.address.ifBlank { r.address }, m.body) else null } }
    val worst = verdicts.values.filterNotNull().maxByOrNull { it.score }
    val trusted = remember(tick) { SmsRepo.key(ctx, r.address) in SmsRepo.trusted(ctx) }
    var menu by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) list.scrollToItem(msgs.size) }

    fun report() = scope.launch {
        val ok = withContext(Dispatchers.IO) { SmsActions.report(ctx, r.address) }
        SmsEvents.bump()
        Toast.makeText(ctx, if (ok) "Reported and blocked. Thank you." else "Blocked on this phone. The report wasn't sent.", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        DTopBar(name ?: r.address, onBack = { a.route = SmsRoute.List }, subtitle = if (name != null) r.address else null) {
            if (r.address.any { it.isDigit() } && r.address.none { it.isLetter() }) RoundIcon(Glyphs.Handset, "Call", { a.call(r.address) })
            Box {
                RoundIcon(Glyphs.More, "More", { menu = true })
                DropdownMenu(menu, { menu = false }, containerColor = c.surface, shape = RoundedCornerShape(16.dp)) {
                    @Composable fun item(t: String, icon: ImageVector, onClick: () -> Unit) = DropdownMenuItem(
                        { Text(t, color = c.ink, style = MaterialTheme.typography.bodyLarge) }, { menu = false; onClick() },
                        leadingIcon = { Icon(icon, null, tint = c.ink, modifier = Modifier.size(20.dp)) }, modifier = Modifier.heightIn(min = 48.dp),
                    )
                    item("Report scam", Glyphs.Flag) { report() }
                    if (trusted) item("Stop trusting", Glyphs.Undo) { SmsRepo.setTrusted(ctx, r.address, false); SmsEvents.bump() }
                    else item("Not a scam", Glyphs.Check) { SmsRepo.setTrusted(ctx, r.address, true); SmsEvents.bump() }
                    item("Delete conversation", Glyphs.Trash) {
                        scope.launch { withContext(Dispatchers.IO) { SmsRepo.deleteThread(ctx, r.threadId) }; SmsEvents.bump(); a.route = SmsRoute.List }
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
            if (worst != null && worst.risk == Risk.SCAM) item {
                Banner("Likely scam", worst.why, Modifier.padding(4.dp, 4.dp, 4.dp, 12.dp)) {
                    PillButton("Report scam", { report() }, compact = true)
                    PillButton("Not a scam", { SmsRepo.setTrusted(ctx, r.address, true); SmsEvents.bump() }, kind = PillKind.SECONDARY, compact = true)
                }
            } else if (worst != null && worst.risk == Risk.SUSPICIOUS) item {
                Banner("Be careful", worst.why, Modifier.padding(4.dp, 4.dp, 4.dp, 12.dp), orange = false)
            }
            items(msgs.size, key = { i -> (if (msgs[i].mms) "m" else "s") + msgs[i].id }) { i ->
                val m = msgs[i]
                val next = msgs.getOrNull(i + 1)
                val showTime = next == null || next.incoming != m.incoming || next.date - m.date > 5 * 60_000
                Bubble(a, m, verdicts[m.id], showTime)
            }
        }
        Composer(r.draft) { text ->
            scope.launch { withContext(Dispatchers.IO) { SmsSender.send(ctx, r.address, text) } }
        }
    }
}

@Composable
private fun Bubble(a: SmsActivity, m: SmsMessage, v: SmsVerdict?, showTime: Boolean) {
    val c = D.c
    val ctx = LocalContext.current
    val out = !m.incoming
    val scam = v != null && v.risk == Risk.SCAM
    val bg = if (out) c.ink else c.surface
    val fg = if (out) c.bg else c.ink
    val shape = RoundedCornerShape(20.dp, 20.dp, if (out) 6.dp else 20.dp, if (out) 20.dp else 6.dp)
    var armed by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalAlignment = if (out) Alignment.End else Alignment.Start) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(shape).background(bg)
                .then(if (!out) Modifier.border(1.dp, if (scam) c.orange.copy(alpha = .6f) else c.line, shape) else Modifier)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            for (img in m.images) MmsImage(img)
            if (m.pendingMms) Text("Picture message. ExtraTunnel can't download pictures yet: open it in your previous messages app.", color = fg, style = MaterialTheme.typography.bodyMedium)
            if (m.body.isNotEmpty()) {
                val bad = v?.badLinks ?: emptySet()
                val text = linkify(m.body, bad, if (out) c.bg else c.ink, c.orange) { url, risky ->
                    if (risky && armed != url) {
                        armed = url
                        Toast.makeText(ctx, "This link looks unsafe. Tap again to open it in ExtraTunnel Browser.", Toast.LENGTH_LONG).show()
                    } else a.openLink(url)
                }
                Text(text, color = fg, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp, lineHeight = 21.sp))
            }
        }
        if (v?.otp != null && !scam) Row(
            Modifier.padding(top = 6.dp).clip(CircleShape).background(c.orangeSoft).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Glyphs.Otp, null, tint = c.orange, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text("Don't share this code", style = MaterialTheme.typography.labelSmall, color = c.ink)
        }
        if (scam) Text("Likely scam · links off", style = MaterialTheme.typography.labelSmall, color = c.orange, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
        if (showTime || (out && m.type == Telephony.Sms.MESSAGE_TYPE_FAILED)) {
            val status = when {
                !out -> ""
                m.type == Telephony.Sms.MESSAGE_TYPE_FAILED -> " · Not sent"
                m.type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || m.type == Telephony.Sms.MESSAGE_TYPE_QUEUED -> " · Sending"
                m.status == Telephony.Sms.STATUS_COMPLETE -> " · Delivered"
                else -> ""
            }
            Text(shortTime(m.date) + status, style = MaterialTheme.typography.labelSmall,
                color = if (status == " · Not sent") c.orange else c.muted, modifier = Modifier.padding(top = 3.dp, start = 6.dp, end = 6.dp, bottom = 6.dp))
        }
    }
}

/** The text with its links. Risky links are orange and struck through until tapped twice. */
private fun linkify(body: String, bad: Set<String>, ink: Color, orange: Color, onTap: (String, Boolean) -> Unit): AnnotatedString {
    val urls = ScamRules.extractUrls(body)
    return buildAnnotatedString {
        var at = 0
        val spans = urls.mapNotNull { u -> body.indexOf(u, at).takeIf { it >= 0 }?.let { i -> at = i + u.length; i to u } }
        var pos = 0
        for ((i, u) in spans) {
            if (i < pos) continue
            append(body.substring(pos, i))
            val risky = u in bad
            val style = if (risky) SpanStyle(color = orange, textDecoration = TextDecoration.LineThrough) else SpanStyle(color = ink, textDecoration = TextDecoration.Underline)
            withLink(LinkAnnotation.Clickable(u, TextLinkStyles(style)) { onTap(u, risky) }) { append(u) }
            pos = i + u.length
        }
        append(body.substring(pos))
    }
}

@Composable
private fun MmsImage(uri: Uri) {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                val w = info.size.width; if (w > 900) d.setTargetSize(900, info.size.height * 900 / w)
            }.asImageBitmap() }.getOrNull()
        }
    }
    img?.let { Image(it, null, Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.FillWidth) }
}

@Composable
private fun Composer(draft: String, onSend: (String) -> Unit) {
    val c = D.c
    var text by remember(draft) { mutableStateOf(draft) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(c.surface)
                .border(1.dp, c.line, RoundedCornerShape(24.dp)).padding(horizontal = 18.dp, vertical = 13.dp),
        ) {
            if (text.isEmpty()) Text("Text message", color = c.muted, style = MaterialTheme.typography.bodyLarge)
            BasicTextField(text, { text = it }, Modifier.fillMaxWidth(), maxLines = 5,
                textStyle = TextStyle(fontFamily = DSans, fontSize = 16.sp, color = c.ink), cursorBrush = SolidColor(c.orange),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text))
        }
        Spacer(Modifier.width(8.dp))
        val ok = text.isNotBlank()
        RoundIcon(Glyphs.Send, "Send", { if (ok) { onSend(text.trim()); text = "" } }, tint = if (ok) Color.White else c.muted, bg = if (ok) c.orange else c.surface2)
    }
}

// ---- new chat ------------------------------------------------------------------------------------------------

@Composable
private fun NewChat(a: SmsActivity) {
    val c = D.c
    val ctx = LocalContext.current
    BackHandler { a.route = SmsRoute.List }
    var to by remember { mutableStateOf("") }
    val all by produceState(emptyList<Contact>(), a.contactsOk) { value = withContext(Dispatchers.IO) { Contacts.all(ctx) } }
    val q = to.trim().lowercase()
    val digits = q.filter { it.isDigit() }
    val shown = if (q.isEmpty()) all else all.filter { it.name.lowercase().contains(q) || (digits.length >= 3 && it.number.filter { ch -> ch.isDigit() }.contains(digits)) }
    fun start(number: String) { a.route = SmsRoute.Thread(SmsRepo.threadFor(ctx, number), number) }
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        DTopBar("New message", onBack = { a.route = SmsRoute.List })
        Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(52.dp).clip(CircleShape).background(c.surface).border(1.dp, c.line, CircleShape)
            .padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("To", color = c.muted, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                if (to.isEmpty()) Text("Name or number", color = c.muted, style = MaterialTheme.typography.bodyLarge)
                BasicTextField(to, { to = it }, singleLine = true, textStyle = TextStyle(fontFamily = DSans, fontSize = 16.sp, color = c.ink),
                    cursorBrush = SolidColor(c.orange), modifier = Modifier.fillMaxWidth())
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            if (digits.length >= 3 && q.none { it.isLetter() }) item {
                Row(Modifier.fillMaxWidth().clickable { start(to.trim()) }.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Glyphs.Sms, size = 44.dp)
                    Spacer(Modifier.width(14.dp))
                    Text("Send to ${to.trim()}", style = MaterialTheme.typography.titleSmall, color = c.ink)
                }
            }
            if (!a.contactsOk) item {
                Banner("See your contacts here", null, Modifier.padding(16.dp), orange = false, icon = Glyphs.Users) {
                    PillButton("Allow contacts", { a.askContacts() }, kind = PillKind.DARK, compact = true)
                }
            }
            items(shown, key = { it.id.toString() + it.number }) { ct ->
                Row(Modifier.fillMaxWidth().clickable { start(ct.number) }.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(ct.name)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(ct.name, style = MaterialTheme.typography.titleSmall, color = c.ink)
                        Text(ct.number, style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
            }
        }
    }
}
