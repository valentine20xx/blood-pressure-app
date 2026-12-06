# Implementation Plan: PDF Report of Readings and Charts

**Branch**: `004-pdf-report` (not created; current branch `003-data-backup`, research D13) | **Date**: 2026-12-06 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/004-pdf-report/spec.md`

## Summary

Users create one PDF with a summary, a blood pressure chart, a pulse chart, category counts
and a table of every reading in a date range (preset to all readings), then save or share it.

Technical approach:
- **Content and layout in pure Kotlin**: `ReportBuilder` turns readings into display content
  using the same `ReadingStats` code as the Summary screen. `ReportPaginator` lays it out into
  fixed 595 × 792 pt pages (fits A4 and Letter) through a `TextMeasurer` interface, so page
  breaks, repeated headings and "Page n of m" are JVM-tested.
- **Drawing with the Android framework**: `PdfDocument` and `Canvas`, giving real text and
  vector charts. No new library.
- **Save and share** like the CSV export and the backup: the system "create document" screen
  or a `FileProvider` share from `cacheDir/report/`; partial files are deleted.
- **A new "PDF report" screen** next to Export in the History menu.

## Technical Context

**Language/Version**: Kotlin 2.4.21, bytecode target 17. Unchanged.

**Primary Dependencies**: as in 001–003. No new library: `android.graphics.pdf.PdfDocument`
(API 19+), `java.time` localized formatters.

**Storage**: none new in the database (schema v2). One new cache folder, `cacheDir/report/`,
for shared reports only.

**Testing**:
- JVM tests, written first: `ReadingStats.summarize(list)`, `ReportBuilder`, `ReportCharts`,
  `ReportPaginator` (fake measurer), `ReportViewModel`.
- Instrumented: `ReportRenderTest` (a real PDF read back with `PdfRenderer`; text checked on
  API 35+), `ReportFlowTest` (espresso-intents), `DataWiperTest` and `FontScaleAndThemeTest`
  extended, a performance test for 10,000 readings.

**Target Platform**: Android 8.0+ (`minSdk 26`), `compileSdk` 37.2, `targetSdk 37`.

**Project Type**: mobile-app (single `:app` module)

**Performance Goals**: 1,000 readings within 10 s and 10,000 within 60 s (SC-002). Memory is
bounded by drawing page by page; `PdfDocument` keeps finished pages in native memory, about
250 text-only pages for 10,000 readings.

**Constraints**:
- No network, no new permission (FR-019).
- No photos in the report (FR-013).
- Values exactly as stored; nothing estimated (FR-011).
- Grayscale-readable (FR-016); real text (FR-017).
- TalkBack and 200% font on the screen (FR-022).

**Scale/Scope**:
- 3 user stories, 22 functional requirements.
- 1 new screen and 1 menu item.
- A new `domain/report` package and a `data/report` renderer and exporter.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.* Constitution
**v1.1.0**.

| Principle / constraint | Requirement | Pre-research | Post-design | Evidence |
|------------------------|-------------|--------------|-------------|----------|
| I. Privacy & local-first | Data leaves only by explicit user action, and the user sees what is shared; no network; permissions only when needed; photos stay private; delete all | ✅ | ✅ | D10: save or share only after a tap and a system pick; the screen says what the report holds and that it has no password (FR-020, ui-navigation.md); no permission; FR-013: no photos in the PDF; FR-021: `cacheDir/report/` deleted on screen open, at start and by "Delete all data" |
| II. Data integrity | Values never changed; nothing estimated; averages and categories only from readings with the values, and say what was left out; categories cite ESH and are informational | ✅ | ✅ | D4: same `ReadingStats` code as Summary; D7: values printed as stored, empty cells for missing ones; D6: chart averages are labelled as averages; contract "Page 1" item 3 states the left-out count; item 8 the ESH note and disclaimer |
| III. Test-first | Export formatting in plain Kotlin, tests first; a UI test per flow | ✅ | ✅ | D3: builder, charts and paginator in `domain/report/` (`DomainPurityTest`) with the cases in contracts/domain-api.md; `ReportFlowTest` for save and share |
| IV. Fast, accessible | ≤ 3 interactions; TalkBack; 200% font; 48 dp; not color-only; light and dark; offline | ✅ | ✅ | D11: ⋮ → PDF report → Save/Share; ui-navigation.md accessibility; D8: PDF black and greys with line styles and markers; D12: real text, drawn in reading order |
| V. Simplicity & standards | YAGNI; justify non-Jetpack dependencies; recommended architecture | ✅ | ✅ | No library (D1 rejected iText, PDFBox, WebView); one screen; one fixed page size (D2); `ReportExporter` interface in domain, implementation in data; MVI ViewModel with `StateFlow` |
| Tech constraints | Kotlin, Compose M3; R8; CSV export kept; no silent cloud backup | ✅ | ✅ | CSV export unchanged; `cacheDir` is never backed up; release smoke test of the report |
| Workflow gates | Unit, instrumented, lint, release build; call out schema, validation and export changes | ✅ | ✅ | Called out below |

**Changes the constitution requires to be called out**:
- **Database schema**: none.
- **Validation rules**: none.
- **Export format**: the CSV is unchanged. A **new export format**, the PDF report (version
  1), is added as a user-facing contract ([contracts/pdf-report.md](./contracts/pdf-report.md))
  and reviewed against I and II in the table above.

**Result**: PASS, before and after design. No Complexity Tracking entries.

## Project Structure

### Documentation (this feature)

```text
specs/004-pdf-report/
├── plan.md              # This file
├── research.md          # Phase 0: decisions D1–D13
├── data-model.md        # Phase 1: request, content, document, errors, screen state
├── quickstart.md        # Phase 1: checks and manual validation
├── contracts/
│   ├── pdf-report.md    # What the PDF contains, page by page (version 1)
│   ├── domain-api.md    # Domain API and required test cases
│   └── ui-navigation.md # Report screen, flows, accessibility
├── checklists/
│   └── requirements.md  # Spec quality checklist
└── tasks.md             # Phase 2 output (/speckit-tasks, not created here)
```

### Source Code (repository root)

New files are marked `+`, changed ones `~`.

```text
app/
├── build.gradle.kts                 ~ versionCode 3, versionName 0.3.0 (D13)
└── src/
    ├── main/
    │   ├── java/dev/bplog/app/
    │   │   ├── AppContainer.kt      ~ ReportExporter; clean cacheDir/report at start
    │   │   ├── domain/
    │   │   │   ├── ReadingStats.kt  ~ summarize(list) without a period (D4)
    │   │   │   └── report/          + pure Kotlin
    │   │   │       ├── ReportModels.kt     + ReportRequest, ReportLabels, ReportContent, ReportChart, ReportRow, ReportError
    │   │   │       ├── ReportBuilder.kt    + content and row strings (D7)
    │   │   │       ├── ReportCharts.kt     + points and buckets (D6)
    │   │   │       ├── ReportPaginator.kt  + pages, wrapping, footers (D3, D9); TextMeasurer
    │   │   │       └── ReportExporter.kt   + interface
    │   │   ├── data/
    │   │   │   ├── report/PdfReportRenderer.kt     + PdfDocument drawing, Paint measurer
    │   │   │   ├── report/AndroidReportExporter.kt + SAF save, share file, cleanup (D10)
    │   │   │   └── DeviceDataWiper.kt              ~ delete cacheDir/report
    │   │   └── ui/
    │   │       ├── report/          + ReportRoot/ReportScreen, ReportViewModel, labels from resources
    │   │       ├── navigation/      ~ ReportRoute
    │   │       └── history/         ~ menu item "PDF report"
    │   └── res/
    │       ├── values/strings.xml   ~ report strings
    │       └── xml/file_paths.xml   ~ cache path report/
    ├── test/java/dev/bplog/app/
    │   ├── domain/                  ~ ReadingStatsTest (list overload)
    │   ├── domain/report/           + builder, charts, paginator tests
    │   ├── ui/report/               + ReportViewModelTest
    │   └── fakes/FakeReportExporter.kt +
    └── androidTest/java/dev/bplog/app/
        ├── data/ReportRenderTest.kt        + real PDF via PdfRenderer
        └── ui/ReportFlowTest.kt            + save and share with faked system screens
```

**Structure Decision**: same single module and layering as 001–003. What the report says and
how it is laid out is pure Kotlin in `domain/report/`, because it is the user-facing export
contract and must be tested first on the JVM. Only measuring and drawing text and the file
handling are Android code, in `data/report/` behind `ReportExporter`. One screen package,
`ui/report/`, follows the State/Action/Event and Root/Screen pattern.

## Complexity Tracking

> **Fill ONLY if Constitution Check has violations that must be justified**

No violations and no new dependencies.
