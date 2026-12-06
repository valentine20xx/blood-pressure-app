# Feature Specification: Back Up and Restore All Data

**Feature Branch**: `003-data-backup` (no git branch created; there is no branch-creation hook)

**Created**: 2026-12-06

**Status**: Draft

**Input**: User description: "I need a function, that helps to export and import of all data.
Something like backup so the user can save app state."

**Builds on**: [001-bp-reading-log](../001-bp-reading-log/spec.md) and
[002-reading-photo](../002-reading-photo/spec.md). References such as "001 FR-004" point to
requirements in those specs. Spec 001 listed "importing a file back in" as out of scope for
v1; this feature adds it.

## Clarifications

### Session 2026-12-06

- Q: When a backup is restored on a phone that already has data, what happens to that data?
  → A: The restore replaces all current data. Before the user confirms, the app offers to save
  a backup of the current data first.
- Q: How is the backup file protected? → A: Every backup is encrypted with a password the user
  chooses, and the same password is needed to restore it. A forgotten password means the
  backup can't be restored.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Save a backup of everything (Priority: P1)

The person wants a safety copy of their log, for example before changing phones or
resetting the device. They open the backup screen and save one backup file. It contains all
their readings, including photos of the monitor, and their reminders. They choose where it
goes, for example the phone's Downloads folder, a USB stick or their own cloud storage.

**Why this priority**: Without a backup nothing can be restored. On its own it already
protects the user against losing their log.

**Independent Test**: With readings, photos and reminders stored, create a backup, save it,
and check that the file exists where it was saved and that the app reports what it contains.

**Acceptance Scenarios**:

1. **Given** 120 readings (15 with photos) and 2 reminders, **When** the user creates a backup,
   sets a password and chooses where to save it, **Then** one file is saved there, and the app
   confirms how many readings, photos and reminders it contains.
2. **Given** the user is about to save a backup, **When** the save screen appears, **Then** the
   app has explained that the file contains their health data and photos, and nothing is
   written until they pick a location.
3. **Given** the user cancels the save screen, **When** they return to the app, **Then** no
   file is written anywhere and nothing has changed.
4. **Given** no data is stored, **When** the user opens the backup screen, **Then** the app
   says there is nothing to back up instead of creating an empty file.
5. **Given** a backup is being created, **When** it takes more than a moment, **Then** the app
   shows progress and the user can keep the app open without it appearing frozen.

---

### User Story 2 - Restore from a backup (Priority: P2)

On a new phone, or after resetting the app, the person opens the backup screen and chooses
"Restore". They pick the backup file. The app shows what the file contains and when it was
made, and asks them to confirm. After restoring, their history, photos, summary and reminders
are back as they were.

**Why this priority**: Restoring is the reason backups exist, but it needs a backup first and
is used rarely.

**Independent Test**: Create a backup, delete all data, restore the backup, and check that
every reading (values, time, zone, photo) and every reminder is back exactly as before.

**Acceptance Scenarios**:

1. **Given** a backup file, **When** the user picks it to restore, **Then** before anything
   changes the app shows the backup's date and the number of readings, photos and reminders,
   and asks for confirmation.
2. **Given** the user confirms the restore, **When** it finishes, **Then** every reading from
   the backup has the same values, measurement time, time zone, optional details and photo as
   when it was backed up, and every reminder has the same time, weekdays and on/off state.
3. **Given** restored reminders that are turned on, **When** the restore finishes, **Then**
   they fire at their set times as before (001 FR-018b), and notification permission is
   requested if the app doesn't have it yet.
4. **Given** the user picks a file that is not a backup from this app, or a damaged one,
   **When** the app reads it, **Then** it says the file can't be restored and nothing changes.
5. **Given** a backup containing a value that breaks the validation rules (001 FR-004, 002
   FR-005 to FR-007), **When** the user tries to restore it, **Then** nothing is restored and
   the app says the backup contains invalid data. Values are never corrected automatically.
6. **Given** a backup made by a newer version of the app, **When** the user tries to restore
   it, **Then** the app asks them to update the app first and nothing changes.
7. **Given** a restore is in progress, **When** the app is closed or the phone runs out of
   storage, **Then** the data stored before the restore is still there, unchanged, and the user
   is told the restore didn't complete.

8. **Given** the phone already has readings, **When** the user is asked to confirm a restore,
   **Then** the app says the current data will be replaced, and offers to save a backup of it
   first. After confirming, the phone holds exactly the data from the backup.
