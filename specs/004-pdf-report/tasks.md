---

description: "Task list for the PDF report of readings and charts"
---

# Tasks: PDF Report of Readings and Charts

**Input**: Design documents from `/specs/004-pdf-report/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md),
[data-model.md](./data-model.md), [contracts/](./contracts/), [quickstart.md](./quickstart.md)

**Tests**: Required. Constitution III makes export formatting test-first in plain Kotlin and
asks for a UI test per flow. Write each test task first and see it fail before the matching
implementation task.

**Organization**: Tasks are grouped by user story so each story can be built and checked on
its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on unfinished tasks)
- **[Story]**: The user story the task belongs to (US1, US2, US3)

## Path Conventions

Single `:app` module. Abbreviations used below:
- `main/` = `app/src/main/java/dev/bplog/app/`
- `test/` = `app/src/test/java/dev/bplog/app/`
- `androidTest/` = `app/src/androidTest/java/dev/bplog/app/`
- `res/` = `app/src/main/res/`

---

## Phase 1: Setup

**Purpose**: Version, file sharing path and strings

- [x] T001 Bump `versionCode` to 3 and `versionName` to 0.3.0 in `app/build.gradle.kts` (research D13)
- [x] T002 [P] Add `<cache-path name="report" path="report/" />` to `res/xml/file_paths.xml` (research D10)
- [x] T003 [P] Add report strings to `res/values/strings.xml`: menu item, screen title, intro, privacy note, count plural, "Nothing to report in this date range.", "Report saved", "Creating report… page %1$d of %2$d", Cancel, the `ReportLabels` texts from data-model.md "ReportLabels" and the error messages from data-model.md "ReportError" (wording from contracts/ui-navigation.md and contracts/pdf-report.md)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Shared models, the statistics refactor, the exporter interface and cleanup

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

- [x] T004 [P] Write tests for `ReadingStats.summarize(readings: List<Reading>)` in `test/domain/ReadingStatsTest.kt`: same results as the period overload for the same readings, photo-only readings in `excludedCount` (research D4)
- [x] T005 Extract `summarize(readings: List<Reading>)` in `main/domain/ReadingStats.kt` and make `summarize(readings, period, now)` call it; existing tests stay green
- [x] T006 [P] Create `main/domain/report/ReportModels.kt`: `ReportRequest` (data-model.md `ReportRequest.range`, `.createdAt`, `.zone`, `.locale`), `ReportLabels`, `ReportContent` (data-model.md `ReportContent.header` … `.rows`), `ReportChart` (data-model.md `ReportChart.bucket`, `.points`, `.startMillis`, `.endMillis`, `.yMin`, `.yMax`), `ReportRow`, `ReportDocument` and `ReportPage` (data-model.md `ReportDocument.pageWidth`, `.pageHeight`, `.pages`, `ReportPage.items`), `ReportTextStyle`, `ReportError` (data-model.md "ReportError")
- [x] T007 [P] Create the `ReportExporter` interface in `main/domain/report/ReportExporter.kt` and the `TextMeasurer` interface in `main/domain/report/TextMeasurer.kt` (contracts/domain-api.md)
- [x] T008 [P] Create `test/fakes/FakeReportExporter.kt`: records calls, configurable result, an `afterProgress` hook as in `FakeBackupRepository`
- [x] T009 [P] Create `test/fakes/FixedWidthMeasurer.kt`: width = characters × a per-style constant, for paginator tests
- [x] T010 Delete `cacheDir/report/` in `main/data/DeviceDataWiper.kt` (constant `REPORT_SHARE_DIR`) and add the check to `androidTest/data/DataWiperTest.kt` (FR-021, data-model.md "Delete all data")

**Checkpoint**: Foundation ready; the domain compiles and `DomainPurityTest` passes

---

## Phase 3: User Story 1 - Create a PDF report for the doctor (Priority: P1) 🎯 MVP

**Goal**: From History, pick a date range (preset to all readings), then save or share a PDF
with a short summary and a table of every reading.

**Independent Test**: With readings stored, create the report, open it in a PDF viewer and
check every reading appears with its values.

### Tests for User Story 1 ⚠️

> Write these first and see them fail.

- [x] T011 [P] [US1] `test/domain/report/ReportBuilderTest.kt`, rows and range: readings outside the range left out, the 23:30 own-zone case (data-model.md `ReportRequest.range`), `NOTHING_TO_REPORT`, `INVALID_RANGE`, rows newest first with ties by id descending, values unchanged, empty strings for null values, "Yes" for photos, category labels, `totalCount` (data-model.md `ReportRow`, `ReportContent.rows`, `ReportContent.totalCount`)
- [x] T012 [P] [US1] `test/domain/report/ReportPaginatorTest.kt`, basics: 1 reading → summary page plus table page; 1,000 readings each on exactly one page in order; a 500-character note wraps with no line wider than its column and the row is not split (contracts/domain-api.md "ReportPaginator")
- [x] T013 [P] [US1] `test/ui/report/ReportViewModelTest.kt`: preset From = oldest reading's local date and To = today (research D5); live count; buttons off for an empty or invalid range; Save sends `ChooseSaveLocation` with `bp-log-report_<from>_<to>.pdf` (FR-005); cancel at the system screen does nothing; progress state; Cancel stops and calls nothing further; Share sends `Share(uri)`; errors become messages; `cleanOld` on start
- [x] T014 [P] [US1] `androidTest/data/ReportRenderTest.kt`: a real report of seeded readings is written to a file and opened with `PdfRenderer`; page count matches the paginator; every page is 595 × 792; on API 35+ every reading's systolic, diastolic and note are found in the page text (SC-003, FR-017)
- [x] T015 [P] [US1] `androidTest/ui/ReportFlowTest.kt`: History ⋮ → PDF report → Save with the create-document intent stubbed by espresso-intents → "Report saved" and a non-empty PDF at the stubbed URI; Share → chooser intent with one `application/pdf` stream; an empty range shows "Nothing to report in this date range."; a failure deletes the target document (FR-006)

### Implementation for User Story 1

- [x] T016 [US1] Implement `ReportBuilder.build` rows, header and counts in `main/domain/report/ReportBuilder.kt` (research D5, D7; data-model.md `ReportRow`, `ReportContent.header`, `ReportContent.totalCount`); charts and categories come in US2 (leave them null and empty)
- [x] T017 [US1] Implement `ReportPaginator` in `main/domain/report/ReportPaginator.kt`: summary block, table starting on a new page with the column widths of research D7, word wrapping per cell (breaking words longer than a column), rows never split (research D3, D9)
- [x] T018 [US1] Implement `PdfReportRenderer` in `main/data/report/PdfReportRenderer.kt`: `Paint`-based `TextMeasurer` (sizes and weights from research D8), draws `ReportDocument` pages into a `PdfDocument` in reading order (research D12), reports progress per page, checks for cancellation between pages
- [x] T019 [US1] Implement `AndroidReportExporter` in `main/data/report/AndroidReportExporter.kt`: `save` streams to the SAF URI and deletes the document with `DocumentsContract.deleteDocument` on failure or cancellation; `createShareFile` writes to `cacheDir/report/` and returns a `FileProvider` URI; `cleanOld`; `ENOSPC` → `DISK_FULL` (research D10)
- [x] T020 [US1] Wire `ReportExporter` in `main/AppContainer.kt` and clean `cacheDir/report/` at app start
- [x] T021 [US1] Implement `ReportViewModel` (State, Action, Event) in `main/ui/report/ReportViewModel.kt`, plus `ReportLabels` from resources in `main/ui/report/ReportLabelsFactory.kt` (data-model.md "Report screen state")
- [x] T022 [US1] Implement `ReportRoot` and `ReportScreen` in `main/ui/report/ReportScreen.kt`: date fields and pickers, count, privacy note (FR-020), Save to device and Share, progress with Cancel; create-document and chooser launchers (contracts/ui-navigation.md)
- [x] T023 [US1] Add `ReportRoute` in `main/ui/navigation/Routes.kt` and `BpLogNavHost.kt`, and the "PDF report" menu item after Export in `main/ui/history/HistoryScreen.kt`
- [x] T024 [US1] Map `ReportError` to `UiText` in `main/ui/util/` next to the existing error mappers

**Checkpoint**: A report with header, counts and the full reading table can be saved and shared

**MVP implementation notes (2026-12-06)**:
- `TextMeasurer` lives in `ReportModels.kt` next to the other report types instead of its own
  file (T007), together with `ReportLayout` (page size, margins, column widths, file name).
- The paginator already repeats the column headings on every table page and keeps 18 pt free
  for the footer; T035 is left with the footers and "Page n of m".
- The "failure deletes the target document" check (T015) is in `ReportRenderTest`
  (`cancellingDeletesThePartialFile`), at exporter level, because a write failure can't be
  forced through the UI.
- `ReportLabels` are read from resources each time a report is made, so a language change
  applies without restarting the screen.
- Results: 316 unit tests pass (32 new for the report); on the emulator (API 37.2)
  `ReportRenderTest` (4), `ReportFlowTest` (3) and `DataWiperTest` pass; lint 0 errors, no new
  warnings. A sample 90-reading report was checked by eye: 5 pages of 595 × 792 pt, wrapped
  notes and categories, rows not split, `pdftotext` reads every cell, `pdfimages` lists none.

---

## Phase 4: User Story 2 - Charts and summary in the report (Priority: P2)

**Goal**: Page 1 shows averages, lowest and highest values, the blood pressure and pulse
charts, and category counts with the ESH note and disclaimer.

**Independent Test**: Create a report for known readings; averages, ranges and category counts
match a hand calculation and the Summary screen, and every reading with values is in the chart.

### Tests for User Story 2 ⚠️

- [x] T025 [P] [US2] `test/domain/report/ReportChartsTest.kt`: 200 readings → `NONE`; 201 on different days → `DAY`; long histories → `WEEK` or `MONTH`; bucket averages rounded half up; `yMin`/`yMax` multiples of 20 including 140 and 90; fewer than 2 points → null; pulse chart only from readings with systolic and diastolic (research D4, D6; data-model.md `ReportChart.bucket`, `.points`, `.yMin`, `.yMax`)
- [x] T026 [P] [US2] Extend `test/domain/report/ReportBuilderTest.kt`: 120/80, 130/85, 140/90 → 130/85, equal to `ReadingStats.summarize` (SC-003); `leftOutCount` for photo-only readings; categories in severity order with labels; `bpChart` null below 2 readings (data-model.md `ReportContent.summary`, `.leftOutCount`, `.bpChart`, `.pulseChart`, `.categories`)
- [x] T027 [P] [US2] Extend `test/domain/report/ReportPaginatorTest.kt`: page 1 holds, in order, the summary lines, the chart boxes or the "not enough data" text, the pulse chart or its text, the categories with the ESH note and disclaimer (contracts/pdf-report.md "Page 1"); the left-out sentence only when `leftOutCount` > 0; overflow continues on page 2 before the table
- [x] T028 [P] [US2] Extend `androidTest/data/ReportRenderTest.kt`: on API 35+ page 1 text contains the averages, the category labels and the disclaimer

### Implementation for User Story 2

- [x] T029 [US2] Implement `ReportCharts` in `main/domain/report/ReportCharts.kt` (research D6)
- [x] T030 [US2] Add summary, charts and categories to `ReportBuilder.build` in `main/domain/report/ReportBuilder.kt` using `ReadingStats.summarize(list)` (research D4)
- [x] T031 [US2] Lay out page 1 in `main/domain/report/ReportPaginator.kt`: summary lines, chart boxes with legend and caption, category lines with bars, ESH note and disclaimer (research D9)
- [x] T032 [US2] Draw the charts and category bars in `main/data/report/PdfReportRenderer.kt`: axes with labels and units, grid, dotted 140/90 thresholds, systolic solid with circles, diastolic dashed with squares, pulse solid with triangles, markers left out above 150 points, black and greys only (research D6, D8)

**Checkpoint**: The report has the full summary page; US1 still works

**US2 implementation notes (2026-12-06)**:
- `ReportChart` holds a list of `ChartSeries` (systolic, diastolic or pulse) instead of one
  list of points with several values, so the pulse chart uses the same type. The data-model
  and contract were updated.
- The T025 case "201 readings on different days → DAY" was wrong: 201 days give 201 daily
  points, so the chart moves on to weeks. The test uses 201 readings on 101 days instead, and
  contracts/domain-api.md says so.
- With one reading that has a pulse, the pulse section says "Not enough data for a trend"; with
  none, "No readings with a pulse in this period."
- Each block on page 1 (a chart with its heading, legend and caption, or the categories with
  the ESH note) is kept whole; a block that doesn't fit moves to page 2, before the table.
- After a visual check the chart's unit label was moved up (17 pt) so it no longer touches the
  top value label.
- Results: 339 unit tests pass (23 new); `ReportRenderTest` (5) and `ReportFlowTest` (3) pass
  on the emulator, including page 1 text on API 37; lint 0 errors, no new warnings. Samples of
  90 readings (individual points) and 1,500 readings over 3 years (weekly averages, 43 pages)
  checked by eye.

---

## Phase 5: User Story 3 - Readable on paper and on screen (Priority: P3)

**Goal**: Every page can be understood alone, prints in grayscale on A4 and Letter, and shows
times correctly across zones and locales.

**Independent Test**: Print 3 months of readings in grayscale on A4 and Letter: nothing cut
off, every page has the footer, table pages repeat the headings.

### Tests for User Story 3 ⚠️

- [x] T033 [P] [US3] Extend `test/domain/report/ReportPaginatorTest.kt`: footer with title, period and "Page n of m" on every page; headings at the top of every table page; no item outside the 36 pt margins on any page, for 1, 45, 46 and 1,000 rows and for 500-character notes (FR-014, FR-015, SC-005)
- [x] T034 [P] [US3] Extend `test/domain/report/ReportBuilderTest.kt`: " (UTC+02:00)" only when the reading's offset differs from the phone's zone at that instant, including a DST case; localized date formats for `Locale.US`, `Locale.GERMANY` and `Locale("ru")`; period and created-on texts (FR-018; data-model.md `ReportRequest.zone`, `ReportRequest.locale`)

### Implementation for User Story 3

- [x] T035 [US3] Add footers and repeated table headings, with the total page count filled in after pagination, in `main/domain/report/ReportPaginator.kt` (research D9)
- [x] T036 [US3] Add the zone offset rule and localized formats in `main/domain/report/ReportBuilder.kt` (research D7)
- [x] T037 [US3] Draw footers and thin grey row rules, and set the document's title and creator, in `main/data/report/PdfReportRenderer.kt` (contracts/pdf-report.md "File")

**Checkpoint**: All user stories work on their own and together

**US3 implementation notes (2026-12-06)**:
- Footers are added after pagination, when the page count is known: title and period on the
  left (shortened with "…" if they would reach the page number), "Page n of m" right-aligned,
  in the 18 pt kept free since US1. `ReportContent.pageOf` carries the label.
- The offset rule compares the reading's offset with the phone zone's offset at the same
  instant, so it follows daylight saving time (Lagos shows "UTC+01:00" in July but not in
  January when the phone is in Berlin). UTC is written "UTC+00:00". In the 92 pt date column
  the offset wraps onto a second line.
- Java formats US times with a narrow no-break space before "AM"; the test accepts it.
- T037: `PdfDocument` has no API for a document title or creator and writes only
  "Producer: Skia/PDF". contracts/pdf-report.md now says the file carries no metadata, which
  also means nothing about the user is in its properties. Footers are ordinary text items and
  the grey row rules came with US1, so the renderer needed no change.
- Results: 347 unit tests pass (8 new); `ReportRenderTest` (5, now also checking "Page 1 of n")
  and `ReportFlowTest` (3) pass on the emulator; lint 0 errors, no new warnings. A 120-reading
  sample with readings from New York was printed with Ghostscript in grayscale at 100% on A4
  and on Letter: nothing cut off, footers on every page, headings repeated, series told apart.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [x] T038 [P] Add the report screen idle, with a range error and while writing to `androidTest/ui/FontScaleAndThemeTest.kt` at 200% font, light and dark (FR-022)
- [x] T039 [P] Add `androidTest/data/ReportPerformanceTest.kt`: 1,000 readings ≤ 10 s and 10,000 readings ≤ 60 s from request to finished file (SC-002)
- [x] T040 [P] Accessibility review of `main/ui/report/ReportScreen.kt`: heading semantics, labelled date fields, live regions for count and progress, 48 dp targets (contracts/ui-navigation.md "Accessibility")
- [x] T041 [P] Add `ReportSourceHygieneTest` in `test/domain/report/` like `BackupSourceHygieneTest`: no `Log.`, `println(` or `printStackTrace(` in report sources (report contents are health data)
- [x] T042 [P] Update `README.md`: the PDF report, what it contains, that it has no password and no photos
- [x] T043 Run `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug :app:assembleRelease` on the emulator only (`ANDROID_SERIAL=emulator-5554`); release smoke test with a throwaway key, deleted afterwards
- [x] T044 Run [quickstart.md](./quickstart.md): privacy checks, manual scenarios, `pdftotext`, `pdfimages`, grayscale print on A4 and Letter, three viewers; record results in `specs/004-pdf-report/checklists/validation.md`

**Polish notes**: T040 needed no code change; the screen already had heading semantics,
labelled date fields, live regions and 48 dp targets. T039 lives in `androidTest/` at the
package root next to the other performance tests. T043: 348 unit tests, 145 device tests, lint
0 errors, signed release 2.90 MB with permissions unchanged. T044: see
[checklists/validation.md](./checklists/validation.md).

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: none.
- **Foundational (Phase 2)**: after Setup; blocks all stories.
- **US1 (Phase 3)**: after Foundational.
- **US2 (Phase 4)** and **US3 (Phase 5)**: after US1, because they extend the builder,
  paginator and renderer that US1 creates. US2 and US3 touch the same three files, so do them
  one after the other.
- **Polish (Phase 6)**: after the stories you want to ship.

### Within Each Story

- Tests first and failing, then implementation.
- Domain (builder, charts, paginator) before the renderer, renderer before the exporter,
  exporter before the ViewModel and screen.

### Parallel Opportunities

- T002 and T003.
- T004, T006, T007, T008, T009 (different files).
- All US1 test tasks T011–T015; all US2 test tasks T025–T028; T033 and T034.
- Polish T038–T042.

---

## Parallel Example: User Story 1

```text
Task: "ReportBuilderTest rows and range in test/domain/report/ReportBuilderTest.kt"
Task: "ReportPaginatorTest basics in test/domain/report/ReportPaginatorTest.kt"
Task: "ReportViewModelTest in test/ui/report/ReportViewModelTest.kt"
Task: "ReportRenderTest in androidTest/data/ReportRenderTest.kt"
Task: "ReportFlowTest in androidTest/ui/ReportFlowTest.kt"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Phase 1 and Phase 2.
2. Phase 3 (US1): a PDF with the header, counts and the full table, saved or shared.
3. **Stop and validate**: open the PDF on the desktop; every reading is there.

### Incremental Delivery

1. Setup + Foundational.
2. US1 → validate → commit (MVP).
3. US2 → charts and summary → validate → commit.
4. US3 → footers, headings, zones, print check → validate → commit.
5. Polish → full test run, quickstart, validation record → commit.

## Notes

- Create branch `004-pdf-report` from `003-data-backup` before implementing (research D13).
- Device tests run on the emulator only; they clear the app's data.
- Commit after each phase.
