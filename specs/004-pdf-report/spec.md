# Feature Specification: PDF Report of Readings and Charts

**Feature Branch**: `004-pdf-report` (no git branch created; there is no branch-creation hook)

**Created**: 2026-12-06

**Status**: Draft

**Input**: User description: "I need to export all measurements + graphs as a pdf file"

**Builds on**: [001-bp-reading-log](../001-bp-reading-log/spec.md) (summary, chart, categories,
CSV export), [002-reading-photo](../002-reading-photo/spec.md) (readings with a photo and
optional values) and [003-data-backup](../003-data-backup/spec.md).

## Clarifications

### Session 2026-12-06

- Q: Which readings does the report cover? → A: A period the user chooses with start and end
  dates, preset to all readings.
- Q: Do photos appear in the report? → A: No. The table marks which readings have a photo.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Create a PDF report for the doctor (Priority: P1)

Before an appointment, the person creates one PDF file that holds a summary, the charts and a
table of every reading. They save it to their files or send it with any app, and the doctor
can read or print it without installing anything.

**Why this priority**: A PDF is what most clinicians can open, read and print at once. The
CSV export needs a spreadsheet program and shows no charts. This story alone is a complete,
useful feature.

**Independent Test**: With readings stored, create the report, open it in any PDF viewer and
check that every reading appears with its values, and that the averages and charts match the
app's Summary screen for the same period.

**Acceptance Scenarios**:

1. **Given** stored readings, **When** the user creates the report, **Then** a PDF file is
   produced containing a summary section, the charts and a table with one row per reading in
   the report period.
2. **Given** the report is ready, **When** the user chooses to save it, **Then** the device's
   standard "save as" screen opens, and nothing is written until the user picks a location.
3. **Given** the report is ready, **When** the user chooses to share it, **Then** the device's
   standard share options are offered, and nothing is sent until the user picks a destination.
4. **Given** no readings exist in the report period, **When** the user tries to create the
   report, **Then** the app explains there is nothing to report instead of producing an empty
   file.
5. **Given** the user cancels the "save as" screen or the share options, **When** they return
   to the app, **Then** no file has been saved anywhere outside the app.

---

### User Story 2 - Charts and summary in the report (Priority: P2)

The doctor wants to see the trend at a glance before reading individual numbers. The first
page of the report shows the period, the number of readings, the averages, the lowest and
highest values, a chart of systolic and diastolic over time, a pulse chart, and how many
readings fall into each blood pressure category.

**Why this priority**: The charts are what the user explicitly asked for and what makes the
PDF more useful than the CSV. The table from story 1 is still useful without them.

**Independent Test**: Create a report for a period with known readings and check the
averages, ranges and category counts by hand, and that every reading with values appears as
a point in the chart.

**Acceptance Scenarios**:

1. **Given** readings of 120/80, 130/85 and 140/90 in the report period, **When** the report
   is created, **Then** it shows an average of 130/85, the same as the Summary screen would.
2. **Given** readings in the report period, **When** the report is created, **Then** the
   blood pressure chart shows every reading that has systolic and diastolic, with a labelled
   time axis and mmHg axis, and systolic and diastolic told apart by line style or markers
   as well as color.
3. **Given** readings with a pulse, **When** the report is created, **Then** a pulse chart
   shows them; if no reading in the period has a pulse, the pulse chart is left out and the
   report says so.
4. **Given** fewer than 2 readings with values in the period, **When** the report is created,
   **Then** the report says there is not enough data for a trend instead of an empty or
   misleading chart, and still contains the table.
5. **Given** readings in several categories, **When** the report is created, **Then** it
   shows the count per category with the category names in text, names the guideline (ESH
   2023), and states that categories are informational, not a diagnosis.
6. **Given** some readings in the period have only a photo and no values, **When** the report
   is created, **Then** the summary says how many readings were left out of the averages,
   chart and categories, and why.

---

### User Story 3 - Readable on paper and on screen (Priority: P3)

