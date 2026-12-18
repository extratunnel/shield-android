// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.phone.BuildConfig
import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.core.QrDecoder
import ai.extratunnel.phone.core.ThemeChoice
import ai.extratunnel.phone.data.ReceiptWriter
import ai.extratunnel.phone.guard.NotifGuard
import ai.extratunnel.phone.scam.Risk
import ai.extratunnel.phone.scam.Upi
import ai.extratunnel.phone.scam.UpiPayment
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import ai.extratunnel.phone.shield.ShieldState
import ai.extratunnel.phone.ui.CameraPreview
import ai.extratunnel.phone.ui.Corners
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.kit.BigButton
import ai.extratunnel.phone.ui.kit.Card
import ai.extratunnel.phone.ui.kit.DemoBadge
import ai.extratunnel.phone.ui.kit.EmptyNote
import ai.extratunnel.phone.ui.kit.EtSwitch
import ai.extratunnel.phone.ui.kit.GhostButton
import ai.extratunnel.phone.ui.kit.IconTile
import ai.extratunnel.phone.ui.kit.TileState
import ai.extratunnel.phone.ui.kit.EtIcon
import ai.extratunnel.phone.ui.kit.EtButton
import ai.extratunnel.phone.ui.kit.ButtonKind
import ai.extratunnel.phone.ui.kit.EmptyState
import ai.extratunnel.phone.ui.kit.Hairline
import ai.extratunnel.phone.ui.kit.countUp
import ai.extratunnel.phone.ui.icons.EtIcons
import androidx.compose.foundation.layout.heightIn
import ai.extratunnel.phone.ui.kit.Pill
import ai.extratunnel.phone.ui.kit.SectionTitle
import ai.extratunnel.phone.ui.kit.TopBar
import ai.extratunnel.phone.ui.kit.ago
import ai.extratunnel.phone.ui.kit.pressable
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// ---- receipts --------------------------------------------------------------------------------------------------

@Composable
fun ReceiptsScreen() {
    val c = Et.c
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val list = receiptsFlow(400)
    val total by remember { Shield.db.receipts().count() }.collectAsState(initial = 0)
    var check by remember { mutableStateOf<ReceiptWriter.Verification?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(c.bg)) {
        TopBar("Receipts", onBack = nav.back)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 18.dp), contentPadding = PaddingValues(bottom = 30.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(EtIcons.Receipt, size = 56.dp, dot = check?.let { it.chainOk && it.sigsBad == 0 } == true)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Signed receipts", style = MaterialTheme.typography.headlineSmall)
                        Text(Shield.state.value.signerLabel.ifBlank { Shield.signer.label }, color = c.muted, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text("%,d".format(countUp(total)), style = MaterialTheme.typography.displayLarge.copy(fontSize = 60.sp, lineHeight = 62.sp))
                Text("on this phone, each chained to the last", color = c.muted, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(18.dp))
                val week = list.count { System.currentTimeMillis() - it.ts < 7 * 86_400_000L }
                val stops = list.count { it.kind == "blocked" || it.kind == "flagged" }
                ai.extratunnel.phone.ui.kit.StatsRow(
                    Triple("$week", "this week", c.ink),
                    Triple("$stops", "stops", c.raw),
                    Triple(check?.let { v -> if (v.chainOk && v.sigsBad == 0) "Intact" else "Broken" } ?: "–", "chain", if (check?.let { !it.chainOk || it.sigsBad > 0 } == true) c.raw else c.ink),
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EtButton(if (busy) "Verifying…" else "Verify chain", Modifier.weight(1f), busy = busy) {
                        busy = true
                        scope.launch { check = withContext(Dispatchers.IO) { Shield.receipts.verifyAll() }; busy = false }
                    }
                    EtButton("Export", Modifier.weight(1f), ButtonKind.SECONDARY) { scope.launch { Reports.share(ctx) } }
                }
                check?.let { v ->
                    Spacer(Modifier.height(12.dp))
                    val ok = v.chainOk && v.sigsBad == 0
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EtIcon(if (ok) EtIcons.Check else EtIcons.Alert, tint = if (ok) c.ok else c.raw, size = 18.dp); Spacer(Modifier.width(8.dp))
                        Text(if (ok) "${v.sigsOk} of ${v.rows} signatures valid" else "Broken at row ${v.firstBreak + 1} · ${v.sigsBad} bad signatures",
                            color = if (ok) c.ink else c.raw, style = MaterialTheme.typography.titleSmall)
                    }
                }
                Spacer(Modifier.height(18.dp))
                SectionTitle("All receipts")
            }
            items(list, key = { it.id }) { r ->
                Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    EventRow(r)
                    Row(Modifier.padding(start = 52.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("#${r.id} · ${r.hash.take(12)}… · ${r.alg}", color = c.dim, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace))
                    }
                    Hairline()
                }
            }
            if (list.isEmpty()) item { EmptyState(listOf(EtIcons.Shield, EtIcons.Receipt, EtIcons.Lock), "No receipts yet. Every block and scan is signed here.") }
        }
    }
}