9. **Given** the user chooses to back up the current data first, **When** that backup is saved,
   **Then** the restore continues to the confirmation. If they cancel that save, the restore
   doesn't continue on its own.

---

### User Story 3 - Keep the backup private (Priority: P3)

The person stores the backup somewhere outside the phone, such as a cloud drive or a shared
computer. They want to be sure nobody else can read their blood pressure history or photos
from it.

**Why this priority**: The backup holds sensitive health data and photos that leave the app's
private storage. How it is protected affects whether users trust the feature.

**Independent Test**: Create a backup with a password, check that its contents can't be read
without that password (no reading values, notes or photos are visible in the file), and
restore it with the password.

**Acceptance Scenarios**:

1. **Given** the user creates a backup, **When** they reach the password step, **Then** they
   must enter a password of at least 8 characters twice, and the app explains that a forgotten
   password can't be recovered.
2. **Given** the two password entries differ or the password is too short, **When** the user
   continues, **Then** the app says what is wrong and nothing is saved.
3. **Given** a saved backup, **When** someone opens the file outside the app, **Then** no
   readings, notes or photos can be read from it.
4. **Given** the user restores a backup, **When** they enter the wrong password, **Then** the
   app says the password is wrong, nothing changes, and they can try again.
5. **Given** a backup was saved, **When** the user later looks for the password in the app,
   **Then** it isn't there: the app never stores or shows backup passwords.

---

### Edge Cases

- **Large backups**: a backup with many photos is large, for example 1,000 photos at about
  0.5 MB each. The app shows progress, and saving the backup must not require free space for
  a second copy on the phone.
- **Different time zone**: the restore happens on a phone set to a different time zone. Each
  reading keeps the zone it was recorded in (001 FR-005), and reminders follow the new phone's
  local time (001 assumption).
- **Same backup twice**: the user restores the same backup twice. Because a restore replaces
  everything, the result is the same as restoring it once, with no duplicates.
- **Forgotten password**: the user can't restore that backup. The app says so plainly and
  doesn't offer any way around the encryption.
- **Many wrong passwords**: the app keeps allowing retries. It never deletes the backup file or
  any data because of wrong passwords.
- **Old backup**: a backup made before photos existed (from a 001 version, if such a file
  exists) or by an older version of this feature restores correctly.
- **Low storage**: the phone runs low on storage while restoring photos. The restore stops,
  the previous data is kept unchanged, and the user is told why.
- **Photo missing**: a reading's photo file is missing when the backup is made, for example
  after a crash. The reading is backed up without its photo, and the app says how many photos
  were missing.
- **Delete all data afterwards**: the user deletes all data after a restore. Restored photos
  are removed like any other (002 FR-019).
- **Export files untouched**: the CSV export (001 FR-016, 002 FR-015) is unchanged. It stays
  the format for doctors and spreadsheets. The backup is for the app itself.

## Requirements *(mandatory)*

### Functional Requirements

**Creating a backup**

- **FR-001**: Users MUST be able to create a backup file containing all their data: every
  reading with all its fields (values, measurement time and time zone, pulse, arm, position,
  note, created and edited times), every reading photo, and every reminder (time, weekdays,
  on/off).
- **FR-002**: A backup MUST be a single file that the user saves through the device's standard
  "save as" screen or shares through the standard share options. Nothing is written or sent
  until the user picks a destination (Constitution I).
- **FR-003**: Before the user picks a destination, the app MUST say that the backup contains
  their health data and photos, that it is protected by their password, and that a forgotten
  password can't be recovered.
- **FR-004**: After a backup is saved, the app MUST confirm how many readings, photos and
  reminders it contains, and how many photos were missing, if any.
- **FR-005**: The backup MUST record its creation time and a format version, so later versions
  of the app can recognise and restore it.
- **FR-006**: The app MUST show progress while creating a backup and stay responsive.

**Restoring**

- **FR-007**: Users MUST be able to pick a backup file with the device's standard file picker
  and restore it.
- **FR-008**: Before changing anything, the app MUST show the backup's creation time and the
  number of readings, photos and reminders it contains, and ask for confirmation.
- **FR-009**: A restore MUST be all or nothing. If it fails or is interrupted for any reason
  (invalid file, invalid data, low storage, app closed), the data stored before the restore
  MUST remain exactly as it was.
- **FR-010**: Every restored reading MUST pass the same validation rules as a typed or photo
  reading (001 FR-004, 002 FR-005 to FR-007). A backup with any invalid reading is rejected as
  a whole, and the app names the problem. Values MUST never be corrected automatically.
