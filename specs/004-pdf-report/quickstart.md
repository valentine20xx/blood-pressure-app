# Quickstart & Validation Guide: PDF Report of Readings and Charts

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)

Build commands, prerequisites and `JAVA_HOME` are as in
[001 quickstart.md](../001-bp-reading-log/quickstart.md). Layout rules are in
[contracts/pdf-report.md](./contracts/pdf-report.md).

## Automated checks

```bash
./gradlew :app:testDebugUnitTest
```

Expected: all pass, including every case in [contracts/domain-api.md](./contracts/domain-api.md).

```bash
./gradlew :app:connectedDebugAndroidTest
```

Expected: all pass, including `ReportRenderTest` (a real PDF opened with `PdfRenderer`: page
count, page size 595 × 792, and on API 35+ every reading's values found in the page text) and
`ReportFlowTest` (save and share with the system screens faked by espresso-intents).

```bash
./gradlew :app:lintDebug :app:assembleRelease
```

Expected: no lint errors and a release build.

## Privacy checks

1. `aapt2 dump permissions` on the release APK: unchanged from 003.
2. `dumpsys netstats detail` while creating and sharing a report: no traffic for the app's UID.
3. After sharing, `adb shell run-as dev.bplog.app ls cache/report` shows the file; after
   leaving and reopening the screen, or "Delete all data", the folder is gone.
4. `pdfimages -list report.pdf` lists no images (no photos in the report).

## Manual scenarios

### US1: Create and share

1. Debug "Seed sample data", then History ⋮ → **PDF report**: From is the oldest reading's
   date, To is today, and the count matches History.
2. **Save to device** → Downloads → "Report saved". `adb pull` the file and open it on the
   desktop: summary first, then the table with every reading.
3. **Save to device** and cancel the system screen: no file.
4. **Share**: the chooser shows one PDF. Close without sending.
5. Pick a range with no readings: "Nothing to report in this date range." and the buttons are
   off.

### US2: Charts and summary

1. Compare the averages, lowest/highest and category counts with the Summary screen's "All
   time" (when the range covers all readings): identical.
2. A range with photo-only readings: the left-out sentence gives their number, and they are in
   the table with empty value cells and "Yes" under Photo.
3. A range with 1 reading: "Not enough data for a trend", and the table has the reading.
4. Debug "Seed 10,000 readings": the chart caption says the points are averages, the report
   is created within 60 s (SC-002), and the progress counts pages.

### US3: Paper and screen

1. `pdftotext -layout report.pdf -` shows every value as text (FR-017).
2. Print to PDF or paper in grayscale on A4 and on Letter at 100%: nothing cut off, every page
   has the footer, table pages repeat the headings, series and categories can be told apart.
3. A reading with a 500-character note: the whole note is in its row.
4. A reading made in another zone: its time has " (UTC±hh:mm)".
5. Open the file in three viewers (phone's viewer, a desktop browser, a desktop PDF reader):
   no errors (SC-004). Try read-aloud in one of them (D12).

### Accessibility

TalkBack reads the title, date fields, count, privacy note, buttons and progress. At 200%
font in dark theme every control on the screen can be reached.
