# Contract: Domain Layer API

**Requirements**: FR-004, FR-011, FR-013 to FR-016, FR-018 | **Constitution**: III

Plain Kotlin in package `dev.bplog.app.domain`, with no Android imports, so it can be tested
first on the JVM. Signatures describe behaviour; exact names may change during
implementation, but each function's behaviour and tests must stay as described here.

```kotlin
object ReadingValidator {
    /** Returns every broken rule from data-model.md "Validation rules"; empty = valid. */
    fun validate(input: ReadingInput, now: Instant): List<ReadingError>
}

object EshClassifier {
    /** ESH 2023 category, rules in research R7. Inputs are already validated. */
    fun classify(systolic: Int, diastolic: Int): BpCategory
}

object ReadingStats {
    /** Summary for readings inside [period] relative to [now]; see data-model ReadingSummary. */
    fun summarize(readings: List<Reading>, period: Period, now: Instant): ReadingSummary
}

object CsvFormatter {
    /** Full file contents per contracts/csv-export.md, readings in any order. */
    fun format(readings: List<Reading>): String
    fun fileName(from: LocalDate, to: LocalDate): String
}

object ReminderSchedule {
    /** Next trigger strictly after [now]; DST rules in data-model.md "Next trigger". */
    fun nextTrigger(reminder: Reminder, now: Instant, zone: ZoneId): Instant
    fun validate(hour: Int, minute: Int, daysOfWeek: Set<DayOfWeek>): List<ReminderError>
}
```

## Required test cases (minimum)

| Function | Cases |
|----------|-------|
| `validate` | each rule's boundary −1, boundary, boundary +1; several errors at once; empty optional fields; future time 59 s vs 61 s |
| `classify` | every row of the FR-011 table at both edges; mixed bands (higher wins); ISH grades 1–3; 139/89 vs 140/89 vs 140/90 |
| `summarize` | the spec US3 example (120/80, 130/85, 140/90 → 130/85); half-up rounding; no pulse values; readings exactly on the period edge; 0 and 1 readings |
| `format` | header; quoting of comma, quote and newline in notes; empty optionals; offset on both sides of a DST change; BOM and CRLF present; notes starting with `=`, `+`, `-`, `@`, tab or CR get a leading `'` (csv-export v2) |
| `nextTrigger` | same day later; next allowed weekday; only Sunday set; DST spring-forward gap; DST fall-back overlap; zone change |
