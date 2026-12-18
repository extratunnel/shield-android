// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.browser

import ai.extratunnel.phone.defaults.D
import ai.extratunnel.phone.defaults.DCard
import ai.extratunnel.phone.defaults.DSans
import ai.extratunnel.phone.defaults.GreenDot
import ai.extratunnel.phone.defaults.Glyphs
import ai.extratunnel.phone.defaults.Hairline
import ai.extratunnel.phone.defaults.IconTile
import ai.extratunnel.phone.defaults.PillButton
import ai.extratunnel.phone.defaults.PillKind
import ai.extratunnel.phone.defaults.RoundIcon
import ai.extratunnel.phone.scam.Blocklist
import ai.extratunnel.phone.shield.Shield
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun BrowserScreen(a: BrowserActivity) {
    val s = a.session
    val c = D.c
    val tab = s.current
    BackHandler {
        when {
            s.grid -> s.grid = false
            tab != null -> a.goBack(tab)
            else -> a.finish()
        }
    }
    val incog = tab?.incognito == true
    Box(Modifier.fillMaxSize().background(if (incog) Color(0xFF0A0A0A) else c.bg)) {
        if (s.grid) TabGrid(a) else if (tab != null) Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            AddressBar(a, tab)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // A WebView that never loaded a page paints a white sheet out of place, over the address bar, so a tab
                // whose first page was stopped shows only the interstitial until something really loads.
                val blank = tab.interstitial != null && tab.webView?.url == null
                if (tab.url == null) NewTabPage(a, tab)
                else if (!blank) key(tab.id) {
                    AndroidView(
                        factory = { a.webViewFor(tab).also { (it.parent as? ViewGroup)?.removeView(it) } },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                when (val i = tab.interstitial) {
                    is Interstitial.Blocked -> BlockedPage(i.check, onBack = { a.goBack(tab) }, onProceed = { a.proceedAnyway(tab, i.check) })
                    is Interstitial.NotSecure -> NotSecurePage(i.httpUrl, onBack = { a.goBack(tab) }, onContinue = { a.continueHttp(tab, i.httpUrl) })
                    is Interstitial.Failed -> FailedPage(i.url, i.what, onBack = { a.goBack(tab) }, onRetry = { a.open(tab, i.url) })
                    null -> {}
                }
            }
        }
        Sheets(a)
    }
}

// ---- address bar ---------------------------------------------------------------------------------------------

