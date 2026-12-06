# Contract: Domain API for the PDF Report

**Feature**: [spec.md](../spec.md) | **Data model**: [data-model.md](../data-model.md)

Everything in `domain/report/` is plain Kotlin (`DomainPurityTest`) and written test-first
(Constitution III).

## ReadingStats (changed)

```kotlin
fun summarize(readings: List<Reading>): ReadingSummary          // new, no period filter
fun summarize(readings: List<Reading>, period: Period, now: Instant): ReadingSummary
    // = summarize(inPeriod(readings, period, now)); behaviour unchanged
```

## ReportBuilder

```kotlin
object ReportBuilder {
    fun build(readings: List<Reading>, request: ReportRequest, labels: ReportLabels): Result<ReportContent, ReportError>
}
```

Required tests:
- Readings outside the range are left out; a reading at 23:30 in its own zone stays on that date.
- `NOTHING_TO_REPORT` for an empty range; `INVALID_RANGE` when `from` > `to`.
- 120/80, 130/85, 140/90 → average 130/85, same as `ReadingStats.summarize` (SC-003).
- Photo-only readings: in `rows`, in `totalCount`, counted in `leftOutCount`, not in charts.
- Rows newest first; values unchanged; empty strings for missing values (never "0").
- Offset shown only when the reading's offset differs from the phone's at that instant.
- `bpChart` null with fewer than 2 counted readings; `pulseChart` null with fewer than 2 pulses.

## ReportCharts

```kotlin
object ReportCharts {
    const val MAX_POINTS = 200
    fun bpChart(readings: List<Reading>, range: ExportRequest, zone: ZoneId, locale: Locale): ReportChart?
    fun pulseChart(readings: List<Reading>, range: ExportRequest, zone: ZoneId, locale: Locale): ReportChart?
}
```

Required tests: 200 readings → `NONE`, 201 on different days → `DAY`; a long history picks
`WEEK` or `MONTH`; bucket averages are rounded half up; `yMin`/`yMax` include 140 and 90.

## ReportPaginator

```kotlin
interface TextMeasurer { fun width(text: String, style: ReportTextStyle): Float }

class ReportPaginator(private val measurer: TextMeasurer) {
    fun paginate(content: ReportContent, labels: ReportLabels): ReportDocument
}
```

Required tests, with a fake measurer (fixed width per character):
- 1 reading → 2 pages (summary, table); footers say "Page 1 of 2" and "Page 2 of 2".
- 1,000 readings → every row on exactly one page, in order; headings on every table page.
- A 500-character note wraps; no line wider than the note column; the row is not split.
- No item outside the margins on any page (SC-005).

## ReportExporter (interface; implemented in data)

```kotlin
interface ReportExporter {
    suspend fun save(targetUri: String, content: ReportContent, onProgress: (page: Int, of: Int) -> Unit): EmptyResult<ReportError>
    suspend fun createShareFile(fileName: String, content: ReportContent, onProgress: (Int, Int) -> Unit): Result<String, ReportError>
    suspend fun cleanOld()
}
```

`save` deletes the target document if it fails or is cancelled (FR-006).
