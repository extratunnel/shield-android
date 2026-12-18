// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui

import ai.extratunnel.phone.core.AppState
import ai.extratunnel.phone.core.Browsers
import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.core.GatewayAddress
import ai.extratunnel.phone.core.ProxyMode
import ai.extratunnel.phone.core.ThemeChoice
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(s: AppState, onBack: () -> Unit, onCertificate: () -> Unit) {
    val c = Et.c
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(s.phoneName) }
    var confirmUnpair by remember { mutableStateOf(false) }
    val all = remember { Browsers.installed(context) }
    val chosen = s.browsers.map { it.pkg }.toSet()

    Screen(title = "Settings", onBack = onBack) {
        Caption("This phone's name")
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(40) }, singleLine = true,
            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = c.ink, unfocusedBorderColor = c.line2, cursorColor = c.accent,
                focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
            ),
        )
        if (name.trim() != s.phoneName) {
            SecondaryButton("Save the name", Modifier.fillMaxWidth()) { Engine.rename(name) }
        }
        Text("${s.gatewayName} shows this name in its list of phones.", color = c.dim, style = MaterialTheme.typography.bodySmall)

        Caption("Browsers that go through ExtraTunnel")
        Panel(padding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)) {
            if (all.isEmpty()) Text("No browser found on this phone.", color = c.dim, modifier = Modifier.padding(14.dp))
            for (app in all) {
                val on = app.pkg in chosen
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Checkbox) {
                            Engine.setBrowsers(if (on) chosen - app.pkg else chosen + app.pkg)
                        }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = c.ok, uncheckedColor = c.dim, checkmarkColor = c.bg),
                        modifier = Modifier.padding(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.bodyMedium)
                        if (!app.known) Text(app.pkg, color = c.dim, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Text("Android apps such as ChatGPT, Claude and Gemini are left out on purpose: they don't accept a certificate you add, so sending them through would only break them.",
            color = c.dim, style = MaterialTheme.typography.bodySmall)

        Caption("Theme")
        Segmented(
            listOf(ThemeChoice.SYSTEM to "Match phone", ThemeChoice.DARK to "Dark", ThemeChoice.LIGHT to "Light"),
            s.theme,
        ) { Engine.setTheme(it) }

        Caption("Certificate")
        Panel(onClick = onCertificate) {
            Text(if (s.certOk) "Trusted" else if (s.certInstalled) "Installed" else "Needs you",
                color = if (s.certOk || s.certInstalled) c.ok else c.raw, style = MaterialTheme.typography.titleMedium)
            Text("Steps to install it, and its fingerprint: ${s.pairing?.caSha256?.take(16)?.chunked(4)?.joinToString(" ") ?: ""}…",
                color = c.dim, style = MaterialTheme.typography.bodySmall)
        }

        Caption("How the browsers are pointed at the computer")
        Segmented(listOf(ProxyMode.PAC to "AI sites only (PAC)", ProxyMode.DIRECT to "Every site"), s.proxyMode) { Engine.setProxyMode(it) }
        Text(
            if (s.proxyMode == ProxyMode.PAC) "Only AI sites go to ${s.gatewayName}; everything else goes straight out."
            else "Every web request from the chosen browsers goes to ${s.gatewayName}, which passes non-AI sites through unread. Use this only if AI sites are not being sealed.",
            color = c.dim, style = MaterialTheme.typography.bodySmall,
        )

        Caption("Paired with")
        Panel {
            Text(s.gatewayName, style = MaterialTheme.typography.titleMedium)
            Text(s.pairing?.base?.let { GatewayAddress.host(it) } ?: "", color = c.dim, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            SecondaryButton("Unpair this phone", Modifier.fillMaxWidth()) { confirmUnpair = true }
        }
        Text("ExtraTunnel ${ai.extratunnel.phone.BuildConfig.VERSION_NAME} for Android", color = c.dim, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
    }

    if (confirmUnpair) {
        AlertDialog(
            onDismissRequest = { confirmUnpair = false },
            containerColor = c.surface,
            title = { Text("Unpair this phone?") },
            text = { Text("ExtraTunnel turns off and forgets ${s.gatewayName}. To use it again, scan a new code from the computer.", color = c.muted) },
            confirmButton = {
                TextButton(onClick = { confirmUnpair = false; scope.launch { Engine.unpair() } }) { Text("Unpair", color = c.raw) }
            },
            dismissButton = { TextButton(onClick = { confirmUnpair = false }) { Text("Keep", color = c.ink) } },
        )
    }
}

@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val c = Et.c
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(99.dp)).background(c.surface2).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for ((value, label) in options) {
            val on = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (on) c.surface else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(role = Role.RadioButton) { onSelect(value) }
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) c.ink else c.muted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}
