// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.sms

import ai.extratunnel.phone.R
import ai.extratunnel.phone.cloud.CloudApi
import ai.extratunnel.phone.defaults.Contacts
import ai.extratunnel.phone.guard.Phones
import ai.extratunnel.phone.scam.Blocklist
import ai.extratunnel.phone.scam.Risk
import ai.extratunnel.phone.scam.ScamRules
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SmsMessage as PduMessage
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Bumped whenever a text arrives or changes, so open screens reload. */
object SmsEvents {
    val changed = MutableStateFlow(0L)
    fun bump() { changed.value = System.nanoTime() }
}

/** A text arrived: store it (the default app must), check it, file it, tell the person. */
object SmsInbox {
    fun receive(c: Context, address: String, body: String, sent: Long, subId: Int) {
        Shield.init(c)
        Blocklist.load(c) // a cold start: the lists must be in memory before the text is judged
        val uri = SmsRepo.insertIncoming(c, address, body, sent, subId)
        val id = uri?.lastPathSegment?.toLongOrNull() ?: -1L
        val seen = Shield.prefs.seenDomains
        val v = SmsClassifier.classify(
            body, address, Contacts.name(c, address) != null,
            blocked = { h -> Blocklist.matchIn(h, SmsRepo.PAGE_LISTS)?.let(Blocklist::label) },
            seenBefore = { it in seen },
            trustedSender = SmsRepo.key(c, address) in SmsRepo.trusted(c),
            blockedSender = SmsRepo.isBlockedSender(c, address),
        )
        val regs = v.urls.map { ScamRules.registrable(it.host) }.filter { it.contains('.') }
        if (regs.isNotEmpty()) Shield.prefs.seenDomains = seen + regs
        if (id > 0) SmsRepo.remember(c, id, v)
        SmsRepo.forget()
        val p = Shield.prefs
        p.bump("msg_scanned")
        if (v.urls.isNotEmpty()) p.bump("links_checked", v.urls.size)
        val who = Contacts.name(c, address) ?: address
        if (v.risk != Risk.SAFE) {
            p.bump("msg_flagged")
            val scam = v.risk == Risk.SCAM
            Shield.record(ShieldId.MESSAGES, if (scam) "blocked" else "flagged", if (scam) 3 else 2,
                (if (scam) "Blocked scam text from " else "Careful: text from ") + who, v.why, subject = v.urls.firstOrNull()?.host ?: address, app = "ExtraTunnel Messages")
        }
        Log.i("ExtraTunnel", "sms checked: ${v.risk} ${v.score} -> ${v.folder}")
        val tid = SmsRepo.threadFor(c, address)
        SmsNotifier.incoming(c, tid, address, who, body, v)
        SmsEvents.bump()
    }
}

/** SMS_DELIVER: only the default messages app gets it, and it must write the text to the provider itself. */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull()?.filterNotNull() ?: return
        if (parts.isEmpty()) return
        val subId = intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", intent.getIntExtra("subscription", -1))
        val pending = goAsync()
        Shield.init(c)
        Shield.scope.launch {
            try {
                parts.groupBy { it.displayOriginatingAddress ?: it.originatingAddress ?: "Unknown" }.forEach { (addr, ps) ->
                    SmsInbox.receive(c, addr, ps.joinToString("") { it.displayMessageBody ?: "" }, ps.first().timestampMillis, subId)
                }
            } finally { pending.finish() }
        }
    }
}

object SmsSender {
    const val ACTION_SENT = "ai.extratunnel.phone.sms.SENT"
    const val ACTION_DELIVERED = "ai.extratunnel.phone.sms.DELIVERED"

    @Suppress("DEPRECATION")
    private fun manager(c: Context): SmsManager = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java) else SmsManager.getDefault()

    /** Writes the text to the outbox, sends it, and moves it to Sent or Failed when the radio answers. */
    fun send(c: Context, address: String, body: String): Uri? {
        if (body.isBlank() || address.isBlank()) return null
        val uri = SmsRepo.insertOutgoing(c, address, body)
        val sm = manager(c)
        val parts = sm.divideMessage(body)
        fun pi(action: String, n: Int) = PendingIntent.getBroadcast(
            c, (uri?.hashCode() ?: 0) * 31 + n + action.hashCode(),
            Intent(action, uri, c, SmsStatusReceiver::class.java).putExtra("last", n == parts.size - 1),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val sent = ArrayList((0 until parts.size).map { pi(ACTION_SENT, it) })
        val delivered = ArrayList((0 until parts.size).map { pi(ACTION_DELIVERED, it) })
        runCatching { sm.sendMultipartTextMessage(address, null, parts, sent, delivered) }
            .onFailure { Log.w("ExtraTunnel", "sms send", it); uri?.let { u -> SmsRepo.setType(c, u, Telephony.Sms.MESSAGE_TYPE_FAILED) } }
        SmsEvents.bump()
        return uri
    }
}

