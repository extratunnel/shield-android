// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui

import ai.extratunnel.phone.core.AppState
import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.core.PairCode
import ai.extratunnel.phone.core.PairLink
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

/** What the screens ask the activity for (things that need an Activity: consent dialogs, permissions). */
interface Actions {
    fun turnOn()
    fun turnOff()
}

/**
 * The whole app: first run (welcome, scan or type, pairing), the certificate steps, Home and Settings.
 * A link from the QR code (scanned here, or opened by the phone's camera app) arrives as [incomingLink].
 */
@Composable
fun App(
    s: AppState,
    incomingLink: String?,
    consumeLink: () -> Unit,
    askNotifications: Boolean,
    onNotificationsAnswer: (Boolean) -> Unit,
    actions: Actions,
) {
    val scope = rememberCoroutineScope()
    var route by rememberSaveable { mutableStateOf(if (s.pairing == null) "welcome" else "home") }
    var pairing by remember { mutableStateOf<PairLink?>(null) }
    var pairError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var linkProblem by remember { mutableStateOf<String?>(null) }
    var typed by rememberSaveable { mutableStateOf("" to "") }

    fun startPair(link: PairLink) {
        pairing = link
        pairError = null
        busy = true
        route = "pairing"
        scope.launch {
            val err = Engine.pair(link.gateway, link.code, link.fingerprint, link.name)
            busy = false
            if (err == null) { pairing = null; route = "cert-first" } else pairError = err
        }
    }

    fun take(text: String) {
        when (val r = PairLink.parse(text)) {
            is PairLink.Companion.Result.Ok -> {
                if (s.pairing != null) linkProblem = "This phone is already paired with ${s.gatewayName}. To pair with another computer, unpair it first in Settings."
                else startPair(r.link)
            }
            is PairLink.Companion.Result.Bad -> linkProblem = r.reason
        }
    }

    LaunchedEffect(incomingLink) {
        if (incomingLink != null) { take(incomingLink); consumeLink() }
    }

    // A phone the computer removed, or unpaired here, goes back to the first screen.
    LaunchedEffect(s.pairing == null) {
        if (s.pairing == null && route in setOf("home", "settings", "cert", "cert-first")) route = "welcome"
        if (s.pairing != null && route in setOf("welcome", "scan", "type")) route = "home"
    }

    val back: (() -> Unit)? = when (route) {
        "scan", "type" -> ({ route = "welcome" })
        "pairing" -> ({ route = if (busy) "pairing" else "welcome"; pairing = null })
        "settings", "cert" -> ({ route = "home" })
        else -> null
    }
    BackHandler(enabled = back != null) { back?.invoke() }

    Box(Modifier.fillMaxSize().background(Et.c.bg)) {
        when (route) {
            "welcome" -> WelcomeScreen(s.removedBy, onScan = { Engine.clearRemoved(); route = "scan" }, onType = { Engine.clearRemoved(); route = "type" })
            "scan" -> ScanScreen(onBack = { route = "welcome" }, onType = { route = "type" }, onFound = { take(it) })
            "type" -> TypeCodeScreen(
                initialAddress = typed.first, initialCode = typed.second, busy = busy, error = pairError,
                onBack = { route = "welcome" },
            ) { base, code ->
                typed = base to PairCode.display(code)
                startPair(PairLink(base, code, ai.extratunnel.phone.core.GatewayAddress.host(base), null))
            }
            "pairing" -> pairing?.let { link ->
                PairingProgress(link, if (busy) null else pairError, onBack = { route = "welcome"; pairing = null }, onRetry = { startPair(link) })
            } ?: run { route = "welcome" }
            "cert-first" -> CertificateScreen(s, firstTime = true, onDone = { route = "home" }, onSkip = { Engine.skipCertificate(); route = "home" }, onBack = null)
            "cert" -> CertificateScreen(s, firstTime = false, onDone = { route = "home" }, onSkip = { route = "home" }, onBack = { route = "home" })
            "settings" -> SettingsScreen(s, onBack = { route = "home" }, onCertificate = { route = "cert" })
            else -> HomeScreen(
                s,
                onToggle = { on -> if (on) actions.turnOn() else actions.turnOff() },
                onSettings = { route = "settings" },
                onCertificate = { route = "cert" },
            )
        }

        if (linkProblem != null) {
            AlertDialog(
                onDismissRequest = { linkProblem = null },
                containerColor = Et.c.surface,
                title = { Text("Can't use that code") },
                text = { Text(linkProblem!!, color = Et.c.muted) },
                confirmButton = { TextButton(onClick = { linkProblem = null }) { Text("OK", color = Et.c.ink) } },
            )
        }
        if (askNotifications) {
            AlertDialog(
                onDismissRequest = { onNotificationsAnswer(false) },
                containerColor = Et.c.surface,
                title = { Text("Show that you're connected?") },
                text = {
                    Text(
                        "While ExtraTunnel is on, it keeps one quiet notification: \"Connected\", how long, and how many AI calls it sealed, with a Disconnect button. Android asks you to allow it.",
                        color = Et.c.muted,
                    )
                },
                confirmButton = { TextButton(onClick = { onNotificationsAnswer(true) }) { Text("Continue", color = Et.c.ink) } },
                dismissButton = { TextButton(onClick = { onNotificationsAnswer(false) }) { Text("Not now", color = Et.c.muted) } },
            )
        }
    }
}