@Composable
private fun AddressBar(a: BrowserActivity, tab: Tab) {
    val s = a.session
    val c = D.c
    val incog = tab.incognito
    val fg = if (incog) Color.White else c.ink
    val field = if (incog) Color.White.copy(alpha = .1f) else c.surface2
    var editing by remember { mutableStateOf(false) }
    var text by remember(tab.id) { mutableStateOf(TextFieldValue("")) }
    val focus = LocalFocusManager.current
    val fr = remember { FocusRequester() }
    var menu by remember { mutableStateOf(false) }
    fun submit() {
        val typed = text.text
        if (typed.isBlank()) return
        focus.clearFocus()
        a.go(tab, typed)
    }
    LaunchedEffect(tab.id, tab.url == null) { if (tab.url == null && !incog) { /* new tab: wait for a tap, like Chrome */ } }

    Column(Modifier.fillMaxWidth().background(if (incog) Color(0xFF141414) else c.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            ShieldCount(tab.blockedTotal, incog) { s.sheet = Sheet.Trackers }
            Row(
                Modifier.weight(1f).height(44.dp).clip(CircleShape).background(field)
                    .clickable { fr.requestFocus() }.padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val url = tab.url
                val secureIcon: ImageVector; val secureTint: Color
                when {
                    editing || url == null -> { secureIcon = Glyphs.Search; secureTint = fg.copy(alpha = .6f) }
                    tab.interstitial is Interstitial.Blocked || tab.warn != null || url.startsWith("http://") -> { secureIcon = Glyphs.Alert; secureTint = c.orange }
                    else -> { secureIcon = Glyphs.Lock; secureTint = fg.copy(alpha = .75f) }
                }
                Icon(secureIcon, null, tint = secureTint, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = DSans, fontSize = 15.sp, color = fg),
                        cursorBrush = SolidColor(c.orange),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                        // Read the typed text before dropping focus: losing focus empties the field (see onFocusChanged),
                        // so reading it afterwards sent "" and nothing loaded. Every IME action and a hardware Enter submit.
                        keyboardActions = KeyboardActions(onGo = { submit() }, onSearch = { submit() }, onDone = { submit() }, onSend = { submit() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(fr).onPreviewKeyEvent { e ->
                            val enter = e.key == Key.Enter || e.key == Key.NumPadEnter
                            if (enter && e.type == KeyEventType.KeyUp) submit()
                            enter
                        }.onFocusChanged { f ->
                            editing = f.isFocused
                            text = if (f.isFocused) { val u = tab.url ?: ""; TextFieldValue(u, TextRange(0, u.length)) } else TextFieldValue("")
                        },
                    )
                    if (!editing) Text(
                        if (url == null) "Search ${s.engine.label} or type a web address" else UrlGuard.displayHost(url),
                        color = if (url == null) fg.copy(alpha = .55f) else fg, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (editing && text.text.isNotEmpty()) RoundIcon(Glyphs.X, "Clear", { text = TextFieldValue("") }, tint = fg, size = 36.dp)
                else if (url != null && !editing) RoundIcon(Glyphs.Refresh, "Reload", { a.reload(tab) }, tint = fg.copy(alpha = .75f), size = 36.dp)
            }
            TabsButton(s.tabs.size, incog) { a.snapshot(tab); s.grid = true }
            Box {
                RoundIcon(Glyphs.More, "Menu", { menu = true }, tint = fg)
                BrowserMenu(a, tab, menu) { menu = false }
            }
        }
        // The load bar: thin, orange, only while loading.
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            if (tab.progress in 1..99) Box(Modifier.fillMaxWidth(tab.progress / 100f).height(2.dp).background(c.orange))
        }
    }
}

@Composable
private fun ShieldCount(n: Int, incog: Boolean, onClick: () -> Unit) {
    val c = D.c
    val fg = if (incog) Color.White else c.ink
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "What was blocked", onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Glyphs.Shield, "Shield", tint = fg, modifier = Modifier.size(24.dp))
        if (n > 0) Box(
            Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 3.dp).clip(CircleShape).background(c.orange)
                .padding(horizontal = 5.dp, vertical = 1.dp),
        ) { Text(if (n > 99) "99+" else "$n", color = Color.White, fontSize = 10.sp, fontFamily = DSans, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun TabsButton(n: Int, incog: Boolean, onClick: () -> Unit) {
    val fg = if (incog) Color.White else D.c.ink
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Tabs", onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(21.dp).border(1.7.dp, fg, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
            Text(if (n > 99) ":)" else "$n", color = fg, fontSize = 11.sp, fontFamily = DSans, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun BrowserMenu(a: BrowserActivity, tab: Tab, open: Boolean, close: () -> Unit) {
    val s = a.session
    val c = D.c
    DropdownMenu(open, close, containerColor = c.surface, shape = RoundedCornerShape(16.dp)) {
        @Composable fun item(text: String, icon: ImageVector, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) =
            DropdownMenuItem(
                text = { Text(text, style = MaterialTheme.typography.bodyLarge, color = c.ink) },
                leadingIcon = { Icon(icon, null, tint = c.ink, modifier = Modifier.size(20.dp)) },
                trailingIcon = trailing, onClick = { close(); onClick() },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        item("New tab", Glyphs.Plus) { s.newTab(false) }
        item("New incognito tab", Glyphs.Incognito) { s.newTab(true) }
        if (tab.canForward) item("Forward", Glyphs.Arrow) { tab.webView?.goForward() }
        tab.url?.let { u -> item("Share", Glyphs.External) { a.share(u) } }
        item("Downloads", Glyphs.Download) { a.openDownloads() }
        Hairline(Modifier.padding(vertical = 4.dp))
        for (e in SearchEngine.entries) item("Search with ${e.label}", Glyphs.Search, trailing = { if (s.engine == e) GreenDot(size = 8.dp) }) { a.setEngine(e) }
        item("HTTPS only", Glyphs.Lock, trailing = { Text(if (s.httpsOnly) "On" else "Off", color = if (s.httpsOnly) c.ink else c.orange, style = MaterialTheme.typography.labelMedium) }) {
            a.setHttpsOnly(!s.httpsOnly)
        }
        if (s.tabs.any { it.incognito }) item("Close incognito tabs", Glyphs.X) { a.closeIncognito() }
    }
}

// ---- new tab -------------------------------------------------------------------------------------------------

@Composable
private fun NewTabPage(a: BrowserActivity, tab: Tab) {
    val c = D.c
    val s = a.session
    if (tab.incognito) {
        Column(Modifier.fillMaxSize().background(Color(0xFF0A0A0A)).padding(28.dp), verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFF5F4F0)), contentAlignment = Alignment.Center) {
                Icon(Glyphs.Incognito, null, tint = Color(0xFF0A0A0A), modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("Incognito", color = Color.White, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text("Cookies, history and site data from these tabs are wiped when you close them.", color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(20.dp))
            for (line in listOf("Trackers blocked", "Third-party cookies off", "Phishing check on")) Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                GreenDot(size = 7.dp); Spacer(Modifier.width(10.dp))
                Text(line, color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }
    val trackers = remember { Shield.prefs.countDays("browser_trackers", 7).sumOf { it.second } }
    val stopped = remember { Shield.prefs.countDays("browser_blocked", 7).sumOf { it.second } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Spacer(Modifier.height(24.dp))
        IconTile(Glyphs.Browser, size = 56.dp, ok = Blocklist.loaded)
        Spacer(Modifier.height(16.dp))
        Text("Browse safely.", style = MaterialTheme.typography.headlineMedium, color = c.ink)
        Text("Every page is checked before it opens.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("$trackers", "Trackers blocked", "Last 7 days", Modifier.weight(1f))
            StatTile("$stopped", "Sites stopped", "Phishing and look-alikes", Modifier.weight(1f), orange = stopped > 0)
        }
        Spacer(Modifier.height(12.dp))
        DCard(padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
            StatusRow(Glyphs.Lock, "HTTPS only", if (s.httpsOnly) "On" else "Off", s.httpsOnly)
            Hairline()
            StatusRow(Glyphs.Eye, "Third-party cookies", "Blocked", true)
            Hairline()
            StatusRow(Glyphs.Search, "Search", s.engine.label, true)
            Hairline()
            StatusRow(Glyphs.Shield, "Blocklist", if (Blocklist.loaded) "%,d domains".format(Blocklist.total) else "Loading", Blocklist.loaded)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("New incognito tab", { s.newTab(true) }, kind = PillKind.SECONDARY, icon = Glyphs.Incognito)
        }
    }
}

@Composable
private fun StatTile(big: String, label: String, sub: String, modifier: Modifier, orange: Boolean = false) {
    val c = D.c
    DCard(modifier) {
        Text(big, fontFamily = DSans, fontWeight = FontWeight.Medium, fontSize = 34.sp, color = if (orange) c.orange else c.ink, letterSpacing = (-1).sp)
        Text(label, style = MaterialTheme.typography.titleSmall, color = c.ink)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StatusRow(icon: ImageVector, title: String, value: String, ok: Boolean) {
    val c = D.c
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.bodyMedium, color = c.ink, modifier = Modifier.weight(1f))
        if (ok) { GreenDot(size = 7.dp); Spacer(Modifier.width(6.dp)) }
        Text(value, style = MaterialTheme.typography.labelMedium, color = if (ok) c.ink else c.orange)
    }
}

// ---- tab grid ------------------------------------------------------------------------------------------------

@Composable
private fun TabGrid(a: BrowserActivity) {
    val s = a.session
    val c = D.c
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Glyphs.Back, "Back", { s.grid = false })
            Text("${s.tabs.size} tab${if (s.tabs.size == 1) "" else "s"}", style = MaterialTheme.typography.titleLarge, color = c.ink, modifier = Modifier.weight(1f))
            RoundIcon(Glyphs.Incognito, "New incognito tab", { s.newTab(true); s.grid = false })
            RoundIcon(Glyphs.Plus, "New tab", { s.newTab(false); s.grid = false })
        }
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(s.tabs, key = { it.id }) { t -> TabCard(t, t.id == s.current?.id, onOpen = { s.currentId = t.id; s.grid = false }, onClose = {
                a.closeTab(t)
                if (s.tabs.isEmpty()) { s.newTab(false); s.grid = false }
            }) }
        }
    }
}

@Composable
private fun TabCard(t: Tab, selected: Boolean, onOpen: () -> Unit, onClose: () -> Unit) {
    val c = D.c
    val dark = t.incognito
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (dark) Color(0xFF141414) else c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.orange else c.line, shape).clickable(onClick = onOpen),
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp).padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val icon = t.icon
            if (icon != null) Image(icon.asImageBitmap(), null, Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)))
            else Icon(if (t.incognito) Glyphs.Incognito else Glyphs.Globe, null, tint = if (dark) Color.White else c.ink, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(t.title, color = if (dark) Color.White else c.ink, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            RoundIcon(Glyphs.X, "Close tab", onClose, tint = if (dark) Color.White else c.muted, size = 40.dp)
        }
        Box(Modifier.fillMaxWidth().aspectRatio(.82f).padding(start = 6.dp, end = 6.dp, bottom = 6.dp).clip(RoundedCornerShape(11.dp))
            .background(if (dark) Color(0xFF1E1E1E) else c.surface2), contentAlignment = Alignment.Center) {
            val th = t.thumb
            if (t.interstitial is Interstitial.Blocked) Box(Modifier.fillMaxSize().background(c.orange), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Glyphs.Alert, null, tint = Color.White, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("Blocked", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
            else if (th != null && t.url != null) Image(th.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            else Text(t.url?.let { UrlGuard.displayHost(it) } ?: if (t.incognito) "Incognito" else "New tab",
                color = if (dark) Color.White.copy(alpha = .6f) else c.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ---- interstitials -------------------------------------------------------------------------------------------

@Composable
private fun BlockedPage(chk: LinkCheck, onBack: () -> Unit, onProceed: () -> Unit) {
    val orange = D.c.orange
    Column(Modifier.fillMaxSize().background(orange).clickable(enabled = false) {}.verticalScroll(rememberScrollState()).padding(24.dp)) {
        Spacer(Modifier.height(32.dp))
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(Glyphs.Alert, null, tint = orange, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("Blocked: ${chk.kind}", color = Color.White, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(UrlGuard.unicodeHost(chk.host), color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 15.sp)
        Spacer(Modifier.height(16.dp))
        Text("This page could steal passwords, card numbers or OTPs. ExtraTunnel stopped it before it loaded.",
            color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        for (r in chk.reasons.take(4)) Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
            Spacer(Modifier.width(10.dp))
            Text(r, color = Color.White, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(32.dp))
        PillButton("Go back", onBack, Modifier.fillMaxWidth(), kind = PillKind.ON_ORANGE)
        Spacer(Modifier.height(8.dp))
        TextButton(onProceed, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Proceed anyway", color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.labelLarge, textDecoration = TextDecoration.Underline)
        }
    }
}

@Composable
private fun NotSecurePage(httpUrl: String, onBack: () -> Unit, onContinue: () -> Unit) {
    val c = D.c
    Column(Modifier.fillMaxSize().background(c.bg).clickable(enabled = false) {}.padding(24.dp)) {
        Spacer(Modifier.height(40.dp))
        IconTile(Glyphs.Lock, size = 56.dp, needsYou = true)
        Spacer(Modifier.height(20.dp))
        Text("This site isn't secure", style = MaterialTheme.typography.headlineMedium, color = c.ink)
        Spacer(Modifier.height(6.dp))
        Text(UrlGuard.displayHost(httpUrl), color = c.ink, fontFamily = FontFamily.Monospace, fontSize = 15.sp)
        Spacer(Modifier.height(12.dp))
        Text("It has no HTTPS. Anyone on this network could read or change what you see and type.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        Spacer(Modifier.height(28.dp))
        PillButton("Go back", onBack, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        PillButton("Continue to http", onContinue, Modifier.fillMaxWidth(), kind = PillKind.SECONDARY)
    }
}

@Composable
private fun FailedPage(url: String, what: String, onBack: () -> Unit, onRetry: () -> Unit) {
    val c = D.c
    Column(Modifier.fillMaxSize().background(c.bg).clickable(enabled = false) {}.padding(24.dp)) {
        Spacer(Modifier.height(40.dp))
        IconTile(Glyphs.Globe, size = 56.dp)
        Spacer(Modifier.height(20.dp))
        Text("Can't open this page", style = MaterialTheme.typography.headlineMedium, color = c.ink)
        Spacer(Modifier.height(6.dp))
        Text(UrlGuard.displayHost(url), color = c.ink, fontFamily = FontFamily.Monospace, fontSize = 15.sp)
        Spacer(Modifier.height(12.dp))
        Text("Android said: ${what.replaceFirstChar { it.uppercase() }}.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        Spacer(Modifier.height(28.dp))
        PillButton("Try again", onRetry, Modifier.fillMaxWidth(), kind = PillKind.DARK)
        Spacer(Modifier.height(10.dp))
        PillButton("Go back", onBack, Modifier.fillMaxWidth(), kind = PillKind.SECONDARY)
    }
}

// ---- sheets --------------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheets(a: BrowserActivity) {
    val s = a.session
    val c = D.c
    when (val sh = s.sheet) {
        Sheet.Trackers -> ModalBottomSheet({ s.sheet = null }, containerColor = c.surface) {
            val tab = s.current
            val rows = tab?.blocked?.values?.sortedByDescending { it.count } ?: emptyList()
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Glyphs.Shield, ok = true)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("${tab?.blockedTotal ?: 0} blocked on this page", style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text(tab?.url?.let { UrlGuard.displayHost(it) } ?: "No page open", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (rows.isEmpty()) Text("Nothing to block here yet.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(vertical = 16.dp))
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(rows, key = { it.host }) { r ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.host, style = MaterialTheme.typography.bodyMedium, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (r.category == Blocklist.TRACKERS) "Tracker or ad" else Blocklist.label(r.category).replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.bodySmall, color = if (r.category == Blocklist.TRACKERS) c.muted else c.orange)
                            }
                            Box(Modifier.clip(CircleShape).background(c.surface2).padding(horizontal = 9.dp, vertical = 2.dp)) {
                                Text("${r.count}", style = MaterialTheme.typography.labelMedium, color = c.ink)
                            }
                        }
                        Hairline()
                    }
                }
            }
        }
        is Sheet.Upi -> ModalBottomSheet({ s.sheet = null }, containerColor = c.surface) { UpiSheet(sh, onCancel = { s.sheet = null }, onPay = { a.payUpi(sh.raw) }) }
        is Sheet.ApkWarn -> AlertDialog(
            onDismissRequest = { s.sheet = null }, containerColor = c.surface,
            icon = { IconTile(Glyphs.Download, needsYou = true) },
            title = { Text("Download this app?", color = c.ink) },
            text = {
                Text("It's an APK from ${UrlGuard.displayHost(sh.url)}, not an app store. Scammers send apps like this to take over phones. ExtraTunnel will check it when it finishes.",
                    color = c.muted, style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = { PillButton("Cancel", { s.sheet = null }, compact = true) },
            dismissButton = { PillButton("Download anyway", { a.download(sh.url, sh.userAgent, sh.contentDisposition, sh.mime, s.current?.incognito == true) }, kind = PillKind.SECONDARY, compact = true) },
        )
        is Sheet.ApkResult -> AlertDialog(
            onDismissRequest = { s.sheet = null }, containerColor = c.surface,
            icon = { IconTile(if (sh.verdict.risky) Glyphs.Alert else Glyphs.Check, needsYou = sh.verdict.risky, ok = !sh.verdict.risky) },
            title = { Text(if (sh.verdict.risky) "${sh.name} looks risky" else "Nothing risky found", color = c.ink) },
            text = {
                Column {
                    if (sh.verdict.reasons.isEmpty()) Text("${sh.name} asks for nothing unusual.", color = c.muted, style = MaterialTheme.typography.bodyMedium)
                    for (r in sh.verdict.reasons.take(5)) Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(if (sh.verdict.risky) c.orange else c.muted))
                        Spacer(Modifier.width(10.dp))
                        Text(r, color = c.ink, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                if (sh.verdict.risky) PillButton("Delete it", { a.deleteDownload(sh.downloadId) }, compact = true)
                else PillButton("Done", { s.sheet = null }, kind = PillKind.DARK, compact = true)
            },
            dismissButton = { if (sh.verdict.risky) PillButton("Keep", { s.sheet = null }, kind = PillKind.SECONDARY, compact = true) },
        )
        null -> {}
    }
}

@Composable
private fun UpiSheet(sh: Sheet.Upi, onCancel: () -> Unit, onPay: () -> Unit) {
    val c = D.c
    val p = sh.payment
    val bad = p == null || p.flags.isNotEmpty()
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Glyphs.Shield, needsYou = bad, ok = !bad)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("UPI payment request", style = MaterialTheme.typography.titleMedium, color = c.ink)
                Text(if (bad) "Check before you pay" else "Nothing odd found", style = MaterialTheme.typography.bodySmall, color = if (bad) c.orange else c.muted)
            }
        }
        Spacer(Modifier.height(16.dp))
        if (p == null) Text("This link isn't a valid UPI request.", style = MaterialTheme.typography.bodyMedium, color = c.ink)
        else DCard(padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
            KV("Pays", p.payee ?: "No name given")
            KV("UPI ID", p.vpa)
            p.amount?.let { KV("Amount", it) }
            p.note?.let { KV("Note", it) }
        }
        if (p != null && p.flags.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            for (f in p.flags) Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyphs.Alert, null, tint = c.orange, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text(f, style = MaterialTheme.typography.bodyMedium, color = c.ink)
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Cancel", onCancel, Modifier.weight(1f), kind = if (bad) PillKind.PRIMARY else PillKind.SECONDARY)
            if (p != null) PillButton(if (bad) "Pay anyway" else "Open UPI app", onPay, Modifier.weight(1f), kind = if (bad) PillKind.SECONDARY else PillKind.DARK)
        }
    }
}

@Composable
private fun KV(k: String, v: String) {
    val c = D.c
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.width(80.dp))
        Text(v, style = MaterialTheme.typography.bodyMedium, color = c.ink, modifier = Modifier.weight(1f))
    }
}
