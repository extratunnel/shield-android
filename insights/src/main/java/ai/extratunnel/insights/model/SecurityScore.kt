// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.model

import kotlin.math.roundToInt

/**
 * The 0..100 security score, computed from check states.
 *
 * Each check carries a weight from [CheckCatalog]. PASS earns all of it, UNKNOWN half, FAIL none.
 * NOT_APPLICABLE checks (and checks the host did not report) leave the total, so a phone is never
 * punished for what cannot apply to it. The remaining weights are rescaled to 100.
 */
object SecurityScore {

    /** Points one group lost, already rescaled to the 100-point scale. */
    data class GroupLoss(val group: CheckGroup, val lost: Float, val failed: List<String>, val unknown: List<String>)

    data class Breakdown(val score: Int, val exact: Float, val losses: List<GroupLoss>, val applicableWeight: Int)

    fun compute(checks: Map<String, CheckState>): Int = breakdown(checks).score

    fun breakdown(checks: Map<String, CheckState>): Breakdown {
        val applicable = CheckCatalog.all.filter { val s = checks[it.id]; s != null && s != CheckState.NOT_APPLICABLE }
        val total = applicable.sumOf { it.weight }
        if (total == 0) return Breakdown(0, 0f, emptyList(), 0)
        val scale = 100f / total
        val losses = CheckGroup.entries.mapNotNull { group ->
            val inGroup = applicable.filter { it.group == group }
            val failed = inGroup.filter { checks[it.id] == CheckState.FAIL }
            val unknown = inGroup.filter { checks[it.id] == CheckState.UNKNOWN }
            val lost = (failed.sumOf { it.weight } + unknown.sumOf { it.weight } * 0.5f) * scale
            if (lost <= 0f) null else GroupLoss(group, lost, failed.map { it.id }, unknown.map { it.id })
        }
        val exact = (100f - losses.sumOf { it.lost.toDouble() }.toFloat()).coerceIn(0f, 100f)
        return Breakdown(exact.roundToInt(), exact, losses.sortedByDescending { it.lost }, total)
    }

    /** 0..1 per group, for the radar. Groups with nothing applicable report null. */
    fun groupScores(checks: Map<String, CheckState>): Map<CheckGroup, Float?> = CheckGroup.entries.associateWith { group ->
        val items = CheckCatalog.all.filter { it.group == group }
            .filter { val s = checks[it.id]; s != null && s != CheckState.NOT_APPLICABLE }
        val w = items.sumOf { it.weight }
        if (w == 0) null else items.sumOf { info ->
            when (checks[info.id]) { CheckState.PASS -> info.weight.toDouble(); CheckState.UNKNOWN -> info.weight * 0.5; else -> 0.0 }
        }.toFloat() / w
    }
}
