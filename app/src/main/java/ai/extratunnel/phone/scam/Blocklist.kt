// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.scam

import android.content.Context
import android.util.Log
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * The domain blocklists, matched on the domain and every parent ("a.b.evil.com" matches "evil.com").
 *  - phishing: domains copying banks, payments and couriers, bundled. From Phishing.Database
 *    (https://github.com/Phishing-Database/Phishing.Database, MIT License; see NOTICE and
 *    assets/licenses/Phishing.Database-LICENSE.txt). 43,753 domains in this build.
 *  - intel: the ExtraTunnel Cloud feed (/v1/intel/domains: phishing, malware and scam domains from MIT and
 *    Unlicense sources, listed in cloud/INTEL_SOURCES.md), downloaded by [ai.extratunnel.phone.work.IntelWorker].
 *  - trackers: only the tracker entries of that same feed (FadeMind add.2o7Net and AdGuard cname-trackers, both
 *    MIT). No tracker list is bundled: the one shipped before 1.3.2 came from StevenBlack's unified hosts file,
 *    which merges lists whose licences don't allow commercial use, so it was removed.
 *  - test: three extratunnel.ai test names that are always blocked, to show the shield working.
 * Each list is a sorted array searched by binary search, which is far smaller than a HashSet.
 */
object Blocklist {
    const val TRACKERS = "trackers"
    const val PHISHING = "phishing"
    const val INTEL = "intel"
    const val TEST = "test"

    private class Lists(val byCategory: Map<String, Array<String>>)

    @Volatile private var lists: Lists? = null
    @Volatile var enabled: Set<String> = setOf(TRACKERS, PHISHING, INTEL, TEST)

    val loaded: Boolean get() = lists != null

    fun size(category: String): Int = lists?.byCategory?.get(category)?.size ?: 0

    val total: Int get() = lists?.byCategory?.values?.sumOf { it.size } ?: 0

    fun intelFile(context: Context) = File(context.filesDir, "intel-domains.txt")

    /** The tracker part of the intel feed, kept apart so trackers are counted and switched separately. */
    fun intelTrackersFile(context: Context) = File(context.filesDir, "intel-trackers.txt")

    /** Phishing, scam and malware domains on the lists (what "threats" means in the app). Trackers are not threats. */
    val threats: Int get() = size(PHISHING) + size(INTEL)

    @Synchronized
    fun load(context: Context, force: Boolean = false) {
        if (lists != null && !force) return
        val t0 = System.currentTimeMillis()
        val am = context.assets
        // The build unpacks "x.txt.gz" assets into "x.txt", so read the plain name first and the gzip one as a fallback.
        fun gz(name: String): Array<String> = runCatching {
            am.open("blocklists/${name.removeSuffix(".gz")}").bufferedReader().useLines { clean(it) }
        }.recoverCatching {
            GZIPInputStream(am.open("blocklists/$name")).bufferedReader().useLines { clean(it) }
        }.getOrElse { Log.w("ExtraTunnel", "blocklist $name missing: ${it.javaClass.simpleName}"); emptyArray() }
        val test = runCatching { am.open("blocklists/extratunnel.txt").bufferedReader().useLines { clean(it) } }.getOrDefault(emptyArray())
        fun file(f: File) = runCatching { f.takeIf { it.exists() }?.bufferedReader()?.useLines { clean(it) } }.getOrNull() ?: emptyArray()
        lists = Lists(mapOf(TRACKERS to file(intelTrackersFile(context)), PHISHING to gz("phishing.txt.gz"), INTEL to file(intelFile(context)), TEST to test))
        Log.i("ExtraTunnel", "blocklists loaded: $total domains in ${System.currentTimeMillis() - t0} ms")
    }

    private fun clean(lines: Sequence<String>): Array<String> = lines.map { it.trim().lowercase() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains('.') }
        .toSortedSet().toTypedArray()

    /** The category that blocks [host], or null. */
    fun match(host: String): String? {
        val l = lists ?: return null
        var h = host.lowercase().trimEnd('.')
        while (true) {
            for ((cat, arr) in l.byCategory) {
                if (cat !in enabled) continue
                if (java.util.Arrays.binarySearch(arr, h) >= 0) return cat
            }
            val dot = h.indexOf('.')
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) return null // stop at the registrable part
            h = h.substring(dot + 1)
        }
    }

    /** Like [match], but only in [categories] (the browser blocks trackers on sub-requests and phishing on pages). */
    fun matchIn(host: String, categories: Set<String>): String? {
        val l = lists ?: return null
        var h = host.lowercase().trimEnd('.')
        while (true) {
            for (cat in categories) {
                if (cat !in enabled) continue
                val arr = l.byCategory[cat] ?: continue
                if (java.util.Arrays.binarySearch(arr, h) >= 0) return cat
            }
            val dot = h.indexOf('.')
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) return null
            h = h.substring(dot + 1)
        }
    }

    fun label(category: String): String = when (category) {
        TRACKERS -> "tracker"
        PHISHING -> "phishing"
        INTEL -> "threat list"
        TEST -> "test"
        else -> category
    }
}
