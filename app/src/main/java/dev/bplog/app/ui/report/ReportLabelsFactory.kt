package dev.bplog.app.ui.report

import android.content.Context
import dev.bplog.app.R
import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.report.ReportLabels

/**
 * The PDF's text in the phone's language, from the app's strings (specs/004-pdf-report
 * data-model.md "ReportLabels"). Read each time a report is made, so a language change applies.
 */
fun reportLabels(context: Context): ReportLabels {
    val res = context.resources
    return ReportLabels(
        title = res.getString(R.string.report_doc_title),
        period = { from, to -> res.getString(R.string.report_doc_period, from, to) },
        createdOn = { res.getString(R.string.report_doc_created, it) },
        readingCount = { res.getQuantityString(R.plurals.report_doc_count, it, it) },
        tableHeading = res.getString(R.string.report_doc_table_heading),
        pageOf = { page, total -> res.getString(R.string.report_doc_page, page, total) },
        columns = listOf(
            R.string.report_col_time, R.string.report_col_sys, R.string.report_col_dia, R.string.report_col_pulse,
            R.string.report_col_category, R.string.report_col_arm, R.string.report_col_position,
            R.string.report_col_photo, R.string.report_col_note,
        ).map(res::getString),
        yes = res.getString(R.string.report_doc_yes),
        category = { category ->
            when (category) {
                BpCategory.Optimal -> res.getString(R.string.category_optimal)
                BpCategory.Normal -> res.getString(R.string.category_normal)
                BpCategory.HighNormal -> res.getString(R.string.category_high_normal)
                BpCategory.Grade1 -> res.getString(R.string.category_grade_1)
                BpCategory.Grade2 -> res.getString(R.string.category_grade_2)
                BpCategory.Grade3 -> res.getString(R.string.category_grade_3)
                is BpCategory.IsolatedSystolic -> res.getString(R.string.category_isolated_systolic, category.grade)
            }
        },
        arm = {
            when (it) {
                Arm.LEFT -> res.getString(R.string.arm_left)
                Arm.RIGHT -> res.getString(R.string.arm_right)
            }
        },
        position = {
            when (it) {
                Position.SITTING -> res.getString(R.string.position_sitting)
                Position.STANDING -> res.getString(R.string.position_standing)
                Position.LYING -> res.getString(R.string.position_lying)
            }
        },
    )
}
