package dev.bplog.app.ui.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.bplog.app.R
import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.Period
import dev.bplog.app.domain.model.ReadingSummary
import dev.bplog.app.ui.AppViewModelFactory
import dev.bplog.app.ui.components.CategoryChip
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.UiText

/** Averages, trend chart and category counts (user story 3, spec FR-013 to FR-015). */
@Composable
fun SummaryRoot(
    onOpenExport: () -> Unit,
    viewModel: SummaryViewModel = viewModel(factory = AppViewModelFactory.Default),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SummaryScreen(
        state = state,
        onAction = { action ->
            when (action) {
                SummaryAction.OnExportClick -> onOpenExport()
                else -> viewModel.onAction(action)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SummaryScreen(state: SummaryState, onAction: (SummaryAction) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.summary_title), modifier = Modifier.semantics { heading() }) },
                actions = {
                    IconButton(onClick = { onAction(SummaryAction.OnExportClick) }) {
                        Icon(Icons.Filled.FileDownload, contentDescription = stringResource(R.string.export_title))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Period.entries.forEach { period ->
                    FilterChip(
                        selected = state.period == period,
                        onClick = { onAction(SummaryAction.OnPeriodChange(period)) },
                        label = { Text(periodChipLabel(period)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            if (state.isLoading) return@Column
            val summary = state.summary
            if (summary.count == 0) {
                val empty = if (summary.excludedCount > 0) R.string.summary_no_values else R.string.summary_no_readings
                Text(stringResource(empty), style = MaterialTheme.typography.bodyLarge)
                ExcludedLine(state)
                return@Column
            }

            AveragesCard(summary)
            ExcludedLine(state)

            Heading(stringResource(R.string.summary_trend_heading))
            val chart = state.chart
            if (chart == null) {
                Text(stringResource(R.string.summary_not_enough_data), style = MaterialTheme.typography.bodyLarge)
            } else {
                TrendChart(data = chart, description = state.chartDescription?.asString().orEmpty())
                TrendChartLegend()
            }

            Heading(stringResource(R.string.summary_categories_heading))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                summary.categoryCounts.forEach { (category, count) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        CategoryChip(category, modifier = Modifier.weight(1f, fill = false))
                        Text(
                            pluralStringResource(R.plurals.readings_count, count, count),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.category_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AveragesCard(summary: ReadingSummary) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.summary_average), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.reading_values, summary.avgSystolic ?: 0, summary.avgDiastolic ?: 0),
                style = MaterialTheme.typography.headlineMedium,
            )
            summary.avgPulse?.let { Text(stringResource(R.string.reading_pulse, it), style = MaterialTheme.typography.bodyLarge) }
            Text(pluralStringResource(R.plurals.based_on_readings, summary.count, summary.count), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(
                    R.string.summary_ranges,
                    summary.minSystolic ?: 0,
                    summary.maxSystolic ?: 0,
                    summary.minDiastolic ?: 0,
                    summary.maxDiastolic ?: 0,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Says how many readings without values were left out (constitution II, FR-014). */
@Composable
private fun ExcludedLine(state: SummaryState) {
    state.excludedMessage?.let {
        Text(
            text = it.asString(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}

@Composable
private fun periodChipLabel(period: Period): String = when (period) {
    Period.LAST_7_DAYS -> stringResource(R.string.period_7_days)
    Period.LAST_30_DAYS -> stringResource(R.string.period_30_days)
    Period.LAST_90_DAYS -> stringResource(R.string.period_90_days)
    Period.ALL_TIME -> stringResource(R.string.period_all)
}

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun SummaryScreenPreview() {
    val day = 86_400_000L
    val end = 1_764_316_800_000L
    val points = listOf(
        ChartPoint(end - 26 * day, 128, 84), ChartPoint(end - 22 * day, 135, 86),
        ChartPoint(end - 18 * day, 142, 88), ChartPoint(end - 13 * day, 131, 83),
        ChartPoint(end - 8 * day, 126, 80), ChartPoint(end - 3 * day, 122, 79),
    )
    BpLogTheme(dynamicColor = false) {
        SummaryScreen(
            state = SummaryState(
                period = Period.LAST_30_DAYS,
                summary = ReadingSummary(
                    count = 6, avgSystolic = 131, avgDiastolic = 83, avgPulse = 68,
                    minSystolic = 122, maxSystolic = 142, minDiastolic = 79, maxDiastolic = 88,
                    categoryCounts = linkedMapOf(
                        BpCategory.Normal to 3,
                        BpCategory.HighNormal to 2,
                        BpCategory.IsolatedSystolic(1) to 1,
                    ),
                ),
                chart = TrendChartData(points, end - 30 * day, end, yMin = 70, yMax = 150, startLabel = "Oct 29, 2026", endLabel = "Nov 28, 2026"),
                chartDescription = UiText.DynamicString("Trend chart for the last 30 days: 6 readings."),
                isLoading = false,
            ),
            onAction = {},
        )
    }
}
