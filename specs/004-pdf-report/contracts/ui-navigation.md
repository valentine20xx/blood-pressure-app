# Contract: PDF Report Screen and Navigation

**Feature**: [spec.md](../spec.md) | **Decision**: [research.md](../research.md) D10, D11

## Entry

History ⋮ menu: Export (CSV, unchanged) · **PDF report** (new) · Back up & restore · About.
Route `ReportRoute`.

## Report screen

Top bar "PDF report" with Back. Content, in a scrolling column:

1. Intro: "A report with a summary, charts and every reading, to print or send to your doctor."
2. **From** and **To** date fields (date pickers), preset to the oldest reading's date and
   today (D5). Range error under the fields when From > To.
3. "<n> readings in this range" (live region), or "Nothing to report in this date range."
4. Privacy note: "The report contains your health data and is not password protected. Nothing
   leaves your phone until you choose where to save it or which app to send it with." (FR-020)
5. Buttons **Save to device** and **Share**, disabled while writing or when the range is
   empty or invalid.
6. While writing: "Creating report… page n of m" (live region) with a progress bar and a
   **Cancel** button.

Messages (snackbar): "Report saved", the `ReportError` messages.

## Flows

- **Save**: Save to device → system "create document" (`bp-log-report_<from>_<to>.pdf`) →
  progress → "Report saved". Cancel at the system screen: nothing happens.
- **Share**: Share → progress → system chooser with one PDF.
- **Leave while writing**: generation is cancelled, the partial document deleted.

Interactions from History: ⋮ (1), PDF report (2), Save or Share (3) (FR-001, SC-001).

## Accessibility (FR-022)

Heading semantics on the title; date fields labelled "From" and "To" with their values;
progress and count as polite live regions; buttons ≥ 48 dp; works at 200% font in light and
dark theme (added to `FontScaleAndThemeTest`).
