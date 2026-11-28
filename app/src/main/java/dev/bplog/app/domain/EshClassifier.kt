package dev.bplog.app.domain

import dev.bplog.app.domain.model.BpCategory
import kotlin.math.max

/**
 * 2023 European Society of Hypertension classification (spec FR-011, research R7).
 *
 * 1. Systolic ≥ 140 with diastolic < 90 is isolated systolic hypertension, graded by systolic.
 * 2. Otherwise systolic and diastolic are banded separately and the higher band applies.
 *
 * Inputs are assumed to be validated readings.
 */
object EshClassifier {

    fun classify(systolic: Int, diastolic: Int): BpCategory {
        if (systolic >= 140 && diastolic < 90) {
            return BpCategory.IsolatedSystolic(grade = systolicBand(systolic) - 2)
        }
        return when (max(systolicBand(systolic), diastolicBand(diastolic))) {
            0 -> BpCategory.Optimal
            1 -> BpCategory.Normal
            2 -> BpCategory.HighNormal
            3 -> BpCategory.Grade1
            4 -> BpCategory.Grade2
            else -> BpCategory.Grade3
        }
    }

    /** 0 optimal, 1 normal, 2 high normal, 3–5 grades 1–3. */
    private fun systolicBand(systolic: Int): Int = when {
        systolic >= 180 -> 5
        systolic >= 160 -> 4
        systolic >= 140 -> 3
        systolic >= 130 -> 2
        systolic >= 120 -> 1
        else -> 0
    }

    private fun diastolicBand(diastolic: Int): Int = when {
        diastolic >= 110 -> 5
        diastolic >= 100 -> 4
        diastolic >= 90 -> 3
        diastolic >= 85 -> 2
        diastolic >= 80 -> 1
        else -> 0
    }
}