- **FR-011**: Restored readings MUST keep their original measurement time, time zone, created
  and edited times, and photo (Constitution II: no changes without an explicit user edit).
- **FR-012**: Restored reminders that are turned on MUST be scheduled as if they had been
  created on this phone. If notification permission is missing, the app MUST ask for it
  right after the restore, and otherwise follow 001 FR-018a.
- **FR-013**: A file that isn't a backup from this app, is damaged, or comes from a newer
  format version MUST be refused with a message saying which, and nothing changes.
- **FR-014**: A restore MUST replace all readings, photos and reminders on the phone with those
  in the backup. When the phone has any data, the confirmation MUST say it will be replaced and
  MUST offer to save a backup of the current data first. Photo files of replaced readings MUST
  be deleted once the restore has succeeded.

**Privacy and integrity**

- **FR-015**: Backup files MUST be created and read only on the device. The app MUST NOT upload
  them anywhere by itself, and MUST keep no copy outside its private storage except where the
  user saves one (Constitution I).
- **FR-016**: Every backup MUST be encrypted with a password the user enters when creating it,
  at least 8 characters long and entered twice. Without the password, no reading values,
  notes, photos or reminders can be read from the file, and a changed or damaged file MUST be
  detected on restore.
- **FR-016a**: The app MUST NOT store, show or send backup passwords, and MUST NOT offer a way
  to recover a forgotten one. A wrong password on restore MUST leave everything unchanged and
  allow another try.
- **FR-017**: Temporary files used while creating or restoring a backup MUST be deleted when
  the operation finishes or fails, and by "Delete all data".
- **FR-018**: The backup MUST NOT contain anything except the user's readings, photos and
  reminders and the information needed to restore them (no device identifiers or app
  internals).

**Access and accessibility**

- **FR-019**: Backup and restore MUST be reachable from the app's menu, next to Export, and
  every step MUST work with a screen reader, at 200% font size, and in light and dark themes
  (001 FR-020).

### Key Entities

- **Backup**: one encrypted file holding a complete copy of the user's data at one moment.
  Attributes: creation time, format version, the readings with all their fields, the photo of
  each reading that has one, the reminders, and counts used for the summary shown before
  restoring. Only the format version and what is needed to check the password can be read
  without the password.
- **Restore**: a one-off operation that reads a backup, checks it completely, and then applies
  it to the app's data in one step, or changes nothing.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A user can save a backup in under 1 minute and with no more than 4 interactions
  from the app's main screen, not counting typing the password and the system's "save as"
  screen.
- **SC-002**: A backup of 10,000 readings, 1,000 of them with photos, is created within 60
  seconds and restored within 120 seconds on a mid-range phone.
- **SC-003**: Backing up, deleting all data and restoring gives back 100% of readings, photos
  and reminders, with every field identical to before.
- **SC-004**: In tests of invalid, damaged, foreign and newer-version files, and of restores
  interrupted at any point, 100% leave the previously stored data unchanged.
- **SC-005**: During backup and restore the app makes zero network connections.
- **SC-007**: In a test of 100 backups, 0 reveal any reading value, note or photo when the file
  is opened without the password, and 100% of files changed by even one byte are refused on
  restore.
- **SC-006**: In usability testing, at least 90% of participants restore their data on a new
  phone on their first attempt, without help.

## Assumptions

- The backup is made by hand when the user wants one. Automatic or scheduled backups are out
  of scope, because saving a file outside the app without the user's action would conflict
  with Constitution I.
- The backup contains readings, photos and reminders. The app has no other settings today.
  Notification and camera permissions are not part of a backup; they are asked for again on
  the new phone when needed.
- The backup file is meant for this app. People who want to read their data in a spreadsheet
  use the CSV export.
- Backups can be restored on any phone running a version of the app that knows the backup's
  format version or a newer one.
- Moving data with Android's device-to-device transfer keeps working as before (002 FR-016).
  This feature adds a way that works without it, for example after a reset or across phone
  makers.
- Passwords are typed by the user each time. Remembering them (for example in a password
  manager) is up to the user; the app doesn't save them.
- Restoring replaces data rather than merging it. Combining the data of two phones is out of
  scope.
- **Constitution**: no amendment is expected. Constitution I allows data to leave the device
  through an explicit user action, and Constitution II is kept by validating every restored
  value and never correcting values. The plan must still check this.
