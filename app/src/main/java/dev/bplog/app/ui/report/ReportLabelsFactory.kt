package dev.bplog.app.ui.report

import android.content.Context
import dev.bplog.app.R
import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.report.ChartBucket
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
        leftOut = { res.getQuantityString(R.plurals.report_doc_left_out, it, it) },
        average = { sys, dia -> res.getString(R.string.report_doc_average, sys, dia) },
        averagePulse = { res.getString(R.string.report_doc_average_pulse, it) },
        ranges = { minS, maxS, minD, maxD -> res.getString(R.string.summary_ranges, minS, maxS, minD, maxD) },
        bpChartTitle = res.getString(R.string.report_doc_bp_chart),
        pulseChartTitle = res.getString(R.string.report_doc_pulse_chart),
        notEnoughData = res.getString(R.string.report_doc_not_enough),
        noPulse = res.getString(R.string.report_doc_no_pulse),
        systolic = res.getString(R.string.chart_legend_systolic),
        diastolic = res.getString(R.string.chart_legend_diastolic),
        thresholds = res.getString(R.string.chart_legend_reference),
        pulse = res.getString(R.string.report_doc_legend_pulse),
        unitMmHg = res.getString(R.string.report_doc_unit_mmhg),
        unitBpm = res.getString(R.string.report_doc_unit_bpm),
        bucketCaption = {
            when (it) {
                ChartBucket.NONE -> null
                ChartBucket.DAY -> res.getString(R.string.report_doc_bucket_day)
                ChartBucket.WEEK -> res.getString(R.string.report_doc_bucket_week)
                ChartBucket.MONTH -> res.getString(R.string.report_doc_bucket_month)
            }
        },
        categoriesHeading = res.getString(R.string.summary_categories_heading),
        categoryNote = res.getString(R.string.category_disclaimer),
    )
}
