// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.predict

import ai.extratunnel.insights.model.EventKind
import ai.extratunnel.insights.model.SecurityEvent
import ai.extratunnel.insights.model.Shield
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Small, honest forecasts for the Predictive section. Pure Kotlin, no Android, unit-tested.
 *
 * The method is damped Holt (double exponential smoothing): a level and a trend, with the trend damped so a
 * short run never projects to infinity. The band is the one-step error spread widened with the square root
 * of the horizon (an ~80 % band by default). It is a forecast from the recent pattern, not a guarantee.
 */
object Forecast {

    data class Point(val value: Float, val low: Float, val high: Float)

    data class Result(
        /** One-step-ahead fit over the history (same length). */
        val fitted: List<Float>,
        val ahead: List<Point>,
        val level: Float,
        val trend: Float,
        /** Standard deviation of one-step errors. */
        val errorSd: Float,
        /** Half-width of the band around the sum of [ahead] (errors treated as independent). */
        val totalBand: Float = 0f,
    ) {
        /** The whole horizon added up, e.g. threats next week, with its likely range. */
        val total: Point get() {
            val v = ahead.sumOf { it.value.toDouble() }.toFloat()
            return Point(v, (v - totalBand).coerceAtLeast(0f), v + totalBand)
        }
    }

    fun holt(
        history: List<Float>,
        horizon: Int = 7,
        alpha: Float = 0.5f,
        beta: Float = 0.2f,
        damping: Float = 0.92f,
        z: Float = 1.28f,
        min: Float = 0f,
        max: Float = Float.MAX_VALUE,
    ): Result {
        if (history.isEmpty()) return Result(emptyList(), List(horizon) { Point(0f, 0f, 0f) }, 0f, 0f, 0f)
        if (history.size == 1) {
            val v = history[0].coerceIn(min, max)
            return Result(listOf(v), List(horizon) { Point(v, v, v) }, v, 0f, 0f)
        }
        val k = (history.size - 1).coerceAtMost(4)
        var level = history[0]
        var trend = (history[k] - history[0]) / k
        val fitted = ArrayList<Float>(history.size)
        var sse = 0.0
        var nErr = 0
        history.forEachIndexed { i, y ->
            val f = level + damping * trend
            fitted += if (i == 0) y else f
            if (i > 0) { val e = y - f; sse += (e * e).toDouble(); nErr++ }
            val prev = level
            level = if (i == 0) y else alpha * y + (1 - alpha) * f
            trend = if (i == 0) trend else beta * (level - prev) + (1 - beta) * damping * trend
        }
        var totalBand: Float
        val sd = if (nErr > 1) sqrt(sse / (nErr - 1)).toFloat() else 0f
        // Holt's h-step variance: sd^2 * (1 + sum_{j<h} alpha^2 (1 + j beta)^2)
        var phiSum = 0f
        var phiK = 1f
        var acc = 0f
        val vars = ArrayList<Float>(horizon)
        val ahead = (1..horizon).map { h ->
            phiK *= damping; phiSum += phiK
            if (h > 1) { val t = alpha * (1 + (h - 1) * beta); acc += t * t }
            val v = level + phiSum * trend
            val variance = sd * sd * (1 + acc)
            vars += variance
            val w = z * sqrt(variance)
            Point(v.coerceIn(min, max), (v - w).coerceIn(min, max), (v + w).coerceIn(min, max))
        }
        totalBand = z * sqrt(vars.sum())
        return Result(fitted, ahead, level, trend, sd, totalBand)
    }

    /** Ordinary least squares line through [ys] at x = 0..n-1: (slope, intercept). */
    fun linear(ys: List<Float>): Pair<Float, Float> {
        val n = ys.size
        if (n < 2) return 0f to (ys.firstOrNull() ?: 0f)
        val mx = (n - 1) / 2f
        val my = ys.average().toFloat()
        var num = 0f; var den = 0f
        ys.forEachIndexed { i, y -> num += (i - mx) * (y - my); den += (i - mx) * (i - mx) }
        val slope = if (den == 0f) 0f else num / den
        return slope to (my - slope * mx)
    }

