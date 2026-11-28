# Feature Specification: Blood Pressure Reading Log

**Feature Branch**: `001-bp-reading-log` (no git branch yet; the project is not a git repository)

**Created**: 2026-11-28

**Status**: Draft

**Input**: User description: "Create an application for android to log blood pressure data."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Record a reading (Priority: P1)

A person has just measured their blood pressure with a home monitor. They open the app, type
in the systolic and diastolic values (and pulse, if their monitor shows it), and save. The
time defaults to now. Optionally they note which arm they used, their body position, and a
short note such as "after coffee".

**Why this priority**: Recording readings is the core purpose of the app. Without it nothing
else has data to work with. On its own it already replaces a paper log.

**Independent Test**: Install the app, enter a reading, close and reopen the app, and confirm
the reading is still there with the values and time entered.

**Acceptance Scenarios**:

1. **Given** the app is open on its main screen, **When** the user enters systolic 128,
   diastolic 82, pulse 70 and saves, **Then** the reading is stored with the current date and
   time and the user sees confirmation that it was saved.
2. **Given** the user is entering a reading, **When** they change the date and time to
   earlier today and save, **Then** the reading is stored with the chosen time, not the save
   time.
3. **Given** the user enters systolic 80 and diastolic 120, **When** they try to save,
   **Then** saving is blocked and a message explains that systolic must be higher than
   diastolic.
4. **Given** the user enters systolic 300, **When** they try to save, **Then** saving is
   blocked and a message states the accepted range.
5. **Given** the user leaves pulse, arm, position and note empty, **When** they save,
   **Then** the reading is stored without those optional details.

---

### User Story 2 - Review, correct and delete past readings (Priority: P2)

The person scrolls through their past readings, newest first, to see how they have been
doing. They notice a typo in yesterday's reading and correct it, and they delete an
accidental duplicate entry.

**Why this priority**: A log is only trustworthy if the user can see and fix it. This is the
first thing users do after they have a few readings.

**Independent Test**: With several readings stored, open the history, edit one reading's
values, delete another, and confirm the list reflects both changes after reopening the app.

**Acceptance Scenarios**:

1. **Given** 20 stored readings, **When** the user opens the history, **Then** all readings
   are listed newest first, each showing date, time, systolic/diastolic, pulse (if recorded)
   and its category label.
2. **Given** a stored reading, **When** the user edits its diastolic value and saves,
   **Then** the new value is shown and the original measurement time is kept.
3. **Given** a stored reading, **When** the user chooses to delete it, **Then** they are
   asked to confirm, and after confirming the reading no longer appears.
4. **Given** the user has just deleted a reading, **When** they choose "undo" within a few
   seconds, **Then** the reading is restored unchanged.
5. **Given** no readings are stored, **When** the user opens the history, **Then** they see
   a message inviting them to add their first reading.

---

### User Story 3 - See averages and trends (Priority: P3)

The person wants to know whether their blood pressure is improving. They open a summary that
shows their average systolic, diastolic and pulse over the last 7 and 30 days, a chart of
readings over time, and how their readings are spread across blood pressure categories.

**Why this priority**: Trends turn individual numbers into insight, but they only become
meaningful once a history exists, so they come after recording and reviewing.

**Independent Test**: With readings stored over several weeks, open the summary and check
that averages match a hand calculation and the chart shows every reading in the selected
period.

**Acceptance Scenarios**:

1. **Given** readings in the last 7 days of 120/80, 130/85 and 140/90, **When** the user
   views the 7-day summary, **Then** the average shown is 130/85.
2. **Given** readings spanning 60 days, **When** the user selects the 30-day period,
   **Then** the chart and averages include only readings from the last 30 days.
3. **Given** fewer than 2 readings in the selected period, **When** the user views the
   summary, **Then** the app says there is not enough data for a trend instead of showing an
   empty or misleading chart.
4. **Given** a reading in a high category, **When** it is shown anywhere in the app,
   **Then** its category is shown as text (not only color) together with a note that the
   label is informational and not a diagnosis.

---

### User Story 4 - Export readings to share with a doctor (Priority: P4)

Before a doctor's appointment, the person exports their readings for a chosen date range to
a spreadsheet file and sends it via email or a messaging app, or saves it to their files.

**Why this priority**: Sharing with a clinician is a key reason people keep a log, but it is
used occasionally and depends on the data from stories 1–3.

**Independent Test**: With readings stored, export the last 30 days, open the file in a
spreadsheet program, and confirm every reading in that range appears with all its details.

**Acceptance Scenarios**:

