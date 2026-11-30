# Feature Specification: Photo of the Monitor Display

**Feature Branch**: `002-reading-photo` (no git branch created; there is no branch-creation hook)

**Created**: 2026-11-30

**Status**: Draft

**Input**: User description: "Besides systolic, diastolic, and others, I need the possibility to
also save a photo of the current values on a blood pressure device. If there is a photo, all
fields are optional."

**Builds on**: [001-bp-reading-log](../001-bp-reading-log/spec.md). References such as
"001 FR-004" point to requirements in that spec.

## Clarifications

### Session 2026-11-30

- Q: When readings are exported, what happens with their photos? → A: The export marks
  each reading with whether it has a photo (yes/no); the photos are not exported and stay on
  the device.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Save a reading as a photo (Priority: P1)

The person has just measured and is in a hurry, or their hands are shaking, or they simply
don't want to type. They open the app, tap **Add reading**, take a photo of the monitor's
display, and save. The reading is stored with the photo and the current time, without any
typed values.

**Why this priority**: This is the core of the request: capturing a measurement quickly and
exactly as the monitor showed it. On its own it already works as a photo log.

**Independent Test**: Add a reading by taking a photo only, close and reopen the app, and
confirm the reading is in the history with its photo and time.

**Acceptance Scenarios**:

1. **Given** the add-reading form is open, **When** the user takes a photo and saves without
   typing anything, **Then** the reading is stored with the photo and the current date and
   time, and the user sees confirmation that it was saved.
2. **Given** a photo is attached, **When** the user also types systolic 128 and diastolic 82
   and saves, **Then** the reading is stored with the photo and both values, and shows the
   category "Normal".
3. **Given** a photo is attached, **When** the user types only systolic 128 and saves,
   **Then** the reading is stored with the photo and the systolic value, and no category is
   shown.
4. **Given** a photo is attached, **When** the user types systolic 300, **Then** saving is
   blocked and the message states the accepted range, as for any reading.
5. **Given** no photo is attached, **When** the user leaves systolic or diastolic empty and
   tries to save, **Then** saving is blocked exactly as before this feature.
6. **Given** the camera is open, **When** the user cancels it, **Then** they return to the
   form with everything they had entered unchanged and no photo attached.

---

### User Story 2 - Fill in values later from the photo (Priority: P2)

Later that day the person goes through their photo-only readings. They open one, enlarge the
photo to read the numbers, type them in and save. The reading now has a category and counts
in the summary.

**Why this priority**: A photo alone can't be averaged, charted or classified. Turning photos
into values makes them part of the log.

**Independent Test**: With a photo-only reading stored, open it, type systolic and diastolic
while looking at the photo, save, and confirm the reading now shows values and a category
and still has its photo and original time.

**Acceptance Scenarios**:

1. **Given** a stored reading with a photo and no values, **When** the user opens it,
   **Then** they see the photo and can open it full screen and zoom in to read the display.
2. **Given** the user is editing a photo reading, **When** they type 135/86 and save,
   **Then** the values and the category "High normal" are shown, the photo is kept, and the
   measurement time is unchanged.
3. **Given** the history contains readings with and without values, **When** the user views
   it, **Then** each reading without both values is marked "Values not entered" in text, so
   they can find the ones still to fill in.

---

### User Story 3 - Manage the photo on any reading (Priority: P3)

The person wants a photo next to their typed values as proof of what the monitor showed, or
already took the photo with the phone's camera app. They attach a photo to a typed reading,
choose an existing image instead of taking a new one, replace a blurry photo, or remove a
photo they no longer want.

**Why this priority**: Useful flexibility, but the main value is delivered by stories 1 and 2.

**Independent Test**: Attach an existing image to a stored typed reading, replace it with a
new photo, then remove it, and confirm the reading's values never change.

**Acceptance Scenarios**:

1. **Given** a stored reading without a photo, **When** the user edits it and adds a photo,
   **Then** the photo is saved with the reading and its values and time stay the same.
2. **Given** the add-reading form, **When** the user chooses an existing image from the
   device, **Then** it is attached, and the measurement time is set to when the image was
   taken if that is known and in the past; the user can change it.
3. **Given** a reading with a photo, **When** the user replaces the photo and saves,
   **Then** only the new photo is kept.
4. **Given** a reading with a photo and both systolic and diastolic, **When** the user
   removes the photo and saves, **Then** the reading is kept without a photo.
