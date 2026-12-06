# Research: PDF Report of Readings and Charts

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Date**: 2026-12-06

Decisions are numbered D1–D13 (001 used R, 002 P, 003 B). Each gives the decision, the
reason, and the alternatives that were rejected.

## D1. PDF engine: `android.graphics.pdf.PdfDocument`

- **Decision**: draw the report with the Android framework's `PdfDocument` (API 19+) and its
  `Canvas`. Text is drawn with `Canvas.drawText`, charts with paths and shapes.
- **Rationale**: no new dependency (Constitution V). `PdfDocument` uses Skia's PDF backend,
  which writes text as real, embedded-font text, so it can be selected, searched and read
  aloud (FR-017), and draws vector charts that stay sharp when printed.
- **Alternatives rejected**:
  - *iText / OpenPDF / PDFBox-Android*: full PDF libraries with tables and tagged PDF, but
    large, and iText is AGPL. A justified dependency is not needed for a fixed layout.
  - *HTML in a `WebView` printed to PDF*: needs a `WebView` and the print framework, gives
    little control over page breaks and headers, and is hard to test.
  - *Compose to bitmap*: text becomes images, failing FR-017.

## D2. Page size: one size that fits A4 and US Letter

- **Decision**: every page is 595 × 792 pt (A4 width, Letter height) with 36 pt margins.
- **Rationale**: FR-014 asks for both paper sizes without clipping. 595 × 792 fits inside
  both A4 (595 × 842) and Letter (612 × 792), so printing at 100% never cuts anything off on
  either, and there is a single layout to test.
- **Alternatives rejected**: choosing A4 or Letter from the phone's region (two layouts, and
  the phone's region may not be the doctor's printer); A4 only (clipped on Letter at 100%).

## D3. Layout is pure Kotlin; drawing is Android

- **Decision**: split the work in three:
  1. `ReportBuilder` (domain) turns readings, the range and the labels into `ReportContent`:
     summary, chart series, category counts and table rows as display strings.
  2. `ReportPaginator` (domain) lays `ReportContent` out into pages of positioned text lines,
     chart boxes and table rows, using a `TextMeasurer` interface to measure text widths.
  3. `PdfReportRenderer` (data) measures with `Paint.measureText` and draws the laid-out pages
     into a `PdfDocument`.
- **Rationale**: Constitution III says export formatting is test-first in plain Kotlin. Page
  breaks, repeated headers, "Page n of m", note wrapping and "nothing clipped" are the parts
  most likely to go wrong, and with a fake measurer (fixed width per character) they are fast
  JVM tests. The renderer is left with drawing only.
- **Alternatives rejected**: laying out inside the renderer with `StaticLayout` (only
  testable on a device); a generic layout engine (YAGNI).

## D4. Statistics: the same code as the Summary screen

- **Decision**: extract `ReadingStats.summarize(readings: List<Reading>)` from the existing
  `summarize(readings, period, now)`, which then calls it. The report calls the new function
  with the readings in its date range.
- **Rationale**: SC-003 requires the report's averages and category counts to match the
  Summary screen in 100% of cases. Sharing the function guarantees it, including rounding half
  up and the rule that only readings with both systolic and diastolic count (002 P7).
- **Consequence for pulse**: as on the Summary screen, the pulse average and the pulse chart
  use readings that have systolic and diastolic. A reading with a pulse but no blood pressure
  values (only possible with a photo) is in the table and in the "left out" count. This keeps
  the pulse chart and the pulse average consistent with each other and with the app.

## D5. Report range: `ExportRequest`, preset to all readings

- **Decision**: reuse `ExportRequest(from, to)` (inclusive local dates, each reading judged by
  its date in its own zone, 001 data-model). The screen presets `from` to the local date of
  the oldest reading and `to` to today (FR-002, clarification).
- **Rationale**: the CSV export and the report then include exactly the same readings for the
  same dates, and the range rules are already tested. If readings are added while the screen
  is open, the preset is not moved; the user's dates stay as they are.

## D6. Charts: every reading, or averages per day, week or month

- **Decision**: the chart plots each reading when there are at most 200 readings with values.
  Above that it plots the average per day, then per week, then per month: the first of these
  that gives at most 200 points. The chart's caption says which ("Each point is a daily
  average"). Averages are rounded half up, like the Summary screen.
