// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ai

import ai.extratunnel.phone.data.AiCallDao
import ai.extratunnel.phone.data.AiCallRow
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import android.util.Log
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * The AI monitor. The DNS shield hands every lookup to [onLookup]; the ones that match [AiServices] are written to
 * the ai_calls table with the app that asked (found from the lookup's owner uid). What this can and can't see: which
 * app reached which AI service, and when. Not what was typed, sent or answered: the content never passes through
 * the DNS shield.
 */
object AiWatch {
    private const val TAG = "ExtraTunnel"
    /**
     * The same app reaching the same AI service within this window is one call: one page or prompt makes a burst of
     * lookups (A and AAAA, the API host, the CDN), and counting each would inflate the numbers.
     */
    private const val FOLD_MS = 60_000L

    private data class Open(val id: Long, val ts: Long)
    private val open = ConcurrentHashMap<String, Open>()
    private val noted = ConcurrentHashMap<String, String>()
    @Volatile private var pruned = 0L
    private val lock = Mutex()

    fun onLookup(name: String, pkgs: List<String>?, label: String?) {
        if (!Shield.prefs.aiWatch) return
        val (svc, _) = AiServices.matchDomain(name) ?: return
        val host = name.trim().lowercase().trimEnd('.')
        val pkg = pkgs?.firstOrNull()
        val now = System.currentTimeMillis()
        val key = "${pkg ?: label ?: "?"}|${svc.id}"
        Shield.scope.launch {
            // One at a time, so two lookups in the same instant fold into one row instead of racing to insert two.
            lock.withLock { runCatching {
                val dao = Shield.db.aiCalls()
                val o = open[key]
                if (o != null && now - o.ts < FOLD_MS) {
                    dao.bump(o.id, 1, now)
                    open[key] = o.copy(ts = now)
                } else {
                    val id = dao.insert(AiCallRow(ts = now, service = svc.id, domain = host, pkg = pkg, app = label))
                    open[key] = Open(id, now)
                    Shield.prefs.bump("ai_calls")
                    firstToday(svc, pkg, label, host)
                }
                if (now - pruned > 6 * 3600_000L) prune(now)
            }.onFailure { Log.w(TAG, "ai call not saved", it) } }
        }
    }

    /** One signed receipt per app and AI service per day: "Chrome reached ChatGPT". */
    private fun firstToday(svc: AiService, pkg: String?, label: String?, host: String) {
        val day = LocalDate.now().toString()
        val k = "${pkg ?: label}|${svc.id}"
        if (noted[k] == day) return
        noted[k] = day
        Shield.record(ShieldId.AI, "allowed", 0, "${label ?: "An app"} reached ${svc.name}", "$host · first today", subject = host, app = label)
    }

    suspend fun prune(now: Long = System.currentTimeMillis()) {
        pruned = now
        Shield.db.aiCalls().deleteBefore(now - AiCallDao.RETENTION_DAYS * 86_400_000L)
    }

    suspend fun clearAll() {
        Shield.db.aiCalls().clear()
        open.clear()
    }

    /** Demo mode only: a week of sample AI calls, marked demo, deleted when demo mode is turned off. */
    suspend fun seedDemo() {
        val dao = Shield.db.aiCalls()
        val now = System.currentTimeMillis()
        val apps = listOf(
            Triple("com.android.chrome", "Chrome", "openai"), Triple("com.openai.chatgpt", "ChatGPT", "openai"),
            Triple("com.android.chrome", "Chrome", "gemini"), Triple("com.anthropic.claude", "Claude", "anthropic"),
            Triple("com.google.android.gm", "Gmail", "gemini"), Triple("com.whatsapp", "WhatsApp", "meta"),
            Triple("com.microsoft.office.outlook", "Outlook", "copilot"), Triple("ai.perplexity.app.android", "Perplexity", "perplexity"),
            Triple("com.notes.quick", "Quick Notes", "openai"), Triple("com.android.chrome", "Chrome", "deepseek"),
        )
        repeat(64) { i ->
            val (pkg, label, sid) = apps[(i * 7 + i / 5) % apps.size]
            val svc = AiServices[sid] ?: return@repeat
            val ts = now - i * 157L * 60_000 - (i * 7919L % 900_000)
            dao.insert(AiCallRow(ts = ts, service = sid, domain = svc.domains.first().let { if (sid == "openai" && i % 3 == 0) "api.openai.com" else it },
                pkg = pkg, app = label, count = 1 + i % 4, demo = true))
        }
    }
}

/** What the AI tab and Insights show, worked out from the rows. Pure, for the unit tests. */
object AiStats {
    data class ServiceCount(val serviceId: String, val name: String, val calls: Int)
    data class AppCount(val pkg: String?, val label: String, val calls: Int, val services: List<String>)

    fun dayOf(ts: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()

    fun startOfDay(day: LocalDate, zone: ZoneId): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()

    /** Rows from [since] on, counted per service (lookups folded into a row count as one call each). */
    fun byService(rows: List<AiCallRow>, since: Long): List<ServiceCount> = rows.filter { it.ts >= since }
        .groupBy { it.service }.map { (id, l) -> ServiceCount(id, AiServices[id]?.name ?: id, l.size) }
        .sortedByDescending { it.calls }

    fun byApp(rows: List<AiCallRow>, since: Long): List<AppCount> = rows.filter { it.ts >= since }
        .groupBy { it.pkg ?: it.app ?: "?" }.map { (_, l) ->
            AppCount(l.first().pkg, l.first().app ?: "Unknown app", l.size,
                l.groupBy { it.service }.entries.sortedByDescending { e -> e.value.size }.map { it.key })
        }.sortedByDescending { it.calls }

    /** Calls per day for the last [days] days, oldest first. */
    fun perDay(rows: List<AiCallRow>, today: LocalDate, days: Int, zone: ZoneId): List<Int> {
        val first = today.minusDays(days - 1L)
        val counts = IntArray(days)
        rows.forEach { r ->
            val d = dayOf(r.ts, zone)
            if (!d.isBefore(first) && !d.isAfter(today)) counts[(d.toEpochDay() - first.toEpochDay()).toInt()]++
        }
        return counts.toList()
    }

    /** Per day and per service, for Insights' stacked chart. */
    fun perDayByService(rows: List<AiCallRow>, today: LocalDate, days: Int, zone: ZoneId): List<Pair<LocalDate, Map<String, Int>>> {
        val first = today.minusDays(days - 1L)
        val by = rows.groupBy { dayOf(it.ts, zone) }
        return (0 until days).map { i ->
            val d = first.plusDays(i.toLong())
            d to (by[d] ?: emptyList()).groupBy { AiServices[it.service]?.name ?: it.service }.mapValues { (_, l) -> l.size }
        }
    }
}
