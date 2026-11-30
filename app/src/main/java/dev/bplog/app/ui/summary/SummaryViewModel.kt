package dev.bplog.app.ui.summary

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bplog.app.R
import dev.bplog.app.domain.ReadingLocalDataSource
import dev.bplog.app.domain.ReadingStats
import dev.bplog.app.domain.model.Period
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.model.ReadingSummary
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** One plotted reading. */
data class ChartPoint(val timeMillis: Long, val systolic: Int, val diastolic: Int)

/**
 * Everything the trend chart needs, already scaled: the chart only draws (research R8).
 * The y range always includes the ESH reference lines at [REFERENCE_DIASTOLIC] and
 * [REFERENCE_SYSTOLIC], with a margin rounded to tens.
 */
@Stable
data class TrendChartData(
    val points: List<ChartPoint>,
    val startMillis: Long,
    val endMillis: Long,
    val yMin: Int,
    val yMax: Int,
    /** Date labels for the two ends of the x-axis. */
    val startLabel: String = "",
    val endLabel: String = "",
) {
    companion object {
        const val REFERENCE_SYSTOLIC = 140
        const val REFERENCE_DIASTOLIC = 90
        private const val MARGIN = 10

        fun from(
            readings: List<Reading>,
            startMillis: Long,
            endMillis: Long,
            startLabel: String = "",
            endLabel: String = "",
        ): TrendChartData {
            // Only readings with both values are charted (specs/002-reading-photo P7).
            val points = readings.mapNotNull { r ->
                val systolic = r.systolic ?: return@mapNotNull null
                val diastolic = r.diastolic ?: return@mapNotNull null
                ChartPoint(r.measuredAt.toEpochMilli(), systolic, diastolic)
            }
            val low = minOf(points.minOfOrNull { it.diastolic } ?: REFERENCE_DIASTOLIC, REFERENCE_DIASTOLIC) - MARGIN
            val high = maxOf(points.maxOfOrNull { it.systolic } ?: REFERENCE_SYSTOLIC, REFERENCE_SYSTOLIC) + MARGIN
            return TrendChartData(
                points = points,
                startMillis = startMillis,
                endMillis = endMillis,
                yMin = (Math.floorDiv(low, 10) * 10).coerceAtLeast(0),
                yMax = Math.floorDiv(high + 9, 10) * 10,
                startLabel = startLabel,
                endLabel = endLabel,
            )
        }
    }
}

@Stable
data class SummaryState(
    val period: Period = Period.LAST_30_DAYS,
    val summary: ReadingSummary = ReadingSummary.EMPTY,
    /** Null when there are fewer than 2 readings in the period. */
    val chart: TrendChartData? = null,
    /** What screen readers announce instead of the chart drawing. */
    val chartDescription: UiText? = null,
    /** "n readings without values aren't included" when photo readings were left out (feature 002). */
    val excludedMessage: UiText? = null,
    val isLoading: Boolean = true,
)

sealed interface SummaryAction {
    data class OnPeriodChange(val period: Period) : SummaryAction

    /** Navigation, handled by the Root composable. */
    data object OnExportClick : SummaryAction
}

/** Averages, trend chart and category counts for a chosen period (user story 3). */
class SummaryViewModel(
    dataSource: ReadingLocalDataSource,
    private val clock: () -> Instant,
    private val zone: () -> ZoneId,
) : ViewModel() {

    private val period = MutableStateFlow(Period.LAST_30_DAYS)
    private val dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

    val state: StateFlow<SummaryState> = combine(dataSource.observeAll(), period) { readings, period ->
        val now = clock()
        val summary = ReadingStats.summarize(readings, period, now)
        val chart = if (summary.enoughForTrend) {
            val selected = ReadingStats.inPeriod(readings, period, now)
            val start = period.length?.let { now.minus(it) } ?: selected.first().measuredAt
            TrendChartData.from(
                readings = selected,
                startMillis = start.toEpochMilli(),
                endMillis = now.toEpochMilli(),
                startLabel = start.atZone(zone()).format(dateFormatter),
                endLabel = now.atZone(zone()).format(dateFormatter),
            )
        } else {
            null
        }
        SummaryState(
            period = period,
            summary = summary,
            chart = chart,
            chartDescription = chart?.let { chartDescription(period, summary) },
            excludedMessage = summary.excludedCount.takeIf { it > 0 }?.let {
                UiText.PluralResource(R.plurals.readings_without_values, it, listOf(it))
            },
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SummaryState())

    fun onAction(action: SummaryAction) {
        when (action) {
            is SummaryAction.OnPeriodChange -> period.value = action.period
            SummaryAction.OnExportClick -> Unit
        }
    }

    private fun chartDescription(period: Period, s: ReadingSummary): UiText = UiText.StringResource(
        R.string.chart_description,
        listOf(
            UiText.StringResource(period.descriptionRes()),
            UiText.PluralResource(R.plurals.readings_count, s.count, listOf(s.count)),
            s.avgSystolic ?: 0,
            s.avgDiastolic ?: 0,
            s.minSystolic ?: 0,
            s.maxSystolic ?: 0,
            s.minDiastolic ?: 0,
            s.maxDiastolic ?: 0,
        ),
    )

    private fun Period.descriptionRes(): Int = when (this) {
        Period.LAST_7_DAYS -> R.string.period_desc_7_days
        Period.LAST_30_DAYS -> R.string.period_desc_30_days
        Period.LAST_90_DAYS -> R.string.period_desc_90_days
        Period.ALL_TIME -> R.string.period_desc_all
    }
}