The doctor prints the report in black and white, or reads it on a phone. Every page must be
clear on its own.

**Why this priority**: It improves a report that already works; without it the report is
still complete and correct.

**Independent Test**: Print a report of 3 months of readings in grayscale on A4 and on US
Letter paper, and check that nothing is cut off and that every page can be understood on its
own.

**Acceptance Scenarios**:

1. **Given** a report of more than one page, **When** it is printed, **Then** every page shows
   the report title, the period, the page number and total ("Page 2 of 5"), and every table
   page repeats the column headings.
2. **Given** the report is printed in grayscale, **When** the doctor reads the charts and
   categories, **Then** all information can still be told apart, because nothing relies on
   color alone.
3. **Given** a reading with a long note, **When** it is shown in the table, **Then** the full
   note is shown, wrapped within its row, and never cut off.
4. **Given** readings recorded in different time zones, **When** they are shown in the table,
   **Then** each shows the local date and time it was recorded, and readings from a zone
   other than the phone's current one show their offset (for example "UTC+02:00").

---

### Edge Cases

- **Many readings**: a report of 10,000 readings runs to many pages. The app shows progress
  while creating it and can be cancelled. The charts stay readable because they summarize
  rather than draw every point, for example by showing daily averages when the period is long.
- **One reading**: the report shows the reading and its values, and "not enough data for a
  trend" in place of the charts.
- **Photo-only readings**: listed in the table at their time with "photo only, no values"
  and counted in the total, but not in averages, charts or categories (Constitution II).
- **Partial values**: a reading with only a pulse, or systolic and diastolic without pulse,
  shows what was entered and an empty cell for the rest. Nothing is estimated.
- **Edits**: the table shows current values; the report does not show edit history.
- **Large text setting**: the app's 200% font setting does not change the PDF layout; the
  report has its own fixed, print-friendly size.
- **Dark theme**: the report is always black on white, whatever the app theme.
- **Leaving the screen**: if the user leaves the app while the report is being created, no
  half-written file is left behind anywhere outside the app.
- **Temporary files**: a copy made only for sharing is removed afterwards and by "Delete all
  data" (001 FR-010).
- **CSV and backup unchanged**: the CSV export and the backup keep working as before. The PDF
  is for reading; it is not a format the app can import.

## Requirements *(mandatory)*

### Functional Requirements

**Creating and sharing**

- **FR-001**: Users MUST be able to create a PDF report from the app with no more than 3
  interactions from the History screen, not counting the system "save as" screen or share
  options.