- **Rationale**: 10,000 points in a 520 pt wide chart is a solid block (edge case "Many
  readings"). An average is labelled as such, so no value is presented as measured, and the
  table still lists every reading exactly (Constitution II). 200 points is about 2.5 pt per
  point, the densest that still shows a line.
- **Style**: as `TrendChart` on screen (001 R8): systolic a solid line with circles, diastolic
  a dashed line with squares, the ESH 140/90 thresholds dotted; markers are left out above 150
  points. The pulse chart is a solid line with triangles. All black and greys (D8).

## D7. Table rows: newest first, strings made in the domain

- **Decision**: `ReportBuilder` turns each reading into a row of display strings: date and
  time, systolic, diastolic, pulse, category, arm, position, photo ("Yes" or empty) and note.
  Times use `DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)` with the phone's locale
  in the reading's own zone; when that zone's offset at that moment differs from the phone's
  current zone's, " (UTC+02:00)" is appended (FR-018). Empty values are empty cells, never
  "0" or "–" placeholders (FR-011).
- **Rationale**: all of this is formatting the constitution wants tested on the JVM, and
  `java.time` localization runs there. Label strings (column headings, category names, arm,
  position, "Yes") come from Android resources through a `ReportLabels` value, so the domain
  stays free of Android types.
- **Column widths** (523 pt usable): date 92, sys 30, dia 30, pulse 32, category 92, arm 36,
  position 44, photo 30, note the rest (137). Long category names and notes wrap within the
  row; a note of 500 characters wraps to at most about 16 lines, so any row fits on one page.

## D8. Look: black on white, 9 pt table, 10 pt body

- **Decision**: body text 10 pt, table 8.5 pt, headings 14 pt bold, default system typeface.
  Only black and greys, so a grayscale print looks the same as on screen (FR-016). Table rows
  are separated by thin grey lines; alternate rows are not shaded.
- **Rationale**: the app's theme, dark mode and font scale do not apply to a printed
  document (edge cases "Dark theme", "Large text setting"). 8.5 pt is the smallest size that
  stays comfortably readable on paper with nine columns.

## D9. Page structure

- **Decision**:
  - **Page 1**: title "Blood pressure report", period, "Created on", reading count and left-out
    count, averages, lowest and highest values, the blood pressure chart with legend, the
    pulse chart (or "No readings with a pulse in this period"), category counts with the ESH
    2023 note and the disclaimer. If these don't fit, they continue on page 2.
  - **Table pages**: column headings repeated at the top of every page.
  - **Every page**: a footer with the title, the period and "Page n of m" (FR-015).
- **Rationale**: the doctor sees the overview first (US2), and every printed page can be
  understood alone (US3). "Page n of m" needs the total, so pagination is done fully before
  drawing; D3 makes that natural.

## D10. Save and share flow, like the CSV export and the backup

- **Decision**:
  - **Save**: the system "create document" screen (`application/pdf`, suggested name from
    FR-005), then the PDF is written straight to that URI. If writing fails or is cancelled,
    the document is deleted with `DocumentsContract.deleteDocument` (FR-006), as the backup
    does (003 B4).
  - **Share**: the PDF is written to `cacheDir/report/` and shared through the existing
    `FileProvider` and a chooser. The folder is emptied when the report screen opens, at app
    start, and by "Delete all data" (FR-021).
  - Generation runs on a background dispatcher; progress is the number of pages drawn, and
    cancelling stops between pages.
- **Rationale**: reuses patterns that already passed validation in 001 and 003, needs no
  storage permission, and no file leaves the app without the user picking a destination
  (Constitution I).

## D11. Screen and navigation: a separate "PDF report" screen

- **Decision**: a new History menu item "PDF report" opens a `ReportScreen` with From and To
  dates (preset per D5), the number of readings in the range, a note that the report holds
  health data and has no password (FR-020), and **Save to device** and **Share** buttons.
  The CSV export screen is unchanged.
- **Rationale**: FR-001 allows 3 interactions from History: ⋮, PDF report, Save or Share. A
  format choice on the Export screen would need a fourth, and the two screens have different
  presets (last 30 days for CSV, all readings for the report). The spec's assumption that the
  PDF sits "on the same Export path" was updated to "next to the CSV export in the same menu".
- **Alternatives rejected**: a dialog with the warning before every save (one more tap, and
  the CSV export shows its privacy note the same way, as text on the screen).

## D12. Limits of accessibility in the PDF

- **Decision**: rely on real text for search, selection and read-aloud (FR-017). The PDF is
  not tagged (no structure tree), so screen readers read it in drawing order. The renderer
  draws in reading order: page header, then rows left to right, top to bottom.
- **Rationale**: `PdfDocument` cannot write tagged PDF, and a library that can (D1) would be a
  large dependency. Drawing order gives a sensible reading order in practice. Recorded so the
  validation checks it with a PDF reader's read-aloud.

## D13. Version

- **Decision**: `versionCode 3`, `versionName 0.3.0`.
- **Rationale**: a new user-facing feature after 0.2.0 (003). The branch `004-pdf-report`
  should start from `003-data-backup`, because 003 is not merged into `main` yet and this
  feature changes files 003 also changed (`DeviceDataWiper`, `file_paths.xml`, History menu).
