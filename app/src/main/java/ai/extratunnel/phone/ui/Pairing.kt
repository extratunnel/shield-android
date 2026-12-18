// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui

import ai.extratunnel.phone.core.GatewayAddress
import ai.extratunnel.phone.core.PairCode
import ai.extratunnel.phone.core.PairLink
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Screen(
    title: String? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) QuietButton("‹ Back", color = Et.c.ink, onClick = onBack, modifier = Modifier.padding(end = 4.dp))
            else Brand()
        }
        if (title != null) Text(title, style = MaterialTheme.typography.headlineMedium)
        content()
    }
}

@Composable
fun WelcomeScreen(removedBy: String?, onScan: () -> Unit, onType: () -> Unit) {
    val c = Et.c
    Screen {
        Spacer(Modifier.height(8.dp))
        if (removedBy != null) Note("$removedBy removed this phone. Pair again to turn ExtraTunnel back on.", warn = true)
        RequestPath(ai.extratunnel.phone.core.Look.ON, height = 170)
        Spacer(Modifier.height(4.dp))
        Text("Seal AI chats on this phone", style = MaterialTheme.typography.displaySmall)
        Text(
            "One switch, like a VPN. Private details in your AI chats are swapped for stand-ins before they leave this phone, and put back in the answers. Your computer does the work, so pair this phone with it first.",
            color = c.muted, style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(4.dp))
        PrimaryButton("Scan the QR code", Modifier.fillMaxWidth(), onClick = onScan)
        SecondaryButton("Type it in", Modifier.fillMaxWidth(), onClick = onType)
        Text(
            "On your computer, open ExtraTunnel and choose Add a phone. Keep this phone on the same Wi-Fi.",
            color = c.dim, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
fun TypeCodeScreen(
    initialAddress: String,
    initialCode: String,
    busy: Boolean,
    error: String?,
    onBack: () -> Unit,
    onPair: (base: String, code: String) -> Unit,
) {
    val c = Et.c
    var address by rememberSaveable { mutableStateOf(initialAddress) }
    var code by rememberSaveable { mutableStateOf(initialCode) }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }
    fun submit() {
        val base = GatewayAddress.normalise(address)
        val problem = when {
            base == null -> "Type the address shown under the QR code, like 192.168.1.20:8789."
            else -> PairCode.problem(code)
        }
        localError = problem
        if (problem == null && base != null) onPair(base, PairCode.normalise(code))
    }
    Screen(title = "Type it in", onBack = onBack) {
        Text("Under the QR code, the computer shows an address and an 8-character code.", color = c.muted, style = MaterialTheme.typography.bodyLarge)
        Field("Address", address, "192.168.1.20:8789", KeyboardType.Uri, ImeAction.Next) { address = it.trim(); localError = null }
        Field("Code", code, "K7QM-4XRT", KeyboardType.Ascii, ImeAction.Go, caps = true, big = true, onGo = { submit() }) {
            code = it.uppercase().take(12); localError = null
        }
        val shown = localError ?: error
        if (shown != null) Note(shown, warn = true)
        PrimaryButton(if (busy) "Pairing…" else "Pair", Modifier.fillMaxWidth(), enabled = !busy) { submit() }
        Text("The code works once, for 10 minutes.", color = c.dim, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Field(
    label: String, value: String, placeholder: String, type: KeyboardType, ime: ImeAction,
    caps: Boolean = false, big: Boolean = false, onGo: (() -> Unit)? = null, onChange: (String) -> Unit,
) {
    val c = Et.c
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        label = { Text(label) },
        placeholder = { Text(placeholder, color = c.dim) },
        textStyle = if (big) TextStyle(fontFamily = Switzer, fontSize = 24.sp, letterSpacing = 2.sp, color = c.ink) else MaterialTheme.typography.bodyLarge,
        keyboardOptions = KeyboardOptions(
            keyboardType = type, imeAction = ime, autoCorrectEnabled = false,
            capitalization = if (caps) KeyboardCapitalization.Characters else KeyboardCapitalization.None,
        ),
        keyboardActions = KeyboardActions(onGo = { onGo?.invoke() }),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.ink, unfocusedBorderColor = c.line2, focusedLabelColor = c.ink, unfocusedLabelColor = c.muted,
            cursorColor = c.accent, focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Shown while a scanned or tapped link is being paired. */
@Composable
fun PairingProgress(link: PairLink, error: String?, onBack: () -> Unit, onRetry: () -> Unit) {
    val c = Et.c
    Screen(title = if (error == null) "Pairing…" else "Not paired", onBack = onBack) {
        Panel {
            Text(link.name, style = MaterialTheme.typography.titleMedium)
            Text(GatewayAddress.host(link.gateway) + " · code " + PairCode.display(link.code), color = c.dim, style = MaterialTheme.typography.bodySmall)
        }
        if (error != null) {
            Note(error, warn = true)
            PrimaryButton("Try again", Modifier.fillMaxWidth(), onClick = onRetry)
        } else {
            Text("Checking the computer's certificate against the QR code…", color = c.muted, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
