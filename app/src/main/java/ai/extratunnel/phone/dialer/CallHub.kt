// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.dialer

import ai.extratunnel.phone.R
import ai.extratunnel.phone.cloud.CloudApi
import ai.extratunnel.phone.defaults.Contacts
import ai.extratunnel.phone.guard.CallRules
import ai.extratunnel.phone.guard.Intel
import ai.extratunnel.phone.guard.Phones
import ai.extratunnel.phone.shield.AppScanner
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.Connection
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.util.Log
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class CallUi(
    val id: String,
    val number: String?,
    val e164: String?,
    val name: String?,
    val state: Int,
    val incoming: Boolean,
    val connectedAt: Long,
    val verdict: CallVerdict?,
) {
    val ringing: Boolean get() = state == Call.STATE_RINGING
    val held: Boolean get() = state == Call.STATE_HOLDING
    val active: Boolean get() = state == Call.STATE_ACTIVE
    val title: String get() = name ?: number?.takeIf { it.isNotBlank() } ?: "Hidden number"
}

/** Every live call, for the in-call screen and the notifications. */
object CallHub {
    val calls = MutableStateFlow<List<CallUi>>(emptyList())
    val audio = MutableStateFlow<CallAudioState?>(null)
    /** The screen-sharing app running right now during a call (AnyDesk, TeamViewer...), from the app scanner. */
    val screenShare = MutableStateFlow<String?>(null)
    @Volatile var service: InCallService? = null
    private val live = LinkedHashMap<String, Call>()
    private var watch: Job? = null

    fun idOf(call: Call) = System.identityHashCode(call).toString()

    @Suppress("DEPRECATION")
    fun stateOf(call: Call): Int = if (Build.VERSION.SDK_INT >= 31) call.details.state else call.state

