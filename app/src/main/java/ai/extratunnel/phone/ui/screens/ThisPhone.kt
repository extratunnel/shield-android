// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.phone.shield.InfoAction
import ai.extratunnel.phone.shield.InfoGroup
import ai.extratunnel.phone.shield.InfoRow
import ai.extratunnel.phone.shield.PhoneFormat
import ai.extratunnel.phone.shield.PhoneInfo
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldState
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.icons.EtIcons
import ai.extratunnel.phone.ui.icons.MoreIcons
import ai.extratunnel.phone.ui.kit.Card
import ai.extratunnel.phone.ui.kit.EtIcon
import ai.extratunnel.phone.ui.kit.Hairline
import ai.extratunnel.phone.ui.kit.IconTile
import ai.extratunnel.phone.ui.kit.LocalUndo
import ai.extratunnel.phone.ui.kit.SectionTitle
import ai.extratunnel.phone.ui.kit.Skeleton
import ai.extratunnel.phone.ui.kit.TopBar
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private fun groupIcon(key: String) = when (key) {
    "device" -> EtIcons.Phone; "software" -> EtIcons.Layers; "ids" -> EtIcons.Fingerprint; "sim" -> MoreIcons.Sim
    "network" -> EtIcons.Wifi; "hardware" -> EtIcons.Cpu; "battery" -> EtIcons.Battery; "security" -> EtIcons.Shield
    else -> EtIcons.Clock
}

/**
 * "This phone": every detail a regular app may read, grouped in cards, each with Copy. What Android keeps from apps
 * (IMEI, serial, the Wi-Fi MAC) is shown as hidden, with the person's own ways to see it. Phone numbers and the
 * Wi-Fi name are asked for only here, when the person taps Allow.
 */
@Composable
fun ThisPhoneScreen(st: ShieldState) {
    val c = Et.c
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val undo = LocalUndo.current
    var tick by remember { mutableIntStateOf(0) }
    val phonePerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val locPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Shield.refreshPerms(); Shield.scanAll("location"); tick++ }
    val groups by produceState<List<InfoGroup>?>(null, tick, st.wifi, st.checks.size) {
        value = withContext(Dispatchers.IO) { runCatching { PhoneInfo.collect(ctx, st) }.onFailure { android.util.Log.w("ExtraTunnel", "phone info", it) }.getOrDefault(emptyList()) }
    }
    val (model, android) = remember { PhoneInfo.headline() }

    fun act(a: InfoAction) {
        when (a) {
            InfoAction.GRANT_PHONE -> phonePerm.launch(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_PHONE_NUMBERS))
            InfoAction.GRANT_LOCATION -> locPerm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            InfoAction.DIAL_IMEI -> runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:*%2306%23")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            InfoAction.ABOUT_PHONE -> openSettings(ctx, Settings.ACTION_DEVICE_INFO_SETTINGS)
        }
    }

    fun export() {
        val g = groups ?: return
        val text = PhoneFormat.export(g, "$model · $android", "From ExtraTunnel, " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM yyyy HH:mm")))
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, "$model details")
        ctx.startActivity(Intent.createChooser(send, "Export phone details").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        TopBar("This phone", onBack = nav.back) {
            Row(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(99.dp)).border(1.dp, c.line2, RoundedCornerShape(99.dp))
                .clickable { export() }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                EtIcon(EtIcons.Send, size = 16.dp); Spacer(Modifier.width(6.dp))
                Text("Export as text", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding()) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(EtIcons.Phone, size = 56.dp, dot = true)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(model, style = MaterialTheme.typography.headlineSmall, maxLines = 2)
                    Text(android, color = c.muted, style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(14.dp))
            Card(Modifier.fillMaxWidth(), color = c.surface2, border = c.line) {
                Text("Everything Android lets an app read, read on this phone only. What it keeps from apps, like the IMEI, is marked hidden, with where you can see it yourself.",
                    color = c.muted, style = MaterialTheme.typography.bodySmall)
            }
            val g = groups
            if (g == null) repeat(4) { Spacer(Modifier.height(12.dp)); Skeleton(Modifier.fillMaxWidth().height(160.dp), 16.dp) }
            else if (g.isEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("Couldn't read this phone's details just now. Go back and open this page again.", color = c.muted, style = MaterialTheme.typography.bodyMedium)
            }
            else g.forEach { grp ->
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(groupIcon(grp.key), size = 30.dp)
                    Spacer(Modifier.width(10.dp))
                    SectionTitle(grp.title, Modifier.weight(1f))
                }
                Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                    grp.rows.forEachIndexed { i, r ->
                        InfoRowView(r, onCopy = { v -> copyText(ctx, r.label, v); undo.show("${r.label} copied") }, onAction = ::act)
                        if (i < grp.rows.lastIndex) Hairline()
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun InfoRowView(r: InfoRow, onCopy: (String) -> Unit, onAction: (InfoAction) -> Unit) {
    val c = Et.c
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(r.label, color = c.muted, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(2.dp))
            if (r.value != null) Text(r.value, style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
            else Row(verticalAlignment = Alignment.CenterVertically) {
                if (r.hidden) { Box(Modifier.size(6.dp).clip(CircleShape).background(c.dim)); Spacer(Modifier.width(7.dp)) }
                Text(r.note ?: "Not available", color = if (r.hidden) c.ink else c.dim, style = MaterialTheme.typography.bodySmall)
            }
            if (r.actions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    r.actions.forEach { a ->
                        val (label, primary) = when (a) {
                            InfoAction.GRANT_PHONE -> "Allow phone numbers" to true
                            InfoAction.GRANT_LOCATION -> "Allow location" to true
                            InfoAction.DIAL_IMEI -> "Dial *#06#" to false
                            InfoAction.ABOUT_PHONE -> "About phone" to false
                        }
                        Text(label, style = MaterialTheme.typography.labelLarge, color = if (primary) androidx.compose.ui.graphics.Color.White else c.ink,
                            modifier = Modifier.clip(RoundedCornerShape(99.dp))
                                .then(if (primary) Modifier.background(c.accent) else Modifier.border(1.dp, c.line2, RoundedCornerShape(99.dp)))
                                .clickable { onAction(a) }.heightIn(min = 36.dp).padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            }
        }
        if (r.value != null) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable { onCopy(r.value) }, contentAlignment = Alignment.Center) {
                EtIcon(MoreIcons.Copy, tint = c.muted, size = 18.dp, contentDescription = "Copy ${r.label}")
            }
        }
    }
}
