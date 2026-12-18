// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.ui

import ai.extratunnel.insights.charts.compact
import ai.extratunnel.insights.compliance.LawStatus
import ai.extratunnel.insights.compliance.Readiness
import ai.extratunnel.insights.model.CheckCatalog
import ai.extratunnel.insights.model.CheckGroup
import ai.extratunnel.insights.model.CheckState
import ai.extratunnel.insights.model.EventKind
import ai.extratunnel.insights.model.InsightsData
import ai.extratunnel.insights.model.Shield
import ai.extratunnel.insights.predict.Forecast
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * One card on the Insights menu. [section] is null for the Laws card. [headline] is the big number,
 * [caption] says what it counts, [spark] is a tiny trend (oldest first, may be empty).
 * [needsYou] marks the card orange: something there is worth a look.
 */
data class InsightsMenuItem(
    val section: InsightsSection?,
    val title: String,
    val headline: String,
    val caption: String,
    val spark: List<Float> = emptyList(),
    val needsYou: Boolean = false,
    /** For Laws: how many are ready, partly ready and not ready, drawn as a split bar instead of a trend. */
    val split: List<Int> = emptyList(),
)

/** The numbers on the Insights menu, worked out from [InsightsData] alone. Pure, so it is unit-tested. */
object InsightsMenu {

    const val SPARK_DAYS = 14

    fun items(d: InsightsData): List<InsightsMenuItem> = InsightsSection.entries.map { item(d, it) } + laws(d)

    fun item(d: InsightsData, s: InsightsSection): InsightsMenuItem {
        val today = Derive.today(d)
        return when (s) {
            InsightsSection.OVERVIEW -> {
                val hist = d.scoreHistory.sortedBy { it.day }.takeLast(30).map { it.value }
                InsightsMenuItem(s, s.menuTitle, "${d.score}", "Score out of 100", hist, d.score < 60)
            }
            InsightsSection.PREDICTIVE -> {
                val daily = Derive.dailyThreats(d.events)
                val hist = (29 downTo 0).map { (daily[today.minusDays(it.toLong())] ?: 0).toFloat() }
                val f = Forecast.holt(hist, alpha = 0.3f, beta = 0.1f)
                val week = f.total.value
                val last7 = hist.takeLast(7).sum()
                InsightsMenuItem(s, s.menuTitle, compact(week), "Threats likely in the next 7 days",
                    hist.takeLast(SPARK_DAYS) + f.ahead.map { it.value }, last7 > 0f && week > last7 * 1.1f)
            }
            InsightsSection.CALLS -> {
                val calls = d.callStats.daily.filter { it.day > today.minusDays(7) }
                val msgs = d.messageStats.daily.filter { it.day > today.minusDays(7) }
                val stopped = calls.sumOf { it.blocked + it.scamLikely } + msgs.sumOf { it.flagged }
                val total = calls.sumOf { it.total } + msgs.sumOf { it.total }
                val spark = lastDays(today) { day ->
                    (d.callStats.daily.firstOrNull { it.day == day }?.total ?: 0) + (d.messageStats.daily.firstOrNull { it.day == day }?.total ?: 0)
                }
                InsightsMenuItem(s, s.menuTitle, compact(total.toFloat()),
                    if (stopped > 0) "Calls and texts in 7 days, $stopped flagged" else "Calls and texts in 7 days", spark)
            }
            InsightsSection.APPS -> {
                val risky = d.appRisks.count { it.riskScore >= 70 }
                InsightsMenuItem(s, s.menuTitle, "${d.appRisks.size}",
                    if (risky > 0) "Apps checked, $risky look risky" else "Apps checked", eventSpark(d, today, Shield.APPS), risky > 0)
            }
            InsightsSection.NETWORK -> {
                val blocked = d.events.count { it.kind == EventKind.BLOCKED && it.shield in netShields && it.timeMillis in (d.nowMillis - 7 * DAY_MS + 1)..d.nowMillis }
                val unknownLan = d.network.lanDevices.count { !it.known && !it.isGateway && !it.isThisDevice }
                InsightsMenuItem(s, s.menuTitle, compact(blocked.toFloat()),
                    "Blocked in 7 days" + if (unknownLan > 0) ", $unknownLan unknown on Wi-Fi" else "",
                    lastDays(today) { day -> d.events.count { it.kind == EventKind.BLOCKED && it.shield in netShields && dayOf(it.timeMillis) == day } },
                    unknownLan > 0)
            }
            InsightsSection.DEVICE -> groupItem(d, s, CheckGroup.DEVICE, d.device.batteryHistory.sortedBy { it.timeMillis }.takeLast(48).map { it.percent.toFloat() })
            InsightsSection.IDENTITY -> {
                val recent = d.breaches.count { it.date > today.minusDays(365) }
                InsightsMenuItem(s, s.menuTitle, "${d.breaches.size}",
                    when { d.breaches.isEmpty() -> "Breaches found"; recent > 0 -> "Breaches found, $recent this year"; else -> "Breaches found, none this year" },
                    eventSpark(d, today, Shield.IDENTITY), recent > 0)
            }
            InsightsSection.AI -> {
                val calls = d.aiActivity.daily.filter { it.day > today.minusDays(7) }.sumOf { it.byService.values.sum() }
                val sealed = d.aiShield.daily.filter { it.day > today.minusDays(7) }.sumOf { it.sealedByType.values.sum() }
                if (d.aiActivity.daily.isNotEmpty()) {
                    InsightsMenuItem(s, s.menuTitle, compact(calls.toFloat()),
                        if (sealed > 0) "AI calls in 7 days, $sealed details sealed" else "AI calls in 7 days",
                        lastDays(today) { day -> d.aiActivity.daily.firstOrNull { it.day == day }?.byService?.values?.sum() ?: 0 })
                } else {
                    InsightsMenuItem(s, s.menuTitle, compact(sealed.toFloat()), "Details sealed in 7 days",
                        lastDays(today) { day -> d.aiShield.daily.firstOrNull { it.day == day }?.sealedByType?.values?.sum() ?: 0 })
                }
            }
        }
    }

