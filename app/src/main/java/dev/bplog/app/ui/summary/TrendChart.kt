package dev.bplog.app.ui.summary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.bplog.app.R
import dev.bplog.app.ui.TestTags

/** Above this many points, markers are left out and the line styles alone tell the series apart. */
private const val MAX_MARKERS = 150

private val ReferenceDash = PathEffect.dashPathEffect(floatArrayOf(4f, 8f))
private val DiastolicDash = PathEffect.dashPathEffect(floatArrayOf(18f, 10f))

private data class ChartColors(val systolic: Color, val diastolic: Color, val reference: Color, val grid: Color)

/**
 * Systolic and diastolic over time (research R8). Systolic is a solid line with circles,
 * diastolic a dashed line with squares, and the ESH thresholds 140/90 are dotted, so the chart
 * never relies on color alone. Screen readers get [description] instead of the drawing.
 */
@Composable
fun TrendChart(data: TrendChartData, description: String, modifier: Modifier = Modifier) {
    val colors = ChartColors(
        systolic = MaterialTheme.colorScheme.primary,
        diastolic = MaterialTheme.colorScheme.tertiary,
        reference = MaterialTheme.colorScheme.error,
        grid = MaterialTheme.colorScheme.outlineVariant,
    )
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .testTag(TestTags.TREND_CHART)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val yLabelWidth = textMeasurer.measure("000", labelStyle).size.width + 6.dp.toPx()
        val xLabelHeight = textMeasurer.measure("Ag", labelStyle).size.height + 6.dp.toPx()
        val left = yLabelWidth
        val right = size.width - 8.dp.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - xLabelHeight

        val span = (data.endMillis - data.startMillis).coerceAtLeast(1L).toFloat()
        val yRange = (data.yMax - data.yMin).coerceAtLeast(1).toFloat()
        fun x(t: Long) = left + (t - data.startMillis) / span * (right - left)
        fun y(v: Int) = bottom - (v - data.yMin) / yRange * (bottom - top)

        // Horizontal grid with value labels.
        val step = if (data.yMax - data.yMin > 160) 40 else 20
        var v = ((data.yMin + step - 1) / step) * step
        while (v <= data.yMax) {
            drawLine(colors.grid, Offset(left, y(v)), Offset(right, y(v)), strokeWidth = 1.dp.toPx())
            val label = textMeasurer.measure(v.toString(), labelStyle)
            drawText(label, topLeft = Offset(left - label.size.width - 4.dp.toPx(), y(v) - label.size.height / 2f))
            v += step
        }

        // ESH reference lines.
        for (ref in listOf(TrendChartData.REFERENCE_SYSTOLIC, TrendChartData.REFERENCE_DIASTOLIC)) {
            drawLine(
                colors.reference.copy(alpha = 0.8f),
                Offset(left, y(ref)),
                Offset(right, y(ref)),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = ReferenceDash,
            )
        }

        // Series.
        val points = data.points
        drawSeries(points.map { Offset(x(it.timeMillis), y(it.systolic)) }, colors.systolic, dashed = false)
        drawSeries(points.map { Offset(x(it.timeMillis), y(it.diastolic)) }, colors.diastolic, dashed = true)
        if (points.size <= MAX_MARKERS) {
            val r = 4.dp.toPx()
            points.forEach { p ->
                drawCircle(colors.systolic, radius = r, center = Offset(x(p.timeMillis), y(p.systolic)))
                drawRect(
                    colors.diastolic,
                    topLeft = Offset(x(p.timeMillis) - r, y(p.diastolic) - r),
                    size = Size(2 * r, 2 * r),
                )
            }
        }

        // Date labels: start and end of the period (formatted by the ViewModel).
        val startLabel = textMeasurer.measure(data.startLabel, labelStyle)
        val endLabel = textMeasurer.measure(data.endLabel, labelStyle)
        drawText(startLabel, topLeft = Offset(left, bottom + 4.dp.toPx()))
        drawText(endLabel, topLeft = Offset(right - endLabel.size.width, bottom + 4.dp.toPx()))
    }
}

private fun DrawScope.drawSeries(points: List<Offset>, color: Color, dashed: Boolean) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    drawPath(
        path,
        color,
        style = Stroke(width = 2.5.dp.toPx(), pathEffect = if (dashed) DiastolicDash else null),
    )
}

/** Explains the line styles; read by screen readers as plain text. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrendChartLegend(modifier: Modifier = Modifier) {
    val systolic = MaterialTheme.colorScheme.primary
    val diastolic = MaterialTheme.colorScheme.tertiary
    val reference = MaterialTheme.colorScheme.error
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LegendItem(stringResource(R.string.chart_legend_systolic)) {
            drawLine(systolic, Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = 2.5.dp.toPx())
            drawCircle(systolic, radius = 4.dp.toPx(), center = center)
        }
        LegendItem(stringResource(R.string.chart_legend_diastolic)) {
            drawLine(diastolic, Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = 2.5.dp.toPx(), pathEffect = DiastolicDash)
            val r = 4.dp.toPx()
            drawRect(diastolic, topLeft = Offset(center.x - r, center.y - r), size = Size(2 * r, 2 * r))
        }
        LegendItem(stringResource(R.string.chart_legend_reference)) {
            drawLine(reference, Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = 1.5.dp.toPx(), pathEffect = ReferenceDash)
        }
    }
}

@Composable
private fun LegendItem(label: String, sample: DrawScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(modifier = Modifier.size(width = 28.dp, height = 12.dp), onDraw = sample)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
