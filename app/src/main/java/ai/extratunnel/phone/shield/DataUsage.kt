// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import java.time.LocalDate
import java.time.ZoneId

data class AppUsage(val uid: Int, val pkg: String, val label: String, val wifi: Long, val mobile: Long) {
    val total: Long get() = wifi + mobile
}

data class DayUsage(val day: LocalDate, val pkg: String, val label: String, val wifi: Long, val mobile: Long)

/** Data used per app, from Android's own counters (NetworkStatsManager). Needs usage access. */
object DataUsage {
    fun perApp(context: Context, days: Int = 7): List<AppUsage> {
        val nsm = context.getSystemService(NetworkStatsManager::class.java)
        val end = System.currentTimeMillis()
        val start = end - days * 86_400_000L
        val wifi = sum(nsm, ConnectivityManager.TYPE_WIFI, start, end)
        val mobile = sum(nsm, ConnectivityManager.TYPE_MOBILE, start, end)
        val pm = context.packageManager
        return (wifi.keys + mobile.keys).map { uid ->
            val (pkg, label) = nameOf(pm, uid)
            AppUsage(uid, pkg, label, wifi[uid] ?: 0, mobile[uid] ?: 0)
        }.filter { it.total > 0 }.sortedByDescending { it.total }
    }

    fun daily(context: Context, days: Int = 7, top: Int = 8): List<DayUsage> {
        val nsm = context.getSystemService(NetworkStatsManager::class.java)
        val pm = context.packageManager
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        return (days - 1 downTo 0).flatMap { back ->
            val d = today.minusDays(back.toLong())
            val s = d.atStartOfDay(zone).toInstant().toEpochMilli()
            val e = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val w = sum(nsm, ConnectivityManager.TYPE_WIFI, s, e)
            val m = sum(nsm, ConnectivityManager.TYPE_MOBILE, s, e)
            (w.keys + m.keys).map { uid -> val (pkg, label) = nameOf(pm, uid); DayUsage(d, pkg, label, w[uid] ?: 0, m[uid] ?: 0) }
                .sortedByDescending { it.wifi + it.mobile }.take(top)
        }
    }

    private fun sum(nsm: NetworkStatsManager, type: Int, start: Long, end: Long): Map<Int, Long> {
        val out = mutableMapOf<Int, Long>()
        runCatching {
            val stats = nsm.querySummary(type, null, start, end)
            val b = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(b)
                out[b.uid] = (out[b.uid] ?: 0) + b.rxBytes + b.txBytes
            }
            stats.close()
        }
        return out
    }

    private fun nameOf(pm: android.content.pm.PackageManager, uid: Int): Pair<String, String> = when (uid) {
        android.app.usage.NetworkStats.Bucket.UID_REMOVED -> "removed" to "Removed apps"
        android.app.usage.NetworkStats.Bucket.UID_TETHERING -> "tethering" to "Hotspot & tethering"
        1000 -> "android" to "Android system"
        0 -> "root" to "System (kernel)"
        else -> {
            val pkg = pm.getPackagesForUid(uid)?.firstOrNull()
            if (pkg == null) "uid:$uid" to "App $uid"
            else pkg to runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
        }
    }
}