    fun call(id: String): Call? = synchronized(live) { live[id] }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) { refresh(call) }
        override fun onDetailsChanged(call: Call, details: Call.Details) { refresh(call) }
    }

    fun add(c: Context, call: Call) {
        Shield.init(c)
        val id = idOf(call)
        synchronized(live) { live[id] = call }
        call.registerCallback(callback)
        val raw = call.details.handle?.schemeSpecificPart
        val e164 = Phones.e164(c, raw)
        val ui = CallUi(id, raw, e164, Contacts.name(c, raw), stateOf(call), call.details.callDirection == Call.Details.DIRECTION_INCOMING,
            if (stateOf(call) == Call.STATE_ACTIVE) System.currentTimeMillis() else 0L, null)
        calls.update { it + ui }
        Shield.scope.launch { judge(c, call, ui) }
    }

    /** The verdict: CallRules, the contacts and the network's check, plus ExtraTunnel's reports (2.5 s at most) when caller lookup is on. */
    private suspend fun judge(c: Context, call: Call, ui: CallUi) {
        val failed = Build.VERSION.SDK_INT >= 30 && call.details.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED
        val passed = Build.VERSION.SDK_INT >= 30 && call.details.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_PASSED
        val intel = if (ai.extratunnel.phone.guard.CallerLookup.shouldLookUp(Shield.prefs.callerLookup, ui.e164, Shield.demo, isContact = ui.name != null)) withTimeoutOrNull(2500) {
            runCatching { CloudApi().apply { connectTimeoutMs = 1500; readTimeoutMs = 2000 }.number(ui.e164!!) }.getOrNull()
                ?.let { Intel(it.score, it.reports, it.label?.takeIf { l -> l != "unknown" }?.replace("_", " ")?.replaceFirstChar { ch -> ch.uppercase() }) }
        } else null
        if (intel != null && ui.e164 != null) IntelCache.put(c, ui.e164, intel)
        val d = CallRules.decide(ui.e164, Shield.prefs.blockedNumbers, false, failed, intel ?: ui.e164?.let { IntelCache.get(c, it) }, Phones.myCountryCode(c),
            calledBefore = Phones.calledBefore(c, ui.e164))
        val v = CallVerdicts.map(d, ui.name, passed)
        calls.update { l -> l.map { if (it.id == ui.id) it.copy(verdict = v) else it } }
        Log.i("ExtraTunnel", "call judged: ${v.kind} ${v.label}")
        val now = calls.value.firstOrNull { it.id == ui.id } ?: return
        if (now.ringing) CallNotifs.incoming(c, now)
    }

    fun refresh(call: Call) {
        val id = idOf(call)
        val st = stateOf(call)
        calls.update { l -> l.map { if (it.id == id) it.copy(state = st, connectedAt = if (st == Call.STATE_ACTIVE && it.connectedAt == 0L) System.currentTimeMillis() else it.connectedAt) else it } }
        val s = service ?: return
        val ui = calls.value.firstOrNull { it.id == id } ?: return
        if (st == Call.STATE_ACTIVE) { CallNotifs.ongoing(s, ui); startWatch(s) }
        else if (st != Call.STATE_RINGING && st != Call.STATE_DISCONNECTED) CallNotifs.ongoing(s, ui)
    }

    fun remove(c: Context, call: Call) {
        call.unregisterCallback(callback)
        val id = idOf(call)
        synchronized(live) { live.remove(id) }
        calls.update { l -> l.filter { it.id != id } }
        if (calls.value.isEmpty()) { CallNotifs.cancelAll(c); watch?.cancel(); watch = null; screenShare.value = null }
        else calls.value.firstOrNull()?.let { if (it.ringing) CallNotifs.incoming(c, it) else CallNotifs.ongoing(c, it) }
    }

    /** While a call is live, look every 20 seconds for a screen-sharing app in the foreground. */
    private fun startWatch(c: Context) {
        if (watch?.isActive == true) return
        watch = Shield.scope.launch {
            while (calls.value.isNotEmpty()) {
                val running = runCatching { AppScanner.scan(c).apps.firstOrNull { it.remoteControl && it.running }?.label }.getOrNull()
                if (running != null && screenShare.value == null) {
                    Shield.record(ShieldId.CALLS, "flagged", 3, "$running running during a call", "Screen sharing while on a call is how remote-access scams work",
                        subject = calls.value.firstOrNull()?.e164, app = running)
                }
                screenShare.value = running
                delay(20_000)
            }
        }
    }

    // ---- actions ---------------------------------------------------------------------------------------------

    fun answer(id: String) { call(id)?.answer(VideoProfile.STATE_AUDIO_ONLY) }

    fun decline(id: String) { call(id)?.reject(false, null) }

    fun hangup(id: String) { call(id)?.let { if (stateOf(it) == Call.STATE_RINGING) it.reject(false, null) else it.disconnect() } }

    fun toggleHold(id: String) { call(id)?.let { if (stateOf(it) == Call.STATE_HOLDING) it.unhold() else it.hold() } }

    fun dtmf(id: String, ch: Char) { call(id)?.let { it.playDtmfTone(ch); it.stopDtmfTone() } }

    @Suppress("DEPRECATION")
    fun setMuted(on: Boolean) { service?.setMuted(on) }

    @Suppress("DEPRECATION")
    fun setSpeaker(on: Boolean) { service?.setAudioRoute(if (on) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE) }

    /** Rejects the call, blocks the number for calls and texts, and (signed in only) reports it to ExtraTunnel. */
    fun blockAndReport(c: Context, id: String) {
        val ui = calls.value.firstOrNull { it.id == id }
        hangup(id)
        val e164 = ui?.e164 ?: return
        Shield.prefs.blockedNumbers = Shield.prefs.blockedNumbers + e164
        Shield.scope.launch {
            val ok = Shield.prefs.token != null && runCatching { CloudApi(token = { Shield.prefs.token }).reportNumber(e164, "scam") }.isSuccess
            Shield.record(ShieldId.CALLS, "blocked", 3, if (ok) "Blocked and reported $e164" else "Blocked $e164",
                if (ok) "Report sent to ExtraTunnel" else "Blocked on this phone. The report wasn't sent.",
                subject = e164, app = "ExtraTunnel Phone")
        }
    }
}

/** The number intel the cloud gave last time, so recents can show a verdict without asking again. */
object IntelCache {
    private fun p(c: Context) = c.getSharedPreferences("call_intel", Context.MODE_PRIVATE)
    fun put(c: Context, e164: String, i: Intel) { p(c).edit().putString(e164, "${i.score}\t${i.reports}\t${i.label ?: ""}").apply() }
    fun get(c: Context, e164: String): Intel? = p(c).getString(e164, null)?.split('\t')?.takeIf { it.size == 3 }?.let {
        Intel(it[0].toIntOrNull() ?: 0, it[1].toIntOrNull() ?: 0, it[2].ifBlank { null })
    }
}

/** ExtraTunnel Phone's in-call service: Android hands it every call once it is the default phone app. */
class EtInCallService : InCallService() {
    override fun onCallAdded(call: Call) {
        CallHub.service = this
        CallHub.add(this, call)
        val ui = CallHub.calls.value.lastOrNull() ?: return
        if (ui.ringing) CallNotifs.incoming(this, ui)
        else { CallNotifs.ongoing(this, ui); InCallActivity.start(this) }
    }

    override fun onCallRemoved(call: Call) { CallHub.remove(this, call) }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) { CallHub.audio.value = audioState }

    override fun onDestroy() {
        if (CallHub.service === this) CallHub.service = null
        super.onDestroy()
    }
}