/** A JSON file of the phone's state and receipts, with the public key to check them, shared with any app. */
object Reports {
    suspend fun share(ctx: Context) {
        val file = withContext(Dispatchers.IO) {
            val s = Shield.state.value
            val rows = Shield.db.receipts().all().filter { !it.demo || Shield.demo }
            val o = JSONObject()
                .put("format", "extratunnel-report-v1")
                .put("generated", System.currentTimeMillis())
                .put("device", s.device?.model ?: android.os.Build.MODEL)
                .put("score", s.score)
                .put("verdict", s.verdict.label)
                .put("checks", JSONObject().apply { s.checks.forEach { (k, v) -> put(k, v.state.wire) } })
                .put("signer", JSONObject().put("alg", Shield.signer.algorithm).put("public_key", Shield.signer.publicKeyB64()))
                .put("receipts", JSONArray().apply {
                    rows.forEach { r ->
                        put(JSONObject().put("id", r.id).put("ts", r.ts).put("shield", r.shield).put("kind", r.kind).put("severity", r.severity)
                            .put("title", r.title).put("detail", r.detail).put("subject", r.subject ?: "").put("app", r.app ?: "")
                            .put("demo", r.demo).put("prev", r.prevHash).put("hash", r.hash).put("sig", r.sig).put("alg", r.alg))
                    }
                })
            val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
            File(dir, "extratunnel-report.json").apply { writeText(o.toString(2)) }
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "ExtraTunnel report").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Share the signed report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

// ---- settings / profile ----------------------------------------------------------------------------------------

@Composable
fun SettingsScreen(onSignOut: () -> Unit) {
    val c = Et.c
    val nav = LocalNav.current
    val p = Shield.prefs
    val es by Engine.state.collectAsState()
    val st by Shield.state.collectAsState()
    val scope = rememberCoroutineScope()
    var askDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deleteErr by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        TopBar("Settings", onBack = nav.back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding()) {
            Card(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.name, 60)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name ?: "You", style = MaterialTheme.typography.headlineSmall)
                        Text(ai.extratunnel.phone.guard.Phones.pretty(androidx.compose.ui.platform.LocalContext.current, p.phone), color = c.muted, style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.email ?: "", color = c.muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                            if (p.emailVerified) { Spacer(Modifier.width(6.dp)); EtIcon(EtIcons.Check, tint = c.ok, size = 16.dp, contentDescription = "Verified") }
                        }
                    }
                }
                if (p.token == null) {
                    Spacer(Modifier.height(12.dp))
                    Text("No account. Checks run on this phone. The blocklist updates from ExtraTunnel, and unknown callers are looked up only if you turn that on below.",
                        color = c.muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    BigButton("Sign in (optional)", Modifier.fillMaxWidth()) { nav.go("phone") }
                }
                if (p.signedInDemo) { Spacer(Modifier.height(10.dp)); Row { DemoBadge(); Spacer(Modifier.width(8.dp)); Text("Signed in offline (demo mode)", color = c.muted, style = MaterialTheme.typography.labelMedium) } }
            }
            Spacer(Modifier.height(16.dp))
            SectionTitle("Look")
            Card(Modifier.fillMaxWidth()) {
                Text("Theme", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.clip(RoundedCornerShape(99.dp)).background(c.surface2).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(Triple(ThemeChoice.LIGHT, "Light", EtIcons.Sun), Triple(ThemeChoice.DARK, "Dark", EtIcons.Moon), Triple(ThemeChoice.SYSTEM, "Phone", EtIcons.Phone)).forEach { (t, l, ic) ->
                        val sel = es.theme == t
                        Row(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(99.dp)).background(if (sel) c.surface else Color.Transparent)
                            .clickable { Engine.setTheme(t) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            EtIcon(ic, tint = if (sel) c.ink else c.muted, size = 16.dp); Spacer(Modifier.width(6.dp))
                            Text(l, color = if (sel) c.ink else c.muted, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            SectionTitle("Protection")
            Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                // Same nine steps and same rules as the Protect checklist, so both screens show one number.
                val setCtx = LocalContext.current
                val pp = st.perms
                val setUp = listOf(pp.callRole, pp.notifAccess, pp.vpnConsent && st.toggles?.dnsOn == true, pp.usageAccess, pp.location, pp.notifications).count { it } +
                    listOf(android.app.role.RoleManager.ROLE_BROWSER, android.app.role.RoleManager.ROLE_SMS, android.app.role.RoleManager.ROLE_DIALER)
                        .count { ai.extratunnel.phone.defaults.DefaultRoles.isDefault(setCtx, it) }
                LinkRow(EtIcons.Shield, "Permissions and default apps", "$setUp of 9 set up") { nav.go("protect") }
                Divider()
                LinkRow(EtIcons.Receipt, "Receipts", st.signerLabel.ifBlank { "Signed log" }) { nav.go("receipts") }
                Divider()
                LinkRow(EtIcons.Shieldai, "AI on this phone", "Seal details, see AI calls") { nav.go("tab/ai") }
                Divider()
                LinkRow(EtIcons.Laptop, "Also protect your computer", if (es.pairing != null) "Paired with ${es.gatewayName}" else "Optional · pair by QR") { nav.go("ai") }
                Divider()
                LinkRow(EtIcons.Phone, "This phone", "Model, Android, SIM, hardware, IDs") { nav.go("thisphone") }
            }
            Spacer(Modifier.height(16.dp))
            SectionTitle("Privacy")
            PrivacyCard()
            if (Shield.demoAllowed) {
                Spacer(Modifier.height(16.dp))
                SectionTitle("Demo build")
                Card(Modifier.fillMaxWidth(), padding = PaddingValues(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(EtIcons.Bug, size = 36.dp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Offline demo mode", style = MaterialTheme.typography.titleSmall)
                            Text("Sample events, marked Demo. Not in the store build.", color = c.muted, style = MaterialTheme.typography.bodySmall)
                        }
                        EtSwitch(st.toggles?.demo == true, { Shield.setDemo(it) }, label = "Demo mode")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            SectionTitle("About")
            Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                val aboutCtx = LocalContext.current
                LinkRow(EtIcons.Code, "Open source, AGPL-3.0", "github.com/extratunnel/shield-android") {
                    runCatching {
                        aboutCtx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/extratunnel/shield-android"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                Divider()
                LinkRow(EtIcons.Info, "Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", null)
            }
            // Sign out and Delete account only make sense with an account on the server.
            if (p.token != null) {
                Spacer(Modifier.height(16.dp))
                GhostButton("Sign out", Modifier.fillMaxWidth(), icon = EtIcons.Logout) {
                    scope.launch { ai.extratunnel.phone.cloud.Auth.logout(); onSignOut() }
                }
                Spacer(Modifier.height(4.dp))
                Text("Delete account", color = c.muted, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { askDelete = true }.padding(12.dp))
            }
            Spacer(Modifier.height(30.dp))
        }
    }
    if (askDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!deleting) askDelete = false },
            containerColor = c.surface,
            title = { Text("Delete your account?") },
            text = {
                Column {
                    Text("ExtraTunnel Cloud deletes your account, sign-ins, devices, posture history and number reports. " +
                        "Receipts on this phone stay until you uninstall the app.", color = c.muted, style = MaterialTheme.typography.bodyMedium)
                    deleteErr?.let { Spacer(Modifier.height(8.dp)); Text(it, color = c.raw, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(enabled = !deleting, onClick = {
                    deleting = true; deleteErr = null
                    scope.launch {
                        try { ai.extratunnel.phone.cloud.Auth.deleteAccount(); askDelete = false; onSignOut() }
                        catch (e: ai.extratunnel.phone.cloud.Auth.Problem) { deleteErr = e.message }
                        finally { deleting = false }
                    }
                }) { Text(if (deleting) "Deleting…" else "Delete", color = c.raw) }
            },
            dismissButton = { androidx.compose.material3.TextButton(enabled = !deleting, onClick = { askDelete = false }) { Text("Keep", color = c.ink) } },
        )
    }
}

/**
 * What leaves the phone, in plain words: the caller-lookup switch, the device-name switch, and every connection the
 * app makes on its own. Keep this list in step with the code (CallGuard, CallHub, IntelWorker, NetProbe,
 * TunnelService, Shield.reportPosture, PwnedPasswords).
 */
@Composable
fun PrivacyCard() {
    val c = Et.c
    // Read the state so the switches redraw when Shield.set changes a pref.
    @Suppress("UNUSED_VARIABLE") val st by Shield.state.collectAsState()
    val p = Shield.prefs
    Card(Modifier.fillMaxWidth(), padding = PaddingValues(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
        OptionRow("Look up unknown callers",
            "Sends the caller's number to ExtraTunnel to check community reports. Off: only your block list and built-in rules are used.",
            p.callerLookup) { Shield.set { callerLookup = it } }
        Divider()
        OptionRow("Use my name for this phone",
            "Only when signed in. On: your account shows \"${p.name?.substringBefore(' ') ?: "Your name"}'s phone\". Off: \"Android phone\".",
            p.shareDeviceName) { v -> Shield.set { shareDeviceName = v }; Shield.renameDevice() }
    }
    Spacer(Modifier.height(10.dp))
    Card(Modifier.fillMaxWidth()) {
        Text("Connections this app makes", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        listOf(
            "Blocklist: downloads ExtraTunnel's list of phishing, scam and tracker domains every 12 hours. Your lookups are matched on the phone.",
            "Network checks: each scan opens www.google.com, one.one.one.one and api.extratunnel.ai to see who signed their certificates, and looks up one.one.one.one and dns.google to spot changed answers.",
            "DNS shield: lookups go to your network's own DNS servers (or Cloudflare 1.1.1.1 and Google 8.8.8.8 if it has none), not through ExtraTunnel.",
            "Caller lookup: only if you turn it on above.",
            "Password check: sends the first 5 characters of the password's SHA-1 hash to Have I Been Pwned, only when you tap Check.",
            "Account (only if you sign in): this phone's model, Android version, name and check results go to your account every hour or so. Not your files, messages, contacts or browsing.",
            "Reports you send: the number you report, only when you tap Report.",
        ).forEach { line ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 7.dp).size(5.dp).clip(CircleShape).background(c.muted)); Spacer(Modifier.width(10.dp))
                Text(line, color = c.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun LinkRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String, onClick: (() -> Unit)?) {
    val c = Et.c
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(12.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, size = 36.dp); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onClick != null) EtIcon(EtIcons.Chevron, tint = c.muted, size = 18.dp)
    }
}

@Composable
fun Avatar(name: String?, size: Int, onClick: (() -> Unit)? = null) {
    val c = Et.c
    val initials = name?.split(' ')?.filter { it.isNotBlank() }?.take(2)?.joinToString("") { it.take(1).uppercase() }?.ifBlank { null } ?: "ET"
    Box(Modifier.size(size.dp).clip(CircleShape)
        .background(c.ink)
        .then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier), contentAlignment = Alignment.Center) {
        Text(initials, color = c.bg, style = MaterialTheme.typography.titleMedium.copy(fontSize = (size * .36f).sp, fontWeight = FontWeight.SemiBold))
    }
}

// ---- QR ----------------------------------------------------------------------------------------------------------

sealed interface QrResult {
    data class Payment(val p: UpiPayment) : QrResult
    data class Link(val v: ai.extratunnel.phone.scam.UrlVerdict) : QrResult
    data class Plain(val text: String) : QrResult
}

fun classifyQr(text: String): QrResult {
    Upi.parse(text)?.let { return QrResult.Payment(it) }
    val v = NotifGuard.check(text)
    v.urls.firstOrNull()?.let { return QrResult.Link(it) }
    return QrResult.Plain(text)
}

fun recordQr(r: QrResult) {
    Shield.prefs.bump("qr_scanned")
    when (r) {
        is QrResult.Payment -> Shield.record(ShieldId.LINKS, if (r.p.flags.size >= 2) "flagged" else "scanned", if (r.p.flags.size >= 2) 3 else 1,
            "UPI QR: ${r.p.payee ?: r.p.vpa}", (listOf(r.p.vpa) + r.p.flags.take(2)).joinToString(" · "), subject = r.p.vpa)
        is QrResult.Link -> Shield.record(ShieldId.LINKS, if (r.v.risk == Risk.SAFE) "scanned" else "flagged", if (r.v.risk == Risk.SCAM) 3 else if (r.v.risk == Risk.SUSPICIOUS) 2 else 0,
            "QR link: ${r.v.host}", "${r.v.risk.label} · score ${r.v.score}", subject = r.v.host)
        is QrResult.Plain -> Shield.record(ShieldId.LINKS, "scanned", 0, "QR with text", r.text.take(60))
    }
}

fun decodeBitmap(ctx: Context, uri: Uri): String? = runCatching {
    val src = ImageDecoder.createSource(ctx.contentResolver, uri)
    val bmp = ImageDecoder.decodeBitmap(src) { d, _, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; d.isMutableRequired = false }
    val b = if (bmp.config != Bitmap.Config.ARGB_8888) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
    val w = b.width; val h = b.height
    val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
    val lum = ByteArray(w * h) { i -> val p = px[i]; (((p shr 16 and 0xFF) * 299 + (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000).toByte() }
    QrDecoder.decode(lum, w, w, h)
}.getOrNull()

@Composable
fun QrScreen(fromImage: Boolean) {
    val c = Et.c
    val nav = LocalNav.current
    val ctx = LocalContext.current
    var result by remember { mutableStateOf<QrResult?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val t = decodeBitmap(ctx, uri)
            if (t == null) problem = "No QR code found in that picture." else { problem = null; result = classifyQr(t).also(::recordQr) }
        }
    }
    LaunchedEffect(fromImage) { if (fromImage) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        TopBar("Scan a QR", onBack = nav.back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().animateContentSize()) {
            if (result == null) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)).background(c.surface).border(1.dp, c.line, RoundedCornerShape(28.dp)),
                    contentAlignment = Alignment.Center) {
                    if (granted && !fromImage) {
                        CameraPreview(onFound = { t -> result = classifyQr(t).also(::recordQr) })
                        Corners()
                    } else if (!granted) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Text("The camera only reads the code. Nothing is recorded.", color = c.muted, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(12.dp))
                            BigButton("Allow the camera", color = c.accent, textColor = Color.White) { camPerm.launch(Manifest.permission.CAMERA) }
                        }
                    } else EmptyState(listOf(EtIcons.Image, EtIcons.Qr, EtIcons.Scan), "Pick a picture with a QR code.")
                }
                Spacer(Modifier.height(14.dp))
                GhostButton("Pick a picture instead", Modifier.fillMaxWidth(), icon = EtIcons.Image) {
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                problem?.let { Spacer(Modifier.height(10.dp)); Text(it, color = c.raw, style = MaterialTheme.typography.bodyMedium) }
            } else {
                QrResultView(result!!)
                Spacer(Modifier.height(14.dp))
                GhostButton("Scan another", Modifier.fillMaxWidth()) { result = null }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun QrResultView(r: QrResult) {
    val c = Et.c
    when (r) {
        is QrResult.Payment -> {
            val p = r.p
            val bad = p.flags.size >= 2
            val warn = bad || p.flags.isNotEmpty()
            val col = if (warn) c.raw else c.ink
            Card(Modifier.fillMaxWidth(), border = if (warn) c.accent.copy(alpha = .45f) else c.line) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(EtIcons.Card, size = 52.dp, state = if (warn) TileState.NEEDS_YOU else TileState.NORMAL, dot = !warn)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("UPI payment", color = c.muted, style = MaterialTheme.typography.labelMedium)
                        Text(if (bad) "Don't pay" else if (p.flags.isNotEmpty()) "Check before paying" else "Looks fine", style = MaterialTheme.typography.headlineSmall, color = col)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Pays", color = c.muted, style = MaterialTheme.typography.labelSmall)
                Text(p.payee ?: "(no name)", style = MaterialTheme.typography.headlineMedium)
                Text(p.vpa, color = c.muted, style = MaterialTheme.typography.titleMedium)
                p.amount?.let { Spacer(Modifier.height(8.dp)); Text(it, style = MaterialTheme.typography.displaySmall, color = c.raw) }
                p.note?.let { Text(it, color = c.muted, style = MaterialTheme.typography.bodyMedium) }
                if (p.flags.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    p.flags.forEach { f ->
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(col)); Spacer(Modifier.width(8.dp))
                            Text(f, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        is QrResult.Link -> VerdictCard(r.v.risk, r.v.score, r.v.reasons, r.v.url)
        is QrResult.Plain -> Card(Modifier.fillMaxWidth()) {
            Text("Text", color = c.muted, style = MaterialTheme.typography.labelMedium)
            Text(r.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
