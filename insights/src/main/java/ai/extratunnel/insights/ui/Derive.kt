// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.ui

import ai.extratunnel.insights.model.EventKind
import ai.extratunnel.insights.model.InsightsData
import ai.extratunnel.insights.model.SecurityEvent
import ai.extratunnel.insights.model.Shield
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val DAY_MS = 86_400_000L
internal const val HOUR_MS = 3_600_000L

/** Time window for event-based charts. */
enum class TimeRange(val label: String, val millis: Long, val buckets: Int) {
    H24("24h", DAY_MS, 24), D7("7d", 7 * DAY_MS, 28), D30("30d", 30 * DAY_MS, 30)
}

/** Window for charts built on daily stats. */
enum class DayRange(val label: String, val days: Int) { D7("7d", 7), D30("30d", 30), D90("90d", 90) }

internal val dayLabelFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val hourFmt = DateTimeFormatter.ofPattern("HH:00", Locale.getDefault())
private val dayHourFmt = DateTimeFormatter.ofPattern("EEE HH:00", Locale.getDefault())

internal fun LocalDate.short(): String = format(dayLabelFmt)

internal object Derive {
    val zone: ZoneId get() = ZoneId.systemDefault()

    fun today(d: InsightsData): LocalDate = Instant.ofEpochMilli(d.nowMillis).atZone(zone).toLocalDate()

    fun inRange(events: List<SecurityEvent>, now: Long, r: TimeRange, back: Int = 0): List<SecurityEvent> {
        val end = now - back * r.millis
        val start = end - r.millis
        return events.filter { it.timeMillis in (start + 1)..end }
    }

    fun bucketLabels(now: Long, r: TimeRange): List<String> {
        val size = r.millis / r.buckets
        val start = now - r.millis
        return List(r.buckets) { i ->
            val t = Instant.ofEpochMilli(start + i * size + size / 2).atZone(zone)
            when (r) { TimeRange.H24 -> t.format(hourFmt); TimeRange.D7 -> t.format(dayHourFmt); TimeRange.D30 -> t.toLocalDate().short() }
        }
    }

    fun bucketCounts(events: List<SecurityEvent>, now: Long, r: TimeRange, filter: (SecurityEvent) -> Boolean = { true }): List<Float> {
        val size = r.millis / r.buckets
        val start = now - r.millis
        val out = FloatArray(r.buckets)
        events.forEach { e ->
            if (e.timeMillis <= start || e.timeMillis > now || !filter(e)) return@forEach
            out[((e.timeMillis - start - 1) / size).toInt().coerceIn(0, r.buckets - 1)]++
        }
        return out.toList()
    }

    fun countKind(events: List<SecurityEvent>, vararg kinds: EventKind) = events.count { it.kind in kinds }

    fun delta(now: Int, before: Int): Float? = if (before <= 0) null else (now - before).toFloat() / before

    /** Threats per day: anything blocked or flagged. */
    fun dailyThreats(events: List<SecurityEvent>): Map<LocalDate, Int> = events
        .filter { it.kind == EventKind.BLOCKED || it.kind == EventKind.FLAGGED }
        .groupingBy { Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate() }.eachCount()

    /** 7 x 24, Monday first. */
    fun hourWeek(events: List<SecurityEvent>, filter: (SecurityEvent) -> Boolean): List<IntArray> {
        val m = List(7) { IntArray(24) }
        events.forEach { e ->
            if (!filter(e)) return@forEach
            val t = Instant.ofEpochMilli(e.timeMillis).atZone(zone)
            m[t.dayOfWeek.value - 1][t.hour]++
        }
        return m
    }

    val streamShields = listOf(Shield.DNS, Shield.FIREWALL, Shield.AI, Shield.MESSAGES, Shield.CALLS)
}