object CallNotifs {
    private const val CH_IN = "incoming_calls"
    private const val CH_ON = "ongoing_calls"
    private const val ID = 4401
    const val ACTION_ANSWER = "ai.extratunnel.phone.call.ANSWER"
    const val ACTION_DECLINE = "ai.extratunnel.phone.call.DECLINE"
    const val ACTION_HANGUP = "ai.extratunnel.phone.call.HANGUP"
    const val ACTION_BLOCK = "ai.extratunnel.phone.call.BLOCK"

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    private fun ensure(c: Context) {
        val nm = nm(c)
        if (nm.getNotificationChannel(CH_IN) == null) nm.createNotificationChannel(NotificationChannel(CH_IN, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null) // Android's own ringtone plays; this is the screen.
            description = "The incoming-call screen, with ExtraTunnel's verdict."
        })
        if (nm.getNotificationChannel(CH_ON) == null) nm.createNotificationChannel(NotificationChannel(CH_ON, "Ongoing calls", NotificationManager.IMPORTANCE_LOW))
    }

    private fun act(c: Context, action: String, id: String) = PendingIntent.getBroadcast(
        c, (action + id).hashCode(), Intent(action, null, c, CallActionReceiver::class.java).putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Answer opens the in-call screen itself (Android 12+ blocks activity starts from notification broadcasts). */
    private fun answer(c: Context, id: String) = PendingIntent.getActivity(
        c, (ACTION_ANSWER + id).hashCode(),
        Intent(ACTION_ANSWER, null, c, InCallActivity::class.java).putExtra("id", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun screen(c: Context) = PendingIntent.getActivity(
        c, 11, Intent(c, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun person(ui: CallUi) = Person.Builder().setName(ui.title).setImportant(ui.verdict?.kind == ai.extratunnel.phone.defaults.VerdictKind.VERIFIED).build()

    private fun line(ui: CallUi): String = ui.verdict?.let { v -> if (v.kind == ai.extratunnel.phone.defaults.VerdictKind.VERIFIED) "Verified · ${v.reason}" else "${v.label} · ${v.reason}" } ?: "Checking the number…"

    fun incoming(c: Context, ui: CallUi) {
        ensure(c)
        val b = Notification.Builder(c, CH_IN)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(ui.title)
            .setContentText(line(ui))
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setColor(c.getColor(R.color.accent))
            .setFullScreenIntent(screen(c), true)
            .setContentIntent(screen(c))
        if (Build.VERSION.SDK_INT >= 31) {
            b.setStyle(Notification.CallStyle.forIncomingCall(person(ui), act(c, ACTION_DECLINE, ui.id), answer(c, ui.id)))
            if (ui.e164 != null) b.addAction(Notification.Action.Builder(null, "Block & report", act(c, ACTION_BLOCK, ui.id)).build())
        } else {
            b.addAction(Notification.Action.Builder(null, "Decline", act(c, ACTION_DECLINE, ui.id)).build())
            b.addAction(Notification.Action.Builder(null, "Answer", answer(c, ui.id)).build())
            if (ui.e164 != null) b.addAction(Notification.Action.Builder(null, "Block & report", act(c, ACTION_BLOCK, ui.id)).build())
        }
        runCatching { nm(c).notify(ID, b.build()) }.onFailure { Log.w("ExtraTunnel", "incoming notif", it) }
    }

    fun ongoing(c: Context, ui: CallUi) {
        ensure(c)
        val b = Notification.Builder(c, CH_ON)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(ui.title)
            .setContentText(if (ui.held) "On hold" else line(ui))
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setColor(c.getColor(R.color.accent))
            // Android only posts a CallStyle notification from a foreground service or with a full-screen intent.
            // On this low-importance channel the intent never pops the screen; it only makes the post legal.
            .setFullScreenIntent(screen(c), false)
            .setContentIntent(screen(c))
        if (ui.connectedAt > 0) b.setUsesChronometer(true).setWhen(ui.connectedAt)
        if (Build.VERSION.SDK_INT >= 31) b.setStyle(Notification.CallStyle.forOngoingCall(person(ui), act(c, ACTION_HANGUP, ui.id)))
        else b.addAction(Notification.Action.Builder(null, "Hang up", act(c, ACTION_HANGUP, ui.id)).build())
        runCatching { nm(c).notify(ID, b.build()) }.onFailure { Log.w("ExtraTunnel", "ongoing notif", it) }
    }

    fun cancelAll(c: Context) = runCatching { nm(c).cancel(ID) }
}

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        when (intent.action) {
            CallNotifs.ACTION_ANSWER -> CallHub.answer(id)
            CallNotifs.ACTION_DECLINE -> CallHub.decline(id)
            CallNotifs.ACTION_HANGUP -> CallHub.hangup(id)
            CallNotifs.ACTION_BLOCK -> CallHub.blockAndReport(c, id)
        }
    }
}
