package dev.bplog.app.fakes

import dev.bplog.app.domain.model.BpCategory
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
)