/** Sent and delivery reports for the texts we send. */
class SmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val uri = intent.data ?: return
        when (intent.action) {
            SmsSender.ACTION_SENT -> {
                if (resultCode == Activity.RESULT_OK) {
                    if (intent.getBooleanExtra("last", true)) { SmsRepo.setType(c, uri, Telephony.Sms.MESSAGE_TYPE_SENT); SmsRepo.setStatus(c, uri, Telephony.Sms.STATUS_NONE) }
                } else SmsRepo.setType(c, uri, Telephony.Sms.MESSAGE_TYPE_FAILED)
            }
            SmsSender.ACTION_DELIVERED -> {
                val pdu = intent.getByteArrayExtra("pdu")
                val status = pdu?.let { runCatching { PduMessage.createFromPdu(it, intent.getStringExtra("format")).status }.getOrNull() }
                SmsRepo.setStatus(c, uri, if (status == null || status < 0x20) Telephony.Sms.STATUS_COMPLETE else Telephony.Sms.STATUS_FAILED)
            }
        }
        SmsEvents.bump()
    }
}

/** Reply and mark-read from the notification. */
class SmsActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val tid = intent.getLongExtra(SmsNotifier.EXTRA_THREAD, -1)
        val address = intent.getStringExtra(SmsNotifier.EXTRA_ADDRESS) ?: return
        val pending = goAsync()
        Shield.init(c)
        Shield.scope.launch {
            try {
                when (intent.action) {
                    SmsNotifier.ACTION_REPLY -> {
                        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(SmsNotifier.KEY_REPLY)?.toString()
                        if (!text.isNullOrBlank()) SmsSender.send(c, address, text)
                        SmsRepo.markRead(c, tid)
                        SmsNotifier.cancel(c, tid)
                    }
                    SmsNotifier.ACTION_READ -> { SmsRepo.markRead(c, tid); SmsNotifier.cancel(c, tid) }
                    SmsNotifier.ACTION_REPORT -> SmsActions.report(c, address)
                }
                SmsEvents.bump()
            } finally { pending.finish() }
        }
    }
}

object SmsActions {
    /**
     * Blocks the sender on this phone and, when signed in, sends its number to ExtraTunnel Cloud's scam reports.
     * Nothing is queued: a report that fails is not sent later.
     */
    fun report(c: Context, address: String): Boolean {
        Shield.init(c)
        val e164 = SmsRepo.key(c, address)
        SmsRepo.blockSender(c, address)
        val ok = Shield.prefs.token != null && runCatching { CloudApi(token = { Shield.prefs.token }).reportNumber(e164, "scam") }
            .onFailure { Log.w("ExtraTunnel", "report failed: ${it.javaClass.simpleName}") }.isSuccess
        Shield.record(ShieldId.MESSAGES, "blocked", 3, if (ok) "Reported scam sender $address" else "Blocked scam sender $address",
            if (ok) "Report sent to ExtraTunnel and blocked" else "Blocked on this phone. The report wasn't sent.",
            subject = e164, app = "ExtraTunnel Messages")
        return ok
    }
}

/** "Respond via message" from the incoming-call screen. */
class RespondService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val to = intent?.data?.schemeSpecificPart?.substringBefore('?')?.split(',', ';')?.firstOrNull { it.isNotBlank() }
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        if (intent?.action == "android.intent.action.RESPOND_VIA_MESSAGE" && to != null && !text.isNullOrBlank()) {
            Shield.init(this)
            SmsSender.send(this, Uri.decode(to), text)
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}

/**
 * WAP_PUSH_DELIVER: an MMS is waiting on the carrier's server. We store its notification in the provider (so it
 * is not lost and any messages app can fetch it later) and say plainly that this app can't download pictures yet.
 */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        val data = intent.getByteArrayExtra("data") ?: return
        val n = WapPdu.parseNotification(WapPdu.mmsHeaders(data))
        val from = n?.from ?: "Unknown sender"
        Shield.init(c)
        if (n?.contentLocation != null) runCatching {
            val tid = SmsRepo.threadFor(c, from)
            val now = System.currentTimeMillis() / 1000
            val uri = c.contentResolver.insert(Telephony.Mms.Inbox.CONTENT_URI, ContentValues().apply {
                put(Telephony.Mms.THREAD_ID, tid)
                put(Telephony.Mms.DATE, now)
                put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_INBOX)
                put(Telephony.Mms.READ, 0)
                put(Telephony.Mms.SEEN, 0)
                put(Telephony.Mms.MESSAGE_TYPE, 130)
                put(Telephony.Mms.MMS_VERSION, 0x12)
                put(Telephony.Mms.CONTENT_LOCATION, n.contentLocation)
                n.transactionId?.let { put(Telephony.Mms.TRANSACTION_ID, it) }
                n.size?.let { put(Telephony.Mms.MESSAGE_SIZE, it) }
                n.expirySeconds?.let { put(Telephony.Mms.EXPIRY, if (n.expiryAbsolute) it else now + it) }
                put(Telephony.Mms.MESSAGE_CLASS, "personal")
            })
            val id = uri?.lastPathSegment
            if (id != null) c.contentResolver.insert(Uri.parse("content://mms/$id/addr"), ContentValues().apply {
                put("address", from); put("type", 137); put("charset", 106); put("msg_id", id)
            })
        }.onFailure { Log.w("ExtraTunnel", "mms store", it) }
        SmsNotifier.mms(c, Contacts.name(c, from) ?: from)
        SmsEvents.bump()
    }
}