5. **Given** a reading with a photo but without both systolic and diastolic, **When** the
   user tries to remove the photo, **Then** this is blocked and a message explains that a
   reading without a photo needs systolic and diastolic.

---

### User Story 4 - Photo readings in summary and export (Priority: P4)

The person checks their summary and exports their log for the doctor while some readings are
still photo-only. The summary stays correct and says what was left out; the export still
lists every reading.

**Why this priority**: Keeps existing features trustworthy once readings may lack values. It
depends on stories 1 and 2 to have such readings.

**Independent Test**: With a mix of typed and photo-only readings, open the summary and an
export, and confirm averages use only complete readings and the export has one row per
reading.

**Acceptance Scenarios**:

1. **Given** readings 120/80 and 140/90 and one photo-only reading in the last 7 days,
   **When** the user views the 7-day summary, **Then** the average is 130/85 and the summary
   says 1 reading without values is not included.
2. **Given** a photo-only reading in the export range, **When** the user exports, **Then**
   the file has a row for it with its time, empty value and category fields, and a mark
   that the reading has a photo. The photo itself is not in the file.
3. **Given** a photo-only reading, **When** it appears in the chart or category counts,
   **Then** it doesn't: only readings with both systolic and diastolic are charted and
   counted.

---

### Edge Cases

- The device has no camera, or the user denies camera access: the app explains this, and
  the user can still choose an existing image or type the values.
- The system closes the app while the camera is open (common on low-memory phones): when the
  user returns, the photo they took is attached and the rest of the form is restored.
- The chosen file is not a readable image: the app says so and attaches nothing.
- A very large image (e.g. 50 megapixels) is chosen: it is stored at a reduced size that
  still keeps the display readable.
- A photo taken sideways is shown upright.
- The device is low on storage when saving: the user is told the reading could not be saved,
  and the photo and values stay in the form.
- A reading with a photo is deleted and the user taps **Undo**: the reading returns with its
  photo.
- The user deletes all data: every photo is removed as well, and nothing remains in the app's
  storage.
- The chosen image's capture time is unknown or in the future: the measurement time defaults
  to now.
- The photo doesn't show a blood pressure monitor: the app doesn't check what the photo
  shows.
- Readings without values in a period with fewer than 2 complete readings: the summary says
  there is not enough data for a trend (001 US3 scenario 3) and how many readings had no
  values.
- Several years of readings, many with photos: the history still opens and scrolls without
  noticeable delay.

## Requirements *(mandatory)*

### Functional Requirements

**Attaching a photo**

- **FR-001**: Users MUST be able to attach one photo to a reading, either by taking a new
  photo with the device camera or by choosing an existing image on the device, when adding
  or editing a reading.
- **FR-002**: Users MUST be able to replace or remove a reading's photo.
- **FR-003**: A photo reading MUST be savable within three in-app interactions from opening
  the app (Add reading, Take photo, Save), not counting the camera's own shutter and confirm
  buttons, in line with 001 FR-006.
- **FR-004**: If the system closes the app while the camera is open, the photo MUST still be
  attached and the form restored when the user returns.

**Which fields are required**

- **FR-005**: A reading with a photo MUST be savable with any of systolic, diastolic, pulse,
  arm, position and note left empty, including all of them. Its measurement time is always
  recorded and follows 001 FR-003 and FR-005.
- **FR-006**: A reading without a photo MUST keep the existing rules: systolic and diastolic
  are required (001 FR-001).
- **FR-007**: Every value that is entered MUST meet the existing ranges (001 FR-004). The
  rule "systolic greater than diastolic" applies when both are entered. Values MUST never be
  filled in, guessed or changed automatically.
- **FR-008**: Removing the photo from a reading that lacks systolic or diastolic MUST be
  blocked with a message explaining why.
- **FR-009**: When an existing image is chosen for a new reading, the measurement time MUST
  default to when the image was taken if that is known and not in the future, and otherwise
  to now. The user can change it.

**Viewing and filling in**

- **FR-010**: Users MUST be able to see a reading's photo when viewing or editing it, open it
  full screen, and zoom in, so they can read the values while typing them.
- **FR-011**: Adding or changing values on a photo reading MUST keep its photo and its
  original measurement time (001 FR-008).
- **FR-012**: The history MUST show which readings have a photo, and MUST mark every reading
  without both systolic and diastolic as "Values not entered" in text, not only with an icon
  or color.

