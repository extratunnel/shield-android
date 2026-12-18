// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import ai.extratunnel.phone.MainActivity
import ai.extratunnel.phone.R
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** The shields' own notifications: a scam text, a screened call, a new device on the Wi-Fi. */
object Alerts {
    private const val CHANNEL = "alerts"
    private const val CALLS = "calls"

    private fun ensure(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Scam alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "A scam text or notification, a risky link, or a new device on your Wi-Fi."
            })
        }
        if (nm.getNotificationChannel(CALLS) == null) {
            nm.createNotificationChannel(NotificationChannel(CALLS, "Screened calls", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Calls ExtraTunnel blocked, silenced or labelled."
            })
        }
    }

    private fun open(c: Context, shield: ShieldId): PendingIntent = PendingIntent.getActivity(
        c, shield.ordinal + 100,
        Intent(c, MainActivity::class.java).putExtra("shield", shield.key).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun post(c: Context, channel: String, id: Int, title: String, text: String, shield: ShieldId) {
        ensure(c)
        val n = Notification.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_stat_tunnel)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setColor(c.getColor(R.color.accent))
            .setAutoCancel(true)
            .setContentIntent(open(c, shield))
            .build()
        runCatching { c.getSystemService(NotificationManager::class.java).notify(id, n) }
    }

    fun scam(c: Context, from: String, verdict: String, reasons: List<String>, shield: ShieldId) =
        post(c, CHANNEL, (from + reasons).hashCode(), "$verdict · $from", reasons.take(3).joinToString(" · "), shield)

    fun call(c: Context, number: String, what: String, why: String) =
        post(c, CALLS, number.hashCode(), "$what · $number", why, ShieldId.CALLS)

    fun newDevice(c: Context, ssid: String?, ip: String, kind: String?) =
        post(c, CHANNEL, ip.hashCode(), "New device on ${ssid ?: "your Wi-Fi"}", "$ip${kind?.let { " · $it" } ?: ""}. Tap to review.", ShieldId.WIFI)
}
