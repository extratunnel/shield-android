// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.core

import java.text.NumberFormat
import java.util.Locale

/** Words and numbers as every ExtraTunnel surface writes them (app/PHONES.md, "Look and feel"). */
object Format {
    /** Running time: `mm:ss` under an hour, `h:mm:ss` after. 252 -> "04:12", 3852 -> "1:04:12". */
    fun elapsed(totalSeconds: Long): String {
        val s = if (totalSeconds < 0) 0 else totalSeconds
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h == 0L) String.format(Locale.US, "%02d:%02d", m, sec)
        else String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
    }

    fun number(n: Long): String = NumberFormat.getIntegerInstance(Locale.US).format(n)

    /** count(12, "request", "requests") -> "12 requests"; count(1, ...) -> "1 request". */
    fun count(n: Long, one: String, many: String): String = number(n) + " " + (if (n == 1L) one else many)

    fun sealed(n: Long) = count(n, "request sealed", "requests sealed")
    fun kept(n: Long) = count(n, "detail kept", "details kept")
    fun blocked(n: Long) = count(n, "blocked", "blocked")

    /** "12 requests sealed · 40 details kept": the line under the notification title. */
    fun notificationLine(requests: Long, kept: Long): String = sealed(requests) + " · " + kept(kept)

    /** How long ago, short: "now", "12s", "4m", "2h", "3d". */
    fun ago(ts: Long, now: Long): String {
        val d = now - ts
        return when {
            d < 5 -> "now"
            d < 60 -> "${d}s"
            d < 3600 -> "${d / 60}m"
            d < 86400 -> "${d / 3600}h"
            else -> "${d / 86400}d"
        }
    }
}

/**
 * The connection timer, corrected for a phone whose clock is wrong: at fetch time the elapsed seconds are the
 * computer's `now - since`; after that the phone counts on its own monotonic clock.
 */
data class ConnectedClock(val elapsedAtFetch: Long, val fetchedAtMonoMs: Long) {
    fun elapsedAt(monoMs: Long): Long = elapsedAtFetch + ((monoMs - fetchedAtMonoMs) / 1000).coerceAtLeast(0)

    /** The wall-clock moment the session started, by this phone's clock: for Notification.setWhen. */
    fun startedAtWallMs(wallNowMs: Long, monoNowMs: Long): Long =
        wallNowMs - elapsedAtFetch * 1000 - (monoNowMs - fetchedAtMonoMs).coerceAtLeast(0)

    companion object {
        fun from(since: Long, now: Long, fetchedAtMonoMs: Long) = ConnectedClock((now - since).coerceAtLeast(0), fetchedAtMonoMs)
    }
}