object SmsNotifier {
    private const val CH = "sms"
    private const val CH_BLOCKED = "sms_blocked"
    const val ACTION_REPLY = "ai.extratunnel.phone.sms.REPLY"
    const val ACTION_READ = "ai.extratunnel.phone.sms.READ"
    const val ACTION_REPORT = "ai.extratunnel.phone.sms.REPORT"
    const val EXTRA_THREAD = "thread_id"
    const val EXTRA_ADDRESS = "address"
    const val KEY_REPLY = "reply"

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    private fun ensure(c: Context) {
        val nm = nm(c)
        if (nm.getNotificationChannel(CH) == null) nm.createNotificationChannel(NotificationChannel(CH, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "New texts."
        })
        if (nm.getNotificationChannel(CH_BLOCKED) == null) nm.createNotificationChannel(NotificationChannel(CH_BLOCKED, "Blocked texts", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Scam texts ExtraTunnel moved to Blocked."
        })
    }

    private fun open(c: Context, tid: Long, address: String) = PendingIntent.getActivity(
        c, tid.toInt(), Intent(c, SmsActivity::class.java).putExtra(EXTRA_THREAD, tid).putExtra(EXTRA_ADDRESS, address)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(c: Context, action: String, tid: Long, address: String, mutable: Boolean = false) = PendingIntent.getBroadcast(
        c, (action + tid).hashCode(),
        Intent(action, null, c, SmsActionReceiver::class.java).putExtra(EXTRA_THREAD, tid).putExtra(EXTRA_ADDRESS, address),
        (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE) or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun incoming(c: Context, tid: Long, address: String, who: String, body: String, v: SmsVerdict) {
        ensure(c)
        val color = c.getColor(R.color.accent)
        val n = if (v.folder == SmsFolder.BLOCKED) {
            Notification.Builder(c, CH_BLOCKED)
                .setSmallIcon(R.drawable.ic_stat_sms)
                .setContentTitle("Likely scam blocked · $who")
                .setContentText(v.why)
                .setStyle(Notification.BigTextStyle().bigText(v.why + "\nMoved to Blocked. Links are off."))
                .setColor(color)
                .setAutoCancel(true)
                .setContentIntent(open(c, tid, address))
                .addAction(Notification.Action.Builder(null, "Report scam", action(c, ACTION_REPORT, tid, address)).build())
                .build()
        } else {
            val me = Person.Builder().setName("You").build()
            val them = Person.Builder().setName(who).setKey(address).build()
            val style = Notification.MessagingStyle(me).addMessage(body, System.currentTimeMillis(), them)
            val reply = Notification.Action.Builder(null, "Reply", action(c, ACTION_REPLY, tid, address, mutable = true))
                .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build())
                .setSemanticAction(Notification.Action.SEMANTIC_ACTION_REPLY).setAllowGeneratedReplies(true).build()
            val read = Notification.Action.Builder(null, "Mark as read", action(c, ACTION_READ, tid, address))
                .setSemanticAction(Notification.Action.SEMANTIC_ACTION_MARK_AS_READ).build()
            Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.ic_stat_sms)
                .setStyle(style)
                .setColor(color)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(open(c, tid, address))
                .apply {
                    if (v.otp != null) setSubText("Don't share this code")
                    else if (v.risk == Risk.SUSPICIOUS) setSubText("Be careful: " + v.reasons.firstOrNull().orEmpty())
                }
                .addAction(reply).addAction(read)
                .build()
        }
        runCatching { nm(c).notify(tag(tid), 1, n) }
    }

    fun mms(c: Context, who: String) {
        ensure(c)
        val n = Notification.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_stat_sms)
            .setContentTitle("MMS received · $who")
            .setContentText("Open it in your previous messages app.")
            .setStyle(Notification.BigTextStyle().bigText("ExtraTunnel Messages can't download picture messages yet. It saved this one, so your previous messages app can fetch it: open it there."))
            .setColor(c.getColor(R.color.accent))
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(c, 7, Intent(c, SmsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))
            .build()
        runCatching { nm(c).notify("mms", who.hashCode(), n) }
    }

    private fun tag(tid: Long) = "sms:$tid"

    fun cancel(c: Context, tid: Long) = runCatching { nm(c).cancel(tag(tid), 1) }
}
