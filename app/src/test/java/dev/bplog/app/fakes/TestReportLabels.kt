package dev.bplog.app.fakes

import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.report.ChartBucket
import dev.bplog.app.domain.report.ReportLabels

/** English labels like the app's strings, for report tests. */
fun testReportLabels() = ReportLabels(
    title = "Blood pressure report",
    period = { from, to -> "$from – $to" },
    createdOn = { "Created on $it" },
    readingCount = { if (it == 1) "1 reading" else "$it readings" },
    tableHeading = "Readings",
    pageOf = { page, total -> "Page $page of $total" },
    columns = listOf("Date and time", "Sys", "Dia", "Pulse", "Category", "Arm", "Position", "Photo", "Note"),
    yes = "Yes",
    category = { c ->
        when (c) {
            BpCategory.Optimal -> "Optimal"
            BpCategory.Normal -> "Normal"
            BpCategory.HighNormal -> "High normal"
            BpCategory.Grade1 -> "Grade 1 hypertension"
            BpCategory.Grade2 -> "Grade 2 hypertension"
            BpCategory.Grade3 -> "Grade 3 hypertension"
            is BpCategory.IsolatedSystolic -> "Isolated systolic hypertension, grade ${c.grade}"
        }
    },
    arm = { it.name.lowercase().replaceFirstChar(Char::uppercase) },
    position = { it.name.lowercase().replaceFirstChar(Char::uppercase) },
    leftOut = { "$it readings without blood pressure values are listed in the table but not used in averages, charts or categories." },
    average = { s, d -> "Average $s/$d mmHg" },
    averagePulse = { "Average pulse $it bpm" },
    ranges = { a, b, c, d -> "Systolic $a–$b · diastolic $c–$d mmHg" },
    bpChartTitle = "Blood pressure",
    pulseChartTitle = "Pulse",
    notEnoughData = "Not enough data for a trend. At least 2 readings with values are needed.",
    noPulse = "No readings with a pulse in this period.",
    systolic = "Systolic",
    diastolic = "Diastolic",
    thresholds = "ESH thresholds 140/90",
    pulse = "Pulse",
    unitMmHg = "mmHg",
    unitBpm = "bpm",
    bucketCaption = {
        when (it) {
            ChartBucket.NONE -> null
            ChartBucket.DAY -> "Each point is a daily average."
            ChartBucket.WEEK -> "Each point is a weekly average."
            ChartBucket.MONTH -> "Each point is a monthly average."
        }
    },
    categoriesHeading = "Categories",
    categoryNote = "Categories follow the 2023 ESH guideline and are for information only, not a diagnosis.",
)
