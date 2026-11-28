package dev.bplog.app.domain.model

/**
 * 2023 ESH blood pressure categories (spec FR-011). [severity] orders categories from lowest
 * to highest. [key] is the stable identifier used in CSV export (contracts/csv-export.md).
 */
sealed class BpCategory(val severity: Int, val key: String) {
    data object Optimal : BpCategory(0, "optimal")
    data object Normal : BpCategory(1, "normal")
    data object HighNormal : BpCategory(2, "high_normal")
    data object Grade1 : BpCategory(3, "grade_1")
    data object Grade2 : BpCategory(4, "grade_2")
    data object Grade3 : BpCategory(5, "grade_3")

    /** Systolic ≥ 140 with diastolic < 90; [grade] 1–3 comes from the systolic value. */
    data class IsolatedSystolic(val grade: Int) :
        BpCategory(2 + grade, "isolated_systolic_grade_$grade") {
        init {
            require(grade in 1..3) { "ISH grade must be 1–3, was $grade" }
        }
    }
}