- **FR-002**: Users MUST be able to choose the report period with a start and end date. The
  period MUST be preset to all readings (from the first reading's date to today), and the
  report MUST state the period it covers on every page.
- **FR-003**: Users MUST be able to save the report through the device's standard "save as"
  screen or send it through the device's standard share options. Nothing leaves the app until
  the user picks a location or destination.
- **FR-004**: The report MUST NOT be created when the period holds no readings; the app MUST
  say there is nothing to report.
- **FR-005**: The file name MUST include the app name and the period, for example
  `bp-log-report_2026-11-01_2026-11-30.pdf`.
- **FR-006**: While the report is created, the app MUST show progress and let the user cancel.
  Cancelling or failing MUST leave no partial file in the chosen location.

**Content**

- **FR-007**: The report MUST start with a summary: the period, the date the report was
  created, the number of readings, the averages of systolic, diastolic and pulse, and the
  lowest and highest systolic and diastolic, using the same calculations as the Summary
  screen (001 FR-013).
- **FR-008**: The report MUST include a chart of systolic and diastolic over time and a chart
  of pulse over time, each with labelled axes and units, and a count of readings per category
  (001 FR-011, FR-015).
- **FR-009**: The report MUST include a table with one row per reading in the period, newest
  first, with the date and time, systolic, diastolic, pulse, category, arm, position, whether
  it has a photo, and the note.
- **FR-010**: Readings without the values a calculation needs MUST be left out of that
  calculation, and the report MUST say how many were left out (Constitution II). They MUST
  still appear in the table.
- **FR-011**: Every reading's values MUST be shown exactly as stored. The report MUST NOT
  estimate or fill in values; averages are rounded the same way as on the Summary screen.
- **FR-012**: Wherever categories appear, the report MUST name the guideline (ESH 2023) and
  state that categories are informational, not a diagnosis.
- **FR-013**: Photos MUST NOT be included in the report. The table only marks which readings
  have a photo, so pictures of the room or a face never leave the app through a report.

**Layout**

- **FR-014**: The report MUST fit A4 and US Letter paper without anything being cut off.
- **FR-015**: Every page MUST show the report title, the period and "Page n of m"; table pages
  MUST repeat the column headings.
- **FR-016**: Charts, categories and the table MUST be readable when printed in grayscale:
  series and categories are told apart by text, line style or markers, not color alone
  (Constitution IV).
- **FR-017**: Text in the report MUST be real text (selectable and readable by screen readers
  in PDF viewers), not an image of text.
- **FR-018**: Dates, times and numbers MUST use the phone's language and regional format; each
  reading's time is shown in the zone it was recorded in, with the offset when it differs from
  the phone's current zone.

**Privacy and accessibility**

- **FR-019**: Creating the report MUST NOT use the network or need any new permission.
- **FR-020**: Before saving or sharing, the app MUST tell the user that the report holds their
  health data and is not protected by a password.
- **FR-021**: Any temporary copy of the report made inside the app MUST be deleted after use,
  at the next app start if the app was closed, and by "Delete all data".
- **FR-022**: The report screen MUST work with TalkBack, at 200% font, in light and dark theme,
  with touch targets of at least 48dp.

### Key Entities

- **Report request**: the period to cover and the moment the report is created (used for
  "created on" and to decide which readings fall in the period).
- **Report summary**: reading count, readings left out of each calculation and why, averages,
  lowest and highest values, and counts per category, all computed from the stored readings
  in the period.
- **Report document**: the PDF file itself, with summary, charts and reading table. It is
  created only on the user's request and stored only where the user saves or sends it.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A user can create and share a report in under 1 minute and with no more than 3
  interactions from the History screen, not counting the system's own screens.
- **SC-002**: A report of 1,000 readings is ready within 10 seconds, and a report of 10,000
  readings within 60 seconds, on a mid-range phone.
- **SC-003**: In tests, 100% of readings in the period appear in the table with values
  identical to those stored, and the averages and category counts match the Summary screen
  for the same period in 100% of cases.
- **SC-004**: The report opens without errors in at least 3 common PDF viewers (for example a
  phone's built-in viewer, a desktop browser and a desktop PDF reader).
- **SC-005**: Printed in grayscale on A4 and US Letter, 0 pages have clipped content, and
  every chart series and category can be identified.
- **SC-006**: While creating, saving and sharing a report the app makes zero network
  connections.
- **SC-007**: In usability testing, at least 90% of participants create and send a report on
  their first attempt, without help.

## Assumptions

- The report is in the app's language and uses the phone's regional formats. Translating it
  into the doctor's language is out of scope.
- The report holds no personal details such as name or date of birth; the app does not store
  any. The user can write them on a printout.
- The PDF is not password protected. The user decides where it goes, and the app warns that it
  holds health data (FR-020). Password protection could be added later if needed.
- The CSV export stays as it is, for spreadsheets. The PDF report is offered next to it in the
  same History menu, with its own screen (research D11).
- Reminders are not part of the report; they are not measurements.
- **Constitution**: no amendment is expected. Constitution I allows data to leave the device
  through an explicit user action where the user sees what is shared; Constitution II is kept
  by showing values exactly and saying which readings were left out of calculations;
  Constitution IV by not relying on color. The plan must still check this, and must record
  any non-Jetpack library for PDF or charts in Complexity Tracking (Constitution V).