    /** The Law readiness card: for how many privacy laws this phone has every mapped device control in place. */
    fun laws(d: InsightsData): InsightsMenuItem {
        val all = Readiness.all(d.checks)
        val ready = all.count { it.status == LawStatus.READY }
        val notReady = all.count { it.status == LawStatus.NOT_READY }
        val avg = if (all.isEmpty()) 0 else (all.sumOf { it.percent } / all.size.toFloat()).roundToInt()
        return InsightsMenuItem(null, "Law readiness", "$ready of ${all.size}", "Laws with every device control met, $avg% on average",
            emptyList(), notReady > 0, listOf(ready, all.count { it.status == LawStatus.PARTIAL }, notReady))
    }

    private val netShields = setOf(Shield.DNS, Shield.FIREWALL, Shield.NETWORK)

    private fun groupItem(d: InsightsData, s: InsightsSection, g: CheckGroup, spark: List<Float>): InsightsMenuItem {
        val ids = CheckCatalog.all.filter { it.group == g }.map { it.id }
        val known = ids.mapNotNull { d.checks[it] }.filter { it == CheckState.PASS || it == CheckState.FAIL }
        val pass = known.count { it == CheckState.PASS }
        val fail = known.size - pass
        return InsightsMenuItem(s, s.menuTitle, "$pass of ${known.size}",
            if (fail > 0) "Checks passing, $fail to fix" else "Checks passing", spark, fail > 0)
    }

    private fun dayOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(Derive.zone).toLocalDate()

    private fun lastDays(today: LocalDate, n: Int = SPARK_DAYS, f: (LocalDate) -> Int): List<Float> =
        ((n - 1) downTo 0).map { f(today.minusDays(it.toLong())).toFloat() }

    private fun eventSpark(d: InsightsData, today: LocalDate, shield: Shield): List<Float> {
        val per = d.events.filter { it.shield == shield }.groupingBy { dayOf(it.timeMillis) }.eachCount()
        return lastDays(today) { per[it] ?: 0 }
    }
}
