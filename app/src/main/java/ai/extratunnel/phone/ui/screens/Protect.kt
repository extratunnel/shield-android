// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.phone.defaults.DefaultRoles
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.EtEase
import ai.extratunnel.phone.ui.icons.EtIcons
import ai.extratunnel.phone.ui.kit.BigButton
import ai.extratunnel.phone.ui.kit.Card
import ai.extratunnel.phone.ui.kit.EtIcon
import ai.extratunnel.phone.ui.kit.IconTile
import ai.extratunnel.phone.ui.kit.TileState
import ai.extratunnel.phone.ui.kit.pressable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The Android grants the shields need, and how to ask for each. Used by the checklist and by each shield screen. */
class Grants(
    val callRole: () -> Unit,
    val notifAccess: () -> Unit,
    val usageAccess: () -> Unit,
    val vpn: () -> Unit,
    val location: () -> Unit,
    val notifications: () -> Unit,
)

fun openSettings(ctx: Context, action: String, pkgData: Boolean = false) {
    val i = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (pkgData) i.data = Uri.parse("package:${ctx.packageName}")
    runCatching { ctx.startActivity(i) }.onFailure { runCatching { ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

@Composable
fun rememberGrants(onVpnGranted: () -> Unit = { Shield.setDns(true) }): Grants {
    val ctx = LocalContext.current
    val refresh = { Shield.refreshPerms() }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }
    val vpn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        refresh(); if (r.resultCode == android.app.Activity.RESULT_OK) onVpnGranted()
    }
    val loc = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh(); Shield.scanAll("location") }
    val post = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    return remember {
        Grants(
            callRole = {
                val rm = ctx.getSystemService(RoleManager::class.java)
                if (rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) role.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
            },
            notifAccess = {
                if (Build.VERSION.SDK_INT >= 30) {
                    val i = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(ctx, "ai.extratunnel.phone.guard.NotifGuard").flattenToString())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { ctx.startActivity(i) }.onFailure { openSettings(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
                } else openSettings(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            },
            usageAccess = { openSettings(ctx, Settings.ACTION_USAGE_ACCESS_SETTINGS, pkgData = true) },
            vpn = { val i = VpnService.prepare(ctx); if (i != null) vpn.launch(i) else onVpnGranted() },
            location = { loc.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
            notifications = { if (Build.VERSION.SDK_INT >= 33) post.launch(Manifest.permission.POST_NOTIFICATIONS) },
        )
    }
}

private data class Step(val key: String, val icon: ImageVector, val title: String, val why: String, val granted: Boolean, val ask: () -> Unit, val verb: String = "Allow")

/**
 * "Protect this phone": one card per Android grant, then the three default apps. Each card has the site's icon
 * tile, one line on why, and an Allow pill; a done card shows a green tick. The ring at the top counts them.
 */
@Composable
fun ProtectScreen(onDone: () -> Unit) {
    val c = Et.c
    val ctx = LocalContext.current
    val st by Shield.state.collectAsState()
    val p = st.perms
    val g = rememberGrants()
    // Default apps go through the default-apps package's DefaultRoles helper.
    var roleTick by remember { mutableIntStateOf(0) }
    var asked by remember { mutableStateOf<String?>(null) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        roleTick++; Shield.refreshPerms()
        // The dialog answers "cancelled" at once for someone who refused it before: Android's default-apps page then.
        val role = asked
        if (role != null && r.resultCode != android.app.Activity.RESULT_OK && !DefaultRoles.isDefault(ctx, role)) DefaultRoles.openSettings(ctx)
    }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) roleTick++ }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    fun askRole(role: String) {
        asked = role
        DefaultRoles.requestIntent(ctx, role)?.let { roleLauncher.launch(it) } ?: DefaultRoles.openSettings(ctx)
    }
    val roleIds = listOf(RoleManager.ROLE_BROWSER, RoleManager.ROLE_SMS, RoleManager.ROLE_DIALER)
    val roles = remember(roleTick) { roleIds.associateWith { DefaultRoles.isDefault(ctx, it) } }
    val perms = listOf(
        Step("calls", EtIcons.Call, "Screen calls", "Flags spoofed caller IDs, premium-rate numbers and numbers you block.", p.callRole, g.callRole),
        Step("notif", EtIcons.Eye, "Scan alerts", "Spots scam links in texts and chats. Checked on the phone; the text isn't sent.", p.notifAccess, g.notifAccess),
        Step("vpn", EtIcons.Filter, "Block bad sites", "Uses Android's VPN slot to filter lookups on this phone. If you use a work VPN, this turns it off.", p.vpnConsent && st.toggles?.dnsOn == true, g.vpn),
        Step("usage", EtIcons.Apps, "See app activity", "Finds screen-sharing apps and data hogs.", p.usageAccess, g.usageAccess),
        Step("loc", EtIcons.Wifi, "Check your Wi-Fi", "Android needs location to read the Wi-Fi name.", p.location, g.location),
        Step("post", EtIcons.Bell, "Warn you", "Tells you the moment something needs you.", p.notifications, g.notifications),
    )
    val defaults = listOf(
        Step("browser", EtIcons.Browser, "Browser", "Opens every link through the scam check.", roles[RoleManager.ROLE_BROWSER] == true, { askRole(RoleManager.ROLE_BROWSER) }, "Set"),
        Step("sms", EtIcons.Sms, "Messages", "Checks each text before you read it.", roles[RoleManager.ROLE_SMS] == true, { askRole(RoleManager.ROLE_SMS) }, "Set"),
        Step("dialer", EtIcons.Dialpad, "Phone", "Screens calls and shows who's really calling.", roles[RoleManager.ROLE_DIALER] == true, { askRole(RoleManager.ROLE_DIALER) }, "Set"),
    )
    val all = perms + defaults
    val done = all.count { it.granted }
    // One orange pill at a time: the next thing to allow. The rest wait in outline.
    val next = all.firstOrNull { !it.granted }?.key
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Set up", color = c.raw, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Text("Protect\nthis phone", style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp, lineHeight = 40.sp))
                    Spacer(Modifier.height(10.dp))
                    Text("Allow what you want. Every one is optional.", color = c.muted, style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(Modifier.width(12.dp))
                ProgressRing(done, all.size)
            }
            Spacer(Modifier.height(26.dp))
            Text("Permissions", style = MaterialTheme.typography.titleMedium, color = c.muted)
            Spacer(Modifier.height(10.dp))
            perms.forEach { StepCard(it, it.key == next) }
            Spacer(Modifier.height(18.dp))
            Text("Make ExtraTunnel your default", style = MaterialTheme.typography.titleMedium, color = c.muted)
            Spacer(Modifier.height(4.dp))
            Text("Your contacts, texts and bookmarks stay where they are.", color = c.dim, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            defaults.forEach { StepCard(it, it.key == next) }
            Spacer(Modifier.height(12.dp))
        }
        Column(Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 20.dp, vertical = 14.dp)) {
            BigButton(if (done == all.size) "Done" else "Continue", Modifier.fillMaxWidth(), color = if (done == all.size) c.accent else c.ink) { onDone() }
            Text(if (done == all.size) "All set up." else "${all.size - done} left. You can finish these later in Settings.",
                color = c.muted, style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
}

/** The count of what's on: an orange arc that turns ink when everything is done. */
@Composable
private fun ProgressRing(done: Int, total: Int) {
    val c = Et.c
    val v by animateFloatAsState(done / total.toFloat(), tween(700, easing = EtEase), label = "ring")
    val col by animateColorAsState(if (done == total) c.ink else c.accent, tween(400), label = "ringCol")
    Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = 8.dp.toPx()
            val tl = Offset(s / 2, s / 2); val sz = Size(size.width - s, size.height - s)
            drawArc(c.surface2, -90f, 360f, false, tl, sz, style = Stroke(s))
            drawArc(col, -90f, 360f * v, false, tl, sz, style = Stroke(s, cap = StrokeCap.Round))
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$done", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium))
            Text("/$total", color = c.muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun StepCard(s: Step, isNext: Boolean) {
    val c = Et.c
    Card(Modifier.fillMaxWidth().padding(bottom = 10.dp).animateContentSize(), padding = PaddingValues(start = 14.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        onClick = if (s.granted) null else s.ask) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(s.icon, size = 44.dp, dot = s.granted)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(s.why, color = c.muted, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(10.dp))
            AnimatedContent(s.granted, transitionSpec = { (fadeIn(tween(220)) + scaleIn(tween(260, easing = EtEase), initialScale = .8f)) togetherWith fadeOut(tween(150)) }, label = "done") { on ->
                if (on) {
                    Row(Modifier.height(40.dp).clip(RoundedCornerShape(99.dp)).background(c.surface2).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        EtIcon(EtIcons.Check, tint = c.ok, size = 16.dp)
                        Spacer(Modifier.width(5.dp))
                        Text("On", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Box(Modifier.height(40.dp).widthIn(min = 76.dp).clip(RoundedCornerShape(99.dp)).background(if (isNext) c.accent else Color.Transparent)
                        .then(if (isNext) Modifier else Modifier.border(1.dp, c.line2, RoundedCornerShape(99.dp)))
                        .clickable(onClick = s.ask).padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center) {
                        Text(s.verb, color = if (isNext) Color.White else c.ink, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

