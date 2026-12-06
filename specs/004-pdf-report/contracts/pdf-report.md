# Contract: PDF Report (version 1)

**Feature**: [spec.md](../spec.md) | **Decisions**: [research.md](../research.md) D1–D9

The report is read by people, not by programs; the app never imports it. This contract fixes
what a reader can rely on, so tests can check it.

## File

- MIME type `application/pdf`, extension `.pdf`.
- Name: `bp-log-report_<from>_<to>.pdf`, dates as `yyyy-MM-dd` (FR-005).
- Pages 595 × 792 pt, portrait, 36 pt margins (D2).
- Text is real text in the default system typeface (D1); colors are black and greys only (D8).
- No password, no attachments, no images of photos (FR-013). No document metadata: the
  framework's `PdfDocument` can't set a title or creator and writes only "Producer: Skia/PDF",
  so nothing about the user or the device is in the file's properties.

## Every page

- Footer: title, period ("1 Nov 2026 – 30 Nov 2026"), "Page n of m" (FR-015).

## Page 1: summary

In this order (continued on page 2 if needed):

1. Heading "Blood pressure report".
2. Period, "Created on <date, time>".
3. "<n> readings". When `leftOutCount` > 0: "<k> readings without blood pressure values are
   listed in the table but not used in averages, charts or categories."
4. Averages: "Average <sys>/<dia> mmHg", "Average pulse <p> bpm" (left out if none).
5. Lowest and highest: "Systolic <min>–<max> · diastolic <min>–<max> mmHg".
6. Blood pressure chart, legend underneath (systolic, diastolic, ESH thresholds 140/90), and
   a caption when points are averages ("Each point is a daily average"). Or the text "Not
   enough data for a trend. At least 2 readings with values are needed."
7. Pulse chart with caption, or "No readings with a pulse in this period."
8. Categories: one line per category present, "<label>  <count>", with a grey bar whose length
   is the count relative to the largest; then the ESH 2023 note and disclaimer (FR-012).

## Reading table

- Columns: Date and time · Sys · Dia · Pulse · Category · Arm · Position · Photo · Note.
- Headings repeated at the top of every table page. The table starts on a new page.
- One row per reading in range, newest first. Values exactly as stored; empty cells for
  missing values (FR-011). Cells wrap; a row is never split across pages.
- Readings from another zone show " (UTC±hh:mm)" after the time (FR-018).

## Guarantees

1. Every reading in the range appears in exactly one row (SC-003).
2. Averages, lowest and highest values and category counts equal the Summary screen's for the
   same readings (D4).
3. No content outside the margins (SC-005).
4. Nothing on any page depends on color to be understood (FR-016).
