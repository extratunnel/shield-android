// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.dialer

import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.defaults.Avatar
import ai.extratunnel.phone.defaults.D
import ai.extratunnel.phone.defaults.DSans
import ai.extratunnel.phone.defaults.DefaultsTheme
import ai.extratunnel.phone.defaults.Glyphs
import ai.extratunnel.phone.defaults.VerdictChip
import ai.extratunnel.phone.defaults.VerdictKind
import ai.extratunnel.phone.defaults.clock
import ai.extratunnel.phone.shield.Shield
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.telecom.CallAudioState
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** The in-call screen: who is calling, ExtraTunnel's verdict, and the call controls. Shows over the lock screen. */
class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Engine.init(this)
        Shield.init(this)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        handle(intent)
        setContent { DefaultsTheme(forceDark = true) { InCallScreen(onDone = { finishAndRemoveTask() }) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        if (i?.action == CallNotifs.ACTION_ANSWER) i.getStringExtra("id")?.let { CallHub.answer(it) }
    }

    companion object {
        fun start(c: Context) {
            runCatching { c.startActivity(Intent(c, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)) }
        }
    }
}

private val Black = Color(0xFF0A0A0A)
private val Card = Color.White.copy(alpha = .08f)

@Composable
fun InCallScreen(onDone: () -> Unit) {
    val calls by CallHub.calls.collectAsState()
    val audio by CallHub.audio.collectAsState()
    val share by CallHub.screenShare.collectAsState()
    var seenCall by remember { mutableStateOf(false) }
    LaunchedEffect(calls.isEmpty()) {
        if (calls.isNotEmpty()) seenCall = true
        else { delay(if (seenCall) 900 else 2500); if (CallHub.calls.value.isEmpty()) onDone() }
    }
    val ui = calls.firstOrNull { it.ringing } ?: calls.firstOrNull { it.active } ?: calls.firstOrNull()
    var keypad by remember { mutableStateOf(false) }
    var digits by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    val orange = D.c.orange

    Column(Modifier.fillMaxSize().background(Black).systemBarsPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(20.dp))
        if (ui == null) {
            Spacer(Modifier.weight(1f))
            Text("Call ended", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.weight(1f))
            return@Column
        }
        val v = ui.verdict
        if (v != null) VerdictChip(v.kind, v.label, onDark = true) else VerdictChip(VerdictKind.UNKNOWN, "Checking…", onDark = true)
        Spacer(Modifier.height(28.dp))
        Avatar(ui.name, size = 96.dp, scam = v?.kind == VerdictKind.SCAM, dark = true)
        Spacer(Modifier.height(18.dp))
        Text(ui.title, color = Color.White, fontFamily = DSans, fontWeight = FontWeight.Medium, fontSize = 30.sp, letterSpacing = (-0.8).sp, textAlign = TextAlign.Center, maxLines = 2)
        if (ui.name != null && ui.number != null) Text(ui.number, color = Color.White.copy(alpha = .6f), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(6.dp))
        val status = when {
            ui.ringing -> "Incoming call"
            ui.held -> "On hold"
            ui.active && ui.connectedAt > 0 -> clock((now - ui.connectedAt) / 1000)
            else -> "Calling…"
        }
        Text(status, color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.bodyMedium)
        if (v != null && v.kind != VerdictKind.VERIFIED) Text(v.reason, color = if (v.kind == VerdictKind.SCAM) orange else Color.White.copy(alpha = .5f),
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))

        Spacer(Modifier.height(20.dp))
        if (share != null) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(orange).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyphs.Alert, null, tint = Color.White, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("$share is running", color = Color.White, style = MaterialTheme.typography.titleSmall)
                    Text("Someone may be watching your screen. Hang up, then close it.", color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (v?.caution != false) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Glyphs.Shield, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text("Real banks don't ask for codes or screen sharing.", color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(Modifier.weight(1f))
        if (ui.ringing) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                BigRound(Glyphs.CallEnd, "Decline", orange, Color.White) { CallHub.decline(ui.id) }
                BigRound(Glyphs.Handset, "Answer", Color.White, Black) { CallHub.answer(ui.id) }
            }
            Spacer(Modifier.height(8.dp))
            BlockReport(ui)
        } else if (keypad) {
            Text(digits, color = Color.White, fontSize = 28.sp, fontFamily = DSans, modifier = Modifier.heightIn(min = 40.dp))
            DtmfPad { ch -> digits += ch; CallHub.dtmf(ui.id, ch) }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Toggle(Glyphs.Dialpad, "Hide", true) { keypad = false }
                BigRound(Glyphs.CallEnd, "End", orange, Color.White) { CallHub.hangup(ui.id) }
                Spacer(Modifier.size(64.dp))
            }
        } else {
            val muted = audio?.isMuted == true
            val speaker = audio?.route == CallAudioState.ROUTE_SPEAKER
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Toggle(if (muted) Glyphs.MicOff else Glyphs.Mic, "Mute", muted) { CallHub.setMuted(!muted) }
                Toggle(Glyphs.Volume, "Speaker", speaker) { CallHub.setSpeaker(!speaker) }
                Toggle(Glyphs.Dialpad, "Keypad", false) { keypad = true }
                Toggle(Glyphs.Pause, if (ui.held) "Resume" else "Hold", ui.held) { CallHub.toggleHold(ui.id) }
            }
            Spacer(Modifier.height(28.dp))
            BigRound(Glyphs.CallEnd, "End call", orange, Color.White) { CallHub.hangup(ui.id) }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun BlockReport(ui: CallUi) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    if (ui.e164 == null) return
    TextButton({ CallHub.blockAndReport(ctx, ui.id) }, Modifier.heightIn(min = 48.dp)) {
        Icon(Glyphs.Block, null, tint = Color.White.copy(alpha = .8f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Block & report", color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun BigRound(icon: ImageVector, label: String, bg: Color, fg: Color, size: Dp = 76.dp, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size).clip(CircleShape).background(bg).clickable(role = Role.Button, onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = fg, modifier = Modifier.size(32.dp))
        }
        Text(label, color = Color.White.copy(alpha = .75f), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Toggle(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(if (on) Color.White else Card).clickable(role = Role.Switch, onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = if (on) Black else Color.White, modifier = Modifier.size(26.dp)) }
        Text(label, color = Color.White.copy(alpha = .75f), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun DtmfPad(onKey: (Char) -> Unit) {
    val keys = listOf("123", "456", "789", "*0#")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in keys) Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            for (k in row) Box(Modifier.size(68.dp).clip(CircleShape).background(Card).clickable { onKey(k) }, contentAlignment = Alignment.Center) {
                Text(k.toString(), color = Color.White, fontSize = 28.sp, fontFamily = DSans)
            }
        }
    }
}
