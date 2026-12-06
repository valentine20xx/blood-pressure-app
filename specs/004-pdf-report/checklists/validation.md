# Validation Record: PDF Report of Readings and Charts

**Date**: 2026-12-06 | **Guide**: [quickstart.md](../quickstart.md) | **Build**: debug and signed release (R8), `versionName 0.3.0`

**Device**: Android emulator "Pixel_10", API 37.2. **No tests ran on the physical phone**
(`RF8M722FR5W`): the tests clear BP Log's data, which could hold the owner's real readings.

Legend: ✅ passed · ⚠️ passed with a note · ⬜ not run

## Automated checks

| Check | Result | Evidence |
|-------|--------|----------|
| Unit tests | ✅ | 348 / 348, including every case in [contracts/domain-api.md](../contracts/domain-api.md) and `ReportSourceHygieneTest` |
| Instrumented tests | ✅ | 145 / 145 in one full run, including `ReportRenderTest`, `ReportFlowTest`, `ReportPerformanceTest`, the report cases in `FontScaleAndThemeTest` and `DataWiperTest` |
| Android Lint | ✅ | 0 errors. 5 warnings, none new: newer AGP, Gradle dependency and plugin versions, and the existing `UsableSpace` hint |
| Release build (R8, throwaway key deleted afterwards) | ✅ | 2.90 MB, `apksigner verify` OK, versionCode 3 / versionName 0.3.0 |
| SC-002 timing | ✅ | `ReportPerformanceTest`, from reading the database to the finished file: 1,000 readings 0.45 s (limit 10 s), 10,000 readings 1.5 s (limit 60 s). Each test's time includes seeding |

## Privacy checks (Constitution I, FR-013, FR-021)

| Check | Result | Evidence |
|-------|--------|----------|
| Release APK permissions | ✅ | `aapt2 dump permissions`: unchanged from 0.2.0 (`POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`, `CAMERA`); no `INTERNET`, no storage permission |
| No network traffic | ✅ | `dumpsys netstats detail`: no records for BP Log's UID (10246) after the report save, share and 10,000-reading runs |
| Share file cleaned up | ✅ | `ReportRenderTest.shareFilesGoToTheReportFolderAndAreCleanedUp`; `DataWiperTest` covers "Delete all data"; `run-as … ls cache/report` after the runs: no folder |
| No photos in the file | ✅ | `pdfimages -list` on the 90-, 120- and 1,500-reading samples (with photo readings): no images |
| No metadata about the user | ✅ | `pdfinfo`: only "Producer: Skia/PDF"; no title, author or creator |
| No logging of report contents | ✅ | `ReportSourceHygieneTest` |

## Manual scenarios

### US1: Create and share

| Step | Result | Evidence |
|------|--------|----------|
| Preset range: From = oldest reading, To = today; count matches | ✅ | `ReportViewModelTest` |
| Save to device → file where chosen, "Report saved" | ✅ | `ReportFlowTest.reportIsSavedWhereTheUserChose` |
| Cancel the system save screen → no file | ✅ | `ReportViewModelTest`; `AndroidReportExporter` deletes the document on cancel |
| Share → one PDF in the chooser | ✅ | `ReportFlowTest` (espresso-intents) |
| Empty range → "Nothing to report", buttons off | ✅ | `ReportFlowTest.withoutReadingsThereIsNothingToReport` |

### US2: Charts and summary

| Step | Result | Evidence |
|------|--------|----------|
| Averages, ranges and category counts equal the Summary screen's | ✅ | `ReportBuilderTest` compares with `ReadingStats.summarize` (SC-003) |
| Photo-only readings: counted in the left-out sentence, in the table with "Yes" | ✅ | `ReportBuilderTest`; 120-reading sample |
| 1 reading → "Not enough data for a trend" | ✅ | `ReportBuilderTest`, `ReportPaginatorTest` |
| Long history → points are averages, with caption | ✅ | `ReportChartsTest`; 1,500-reading sample shows weekly averages |

### US3: Paper and screen

| Step | Result | Evidence |
|------|--------|----------|
| `pdftotext -layout` shows every value as text | ✅ | Samples; `ReportRenderTest` finds every reading's values in the page text |
| Grayscale print on A4 and Letter at 100% | ✅ | Ghostscript grayscale on both sizes: nothing cut off, footers on every page, table headings repeated, series told apart by line style and markers |
| 500-character note wraps in its row | ✅ | `ReportPaginatorTest` |
| Reading from another zone shows " (UTC±hh:mm)" | ✅ | `ReportBuilderTest`; sample |
| Three viewers | ⚠️ | Android `PdfRenderer` (`ReportRenderTest`), poppler (`pdftoppm`, `pdftotext`) and Ghostscript open it without errors. A desktop browser and read-aloud were not tried |

### Accessibility

| Check | Result | Evidence |
|-------|--------|----------|
| 200% font, light and dark | ✅ | `FontScaleAndThemeTest`: idle, range error and while writing, every control reachable |
| Semantics | ✅ | Code review (T040): heading, labelled date fields, live regions for count and progress, 48 dp targets |
| TalkBack walkthrough | ⬜ | Not run by hand |