    /** A kind of threat the person may see next, and why we think so. */
    data class ThreatOdds(
        val id: String,
        val title: String,
        /** Share of the expected threats over the next day, 0..1. The list adds up to 1. */
        val share: Float,
        /** Expected count per day, from the recent rate and trend. */
        val perDay: Float,
        /** Chance of at least one in the next 24 hours, 0..1 (Poisson). */
        val chanceToday: Float,
        val last7: Int,
        val prev7: Int,
        /** Busiest hour of day (0..23) and weekday over the last 4 weeks, when there is enough data. */
        val peakHour: Int?,
        val peakDay: DayOfWeek?,
    ) {
        val change: Float? get() = if (prev7 > 0) (last7 - prev7).toFloat() / prev7 else null
    }

    private class Kind(val id: String, val title: String, val match: (SecurityEvent) -> Boolean)

    private val kinds = listOf(
        Kind("web", "Tracker or bad site") { it.shield == Shield.DNS && it.kind == EventKind.BLOCKED },
        Kind("network", "Unwanted connection") { (it.shield == Shield.FIREWALL || it.shield == Shield.NETWORK) && it.kind == EventKind.BLOCKED },
        Kind("ai", "Private data sent to AI") { it.shield == Shield.AI && it.kind == EventKind.SEALED },
        Kind("text", "Scam text or alert") { (it.shield == Shield.MESSAGES || it.shield == Shield.NOTIFICATIONS) && (it.kind == EventKind.BLOCKED || it.kind == EventKind.FLAGGED) },
        Kind("call", "Scam or spam call") { it.shield == Shield.CALLS && (it.kind == EventKind.BLOCKED || it.kind == EventKind.FLAGGED) },
        Kind("app", "Risky app behaviour") { (it.shield == Shield.APPS || it.shield == Shield.DEVICE) && it.kind == EventKind.FLAGGED },
        Kind("identity", "New breach exposure") { it.shield == Shield.IDENTITY && it.kind != EventKind.ALLOWED },
    )

    /**
     * Ranks the kinds of threat by how likely each is to be the next one. The expected daily rate mixes the
     * last 7 days (60 %) and the 3 weeks before (40 %), then leans with the week-on-week change (capped).
     */
    fun nextThreats(events: List<SecurityEvent>, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): List<ThreatOdds> {
        val day = 86_400_000L
        val recent = events.filter { it.timeMillis in (nowMillis - 28 * day + 1)..nowMillis }
        val raw = kinds.map { k ->
            val mine = recent.filter(k.match)
            val last7 = mine.count { it.timeMillis > nowMillis - 7 * day }
            val prev7 = mine.count { it.timeMillis in (nowMillis - 14 * day + 1)..(nowMillis - 7 * day) }
            val older = mine.count { it.timeMillis <= nowMillis - 7 * day }
            val base = 0.6f * last7 / 7f + 0.4f * older / 21f
            val lean = if (prev7 > 0) ((last7 - prev7).toFloat() / prev7).coerceIn(-0.5f, 0.5f) else 0f
            val perDay = max(0f, base * (1f + 0.5f * lean))
            var peakHour: Int? = null
            var peakDay: DayOfWeek? = null
            if (mine.size >= 8) {
                val hours = IntArray(24); val days = IntArray(7)
                mine.forEach { e -> val t = Instant.ofEpochMilli(e.timeMillis).atZone(zone); hours[t.hour]++; days[t.dayOfWeek.value - 1]++ }
                peakHour = hours.indices.maxByOrNull { hours[it] }
                peakDay = DayOfWeek.of((days.indices.maxByOrNull { days[it] } ?: 0) + 1)
            }
            ThreatOdds(k.id, k.title, 0f, perDay, 1f - exp(-perDay), last7, prev7, peakHour, peakDay)
        }.filter { it.perDay > 0f }
        val sum = raw.sumOf { it.perDay.toDouble() }.toFloat().takeIf { it > 0f } ?: return emptyList()
        return raw.map { it.copy(share = it.perDay / sum) }.sortedByDescending { it.perDay }
    }
}
