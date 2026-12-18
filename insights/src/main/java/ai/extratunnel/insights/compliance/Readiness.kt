// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.compliance

import ai.extratunnel.insights.model.CheckCatalog
import ai.extratunnel.insights.model.CheckState

/** Tick, partial or cross for a whole law. */
enum class LawStatus { READY, PARTIAL, NOT_READY, UNKNOWN }

data class ControlResult(
    val control: LawControl,
    /** PASS when every applicable check passes, FAIL when any fails, UNKNOWN otherwise. */
    val state: CheckState,
    /** One line on why, from the first failing (or unknown) check, else the first passing one. */
    val why: String,
    /** The check to fix first, when the control is not met. */
    val fixCheckId: String?,
)

data class LawReadiness(
    val law: Law,
    val controls: List<ControlResult>,
    /** 0..1 over applicable controls. */
    val ratio: Float,
    val status: LawStatus,
) {
    val percent: Int get() = (ratio * 100).toInt()
    val passed: Int get() = controls.count { it.state == CheckState.PASS }
    val applicable: Int get() = controls.count { it.state != CheckState.NOT_APPLICABLE }
}

object Readiness {

    /** A law is "partial" when at least this share of its controls is met, but not all. */
    const val PARTIAL_AT = 0.6f

    fun control(control: LawControl, checks: Map<String, CheckState>): ControlResult {
        val states = control.checkIds.map { it to (checks[it] ?: CheckState.UNKNOWN) }
        val applicable = states.filter { it.second != CheckState.NOT_APPLICABLE }
        val state = when {
            applicable.isEmpty() -> CheckState.NOT_APPLICABLE
            applicable.any { it.second == CheckState.FAIL } -> CheckState.FAIL
            applicable.all { it.second == CheckState.PASS } -> CheckState.PASS
            else -> CheckState.UNKNOWN
        }
        val culprit = applicable.firstOrNull { it.second == CheckState.FAIL } ?: applicable.firstOrNull { it.second == CheckState.UNKNOWN }
        val why = when {
            culprit != null && culprit.second == CheckState.FAIL -> CheckCatalog[culprit.first]?.failWhy ?: "${CheckCatalog.title(culprit.first)} failed."
            culprit != null -> "${CheckCatalog.title(culprit.first)} has not been checked yet."
            applicable.isNotEmpty() -> CheckCatalog[applicable.first().first]?.passWhy ?: "Met."
            else -> "Does not apply to this device."
        }
        return ControlResult(control, state, why, culprit?.first)
    }

    fun law(law: Law, checks: Map<String, CheckState>): LawReadiness {
        val results = law.controls.map { control(it, checks) }
        val applicable = results.filter { it.state != CheckState.NOT_APPLICABLE }
        val passed = applicable.count { it.state == CheckState.PASS }
        val ratio = if (applicable.isEmpty()) 0f else passed.toFloat() / applicable.size
        val status = when {
            applicable.isEmpty() -> LawStatus.UNKNOWN
            passed == applicable.size -> LawStatus.READY
            ratio >= PARTIAL_AT -> LawStatus.PARTIAL
            applicable.none { it.state == CheckState.FAIL } -> LawStatus.UNKNOWN
            else -> LawStatus.NOT_READY
        }
        return LawReadiness(law, results, ratio, status)
    }

    fun all(checks: Map<String, CheckState>, laws: List<Law> = LawControls.all): List<LawReadiness> = laws.map { law(it, checks) }
}
