// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui

import ai.extratunnel.phone.core.AppState
import ai.extratunnel.phone.core.Engine
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun CertificateScreen(s: AppState, firstTime: Boolean, onDone: () -> Unit, onSkip: () -> Unit, onBack: (() -> Unit)?) {
    val c = Et.c
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saved by remember { mutableStateOf<String?>(if (s.certSaved) "ExtraTunnel certificate.crt" else null) }
    var saveError by remember { mutableStateOf<String?>(null) }
    val status = when {
        s.certOk -> "Trusted. A sealed call from this phone has gone through."
        s.certInstalled -> "Installed on this phone. Once you're connected, open ChatGPT, Claude or Gemini in your browser once to confirm it."
        else -> "Needs you"
    }

    Screen(title = "Install the certificate", onBack = onBack) {
        Text(
            "This certificate lets ${s.gatewayName} read your browser's traffic to AI sites, so it can seal private details before they leave. ExtraTunnel sends only AI sites to it. Only install it if ${s.gatewayName} is yours. You can remove it any time in Settings > Encryption & credentials.",
            color = c.muted, style = MaterialTheme.typography.bodyLarge,
        )
        Panel(color = if (s.certOk || s.certInstalled) c.okBg else c.rawBg, border = androidx.compose.ui.graphics.Color.Transparent) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(if (s.certOk || s.certInstalled) c.ok else c.raw)
                Spacer(Modifier.width(10.dp))
                Text(status, color = if (s.certOk || s.certInstalled) c.ok else c.raw, style = MaterialTheme.typography.bodyMedium)
            }
        }

        Step(1, "Save the certificate to Downloads") {
            if (saved != null) Text("Saved as \"$saved\" in Downloads.", color = c.ok, style = MaterialTheme.typography.bodySmall)
            if (saveError != null) Text(saveError!!, color = c.raw, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            SecondaryButton(if (saved == null) "Save the certificate" else "Save it again", Modifier.fillMaxWidth()) {
                scope.launch {
                    val name = Engine.saveCertificate()
                    if (name != null) { saved = name; saveError = null } else saveError = "It could not be saved. Check that this phone has some free space."
                }
            }
        }
        Step(2, "Open Settings") {
            Text(
                "Go to Security & privacy > More security settings > Encryption & credentials > Install a certificate > CA certificate. (On some phones: Security > Advanced, or search Settings for \"CA certificate\".)",
                color = c.muted, style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Open Settings", Modifier.fillMaxWidth()) {
                val tries = listOf(Intent(Settings.ACTION_SECURITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                for (i in tries) {
                    try { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); break } catch (e: ActivityNotFoundException) { }
                }
            }
        }
        Step(3, "Read Android's warning") {
            Text(
                "Android warns that whoever made the certificate can see traffic it covers. That is true: here it is ${s.gatewayName}. If ${s.gatewayName} isn't your own computer, or you're unsure, stop and don't install it. If it is, Android asks you to confirm with your screen lock.",
                color = c.muted, style = MaterialTheme.typography.bodySmall,
            )
        }
        Step(4, "Pick the file") {
            Text(
                "Choose \"ExtraTunnel certificate.crt\" from Downloads, then come back here.",
                color = c.muted, style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.height(4.dp))
        PrimaryButton(if (s.certInstalled || s.certOk) "Done" else "I've installed it", Modifier.fillMaxWidth()) {
            Engine.refreshLocal()
            onDone()
        }
        if (firstTime && !s.certInstalled && !s.certOk) {
            QuietButton("Skip for now", Modifier.fillMaxWidth(), onClick = onSkip)
            Text("You can come back from Home. Until then, AI sites in your browser show a certificate warning while ExtraTunnel is on.",
                color = c.dim, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Step(n: Int, title: String, content: @Composable () -> Unit) {
    val c = Et.c
    Row(Modifier.fillMaxWidth()) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
            Text("$n", style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium))
            content()
        }
    }
}