1. **Given** stored readings, **When** the user exports a date range, **Then** a
   spreadsheet-compatible file is produced containing one row per reading in that range with
   date and time (including time zone offset), systolic, diastolic, pulse, arm, position,
   category and note.
2. **Given** the export file is ready, **When** the user chooses to share it, **Then** the
   device's standard share options are offered and nothing is sent until the user picks a
   destination.
3. **Given** no readings exist in the chosen range, **When** the user tries to export,
   **Then** the app explains there is nothing to export instead of producing an empty file.

---

### User Story 5 - Measurement reminders (Priority: P5)

The person wants to measure at the same times every day. They set one or more reminders,
each at a time and on the weekdays they choose (e.g. 07:30 every day, 21:00 on weekdays).
When a reminder fires, a notification invites them to measure; tapping it opens the
add-reading screen.

**Why this priority**: Reminders help people measure consistently, but the log is fully
usable without them.

**Independent Test**: Set a reminder for a time two minutes ahead and confirm a notification
appears that opens the add-reading screen when tapped.

**Acceptance Scenarios**:

1. **Given** the user has set a reminder at 08:00, **When** 08:00 arrives, **Then** a
   notification appears, and tapping it opens the add-reading screen.
2. **Given** the user has not set a reminder, **When** they use the app, **Then** they are
   never asked for notification permission.
3. **Given** a reminder for 21:00 on weekdays only, **When** it is Saturday at 21:00,
   **Then** no notification appears.
4. **Given** the user turns a reminder off, **When** its time arrives, **Then** no
   notification appears, and the reminder stays in the list so it can be turned on again.
5. **Given** the user has denied notification permission, **When** they open the reminders
   screen, **Then** the app explains that reminders cannot appear and how to allow them.
6. **Given** reminders are set, **When** the phone restarts, **Then** the reminders still
   fire at their set times.

---

### Edge Cases

- A reading entered with a future date and time is rejected with a clear message.
- Two readings with the same time are both kept (people often measure twice in a row).
- The device time zone changes (travel): each reading keeps the local time it was recorded
  in, and the history shows it at that time, labelled with its zone when it differs from the
  current one.
- The device is low on storage when saving: the user is told the reading could not be saved,
  and the values they entered stay on screen.
- The app is closed or interrupted mid-entry (phone call): unsaved values are not silently
  stored as a reading.
- Very large histories (several years of readings, e.g. 10,000 entries) still open and scroll
  without noticeable delay.
- The user deletes all data: they must confirm twice, and afterwards the app is in the same
  state as a fresh install.
- Values on the exact boundary of an accepted range (e.g. systolic 60 or 260) are accepted.

## Requirements *(mandatory)*

### Functional Requirements

**Recording**

- **FR-001**: Users MUST be able to record a reading with systolic and diastolic pressure in
  mmHg and a measurement date and time.
- **FR-002**: Users MUST be able to optionally add pulse (beats per minute), arm (left or
  right), body position (sitting, standing, lying) and a free-text note of up to 500
  characters.
- **FR-003**: The measurement date and time MUST default to the current moment and MUST be
  changeable to any past moment.
- **FR-004**: The app MUST reject a reading unless systolic is 60–260, diastolic is 30–160,
  pulse (if given) is 30–220, and systolic is greater than diastolic, and MUST tell the user
  which rule was broken. Values MUST never be changed automatically.
- **FR-005**: The app MUST store each reading's time together with the time zone it was
  recorded in.
- **FR-006**: A new reading MUST be savable within three interactions from opening the app
  (not counting typing the numbers).

**Reviewing and correcting**

- **FR-007**: Users MUST be able to view all readings in a list, newest first.
- **FR-008**: Users MUST be able to edit any field of a stored reading; the same validation
  as FR-004 applies.
- **FR-009**: Users MUST be able to delete a single reading after confirming, with a short
  chance to undo.
- **FR-010**: Users MUST be able to delete all their data from within the app after a double
  confirmation.

**Categories and trends**

- **FR-011**: The app MUST assign each reading a category using the 2023 European Society of
  Hypertension (ESH) classification, name that guideline in the app, and state that
  categories are informational, not a diagnosis. Categories (mmHg):

  | Category | Systolic | | Diastolic |
  |----------|----------|---|-----------|
  | Optimal | < 120 | and | < 80 |
  | Normal | 120–129 | and/or | 80–84 |
  | High normal | 130–139 | and/or | 85–89 |
  | Grade 1 hypertension | 140–159 | and/or | 90–99 |
  | Grade 2 hypertension | 160–179 | and/or | 100–109 |
  | Grade 3 hypertension | ≥ 180 | and/or | ≥ 110 |
  | Isolated systolic hypertension | ≥ 140 | and | < 90 |

  When systolic and diastolic fall into different bands, the higher band applies. A reading
  with systolic ≥ 140 and diastolic < 90 is labelled "Isolated systolic hypertension" with
  its grade taken from the systolic value (e.g. "Isolated systolic hypertension, grade 2").
