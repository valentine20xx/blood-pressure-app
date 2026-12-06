---

description: "Task list for feature 003: back up and restore all data"
---

# Tasks: Back Up and Restore All Data

**Input**: Design documents from `/specs/003-data-backup/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md),
[data-model.md](./data-model.md), [contracts/](./contracts/), [quickstart.md](./quickstart.md)

**Tests**: Included. Constitution Principle III makes them mandatory. In each phase, write
the test tasks first and confirm they fail before starting the implementation tasks.

**Organization**: Tasks are grouped by user story so each story can be built and tested on
its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: Which user story the task belongs to (US1–US3)
- Field citations such as `data-model.md BackupReading.zoneId` point to the canonical rule in
  [data-model.md](./data-model.md), which in turn points to 001 and 002 for reading and
  reminder fields. Implement exactly that rule; it is not repeated here.
- Research decisions are cited as B1–B13 ([research.md](./research.md)).

## Path Conventions

Single Android module `:app`, Kotlin package `dev.bplog.app` (plan.md "Project Structure").

- Main code: `app/src/main/java/dev/bplog/app/`
- JVM unit tests: `app/src/test/java/dev/bplog/app/`
- Instrumented tests: `app/src/androidTest/java/dev/bplog/app/`
- Resources: `app/src/main/res/`

Builds need `JAVA_HOME=~/.local/share/JetBrains/Toolbox/apps/android-studio/jbr`.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Version number, file sharing path, and cleanup locations.

- [X] T001 Set `versionCode = 2` and `versionName = "0.2.0"` in `app/build.gradle.kts` (B13)
- [X] T002 [P] Add `<cache-path name="backup" path="backup/" />` to `app/src/main/res/xml/file_paths.xml`, so the share flow can offer `cacheDir/backup/` through the existing FileProvider (B4)
- [X] T003 Run `./gradlew :app:assembleDebug :app:lintDebug` and fix until both pass

**Checkpoint**: The app builds as 0.2.0 and behaves exactly as before.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: The backup file format (crypto container, archive, content DTOs), the repository
interface and its fake, and cleanup. Every story needs these.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

### Tests for Foundational (write first, see them fail)

- [X] T004 [P] Write `app/src/test/java/dev/bplog/app/domain/backup/BackupCryptoTest.kt`: every `BackupCrypto` case in contracts/domain-api.md "Required test cases", using a test iteration count of 1,000, plus `ITERATIONS == 600_000` (contracts/backup-file.md Header and Body; data-model.md "BackupError" NotABackup, NewerVersion, WrongPassword, Damaged)
- [X] T005 [P] Write `app/src/test/java/dev/bplog/app/domain/backup/BackupArchiveTest.kt`: every `BackupArchive` case in contracts/domain-api.md, covering data-model.md BackupManifest (all fields), BackupReading (all fields, enum keys, nullable `systolic`/`diastolic`/`photo`) and BackupReminder (`days` keys)
- [X] T006 [P] Write `app/src/test/java/dev/bplog/app/domain/backup/BackupPasswordRulesTest.kt`: the `BackupPasswordRules` cases (data-model.md "BackupPassword")
- [X] T007 [P] Extend `app/src/androidTest/java/dev/bplog/app/data/DataWiperTest.kt`: after `wipeAll`, `cacheDir/backup/` and `noBackupFilesDir/restore-staging/` are gone (FR-017, B12)

### Implementation for Foundational

- [X] T008 Create `app/src/main/java/dev/bplog/app/domain/backup/BackupRepository.kt`:
  - the `BackupRepository` interface per contracts/domain-api.md;
  - `BackupError` (data-model.md "BackupError"), including `InvalidContent(problems: List<BackupProblem>)`;
  - `BackupCounts`, `BackupStats` (readings, photos, reminders, photosMissing), `StagedRestore` (handle, manifest, current counts) and `RestoreResult`.
- [X] T009 [P] Create `app/src/main/java/dev/bplog/app/domain/backup/BackupPasswordRules.kt` (data-model.md "BackupPassword")
- [X] T010 [P] Create `app/src/main/java/dev/bplog/app/domain/backup/BackupCrypto.kt`:
  - the header writer and reader with magic, version and length checks;
  - PBKDF2WithHmacSHA256 producing 64 bytes (32 AES key, 32 check key), with `passwordCheck` as HMAC-SHA256 over header bytes 0–41;
  - `encryptingStream` and `decryptingStream` as AES-256-GCM chunks with nonce `prefix‖index‖last` and the header as associated data (contracts/backup-file.md; B2, B3).

  Clear derived key bytes and password arrays after use. Throw a private `BackupDamagedException` on framing or tag errors, mapped to `BackupError.Damaged` by callers.
- [X] T011 [P] Create `app/src/main/java/dev/bplog/app/domain/backup/BackupModels.kt`:
  - `@Serializable` `BackupManifest`, `BackupReading` and `BackupReminder` with the exact JSON field names in data-model.md;
  - mappers to and from `Reading`/`Reminder` (instants as ISO-8601, zones as IANA ids, enums as lowercase keys, days as weekday names);
  - a shared `Json { ignoreUnknownKeys = true; encodeDefaults = true }` (B5).
- [X] T012 Create `app/src/main/java/dev/bplog/app/domain/backup/BackupArchive.kt`:
  - writes `manifest.json` first, then `readings.json`, `reminders.json` (DEFLATE) and `photos/<name>` (STORED, with CRC computed while streaming);
  - reads entries and refuses unknown names or ones containing `..` or starting with `/`;
  - photo entries go to the `savePhoto` callback;
  - progress is reported per photo (contracts/backup-file.md "Plaintext: a ZIP archive").
- [X] T013 [P] Create `app/src/test/java/dev/bplog/app/fakes/FakeBackupRepository.kt`: scripted results per call, records calls and passwords (checked as cleared afterwards), and can emit progress
- [X] T014 Update `app/src/main/java/dev/bplog/app/data/DeviceDataWiper.kt` to also delete `cacheDir/backup/` and `noBackupFilesDir/restore-staging/` (data-model.md "Delete all data (additions)")
- [X] T015 Run `./gradlew :app:testDebugUnitTest` (T004–T006 and all existing tests pass, including `DomainPurityTest` with the new `domain/backup` package) and `DataWiperTest`

**Checkpoint**: The backup file format can be written and read on the JVM, including tamper
and wrong-password detection.

---

## Phase 3: User Story 1 - Save a backup of everything (Priority: P1) 🎯 MVP

**Goal**: History ⋮ → Back up & restore → Back up → password → save, which writes one
encrypted `.bplog` file with every reading, photo and reminder. Share works the same way.

**Independent Test**: With readings, photos and reminders stored, create a backup, save it,
and check the file exists, starts with `BPLOGBAK`, and decrypts in a test to the same counts
(spec US1).

### Tests for User Story 1 (write first, see them fail)

- [X] T016 [P] [US1] Write `app/src/test/java/dev/bplog/app/ui/backup/BackupViewModelTest.kt` (backup part), per the `BackupViewModel` backup cases in contracts/domain-api.md:
  - the password dialog shows both `BackupPasswordRules` errors;
  - a valid password leads to the `PickDestination` event with the file name from contracts/backup-file.md;
  - a cancelled pick writes nothing;
  - progress updates the state;
  - success shows the counts and missing photos;
  - with no data, Back up is disabled with "nothing to back up";
  - an error shows its data-model.md message;
  - the password `CharArray` is cleared after the call.
- [X] T017 [US1] Write `app/src/androidTest/java/dev/bplog/app/data/BackupRoundTripTest.kt` (backup part):
  - seed readings (typed, photo-only, partial, every optional field, two zones), photos generated with `TestImages`, and 2 reminders;
  - `AndroidBackupRepository.createBackup` to a file URI, using a test iteration count;
  - decrypt and read the file with `BackupCrypto` and `BackupArchive`, and assert every field and photo byte matches (SC-003, first half);
  - a deleted photo file counts as `photosMissing`.
- [X] T018 [US1] Write `app/src/androidTest/java/dev/bplog/app/ui/BackupFlowTest.kt` (backup part), with espresso-intents answering `ACTION_CREATE_DOCUMENT` with a cache file URI and `ACTION_CHOOSER` with OK:
  - History ⋮ → "Back up & restore" → Back up → a short password shows an error;
  - a valid password → Continue → "Backup saved: n readings, p photos, r reminders";
  - the file starts with `BPLOGBAK`;
  - Share backup… opens a chooser with one `.bplog` file.

### Implementation for User Story 1

- [X] T019 [P] [US1] Add US1 strings to `app/src/main/res/values/strings.xml`: the menu item, screen title, card texts, password dialog text and errors, show/hide labels, progress texts, the result plurals, and the `BackupError` messages from data-model.md
- [X] T020 [US1] Add a snapshot read to the DAOs: `ReadingDao.getAll()` (oldest first) and use `ReminderDao.getAll()`, called inside `database.withTransaction` in the repository (B4, consistent snapshot)
- [X] T021 [US1] Create `app/src/main/java/dev/bplog/app/data/backup/AndroidBackupRepository.kt` (backup part):
  - `counts()`;
  - `createBackup(targetUri, …)`: open the SAF output stream, `BackupCrypto.newSession`, `encryptingStream`, `BackupArchive.write` with photos read from `FilePhotoStore`, all on `Dispatchers.IO`;
  - on any failure or cancellation, `DocumentsContract.deleteDocument` and map to `BackupError`;
  - `createShareFile` writes to `cacheDir/backup/` and returns a FileProvider URI;
  - `cleanLeftovers()` deletes old share files.
- [X] T022 [US1] Wire `backupRepository` in `app/src/main/java/dev/bplog/app/AppContainer.kt` and call `cleanLeftovers()` at app start (B11). Add the `BackupViewModel` initializer to `ui/ViewModelFactory.kt`.
- [X] T023 [US1] Create `app/src/main/java/dev/bplog/app/ui/backup/BackupViewModel.kt` (State, Action, Event; backup part):
  - password dialog state, holding the text only in the dialog's state and never in `SavedStateHandle`;
  - `PickDestination(fileName)` and `Share(uri)` events, progress, a result card and errors;
  - cancels the job, deleting the partial file, in `onCleared` (data-model.md "Backup lifecycle", B11).
- [X] T024 [US1] Create `app/src/main/java/dev/bplog/app/ui/backup/PasswordDialog.kt`:
  - two password fields (or one for restore) with show/hide;
  - `KeyboardType.Password` and content types "new password" or "password";
  - errors under the fields, and the warning text;
  - previews (contracts/ui-navigation.md "Back up flow").
- [X] T025 [US1] Create `app/src/main/java/dev/bplog/app/ui/backup/BackupScreen.kt`:
  - `BackupRoot` with a `CreateDocument("application/octet-stream")` launcher and the share chooser;
  - a stateless `BackupScreen` with the Back up and Restore cards (restore button disabled until US2), progress with a live region, the result card, and previews (contracts/ui-navigation.md "Screen layout").
- [X] T026 [US1] Add `BackupRoute` to `ui/navigation/Routes.kt` and `BpLogNavHost.kt`. Add the "Back up & restore" item next to "Export" in the History ⋮ menu (`ui/history/HistoryScreen.kt`, `HistoryViewModel.kt` action `OnBackupClick`) (FR-019).
- [X] T027 [US1] Run the US1 tests (T016–T018). Then by hand (quickstart.md "US1" 1–6), save a backup to Downloads and check it with `xxd` (quickstart privacy check 3).

**Checkpoint**: Users can save encrypted backups. This is the MVP: data can now be protected
against loss.

---

## Phase 4: User Story 2 - Restore from a backup (Priority: P2)

**Goal**: Restore from file → password → summary with the replace warning and "back up first"
→ the data is replaced all at once, reminders are rescheduled, and notification permission is
asked if needed.

**Independent Test**: Back up, delete all data, restore, and check every reading, photo and
reminder is identical. Interrupted, wrong-password, invalid and foreign files change nothing
(spec US2).

### Tests for User Story 2 (write first, see them fail)

- [X] T028 [P] [US2] Write `app/src/test/java/dev/bplog/app/domain/backup/BackupValidatorTest.kt`: every `BackupValidator` case in contracts/domain-api.md, citing data-model.md BackupReading.systolic, BackupReading.diastolic, BackupReading.pulse, BackupReading.measuredAt, BackupReading.zoneId, BackupReading.arm, BackupReading.position, BackupReading.note, BackupReading.createdAt, BackupReading.updatedAt, BackupReading.photo, BackupReading.id, BackupReminder.id, BackupReminder.hour, BackupReminder.minute, BackupReminder.days, BackupManifest.readingCount, BackupManifest.photoCount, BackupManifest.reminderCount and BackupManifest.contentVersion
- [X] T029 [P] [US2] Extend `BackupViewModelTest.kt` with the restore cases in contracts/domain-api.md:
  - a wrong password then the right one;
  - `NotABackup` and `NewerVersion` end the flow;
  - an invalid backup shows its first problem and "and n more";
  - the confirmation shows counts and the replace warning only when data exists;
  - "back up first" returns to the confirmation, also when its save is cancelled;
  - cancel discards staging;
  - success requests notification permission only when an enabled reminder was restored and notifications aren't allowed;
  - leaving the screen discards staging.
- [X] T030 [US2] Extend `BackupRoundTripTest.kt`:
  - back up, `DataWiper.wipeAll()`, restore, then every reading field, photo bytes and reminder field are identical, and the alarms are scheduled for the enabled reminders (SC-003);
  - restoring over different existing data replaces it, and the old photo files are deleted;
  - a wrong password, a damaged byte, a truncated file, a CSV file and a container version 2 header each change nothing (SC-004);
  - **interrupted**: a test hook makes `commit` throw after the photos are moved but before the transaction, and the old database rows and old photos are intact; leftover staging is removed by `cleanLeftovers()`.
- [X] T031 [US2] Extend `BackupFlowTest.kt` with espresso-intents answering `ACTION_OPEN_DOCUMENT` with a backup made in the test:
  - Restore from file → wrong password ("Wrong password. Try again.") → right password;
  - the confirmation shows "Backup from …" and the counts → Replace my data;
  - "Restore finished" appears and History shows the restored readings;
  - the "Back up current data first" path.

### Implementation for User Story 2

- [X] T032 [P] [US2] Create `app/src/main/java/dev/bplog/app/domain/backup/BackupValidator.kt` (B8; data-model.md BackupReading, BackupReminder, BackupManifest rules). `BackupProblem` holds the reading's or reminder's local time and the broken rule as a typed value; the UI maps it to text.
- [X] T033 [P] [US2] Add US2 strings: Restore texts, password and confirmation dialogs, the replace warning, "Back up current data first", "Restore finished" plurals, and `BackupProblem` messages
- [X] T034 [US2] Add the replace-all write to the DAOs: `ReadingDao.insertAllWithIds` and `ReminderDao.insertAllWithIds` (`OnConflictStrategy.ABORT`), used with `deleteAll()` inside one `database.withTransaction` (B7 step 6.3)
- [X] T035 [US2] Extend `AndroidBackupRepository.kt` with the restore part (data-model.md "Restore lifecycle"; B7):
  - `readHeader`;
  - `stage`: decrypt and unzip into `noBackupFilesDir/restore-staging/<uuid>/`, then `BackupValidator`;
  - `commit`, in this order:
    1. `reminderScheduler.cancelAll()`;
    2. rename the staged photos into `filesDir/photos/`;
    3. replace the rows in one transaction;
    4. delete the photos no reading uses;
    5. `reminderScheduler.rescheduleAll()`;
    6. delete staging.
  - `discard`;
  - `cleanLeftovers()` also removes old staging.

  Map storage-full errors to `DiskFull`. Add a test-only failure hook between steps 2 and 3 for T030.
- [X] T036 [US2] Extend `BackupViewModel.kt` with the restore part:
  - `PickBackup` event, then the header, password, staging and confirm states;
  - `OnReplaceClick` → commit;
  - `OnBackUpFirstClick` runs the backup flow and returns to the confirmation;
  - `RequestNotificationPermission` event when needed (B9);
  - `discard` on cancel and in `onCleared`.
- [X] T037 [US2] Create `app/src/main/java/dev/bplog/app/ui/backup/RestoreConfirmDialog.kt` (backup date, counts, replace warning, the three buttons, with the destructive button labelled in words). Extend `BackupScreen.kt`/`BackupRoot` with an `OpenDocument(arrayOf("*/*"))` launcher, the restore password dialog, the confirmation, and a `POST_NOTIFICATIONS` request on Android 13+ (contracts/ui-navigation.md "Restore flow").
- [X] T038 [US2] Run the US2 tests (T028–T031), then quickstart.md "US2" 1–8 by hand, including `am kill` during "Restoring…"

**Checkpoint**: Backups can be restored safely. US1 and US2 together deliver the feature.

---

## Phase 5: User Story 3 - Keep the backup private (Priority: P3)

**Goal**: Show and enforce that a backup can't be read without the password, the password is
never kept, and tampering is always detected.

**Independent Test**: Make a backup with known values, notes and photos, and check that no
value, note, zone id or JPEG marker appears in the file. Restore needs the password, and a
changed byte is refused (spec US3).

### Tests for User Story 3 (write first, see them fail)

- [X] T039 [P] [US3] Write `app/src/androidTest/java/dev/bplog/app/data/BackupPrivacyTest.kt`:
  - 100 backups with random data and passwords (test iteration count): none contains any reading value as text, the note text, a zone id, `JFIF`, `Exif` or the JPEG start marker `FF D8 FF` after the header;
  - 100 single-byte changes at random positions are all refused with `WrongPassword` or `Damaged`, and data is unchanged (SC-007; contracts/backup-file.md guarantees 1–2).
- [X] T040 [P] [US3] Extend `BackupViewModelTest.kt`:
  - the password text never reaches `SavedStateHandle` or any log, and a recreated ViewModel starts with empty fields (FR-016a, B11);
  - many wrong passwords never delete the file or data.

### Implementation for User Story 3

- [X] T041 [US3] Harden `PasswordDialog.kt` and `BackupViewModel.kt` until T040 passes:
  - the password is held as `CharArray` and cleared on dismiss and after use;
  - the field text isn't saved by `rememberSaveable`;
  - `FLAG_SECURE` is set on the backup screen while a password dialog is shown, so the screenshot and recents preview are blank.
- [X] T042 [US3] Run T039–T040 and quickstart.md "Privacy checks" 1–6 by hand, including `strings -n 6` on a real backup and the one-byte change

**Checkpoint**: All three stories work and the privacy promises are tested.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T043 [P] Extend `app/src/androidTest/java/dev/bplog/app/ui/FontScaleAndThemeTest.kt` with `BackupScreen` (idle, progress, result), `PasswordDialog` (backup and restore) and `RestoreConfirmDialog` at 200% in light and dark
- [X] T044 [P] Write `app/src/androidTest/java/dev/bplog/app/BackupPerformanceTest.kt`: seed 10,000 readings with 1,000 photos (debug `DebugTools`), then back up to a cache file and restore with the production iteration count, logging both times. Assert backup ≤ 60 s and restore ≤ 120 s (SC-002).
- [X] T045 Accessibility pass over `ui/backup/`: headings, labels, show/hide wording, live-region progress, focus order in the dialogs, 48dp targets (FR-019, Constitution IV)
- [X] T046 [P] Update `README.md`:
  - a "Back up and restore" section: what is in the file, that the password is needed and can't be recovered, that restore replaces data, and that CSV is for doctors while `.bplog` is for the app;
  - under Privacy: backups are encrypted and the app never uploads them.
- [X] T047 Release build with a throwaway local key (deleted afterwards). R8 smoke test: back up, restore and share on the emulator with 0 crashes. Check that the kotlinx-serialization DTOs survive R8 by restoring a backup made by the debug build into the release build.
- [X] T048 Run `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug :app:assembleRelease` and fix until everything passes
- [X] T049 Run every check in [quickstart.md](./quickstart.md) and record the results in `specs/003-data-backup/checklists/validation.md` (same format as 002), listing what couldn't be checked: a real phone, an independent review of the crypto construction (plan.md "Your attention needed"), API 26

---

## Implementation Notes (MVP: Setup, Foundational, US1, 2026-12-06)

- **Test results**: 250 unit tests and 103 instrumented tests pass on the Pixel_10 emulator.
  Lint: 0 errors. The remaining warnings are newer Gradle, Compose BOM and Kotlin plugin
  versions, plus the existing `UsableSpace` hint.
- **Device choice**: a physical phone (`RF8M722FR5W`) was connected but **unauthorized**. Every
  instrumented run used `ANDROID_SERIAL=emulator-5554`.
- **Build files changed outside this session**: rewritten commit `9b20e79` commented out three
  `androidTestImplementation` lines (Compose BOM, kotlin-test, coroutines-test). Without them
  the device tests and lint can't build. The user said they looked like duplicates.
  `testImplementation` (JVM unit tests) and `androidTestImplementation` (device tests) are
  separate classpaths, so they were restored, and `checkDebugAndroidTestDuplicateClasses`
  passes.
- **Also commented out in `9b20e79`**: `debugItems = DebugTools.items…` in `HistoryScreen.kt`,
  which hides the debug "Seed sample data" menu items. It was left as it is. Manual test data
  was entered by hand instead.
- **Bug found by the tests**: the repository never wrote the 74-byte header, because the first
  crypto test helper wrote it by hand. `BackupCrypto.encryptingStream` now writes the header
  itself (`theEncryptingStreamWritesTheHeaderFirst`).
- **Key derivation**: `PBKDF2WithHmacSHA256` matches the RFC 7914 section 11 test vector
  (`keyDerivationMatchesRfc7914TestVector`). Non-ASCII passwords round-trip.
- **Archive details**:
  - Photos are STORED, so each one is read into memory to compute its CRC (at most about
    1 MB per photo, one at a time).
  - JSON entries are limited to 64 MB and photo entries to 32 MB. Larger ones are `Damaged`.
  - A reading whose photo is missing at backup time keeps its values without the photo; one
    with no values left is left out. Both count in `photosMissing`, because without its photo
    such a reading would fail validation on restore.
- **API differences from contracts/domain-api.md** (behaviour unchanged):
  - `BackupContent` holds the file DTOs (`BackupReading`, `BackupReminder`), so the validator
    can report invalid values that can't be mapped to domain models.
  - `BackupArchive.write` takes a `BackupSnapshot` and a `photoAvailable` check.
  - `newSession` takes an optional `chunkSize` for tests.
  - The restore methods of `BackupRepository` come with US2.
- **Manual check** (T027, quickstart "US1" and privacy check 3):
  - Added a typed reading and a photo reading by hand, then History ⋮ → Back up & restore.
  - The password dialog showed the warning and show/hide. It moves up when the keyboard
    opens.
  - Continue opened the system "save as" screen in Downloads with
    `bp-log-backup_2026-12-06.bplog`. Save → "Backup saved: 2 readings, 1 photo,
    0 reminders".
  - The pulled file was 105,704 bytes. `xxd` showed `BPLOGBAK`, version 1, KDF 1 and
    iterations 0x000927C0 (600,000).
  - `strings` and `grep` found no values, zone ids, `JFIF`, `Exif` or entry names, and there
    are no JPEG start markers after the header.
  - Afterwards the test file was deleted from the emulator and the app data cleared.
- **Open**:
  - The restore button is shown but disabled until US2.
  - `FLAG_SECURE` and password hardening come in US3.

## Implementation Notes (US2, 2026-12-06)

- **Test results**: 276 unit tests and 112 instrumented tests pass, all run on the emulator
  only. Lint: 0 errors.
- **Phone kept out**: the phone `RF8M722FR5W` became authorized during this phase, but no tests
  were run on it. The tests clear BP Log's data and would delete real readings there.
- **API added to `BackupRepository`**:
  - `checkFile(uri)` reads the header, so NotABackup and NewerVersion end the flow before the
    password step.
  - `stage(uri, password, progress)` decrypts, unpacks into
    `noBackupFilesDir/restore-staging/<uuid>/` and validates, changing nothing.
  - `commit(staged)` and `discard(staged)`.

  `StagedRestore(id, createdAt, backup counts)` and
  `RestoreResult(readings, photos, reminders, hasEnabledReminder)`. The staged content is held
  in memory by id; if the process dies, `cleanLeftovers()` removes the staging at the next
  start.
- **`commit` order** (B7):
  1. `reminderScheduler.cancelAll()`.
  2. Rename the staged photos into `filesDir/photos/`.
  3. One Room transaction: delete all readings and reminders, then `insertAll` of both with
     their ids.
  4. Delete the photos no restored reading uses.
  5. `rescheduleAll()`.
  6. Delete staging.

  On failure before the transaction commits, the old alarms are rescheduled and staging is
  deleted. The test hook `failBeforeDatabaseForTest` proves the old rows, photos and alarms
  survive.
- **Two bugs caught during this phase**:
  - The compiler flagged `name !in stagedContent` on a `ConcurrentHashMap`, which checks values,
    not keys. It now uses `containsKey`.
  - A ViewModel test raced the background discard. It now uses a test cleanup scope and
    `advanceUntilIdle`.
- **Validator**:
  - `BackupProblem.InvalidReminderField` was added for unknown or repeated day keys.
  - Problems name the reading's local time ("2026-11-28 07:42") or the reminder's time
    ("07:30").
  - The UI shows the first problem plus "(and n more problems)".
- **ViewModel**: "Back up current data first" parks the confirmation and returns to it after
  the backup, a cancelled save or a dismissed password dialog. Leaving the screen discards the
  staged restore.
- **Manual check** (T038, quickstart "US2" 1–3):
  - Added a typed reading and a photo reading, then backed up to Downloads.
  - `pm clear` stood in for a new phone.
  - Restore from file opened the system picker; I picked the backup.
  - A wrong password showed "Wrong password. Try again." and changed nothing.
  - The right password led to "Replace your data?" with "Backup from Dec 6, 2026, 5:44 PM" and
    "2 readings, 1 photo, 0 reminders". With an empty phone there was no replace warning and no
    back-up-first button.
  - Replace my data → "Restore finished: 2 readings, 1 photo, 0 reminders". History showed both
    readings with their original times and the photo.
  - Staging was empty, and BP Log had no crash in logcat (the one crash was another installed
    app, `com.elemage.cc`).
  - The test backups were removed from the emulator's Downloads and the app data cleared.
- **Not checked by hand**: `am kill` during "Restoring…" (quickstart US2 step 8). It is covered
  by the interrupted-restore test, not run by hand.

## Implementation Notes (US3, 2026-12-06)

- **Test results**: 281 unit tests and 116 instrumented tests pass, run on the emulator only.
  The phone `RF8M722FR5W` was connected and authorized but deliberately not used. Lint: 0
  errors.
- **T039 deviation**: the task asked to search the file for the 3-byte JPEG start marker
  `FF D8 FF`. Ciphertext is random, so those 3 bytes appear by chance in about 0.6% of 100 KB
  files, roughly a 45% chance across 100 backups with photos. The test instead checks that the
  photo's first 16 bytes (start marker plus JFIF header) and a 32-byte slice from its middle
  never appear, plus `JFIF`, `Exif`, `"systolic":<value>`, `"diastolic":<value>`, zone ids,
  note texts, entry names and the photo file name. None can match by chance.
- **T039 results**: 100 random backups revealed nothing. 100 single-byte changes were all
  refused (WrongPassword, Damaged, NotABackup or NewerVersion), and the stored rows, photo
  files and staging stayed unchanged. 20 wrong passwords left the file byte-identical and the
  data unchanged.
- **T040**:
  - A recreated ViewModel starts with no password dialogs.
  - `BackupViewModel` has no `SavedStateHandle` parameter (checked by reflection).
  - 20 wrong passwords never discard, commit or delete, and every attempt's password array is
    cleared.
  - Dismissing the restore password dialog forgets the chosen file.
  - New `BackupSourceHygieneTest` fails if any backup source logs, prints, uses
    `rememberSaveable` or uses `SavedStateHandle`.
- **T041**:
  - Both password dialogs use `DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)`.
    The flag goes on the dialog's own window, the only one holding a password; the screen
    behind it shows no secret.
  - `BackupFlowTest.passwordDialogsBlockScreenshots` reads `FLAG_SECURE` from both dialogs'
    windows.
  - The password was already held as `CharArray` and cleared after each use.
- **Manual checks** (T042, quickstart "Privacy checks"):
  - A screenshot with the backup password dialog open shows the dialog as a black box.
  - A saved backup of 731 bytes: `strings -n 6` shows only `BPLOGBAK` and random fragments.
  - One byte flipped at offset 365 and pushed back as `damaged-copy.bplog`; restoring it with
    the right password gave "This backup is damaged and can't be restored." and the data
    stayed.
  - `dumpsys netstats detail` has no records for BP Log's UID (10258).
  - The test files were removed from Downloads and the app data cleared.
- **Not checked**:
  - Privacy check 1 (`aapt2` on a release APK) waits for the polish release build.
  - Privacy check 6 (watching staging during "Checking backup…") is covered by the device
    tests, which assert staging is empty after cancel, failure and commit.

## Implementation Notes (Polish, 2026-12-06)

- **Final test results**: 281 unit tests. 129 instrumented tests, 128 passing in the full run;
  `PerformanceTest` (001/002 timing) was slow once under machine load and passed alone twice.
  Lint: 0 errors. Full record: [checklists/validation.md](./checklists/validation.md).
- **T043**: `FontScaleAndThemeTest` adds 6 backup screens and dialogs, so 17 screens × 2 themes.
- **T044**: `BackupPerformanceTest` with 10,000 readings and 1,000 photos, using the production
  key derivation: backup 4.5 s (10 MB), restore 5.2 s.
- **T045**: the code review found nothing to change.
- **T046**: README has "Back up and restore", backup privacy and the project layout.
- **T047**:
  - Signed release, 2.85 MB, version 0.2.0, same permissions as before. The throwaway key was
    deleted.
  - A backup made by the debug build restored in the R8 release build, which then wrote its own
    backup. 0 crashes.
- **Open**:
  - An independent crypto review.
  - Physical phone, TalkBack, API 26.
  - The README mentions debug seed menu items that `9b20e79` commented out.

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependencies.
- **Foundational (Phase 2)**: depends on Setup. Blocks all user stories.
- **US1 (Phase 3)**: depends on Foundational.
- **US2 (Phase 4)**: depends on Foundational. Its tests create backups with
  `BackupCrypto`/`BackupArchive` directly, so its logic doesn't need US1. It adds to the
  screen and ViewModel from US1 (T023, T025), and its "Back up current data first" path uses
  the US1 flow.
- **US3 (Phase 5)**: depends on US1 and US2 (it tests their files and dialogs).
- **Polish (Phase 6)**: depends on all stories.

### Within Each Phase

- Tests are written first and must fail before the implementation.
- Domain before data, data before ViewModel, ViewModel before Screen.
- `BackupViewModel.kt`, `BackupScreen.kt` and `AndroidBackupRepository.kt` are changed in US1,
  US2 and US3, so those tasks run in order, never in parallel.

### Parallel Opportunities

- Setup: T002 alongside T001.
- Foundational: the tests T004–T007 together; the implementation T009, T010, T011 and T013
  together. T012 needs T011's DTOs.
- US1: T016 alongside T019. US2: T028, T029, T032 and T033 together.
- US3: T039 and T040 together. Polish: T043, T044 and T046 together.

---

## Parallel Example: Foundational tests

```bash
Task: "Write BackupCryptoTest in app/src/test/java/dev/bplog/app/domain/backup/BackupCryptoTest.kt"
Task: "Write BackupArchiveTest in app/src/test/java/dev/bplog/app/domain/backup/BackupArchiveTest.kt"
Task: "Write BackupPasswordRulesTest in app/src/test/java/dev/bplog/app/domain/backup/BackupPasswordRulesTest.kt"
Task: "Extend DataWiperTest for backup folders"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Phase 1 Setup, then Phase 2 Foundational. The file format is tested on the JVM.
2. Phase 3, US1: save an encrypted backup.
3. **Stop and validate** with quickstart.md "US1" and privacy check 3.

### Incremental Delivery

1. + US1: backups can be saved (MVP).
2. + US2: backups can be restored, all or nothing.
3. + US3: the privacy promises are proven by tests and hardened.
4. Polish: accessibility, performance, README, release build, validation record.

---

## Notes

- **Call-outs for the commit message**: the constitution requires these changes to be named.
  - No schema change.
  - No validation rule change.
  - The CSV export is unchanged.
  - A **new user-facing file format** is added ([contracts/backup-file.md](./contracts/backup-file.md)), container 1 / content 1.0.
- **Passwords**: never logged, never in `SavedStateHandle`, cleared after use.
- **Commits**: commit after each phase checkpoint.
