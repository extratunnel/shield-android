// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.guard

import ai.extratunnel.phone.scam.Blocklist
import ai.extratunnel.phone.scam.Risk
import ai.extratunnel.phone.scam.ScamRules
import ai.extratunnel.phone.scam.TextVerdict
import ai.extratunnel.phone.shield.Alerts
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import android.app.Notification
import android.os.Bundle
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/**
 * The message and notification guard. With notification access it reads the text of each new notification on
 * the phone (never stores it), runs the scam rules and the blocklists on it, and raises an alert when a text,
 * chat or email looks like a scam. SMS comes through the messaging app's notification, so no SMS permission.
 */
class NotifGuard : NotificationListenerService() {
    private val seen = ConcurrentHashMap<String, Long>()

    override fun onListenerConnected() {
        Shield.init(this)
        Shield.refreshPerms()
    }

    override fun onListenerDisconnected() {
        runCatching { Shield.refreshPerms() }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Shield.init(this)
        val pkg = sbn.packageName
        if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val text = textOf(n.extras)
        if (text.isBlank()) return
        val key = sbn.key + "|" + text.hashCode()
        val now = System.currentTimeMillis()
        if ((seen[key] ?: 0L) > now - 60_000) return
        seen[key] = now
        if (seen.size > 500) seen.entries.removeIf { it.value < now - 600_000 }

        val isSms = pkg == runCatching { Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull() || pkg in messagingApps
        val shield = if (isSms) ShieldId.MESSAGES else ShieldId.NOTIFS
        val p = Shield.prefs
        if (isSms && !p.messagesOn) return
        if (!isSms && !p.notifsOn) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.take(60) ?: appLabel(pkg)
        val v = check(text)
        p.bump(if (isSms) "msg_scanned" else "notif_scanned")
        if (v.urls.isNotEmpty()) p.bump("links_checked", v.urls.size)
        Log.i("ExtraTunnel", "scanned ${shield.key} from $pkg: ${v.risk} ${v.score}")
        if (v.risk == Risk.SAFE) return
        p.bump(if (isSms) "msg_flagged" else "notif_flagged")
        val verdict = if (v.risk == Risk.SCAM) "Likely scam" else "Be careful"
        Shield.record(shield, if (v.risk == Risk.SCAM) "blocked" else "flagged", if (v.risk == Risk.SCAM) 3 else 2,
            "$verdict from $title", v.reasons.take(3).joinToString(" · "), subject = v.urls.firstOrNull()?.host, app = appLabel(pkg))
        Alerts.scam(this, title, verdict, v.reasons, shield)
        if (v.risk == Risk.SCAM && p.hideScams) runCatching { cancelNotification(sbn.key) }
    }

    private fun appLabel(pkg: String) = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)

    companion object {
        val messagingApps = setOf(
            "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "com.whatsapp",
            "com.whatsapp.w4b", "org.telegram.messenger", "org.thoughtcrime.securesms", "com.truecaller", "com.facebook.orca",
            "com.oneplus.mms", "com.miui.smsextra", "com.android.messaging",
        )

        fun textOf(e: Bundle): String {
            val parts = mutableListOf<String>()
            e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.let { parts += it.toString() }
                ?: e.getCharSequence(Notification.EXTRA_TEXT)?.let { parts += it.toString() }
            e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { parts += it.toString() }
            @Suppress("DEPRECATION")
            e.getParcelableArray(Notification.EXTRA_MESSAGES)?.forEach { m -> (m as? Bundle)?.getCharSequence("text")?.let { parts += it.toString() } }
            return parts.distinct().joinToString("\n").take(4000)
        }

        /** The scam rules with this phone's blocklists and the domains it has met before. */
        fun check(text: String): TextVerdict {
            val seenSet = Shield.prefs.seenDomains
            val v = ScamRules.scanText(text, blocked = { Blocklist.match(it)?.let(Blocklist::label) }, seenBefore = { it in seenSet })
            val regs = v.urls.map { ScamRules.registrable(it.host) }.filter { it.isNotBlank() }
            if (regs.isNotEmpty()) Shield.prefs.seenDomains = seenSet + regs
            return v
        }
    }
}