**Categories, summary and export**

- **FR-013**: A category MUST be assigned and shown only when both systolic and diastolic are
  present. A reading missing either has no category anywhere in the app or export.
- **FR-014**: Averages, the chart and category counts MUST use only readings with both
  systolic and diastolic (pulse average: those that also have pulse). When readings were
  left out, the summary MUST say how many.
- **FR-015**: The export MUST contain one row for every reading in the range, with empty
  fields for missing values and an empty category when FR-013 gives none.
- **FR-015a**: The export MUST mark for each reading whether it has a photo (yes or no). The
  photos themselves MUST NOT be part of the export; they stay on the device.

**Privacy and data safety**

- **FR-016**: Photos MUST be stored only in the app's private storage on the device. They
  MUST NOT be added to the device's shared photo gallery, MUST NOT be sent anywhere except
  through a user-initiated export or share, and MUST follow the same backup rules as readings
  (excluded from cloud backup, included in device-to-device transfer).
- **FR-017**: The stored copy of a photo MUST NOT contain location or device-identifying
  information from the original image.
- **FR-018**: Camera access MUST be requested, where the device requires it, only when the
  user first chooses to take a photo. Choosing an existing image MUST NOT require access to
  the user's whole photo library.
- **FR-019**: Deleting a reading MUST delete its photo once the undo period has passed;
  **Undo** MUST restore the photo. Deleting all data MUST delete every photo.
- **FR-020**: Existing readings MUST stay unchanged when the app is updated to this version;
  they simply have no photo.

**Accessibility**

- **FR-021**: A photo MUST have a screen-reader description that says it is a photo of the
  monitor display and when it was taken. A reading without values MUST be announced as
  "Values not entered". Photo controls follow 001 FR-020.

### Key Entities

- **Reading** (changed): systolic and diastolic become optional when the reading has a photo;
  at least one of "a photo" or "both systolic and diastolic" is always present. Its category
  is derived only when both values are present. It gains an optional photo.
- **Reading photo** (new): an image of the monitor display that belongs to exactly one
  reading. It is a private copy kept by the app, upright, reduced to a readable size, without
  location or device metadata. It is deleted with its reading.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A user can save a photo-only reading within 15 seconds of opening the app.
- **SC-002**: A user can fill in the values of a photo-only reading, while reading them off
  the photo, in under 30 seconds.
- **SC-003**: In test photos of a monitor display taken at arm's length in normal room light,
  100% of the displayed digits are readable on the stored photo when viewed full screen.
- **SC-004**: A stored photo takes no more than 1 MB of device storage on average.
- **SC-005**: With 10,000 stored readings, 1,000 of them with photos, the history and the
  summary each still appear within 1 second of being opened (001 SC-004).
- **SC-006**: During a test session that takes, chooses, views and replaces photos, no photo
  appears in the device gallery and the app makes zero network connections.
- **SC-007**: After **Delete all data**, no photo files remain in the app's storage.
- **SC-008**: 100% of photos and readings survive app updates, restarts and closures, and all
  readings stored before this feature are unchanged after the update.

## Assumptions

- **Dependency, constitution amendment**: Constitution 1.0.0 required systolic and diastolic
  on every reading. Version 1.1.0 (2026-11-30) allows a photo of the display instead and adds
  privacy rules for photos, so this feature now complies with Principle II.
- **Dependency, quality gates**: this feature changes validation rules, the stored data and
  the export format. Per the constitution these changes must be called out and reviewed
  against Principles I and II, the database change needs a tested migration, and the CSV
  contract needs a version bump.
- One photo per reading. Several photos per reading are out of scope.
- Exporting the photos themselves (e.g. as a ZIP) is out of scope; the export only says
  which readings have one.
- The app does not read the numbers from the photo automatically (text recognition); the
  user types them. This could be a later feature and would have to run on the device to meet
  Principle I.
- Photos are for the user's own record and for filling in values. The app doesn't edit,
  crop or annotate photos.
- Photos are taken with the device's camera and chosen through the system's standard image
  picker; no in-app camera features (flash control, focus aids) beyond what that provides.
- The three-interaction rule (Constitution IV) counts in-app taps; the camera's own shutter
  and confirm buttons are not counted, just as typing the numbers is not counted for typed
  readings.
- Pulse, arm, position and note stay optional for all readings, as before.