- **FR-012**: Categories MUST be shown with text or an icon in addition to any color.
- **FR-013**: Users MUST be able to see average systolic, diastolic and pulse for the last 7
  days, the last 30 days and all time.
- **FR-014**: Users MUST be able to see a chart of systolic and diastolic values over a
  chosen period (7 days, 30 days, 90 days, all time).
- **FR-015**: Users MUST be able to see how many readings in the chosen period fall into each
  category.

**Export**

- **FR-016**: Users MUST be able to export readings for a chosen date range to a CSV file
  that opens in common spreadsheet programs, with timestamps including time zone offset.
- **FR-017**: Users MUST be able to share the export through the device's standard share
  options or save it to device storage. Nothing is sent without the user choosing a
  destination.

**Reminders**

- **FR-018**: Users MUST be able to create any number of reminders, each with a time of day
  and a set of weekdays, and MUST be able to change, turn off, turn on and delete them.
- **FR-018a**: Notification permission MUST only be requested when the user creates their
  first reminder. If it is denied, the app MUST explain that reminders will not appear and
  how to allow them, and MUST otherwise keep working normally.
- **FR-018b**: A reminder notification MUST open the add-reading screen when tapped, and
  reminders MUST keep firing after a phone restart or app update.
- **FR-018c**: Reminders MUST fire within 5 minutes of their set time, and the notification
  MUST NOT contain any reading values.

**Privacy and accessibility**

- **FR-019**: All data MUST stay on the device. The app MUST work fully without a network
  connection and MUST NOT send data anywhere except through a user-initiated export or share.
- **FR-020**: All screens MUST be usable with the screen reader, with system font size up to
  200%, and in both light and dark themes.

### Key Entities

- **Reading**: one blood pressure measurement. Attributes: systolic, diastolic, optional
  pulse, measurement time, time zone at recording, optional arm, optional position, optional
  note, and when it was created and last edited. Its category is derived from systolic and
  diastolic, not stored as user input.
- **Category**: a named band from the 2023 ESH classification (e.g. "Optimal", "High
  normal", "Grade 1 hypertension"), defined by systolic and diastolic thresholds.
- **Reminder**: a time of day, the weekdays it repeats on, and whether it is on.
- **Export**: a one-off file built from the readings in a date range; it is not kept by the
  app after sharing.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A first-time user can record their first reading within 60 seconds of opening
  the app, without instructions.
- **SC-002**: A returning user can record a reading in under 15 seconds.
- **SC-003**: In usability testing, at least 90% of participants complete add, edit, delete
  and export on their first attempt.
- **SC-004**: With 10,000 stored readings, the history and the summary each appear within
  1 second of being opened.
- **SC-005**: 100% of readings survive app updates, device restarts and app closures, with
  values identical to what was entered.
- **SC-006**: An exported file for any date range contains exactly the readings in that range,
  and opens correctly in at least two common spreadsheet programs.
- **SC-007**: Every screen passes an accessibility review covering screen reader labels,
  200% font size and color-independent information.
- **SC-008**: The app makes zero network connections during normal use, verified by
  monitoring device traffic during a test session.

## Assumptions

- One person uses the app per device; there are no multiple user profiles in v1.
- Values are entered by hand. Connecting to Bluetooth blood pressure monitors or health
  platforms (e.g. Health Connect) is out of scope for v1.
- There is no account, login or cloud sync. Moving to a new phone is done through export
  (importing a file back in is out of scope for v1).
- The only pressure unit is mmHg, which home monitors use almost universally.
- The UI is in English, with all text kept translatable so more languages can be added later.
- Average values are shown rounded to whole numbers.
- The app does not give medical advice beyond showing the guideline category and a reminder
  to talk to a doctor about concerns.
- Users run Android 8.0 or newer, in line with the project constitution.
- The ESH categories are defined for readings taken in a clinic. ESH uses a lower threshold
  for home readings (an average of 135/85 or more suggests hypertension). The app applies the
  category table to each reading as is and mentions the home threshold in its information
  text, rather than inventing a separate home scale.
- Reminders follow the device's local time, so a 07:30 reminder still fires at 07:30 local
  time after travel to another time zone.
