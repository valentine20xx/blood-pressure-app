# Data Model: PDF Report of Readings and Charts

**Feature**: [spec.md](./spec.md) | **Research**: [research.md](./research.md) | **Date**: 2026-12-06

No database change: the database stays at schema version 2. Everything here is computed from
the stored readings when the user asks for a report, and is never stored. The page layout is
in [contracts/pdf-report.md](./contracts/pdf-report.md).

## ReportRequest

| Field | Type | Rules |
|-------|------|-------|
| `range` | `ExportRequest(from, to)` | Inclusive local dates; a reading is in range when its date in its own zone is (001 data-model "ExportRequest"). `from` ≤ `to`, else `INVALID_RANGE` |
| `createdAt` | Instant | The moment the report is made; shown as "Created on" |
| `zone` | ZoneId | The phone's current zone, for "Created on" and the offset rule (D7) |
| `locale` | Locale | The phone's locale, for dates and numbers (FR-018) |

Preset on the screen (D5): `from` = local date of the oldest reading, `to` = today.

## ReportLabels

Display strings resolved from Android resources and passed to the domain: title, column
headings, category names, arm and position names, "Yes", the ESH note and disclaimer, chart
captions, "not enough data", "no pulse readings", left-out text, "Page %1$d of %2$d". Plain
strings only, so the domain has no Android types.

## ReportContent (domain, unpaginated)

| Part | Content | Rules |
|------|---------|-------|
| `header` | title, period text, created-on text | FR-007, FR-015 |
| `summary` | `ReadingSummary` from `ReadingStats.summarize(readingsInRange)` | Same function as the Summary screen (D4) |
| `totalCount` | Int | All readings in range, with or without values |
| `leftOutCount` | Int | `summary.excludedCount`: readings without systolic and diastolic (FR-010) |
| `bpChart` | `ReportChart` or null | null when `summary.count < 2` ("not enough data for a trend") |
| `pulseChart` | `ReportChart` or null | null when fewer than 2 counted readings have a pulse; the report says so |
| `categories` | ordered `(label, count)` list | From `summary.categoryCounts`, lowest severity first |
| `rows` | `List<ReportRow>` | Every reading in range, newest first, ties by id descending (FR-009) |

### ReportChart

| Field | Type | Rules |
|-------|------|-------|
| `bucket` | `NONE`, `DAY`, `WEEK`, `MONTH` | The smallest that gives ≤ 200 points (D6) |
| `series` | list of `ChartSeries(kind, points)` | Systolic and diastolic, or pulse; one point per reading or per bucket, at the bucket's mean time; bucket values are averages rounded half up |
| `thresholds` | list of Int | 140 and 90 for blood pressure; none for pulse |
| `startMillis`, `endMillis` | Long | The range's first and last instant; x-axis |
| `yMin`, `yMax` | Int | Rounded out to multiples of 20 around the data and the 140/90 thresholds |

Days and weeks are taken in the phone's current zone; weeks start on the locale's first day
of the week.

### ReportRow

| Column | Source | Empty when |
|--------|--------|------------|
| Date and time | `measuredAt` in `zoneId`, localized SHORT, plus " (UTC±hh:mm)" if its offset differs from the phone's zone at that instant | never |
| Sys, Dia, Pulse | stored Int, as is | null |
| Category | category label | no systolic or diastolic |
| Arm, Position | label | null |
| Photo | "Yes" | no photo |
| Note | stored note, as is | null |

## ReportDocument (domain, paginated)

| Field | Type | Rules |
|-------|------|-------|
| `pageWidth`, `pageHeight` | 595, 792 pt | Fits A4 and Letter (D2) |
| `pages` | `List<ReportPage>` | ≥ 1 |
| `ReportPage.items` | positioned text lines, chart boxes, table rows, rules | Every item lies inside the 36 pt margins; footer "Page n of m" on every page |

Invariants tested in `ReportPaginatorTest`: no item outside the margins; every row on exactly
one page and never split; table headings at the top of every table page; rows in the same
order as `ReportContent.rows`; every wrapped line no wider than its column.

## ReportError (domain)

| Error | When | Message |
|-------|------|---------|
| `INVALID_RANGE` | `from` after `to` | "The start date must not be after the end date." (existing string) |
| `NOTHING_TO_REPORT` | no readings in range | "Nothing to report in this date range." |
| `DISK_FULL` | out of storage while writing | "Not enough storage." |
| `UNKNOWN` | anything else | "The report couldn't be created. Nothing was saved." |

## Report screen state

```text
Idle --Save--> PickLocation --cancel--> Idle (nothing written)
PickLocation --uri--> Writing (page n of m) --ok--> Idle + "Report saved"
Idle --Share--> Writing (to cache) --ok--> Chooser --> Idle
Writing --cancel | failure | screen left--> Idle (partial document deleted, cache file deleted)
```

## Delete all data (addition)

Also delete `cacheDir/report/` (FR-021).
