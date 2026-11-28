---

description: "Task list for the Blood Pressure Reading Log Android app"
---

# Tasks: Blood Pressure Reading Log

**Input**: Design documents from `/specs/001-bp-reading-log/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md),
[data-model.md](./data-model.md), [contracts/](./contracts/), [quickstart.md](./quickstart.md)

**Tests**: Included. The project constitution (Principle III, Test-First Domain Logic) makes
them mandatory. In each story, write the test tasks first and confirm they fail before
starting the implementation tasks.

**Organization**: Tasks are grouped by user story so each story can be built and tested on
its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: Which user story the task belongs to (US1–US5)
- Field citations such as `data-model.md Reading.systolic` point to the canonical constraint
  in [data-model.md](./data-model.md). Implement exactly that rule; it is not repeated here.

## Path Conventions

Single Android module `:app` (see plan.md "Project Structure"). Kotlin package
`dev.bplog.app`.

- Main code: `app/src/main/java/dev/bplog/app/`
- JVM unit tests: `app/src/test/java/dev/bplog/app/`
- Instrumented tests: `app/src/androidTest/java/dev/bplog/app/`
- Resources: `app/src/main/res/`

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: A Gradle project that builds an empty app with the pinned toolchain.

- [X] T001 Create the Gradle 9.9.1 wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.properties`, `gradle/wrapper/gradle-wrapper.jar`) and `settings.gradle.kts` with `rootProject.name = "bp-log"`, `google()` and `mavenCentral()` repositories, and `include(":app")`
- [X] T002 Create `gradle/libs.versions.toml` with AGP 9.4.1, Kotlin 2.4.21, Lifecycle 2.11.0, and the latest stable versions (looked up at this point) of KSP matching Kotlin 2.4.21, Compose BOM, Activity Compose, Navigation Compose, Room, Core KTX, kotlinx-coroutines, kotlinx-serialization JSON, AndroidX Test (runner, rules, ext-junit, espresso-intents), Compose `ui-test-junit4`, JUnit 4 and `kotlin-test` (research R1, R16)
- [X] T003 Create root `build.gradle.kts` (plugins `apply false`: Android application, Kotlin Compose compiler, Kotlin serialization, KSP) and `gradle.properties` (`android.useAndroidX=true`, `android.nonTransitiveRClass=true`, Gradle JVM args)
- [X] T004 Create `app/build.gradle.kts`: namespace and `applicationId` `dev.bplog.app`, `minSdk 26`, `compileSdk 37`, `targetSdk 37`, JDK 21 toolchain, Compose enabled, KSP arg `room.schemaLocation` = `app/schemas`, release build type with R8 minify + resource shrinking, signing config read from Gradle properties or environment variables (never from the repo), `lint { abortOnError = true; warningsAsErrors = false }`, and all dependencies from T002
- [X] T005 [P] Create `.gitignore` covering `build/`, `.gradle/`, `local.properties`, `.idea/`, `*.jks`, `*.keystore` and `keystore.properties`
- [X] T006 [P] Create `app/proguard-rules.pro` with the keep rules needed for kotlinx-serialization navigation route classes in `dev.bplog.app.ui.navigation`
- [X] T007 Create `app/src/main/AndroidManifest.xml` (application with `android:label="@string/app_name"`, `MainActivity` as launcher, **no** `INTERNET` permission), `app/src/main/res/values/strings.xml` (`app_name` = "BP Log"), `app/src/main/res/values/themes.xml` (`Theme.BpLog` parent `android:Theme.Material.Light.NoActionBar`), and a stub `app/src/main/java/dev/bplog/app/MainActivity.kt` that shows an empty Compose surface
- [X] T008 [P] Create the adaptive launcher icon in `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` and `app/src/main/res/drawable/ic_launcher_foreground.xml` (vector heart with pulse line, no third-party artwork)
- [X] T009 Run `./gradlew :app:assembleDebug :app:lintDebug` and fix until both pass (quickstart.md "Build and automated checks")

**Checkpoint**: The app installs and shows an empty screen.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Domain models, database schema v1 (both tables, so later stories need no migration), repository, theme, navigation shell, shared UI components and backup rules.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

### Tests for Foundational (write first, see them fail)

- [X] T010 [P] Write `app/src/test/java/dev/bplog/app/domain/DomainPurityTest.kt`: scans every `.kt` file under `app/src/main/java/dev/bplog/app/domain/` and fails if any imports `android.` or `androidx.` (plan.md "Structure Decision")
- [X] T011 [P] Write `app/src/test/java/dev/bplog/app/domain/EshClassifierTest.kt` with every `classify` case listed in contracts/domain-api.md "Required test cases" (FR-011 table edges, mixed bands, ISH grades 1–3, 139/89 vs 140/89 vs 140/90)

### Implementation for Foundational

- [X] T012 [P] Create `app/src/main/java/dev/bplog/app/domain/model/Reading.kt`: `Reading` (fields `id`, `systolic`, `diastolic`, `pulse`, `measuredAt: Instant`, `zoneId: ZoneId`, `arm`, `position`, `note`, `createdAt`, `updatedAt`, per data-model.md Reading.id, Reading.systolic, Reading.diastolic, Reading.pulse, Reading.measuredAt, Reading.zoneId, Reading.arm, Reading.position, Reading.note, Reading.createdAt, Reading.updatedAt), `ReadingInput` (raw form values as strings/nullable, for validation), and enums `Arm { LEFT, RIGHT }` (data-model.md Reading.arm) and `Position { SITTING, STANDING, LYING }` (data-model.md Reading.position)
- [X] T013 [P] Create `app/src/main/java/dev/bplog/app/domain/model/BpCategory.kt`: sealed type with `Optimal`, `Normal`, `HighNormal`, `Grade1`, `Grade2`, `Grade3`, `IsolatedSystolic(grade: Int)`, a `severity` ordering, and a stable `key` matching contracts/csv-export.md "Category keys" (data-model.md BpCategory)
- [X] T014 [P] Create `app/src/main/java/dev/bplog/app/domain/model/Reminder.kt`: `Reminder(id, hour, minute, daysOfWeek: Set<DayOfWeek>, enabled)` per data-model.md Reminder.id, Reminder.hour, Reminder.minute, Reminder.daysOfWeek, Reminder.enabled
- [X] T015 Implement `app/src/main/java/dev/bplog/app/domain/EshClassifier.kt` following the rule order in research R7 until T011 passes
- [X] T016 [P] Create `app/src/main/java/dev/bplog/app/data/db/ReadingEntity.kt` (table `readings`, all columns and nullability per data-model.md Reading.id, Reading.systolic, Reading.diastolic, Reading.pulse, Reading.measuredAt, Reading.zoneId, Reading.arm, Reading.position, Reading.note, Reading.createdAt, Reading.updatedAt; index `index_readings_measuredAt`) and `app/src/main/java/dev/bplog/app/data/db/Converters.kt` (enum ↔ name string)
- [X] T017 [P] Create `app/src/main/java/dev/bplog/app/data/db/ReminderEntity.kt` (table `reminders`, `daysOfWeek` stored as the bit mask defined in data-model.md Reminder.daysOfWeek; columns per data-model.md Reminder.id, Reminder.hour, Reminder.minute, Reminder.enabled)
- [X] T018 Create `app/src/main/java/dev/bplog/app/data/db/ReadingDao.kt`: `insert` (returns id), `insertWithId` (`OnConflictStrategy.ABORT`, for undo), `update`, `delete`, `getById`, `observeAll()` ordered `measuredAt DESC, id DESC` (data-model.md "Ordering"), `observeSince(fromMillis)`, `getBetween(fromMillis, toMillis)` ordered ascending, `deleteAll()`
- [X] T019 Create `app/src/main/java/dev/bplog/app/data/db/ReminderDao.kt`: `insert`, `update`, `delete`, `getById`, `getEnabled()`, `observeAll()` ordered by `hour, minute`, `deleteAll()`
- [X] T020 Create `app/src/main/java/dev/bplog/app/data/db/BpDatabase.kt` (version 1, `exportSchema = true`, entities from T016–T017, type converters, file name `bplog.db`). Build once so `app/schemas/dev.bplog.app.data.db.BpDatabase/1.json` is generated, and commit that file
- [X] T021 [P] Write `app/src/androidTest/java/dev/bplog/app/data/MigrationTest.kt` using `MigrationTestHelper`: creates schema version 1 from the exported JSON, inserts a reading and a reminder with raw SQL, opens with Room and reads both back unchanged (Constitution II; later migrations are added here)
- [X] T022 [P] Write `app/src/androidTest/java/dev/bplog/app/data/ReadingDaoTest.kt` (in-memory DB): ordering with equal `measuredAt` (data-model.md Reading.measuredAt), `insertWithId` restores an identical row, `getBetween` boundaries, `deleteAll`
- [X] T023 Create `app/src/main/java/dev/bplog/app/data/ReadingRepository.kt`: interface `ReadingRepository` (`observeAll(): Flow<List<Reading>>`, `get(id)`, `add(reading): Result<Long>`, `update(reading): Result<Unit>`, `delete(reading)`, `restore(reading)`, `readingsBetween(from: Instant, to: Instant)`) and `RoomReadingRepository` mapping entities ↔ domain (data-model.md Reading.zoneId stored as the zone id string)
- [X] T024 [P] Create test fakes `app/src/test/java/dev/bplog/app/fakes/FakeReadingRepository.kt` (in-memory, `MutableStateFlow`) and `app/src/test/java/dev/bplog/app/fakes/FixedClock.kt` (settable `Instant` and `ZoneId`)
- [X] T025 Create `app/src/main/java/dev/bplog/app/AppContainer.kt` (creates `BpDatabase`, `RoomReadingRepository`, and provides `clock: () -> Instant` and `zone: () -> ZoneId` from the system) and `app/src/main/java/dev/bplog/app/BpLogApplication.kt` (holds the container); register the application class in `app/src/main/AndroidManifest.xml`
- [X] T026 [P] Create `app/src/main/java/dev/bplog/app/ui/theme/Color.kt`, `Type.kt` and `Theme.kt`: Material 3 light and dark schemes, dynamic color on Android 12+, all text in `sp` (FR-020, research R17)
- [X] T027 Create `app/src/main/java/dev/bplog/app/ui/ViewModelFactory.kt` with a `viewModelFactory { initializer { … } }` helper that reads `AppContainer` from `BpLogApplication`
- [X] T028 Create `app/src/main/java/dev/bplog/app/ui/navigation/Routes.kt` (`@Serializable` routes `HistoryRoute`, `EditReadingRoute(readingId: Long? = null)`, `SummaryRoute`, `ExportRoute`, `RemindersRoute`, `AboutRoute` per contracts/ui-navigation.md "Screens and routes") and `app/src/main/java/dev/bplog/app/ui/navigation/BpLogNavHost.kt` (Scaffold with bottom bar History / Summary / Reminders and placeholder screens); update `app/src/main/java/dev/bplog/app/MainActivity.kt` to show `BpLogTheme { BpLogNavHost() }` with edge-to-edge
- [X] T029 [P] Create `app/src/main/java/dev/bplog/app/ui/components/CategoryChip.kt` (label text + distinct icon per category, color only as extra signal, content description, FR-012) and add the category label/description strings to `app/src/main/res/values/strings.xml`
- [X] T030 [P] Create `app/src/main/java/dev/bplog/app/ui/components/ConfirmDialog.kt` (title, message, confirm/cancel; accessible)
- [X] T031 [P] Create `app/src/main/res/xml/data_extraction_rules.xml` (cloud-backup excludes `database` and `sharedpref`; device-transfer includes them) and `app/src/main/res/xml/backup_rules.xml` (excludes `database`), and reference both from `<application>` in `app/src/main/AndroidManifest.xml` (research R15)

**Checkpoint**: `./gradlew :app:testDebugUnitTest` and the DAO/migration instrumented tests pass, and the app shows an empty bottom-navigation shell.

---

## Phase 3: User Story 1 - Record a reading (Priority: P1) 🎯 MVP

**Goal**: The user can enter and save a valid reading in 2 interactions plus typing, and see it in the list after restarting the app.

**Independent Test**: Install, add 128/82/70, force-stop, reopen, and the reading is shown with the entered values and time (quickstart.md "US1").

### Tests for User Story 1 (write first, see them fail)

- [X] T032 [P] [US1] Write `app/src/test/java/dev/bplog/app/domain/ReadingValidatorTest.kt` with every `validate` case in contracts/domain-api.md "Required test cases", covering the rules for data-model.md Reading.systolic, Reading.diastolic, Reading.pulse, Reading.measuredAt and Reading.note (boundaries −1/0/+1, several errors at once, empty optionals, future time 59 s vs 61 s)
- [X] T033 [P] [US1] Write `app/src/test/java/dev/bplog/app/ui/entry/EditReadingViewModelNewTest.kt`: new form defaults `measuredAt` to the clock and `zoneId` to the current zone; valid save calls `add` with `createdAt == updatedAt`; invalid save shows all errors and keeps the entered values; a failed `add` (storage full) shows an error and keeps the values
- [X] T034 [P] [US1] Write `app/src/androidTest/java/dev/bplog/app/ui/AddReadingFlowTest.kt` (Compose UI): spec US1 acceptance scenarios 1–5; asserts the Add button → Save path needs exactly 2 taps; the reading is still listed after `ActivityScenario.recreate()`

### Implementation for User Story 1

- [X] T035 [US1] Implement `app/src/main/java/dev/bplog/app/domain/ReadingValidator.kt` with sealed `ReadingError` (all errors in the data-model.md "Validation rules" table for Reading.systolic, Reading.diastolic, Reading.pulse, Reading.measuredAt, Reading.note) until T032 passes
- [X] T036 [P] [US1] Create `app/src/main/java/dev/bplog/app/ui/components/NumberField.kt`: number keyboard, label with unit (e.g. "Systolic (mmHg)"), error text below the field, `ImeAction.Next`/`Done`, 48dp minimum height
- [X] T037 [US1] Implement `app/src/main/java/dev/bplog/app/ui/entry/EditReadingViewModel.kt` for new readings: `StateFlow<EditReadingUiState>`, field change handlers, save → validate → `repository.add`, `saved` one-off event; until T033 passes
- [X] T038 [US1] Implement `app/src/main/java/dev/bplog/app/ui/entry/EditReadingScreen.kt`: systolic (auto-focused), diastolic, pulse via `NumberField`; date and time pickers (Material 3 `DatePickerDialog`/`TimePicker`, past only); arm and position as single-choice segmented buttons with "not set" option (data-model.md Reading.arm, Reading.position); note with character counter (data-model.md Reading.note); Save button; scrollable at 200% font scale
- [X] T039 [US1] Implement `app/src/main/java/dev/bplog/app/ui/history/HistoryViewModel.kt` and a basic `app/src/main/java/dev/bplog/app/ui/history/HistoryScreen.kt`: `LazyColumn` with stable keys showing date, time, systolic/diastolic and pulse, newest first; "Add reading" extended FAB; "Reading saved" snackbar after returning from the form
- [X] T040 [US1] Wire `History` and `EditReading(null)` routes in `app/src/main/java/dev/bplog/app/ui/navigation/BpLogNavHost.kt` (History is the start destination; after save, pop back to History)
- [X] T041 [US1] Add all US1 strings (field labels, validation messages with ranges, "Reading saved", "Couldn't save the reading. Your phone may be out of storage.") to `app/src/main/res/values/strings.xml`
- [X] T042 [US1] In `app/src/main/java/dev/bplog/app/data/ReadingRepository.kt`, catch `SQLiteFullException`/`SQLiteException` in `add`/`update` and return `Result.failure` (spec edge case "low on storage")

**Checkpoint**: US1 works on its own. This is the MVP: a working paper-log replacement.

---

## Phase 4: User Story 2 - Review, correct and delete past readings (Priority: P2)

**Goal**: A full history with category labels, editing, delete with undo, an empty state, an About screen, and delete all data.

**Independent Test**: With 20 seeded readings, edit one, delete one and undo, delete another for good, then reopen; the list reflects the changes (quickstart.md "US2").

### Tests for User Story 2 (write first, see them fail)

- [X] T043 [P] [US2] Write `app/src/test/java/dev/bplog/app/ui/entry/EditReadingViewModelEditTest.kt`: loading by id fills the form; saving keeps `id`, `createdAt` and (unless edited) `measuredAt` and `zoneId`, and sets a new `updatedAt` (data-model.md Reading.id, Reading.createdAt, Reading.updatedAt, Reading.measuredAt, Reading.zoneId); validation the same as for new readings
- [X] T044 [P] [US2] Write `app/src/test/java/dev/bplog/app/ui/history/HistoryViewModelTest.kt`: delete removes the reading; undo restores a reading equal in every field with the same id (research R11); empty state flag
- [X] T045 [P] [US2] Write `app/src/androidTest/java/dev/bplog/app/ui/HistoryFlowTest.kt` (Compose UI): spec US2 acceptance scenarios 1–5, plus the zone label shown when a reading's zone differs from the device zone
- [X] T046 [P] [US2] Write `app/src/androidTest/java/dev/bplog/app/data/DataWiperTest.kt`: after `wipeAll()`, both tables are empty and `cacheDir/exports/` doesn't exist

### Implementation for User Story 2

- [X] T047 [US2] Extend `app/src/main/java/dev/bplog/app/ui/entry/EditReadingViewModel.kt` with edit mode (load by `readingId`, `repository.update`, delete with confirm) until T043 passes
- [X] T048 [US2] Extend `app/src/main/java/dev/bplog/app/ui/entry/EditReadingScreen.kt`: "Edit reading" title, delete icon button in the top bar with `ConfirmDialog`, and a zone label when data-model.md Reading.zoneId differs from the current zone
- [X] T049 [US2] Extend `app/src/main/java/dev/bplog/app/ui/history/HistoryViewModel.kt` with `delete(reading)` / `undoDelete()` holding the removed reading (research R11) until T044 passes
- [X] T050 [US2] Extend `app/src/main/java/dev/bplog/app/ui/history/HistoryScreen.kt`: `CategoryChip` on every row (via `EshClassifier`); time shown in the reading's own zone with a zone label when it differs (research R5); tap row → `EditReading(id)`; swipe-to-delete with `ConfirmDialog`; "Reading deleted" snackbar with Undo; empty state inviting the first reading
- [X] T051 [US2] Create `app/src/main/java/dev/bplog/app/data/DataWiper.kt`: in one Room transaction `readingDao.deleteAll()` + `reminderDao.deleteAll()`, then `NotificationManagerCompat.cancelAll()` and delete `cacheDir/exports/`; accepts extra cleanup callbacks (US5 adds alarm cancelling); add to `AppContainer.kt`; until T046 passes
- [X] T052 [US2] Create `app/src/main/java/dev/bplog/app/ui/about/AboutViewModel.kt` and `app/src/main/java/dev/bplog/app/ui/about/AboutScreen.kt`: ESH 2023 category table (spec FR-011), "informational, not a diagnosis" text, home-reading threshold note 135/85, "Delete all data" with two `ConfirmDialog`s calling `DataWiper`
- [X] T053 [US2] Add the top-bar overflow menu ("About") on History, link the `CategoryChip` info action to `About`, register the `About` route in `app/src/main/java/dev/bplog/app/ui/navigation/BpLogNavHost.kt`, and add all US2 strings to `app/src/main/res/values/strings.xml`

**Checkpoint**: US1 and US2 both work on their own.

---

## Phase 5: User Story 3 - See averages and trends (Priority: P3)

**Goal**: A summary screen with averages for 7/30/90 days and all time, a trend chart, and category counts.

**Independent Test**: With 120/80, 130/85 and 140/90 in the last 7 days, the 7-day average shows 130/85; with 1 reading it says there isn't enough data (quickstart.md "US3").

### Tests for User Story 3 (write first, see them fail)

- [X] T054 [P] [US3] Write `app/src/test/java/dev/bplog/app/domain/ReadingStatsTest.kt` with every `summarize` case in contracts/domain-api.md "Required test cases" (spec US3 example, half-up rounding, readings without pulse, period edge, 0 and 1 readings, ISH grades counted separately)
- [X] T055 [P] [US3] Write `app/src/test/java/dev/bplog/app/ui/summary/SummaryViewModelTest.kt`: default period 30 days; switching period updates the summary; `enoughForTrend` false below 2 readings
- [X] T056 [P] [US3] Write `app/src/androidTest/java/dev/bplog/app/ui/SummaryFlowTest.kt` (Compose UI): spec US3 acceptance scenarios 1–4; the chart node has a content description containing the count and averages

### Implementation for User Story 3

- [X] T057 [P] [US3] Create `app/src/main/java/dev/bplog/app/domain/model/Period.kt` and `app/src/main/java/dev/bplog/app/domain/model/ReadingSummary.kt` (data-model.md Period, ReadingSummary)
- [X] T058 [US3] Implement `app/src/main/java/dev/bplog/app/domain/ReadingStats.kt` (research R9) until T054 passes
- [X] T059 [US3] Implement `app/src/main/java/dev/bplog/app/ui/summary/SummaryViewModel.kt` (combines `observeAll()` with the selected period and the clock) until T055 passes
- [X] T060 [US3] Implement `app/src/main/java/dev/bplog/app/ui/summary/TrendChart.kt`: Compose `Canvas` with systolic (circle markers) and diastolic (square markers) lines, dashed reference lines at 140 and 90, date labels on the x-axis, and a `semantics { contentDescription }` summary (research R8)
- [X] T061 [US3] Implement `app/src/main/java/dev/bplog/app/ui/summary/SummaryScreen.kt`: period segmented buttons (7 / 30 / 90 days / All), average cards as text, `TrendChart`, category counts with `CategoryChip`, "Not enough data for a trend" state, disclaimer line; register the route in `app/src/main/java/dev/bplog/app/ui/navigation/BpLogNavHost.kt` and add strings to `app/src/main/res/values/strings.xml`

**Checkpoint**: US1–US3 work on their own.

---

## Phase 6: User Story 4 - Export readings to share with a doctor (Priority: P4)

**Goal**: Export a date range to CSV, then save it to the device or share it.

**Independent Test**: Export the last 30 days, save the file, open it in a spreadsheet program, and every reading in the range appears with all columns (quickstart.md "US4").

### Tests for User Story 4 (write first, see them fail)

- [X] T062 [P] [US4] Write `app/src/test/java/dev/bplog/app/domain/CsvFormatterTest.kt` with every `format` case in contracts/domain-api.md "Required test cases", plus `fileName`, checking every rule in contracts/csv-export.md (BOM, CRLF, header, quoting, empty optionals, offsets across DST, category keys, oldest first)
- [X] T063 [P] [US4] Write `app/src/test/java/dev/bplog/app/ui/export/ExportViewModelTest.kt`: default range is the last 30 days; `from` after `to` gives `InvalidRange` (data-model.md ExportRequest.from, ExportRequest.to); an empty range gives `NothingToExport` and no file; a reading at 23:30 in its own zone is included or excluded by its own local date
- [X] T064 [P] [US4] Write `app/src/androidTest/java/dev/bplog/app/export/ExportFilesTest.kt`: writing to a test URI produces bytes equal to `CsvFormatter.format`; the share file lands in `cacheDir/exports/` and its `FileProvider` URI is readable; `cleanOld()` removes it
- [X] T065 [P] [US4] Write `app/src/androidTest/java/dev/bplog/app/ui/ExportFlowTest.kt` (Compose UI + espresso-intents): spec US4 scenarios 1–3; "Share" fires a chooser `ACTION_SEND` with `text/csv`; "Save" fires `ACTION_CREATE_DOCUMENT` with the expected file name

### Implementation for User Story 4

- [X] T066 [P] [US4] Create `app/src/main/java/dev/bplog/app/domain/model/ExportRequest.kt` (data-model.md ExportRequest.from, ExportRequest.to; inclusive local dates) with a `contains(reading)` function that uses the reading's own data-model.md Reading.zoneId
- [X] T067 [US4] Implement `app/src/main/java/dev/bplog/app/domain/CsvFormatter.kt` per contracts/csv-export.md until T062 passes
- [X] T068 [US4] Add `readingsForExport(request): Result<List<Reading>, DataError.Local>` to `app/src/main/java/dev/bplog/app/domain/ReadingLocalDataSource.kt` and implement it in `app/src/main/java/dev/bplog/app/data/RoomReadingDataSource.kt`: query `getBetween` widened by 14 hours on each side, then filter with `ExportRequest.contains`
- [X] T069 [P] [US4] Create `app/src/main/res/xml/file_paths.xml` (`<cache-path name="exports" path="exports/"/>`) and declare `androidx.core.content.FileProvider` with authority `dev.bplog.app.fileprovider` in `app/src/main/AndroidManifest.xml`
- [X] T070 [US4] Implement `app/src/main/java/dev/bplog/app/export/ExportFiles.kt`: `writeTo(uri, text)` via `ContentResolver`, `createShareFile(name, text): Uri` in `cacheDir/exports/`, and `cleanOld()` (research R14); add to `AppContainer.kt`; until T064 passes
- [X] T071 [US4] Implement `app/src/main/java/dev/bplog/app/ui/export/ExportViewModel.kt` until T063 passes
- [X] T072 [US4] Implement `app/src/main/java/dev/bplog/app/ui/export/ExportScreen.kt` (`ExportRoot` + stateless `ExportScreen` with `@Preview`, `ExportState`/`ExportAction`/`ExportEvent`): from/to date pickers, reading count preview, "Save to device" (`rememberLauncherForActivityResult(CreateDocument("text/csv"))`), "Share" (`Intent.createChooser`), "Nothing to export" message; call `cleanOld()` on open; add "Export" to the History and Summary overflow menus; register the route; add strings; until T065 passes

**Checkpoint**: US1–US4 work on their own.

---

## Phase 7: User Story 5 - Measurement reminders (Priority: P5)

**Goal**: Any number of reminders at chosen times and weekdays, which survive reboots and open the add form when tapped.

**Independent Test**: Set a reminder 2 minutes ahead; a notification appears within 5 minutes, and tapping it opens the add-reading form (quickstart.md "US5").

### Tests for User Story 5 (write first, see them fail)

- [X] T073 [P] [US5] Write `app/src/test/java/dev/bplog/app/domain/ReminderScheduleTest.kt` with every `nextTrigger` case in contracts/domain-api.md "Required test cases" (same day later, next allowed weekday, Sunday only, DST gap and overlap in `Europe/Berlin`, zone change) and `validate` cases for data-model.md Reminder.hour, Reminder.minute, Reminder.daysOfWeek
- [X] T074 [P] [US5] Write `app/src/test/java/dev/bplog/app/ui/reminders/RemindersViewModelTest.kt` (with `FakeReminderLocalDataSource` and a fake scheduler in `app/src/test/java/dev/bplog/app/fakes/`): the first create requests notification permission and later ones don't; toggling off cancels and on schedules (data-model.md Reminder.enabled); delete cancels; a duplicate shows a warning but saves; no days selected is rejected
- [X] T075 [P] [US5] Write `app/src/androidTest/java/dev/bplog/app/reminders/ReminderSchedulerTest.kt`: `schedule` creates a `PendingIntent` for request code data-model.md Reminder.id (checked with `FLAG_NO_CREATE`), `cancel` removes it, `rescheduleAll` restores every enabled reminder
- [X] T076 [P] [US5] Write `app/src/androidTest/java/dev/bplog/app/ui/RemindersFlowTest.kt` (Compose UI): add, edit, toggle and delete a reminder; the denied-permission notice shows with a settings button; launching `MainActivity` with extra `dev.bplog.app.extra.OPEN=add_reading` opens the add form, and Back returns to History (contracts/ui-navigation.md "Reminder entry point")

### Implementation for User Story 5

- [X] T077 [US5] Implement `app/src/main/java/dev/bplog/app/domain/ReminderSchedule.kt` (`nextTrigger`, `validate`, `ReminderError`; data-model.md "Next trigger") until T073 passes
- [X] T078 [US5] Create interface `app/src/main/java/dev/bplog/app/domain/ReminderLocalDataSource.kt` (typed `Result`) and `app/src/main/java/dev/bplog/app/data/RoomReminderDataSource.kt` (maps data-model.md Reminder.daysOfWeek between `Set<DayOfWeek>` and the bit mask)
- [X] T079 [US5] Create `app/src/main/java/dev/bplog/app/reminders/ReminderNotifications.kt`: channel "Measurement reminders" created in `BpLogApplication`; notification text without any reading values (FR-018c); content intent opens `MainActivity` with the `OPEN=add_reading` extra; notification id = data-model.md Reminder.id (research R13)
- [X] T080 [US5] Create `app/src/main/java/dev/bplog/app/reminders/ReminderScheduler.kt`: `schedule(reminder)` uses `setExactAndAllowWhileIdle` when `canScheduleExactAlarms()`, else `setWindow` with 5 minutes; `cancel(id)`; `rescheduleAll()`; `cancelAll()` (research R12); until T075 passes
- [X] T081 [US5] Create `app/src/main/java/dev/bplog/app/reminders/ReminderReceiver.kt`: on alarm, load the reminder, post the notification if it's still enabled and today is one of its days, then schedule its next trigger (use `goAsync()` for the database read)
- [X] T082 [US5] Create `app/src/main/java/dev/bplog/app/reminders/RescheduleReceiver.kt` for `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED` and `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`; declare both receivers and the permissions `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED` and `SCHEDULE_EXACT_ALARM` in `app/src/main/AndroidManifest.xml`
- [X] T083 [US5] Wire `RoomReminderDataSource`, `ReminderScheduler` and `ReminderNotifications` into `app/src/main/java/dev/bplog/app/AppContainer.kt`, and register `ReminderScheduler.cancelAll()` as a cleanup callback on `DeviceDataWiper` (`app/src/main/java/dev/bplog/app/data/DeviceDataWiper.kt`)
- [X] T084 [US5] Implement `app/src/main/java/dev/bplog/app/ui/reminders/RemindersViewModel.kt` until T074 passes
- [X] T085 [US5] Implement `app/src/main/java/dev/bplog/app/ui/reminders/RemindersScreen.kt` (`RemindersRoot` + stateless `RemindersScreen` with `@Preview`, `RemindersState`/`RemindersAction`/`RemindersEvent`; dialog and sheet visibility in ViewModel state): list with time, days and on/off switch; add/edit bottom sheet with Material 3 `TimePicker` and weekday filter chips (data-model.md Reminder.hour, Reminder.minute, Reminder.daysOfWeek); delete with `ConfirmDialog`; `POST_NOTIFICATIONS` request on the first save (Android 13+); denied notice with a button to app notification settings; optional "Allow precise reminders" notice opening `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` (Android 14+); register the route and add strings
- [X] T086 [US5] Handle the `OPEN=add_reading` extra in `app/src/main/java/dev/bplog/app/MainActivity.kt` (`onCreate` and `onNewIntent`) and in `app/src/main/java/dev/bplog/app/ui/navigation/BpLogNavHost.kt` so it navigates to `EditReadingRoute(null)` on top of `HistoryRoute`, until T076 passes

**Checkpoint**: All five user stories work on their own.

---

## Phase 8: Polish & Cross-Cutting Concerns

**Purpose**: Debug tooling, performance, accessibility, privacy and release checks across all stories.

- [X] T087 [P] Create `app/src/debug/java/dev/bplog/app/debug/DebugTools.kt` ("Seed sample data" with 20 readings over 60 days, and "Seed 10,000 readings", shown as overflow menu items on History) and a no-op `app/src/release/java/dev/bplog/app/debug/DebugTools.kt`, so seeding never ships in release (plan.md "Structure Decision")
- [X] T088 [P] Write `app/src/androidTest/java/dev/bplog/app/PerformanceTest.kt`: with 10,000 readings inserted, History's first rows and Summary's averages appear within 1 s (SC-004); if it fails, revisit research R10 (Paging) before going further
- [X] T089 [P] Write `app/src/androidTest/java/dev/bplog/app/ui/FontScaleAndThemeTest.kt`: every screen at font scale 2.0 in light and dark theme; key actions (Save, Add reading, Export, period selector, reminder switch) stay reachable by scrolling (FR-020)
- [X] T090 [P] Write `app/src/androidTest/java/dev/bplog/app/PermissionsTest.kt`: `PackageManager` requested permissions for `dev.bplog.app` are exactly `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED` and `SCHEDULE_EXACT_ALARM`, and never `INTERNET` (Constitution I, SC-008)
- [X] T091 Accessibility pass over every file in `app/src/main/java/dev/bplog/app/ui/`: content descriptions on icon buttons, heading semantics on screen titles, snackbar announcements, 48dp targets, and no color-only information; fix the findings
- [X] T092 Run `./gradlew :app:assembleRelease` with a local test signing key and smoke-test the minified APK (navigation routes, Room, receivers); fix keep rules in `app/proguard-rules.pro` if needed
- [X] T093 [P] Create `README.md` at the repository root: what the app does, privacy stance, build/test commands (link to specs/001-bp-reading-log/quickstart.md), and where signing values go
- [ ] T094 Run the whole of specs/001-bp-reading-log/quickstart.md (automated checks, privacy checks, every manual scenario on API 26 and API 37 emulators) and record the results in `specs/001-bp-reading-log/checklists/validation.md`

## Implementation Notes (MVP, 2026-11-28)

Phases 1–3 (T001–T042) are done. Unit tests: 32 pass. Instrumented tests on the API 37 emulator: 11
pass. `lintDebug`: 0 errors. `assembleRelease` (R8): builds, unsigned.

Where the build differs from the task text:

- **JDK**: no JDK 21 is installed here (the system JDK 25 is a JRE without `javac`). Builds run on
  Android Studio's bundled JBR (JDK 25), with Java/Kotlin bytecode target 17. Set
  `JAVA_HOME=~/.local/share/JetBrains/Toolbox/apps/android-studio/jbr` for command-line builds.
- **compileSdk**: 37 minor 2 (`release(37) { minorApiLevel = 2 }`), because Compose BOM 2026.11.01
  needs API 37.1 or newer. AGP installed the platform automatically. `targetSdk` is still 37.
- **Extra Jetpack dependencies**: the Room Gradle plugin (schema directory and migration test
  assets) and `material-icons-extended` (category icons). Both are Jetpack, so Constitution V
  needs no justification for them.
- **T007**: the adaptive icon is in `res/mipmap/` (AAPT2 rejected plain `mipmap-anydpi`, and lint
  flags `-v26` as obsolete with `minSdk 26`).
- **T016**: enums are stored as name strings in the entity. `Converters.kt` holds the
  entity ↔ domain mapping functions instead of Room `@TypeConverter`s.
- **T028**: no bottom bar or placeholder screens yet. With one top-level screen a bottom bar adds
  nothing; it arrives with US3/US5.
- **T034**: the "change the time" scenario is covered in `EditReadingViewModelNewTest`, not the
  UI test, because driving the time picker in Compose tests is fragile.
- **Pulled forward from US2**: the empty state, the category chip on each history row, and the
  time-zone label (parts of T050) are already in the MVP history list.

## Implementation Notes (US2, 2026-11-28)

T043–T053 are done. Unit tests: 46 pass. Emulator tests: 19 pass. Lint: 0 errors.

- **Delete from the list** uses a delete button on each row (with a label for screen readers)
  instead of swipe-to-delete. A button works with TalkBack and switch access without a hidden
  gesture. Both paths ask for confirmation and offer Undo. contracts/ui-navigation.md is updated.
- **Undo** snackbar uses the long duration (about 10 s) so screen-reader users have time to
  reach it.
- **Category info**: instead of an "i" on every chip, the list header has a "Learn more" button
  that opens About, which avoids an extra 48dp target on every row.
- **Time zone when editing**: an edited reading always keeps its original zone, and the form
  shows and changes times in that zone. That is simpler than the data-model's "unless the user
  is in another zone" rule; data-model.md is updated to match.
- **Delete from the edit screen** hands the id back to History, which deletes it and shows
  Undo, so undo works the same from both places.
- UI tests now use the v2 Compose test rule (`androidx.compose.ui.test.junit4.v2`), because
  the v1 rule is deprecated.

## Implementation Notes (US3, 2026-11-28)

T054–T061 are done. Unit tests: 64 pass. Emulator tests: 24 pass. Lint: 0 errors. Checked by
hand on the emulator with 8 readings across November.

- **Bottom bar**: added now with **History** and **Summary**; Reminders joins with US5. It shows
  only on top-level screens (not on the form or About).
- **Period selector** uses filter chips instead of segmented buttons, so the four options wrap
  instead of clipping at large font sizes.
- **Chart**: diastolic is a dashed line as well as using square markers, so the two series
  stay distinguishable when markers are left out (above 150 points, e.g. "All" with a long
  history). Only the start and end dates are labelled on the x-axis.
- **Chart data** (points, axis range) is prepared in `SummaryViewModel` (`TrendChartData`) and
  unit-tested; the composable only draws.
- `SummaryScreen.kt` has a `@Preview` with realistic data.

## Implementation Notes (skills alignment, 2026-11-28)

The code was reviewed against `.claude/skills/` and brought in line wherever the skills fit the
constitution. Unit tests: 77 pass. Emulator tests: 24 pass. Lint: 0 errors.

- **Layers**: ViewModels now depend only on `domain` interfaces (`ReadingLocalDataSource`,
  `DataWiper`). Room implementations are `RoomReadingDataSource` and `DeviceDataWiper`.
  Mappers are `toReading()` / `toReadingEntity()` in `data/db/ReadingMappers.kt`.
- **Errors**: data sources return a typed `Result<T, DataError.Local>` (`domain/util`) instead
  of throwing; storage failures map to `DISK_FULL` / `UNKNOWN`. Errors reach the UI as
  `UiText` via `toUiText()` mappers in `ui/util`. The validator still returns every error at
  once, because spec FR-004 overrides the skill's one-error-per-Result rule.
- **Screens**: each has `*State` (`@Stable` where it holds lists), a sealed `*Action` handled
  by `onAction`, a sealed `*Event`, a `*Root` composable (ViewModel, events, navigation) and a
  stateless `*Screen` composable with `@Preview`s. Dialog, picker and menu visibility moved
  from `rememberSaveable` into ViewModel state. Dates and the chart's description are prepared
  in ViewModels / UI models (`HistoryItemUi`).
- **Events** are collected with `ObserveAsEvents` (only while STARTED, on
  `Dispatchers.Main.immediate`).
- **Process death**: the reading form keeps its typed values in `SavedStateHandle` and restores
  them (checked on the emulator with `am kill`). A restored form no longer grabs focus, so the
  cursor doesn't land before existing text.
- **Main thread**: `DeviceDataWiper` deletes files on `Dispatchers.IO`.
- **Routes** are named `*Route`.
- **Tests**: UI tests use robot classes (`androidTest/.../ui/robots`); `AboutViewModelTest`
  added so every ViewModel has unit tests.
- **Not adopted** (constitution/plan conflicts): multi-module `:core`/`:feature` layout and
  `:build-logic` (R2), Koin (R2, Constitution V), JUnit5/AssertK/Turbine (R16), Ktor/Coil/
  Kermit/WorkManager (not needed; network is forbidden by Constitution I).

## Implementation Notes (US4, 2026-11-28)

T062–T072 are done. Unit tests: 100 pass. Emulator tests: 30 pass. Lint: 0 errors. Checked by
hand on the emulator: saved through the system "save as" screen to Downloads (file read back
byte for byte: BOM, CRLF, offsets, category keys) and opened the share sheet without sending.

- **File store layering**: T070's `ExportFiles` became a `domain/ExportFileStore` interface
  (string URIs, no Android types) with `export/AndroidExportFileStore.kt` as the
  implementation, so `ExportViewModel` depends only on `domain` (skills alignment).
- **Errors**: invalid range and empty range are `ExportError` values shown as `UiText`; no
  empty file is ever created.
- **Summary** opens Export from an icon in its top bar (it has no overflow menu); History has
  "Export" in its ⋮ menu.
- **Shared date picker**: `ui/components/PastDatePickerDialog.kt` is now used by both the
  reading form and Export.
- **Timestamps** use the `xxx` pattern, so UTC is written as `+00:00` rather than `Z`; this
  still matches contracts/csv-export.md.
- **Formula safety (decided 2026-11-28)**: notes starting with `=`, `+`, `-`, `@`, tab or CR are
  written with a leading `'`, so spreadsheets show them as text instead of running them.
  contracts/csv-export.md is now **version 2** (guarantee 2 changed for those notes only).
  Export format change, flagged per the constitution's workflow gate. Covered by 3 new
  `CsvFormatterTest` cases.

## Implementation Notes (US5, 2026-11-28)

T073–T086 are done. Unit tests: 129 pass. Emulator tests: 41 pass. Lint: 0 errors.

Checked by hand on the API 37 emulator:
- Saving the first reminder (21:45) brought up the system notification-permission prompt.
  After "Allow", the notice switched to the optional "may be a few minutes late" one.
- The alarm was registered for 21:45 with a 5-minute window (no exact-alarm permission). The
  notification appeared at 21:49:40, showed no reading values, and tapping it opened the add
  form with the current time; Back led to History.
- After `adb reboot`, the boot broadcast reached `RescheduleReceiver` (non-exported) and the
  alarm was back for the next day.

Where the build differs from the task text:
- **Layering**: `domain/ReminderScheduler` and `domain/ReminderLocalDataSource` interfaces;
  Android implementations `reminders/AndroidReminderScheduler.kt` and
  `data/RoomReminderDataSource.kt` (skills alignment).
- **Editor** is a dialog, not a bottom sheet (contracts/ui-navigation.md updated).
- **Delete all data** now runs registered cleanups *before* clearing the tables, so alarms can
  be cancelled while the reminder ids are still known.
- **`MainActivity.onNewIntent`** handles the request without `setIntent`; replacing the intent
  isn't needed, and it broke `ActivityScenario` in tests.
- **Tests**: the denied-permission notice is tested on the stateless screen
  (`RemindersScreenTest`), because revoking a real permission restarts the app process. A
  separate `NotificationEntryTest` covers opening the app cold from the notification.

**FR-018c finding and decision**: without the "precise reminders" permission, Android set the
*next* alarm with a 10-minute window, even though the app asks for 5. Decided 2026-11-28: ask at
the first reminder. Right after the notification prompt, a "Get reminders on time?" dialog
offers to open the system setting ("Not now" allowed); the optional notice stays afterwards.
The "notifications are off" notice no longer shows behind the system prompt. Covered by 6 new
`RemindersViewModelTest` cases and 1 new `RemindersScreenTest` case; research R12,
contracts/ui-navigation.md and quickstart.md updated.

## Implementation Notes (Polish, 2026-11-28)

T087–T093 are done; **T094 is partly done** and stays open. Full results:
[checklists/validation.md](./checklists/validation.md). Unit tests: 135 pass. Emulator tests:
57 pass. Lint: 0 errors.

- **T087**: `DebugTools` lives in `src/debug` (seeding via a new `ReadingDao.insertAll`), with an
  empty `src/release` version; the History ⋮ menu shows its items only in debug builds
  (checked in the release smoke test).
- **T088**: `PerformanceTest` measures tab switches in a running app (Summary 467 ms, History
  551 ms with 10,000 readings), so Paging (research R10) isn't needed.
- **T089**: `FontScaleAndThemeTest` renders the 6 stateless screens at 200% font in light and
  dark (12 cases) using `DeviceConfigurationOverride`.
- **T090**: `PermissionsTest` allows AndroidX's private
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` in addition to the three reminder permissions.
- **T091**: screen titles are marked as headings; the date/time buttons on the form and in the
  reminder editor now say what they are ("Date: Nov 28, 2026"). Decorative icons next to text
  keep `contentDescription = null`.
- **T092**: no keep-rule changes were needed; every route, Room and alarm scheduling worked
  after R8, with 0 crashes.
- **T094 still to do**: run on an API 26 emulator, inspect the cloud-backup contents, open an
  export in LibreOffice Calc and Google Sheets, run the Accessibility Scanner, and try a
  physical device.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependencies.
- **Foundational (Phase 2)**: depends on Setup; blocks every user story.
- **US1–US5 (Phases 3–7)**: each depends only on Foundational. They can run in parallel, or in order P1 → P5.
- **Polish (Phase 8)**: after the stories you want in the release. T088 needs US2 and US3; T089 needs all screens; T090 needs US5's manifest changes.

### User Story Dependencies

- **US1 (P1)**: Foundational only.
- **US2 (P2)**: Foundational only. It extends the `EditReading` and `History` files created in US1. If US2 is built before US1, create those files first with a minimal list and form.
- **US3 (P3)**: Foundational only. Needs readings to exist: use US1's form or T087 seeding.
- **US4 (P4)**: Foundational only. Same note on data as US3.
- **US5 (P5)**: Foundational only. T083 touches `DataWiper.kt` from US2; if US2 isn't done yet, skip the `DataWiper` line and add it when US2 lands.

### Within Each User Story

- Tests first, and they must fail before implementation starts (Constitution III).
- Domain models → domain functions → repository → ViewModel → screen → navigation wiring.
- The story is complete, with its tests green, before moving to the next priority.

### Parallel Opportunities

- Setup: T005, T006 and T008 alongside T003–T004.
- Foundational: T010–T014, T016–T017 and T024, T026, T029–T031 are all separate files.
- Every story's test tasks marked [P] can be written together.
- After Foundational, US1–US5 can be built by different people at the same time. Watch the shared files: `BpLogNavHost.kt`, `strings.xml`, `AndroidManifest.xml`, `AppContainer.kt`.

---

## Parallel Example: User Story 1

```bash
# Write all US1 tests together (they must fail first):
Task: "ReadingValidatorTest in app/src/test/java/dev/bplog/app/domain/ReadingValidatorTest.kt"
Task: "EditReadingViewModelNewTest in app/src/test/java/dev/bplog/app/ui/entry/EditReadingViewModelNewTest.kt"
Task: "AddReadingFlowTest in app/src/androidTest/java/dev/bplog/app/ui/AddReadingFlowTest.kt"

# Then, in parallel with the validator:
Task: "NumberField in app/src/main/java/dev/bplog/app/ui/components/NumberField.kt"
```

## Parallel Example: User Story 5

```bash
Task: "ReminderScheduleTest in app/src/test/java/dev/bplog/app/domain/ReminderScheduleTest.kt"
Task: "RemindersViewModelTest in app/src/test/java/dev/bplog/app/ui/reminders/RemindersViewModelTest.kt"
Task: "ReminderSchedulerTest in app/src/androidTest/java/dev/bplog/app/reminders/ReminderSchedulerTest.kt"
Task: "RemindersFlowTest in app/src/androidTest/java/dev/bplog/app/ui/RemindersFlowTest.kt"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Phase 1 Setup → Phase 2 Foundational.
2. Phase 3 (US1).
3. **Stop and validate**: quickstart.md "US1" on an emulator.
4. The app is already usable as a private paper-log replacement.

### Incremental Delivery

1. Setup + Foundational → empty shell with database.
2. + US1 → record readings (MVP).
3. + US2 → trustworthy log: edit, delete, undo, delete all, guideline info.
4. + US3 → averages and trends.
5. + US4 → export for the doctor.
6. + US5 → reminders.
7. Polish → performance, accessibility, privacy and release checks.

Each step leaves the earlier stories working.

---

## Notes

- [P] tasks touch different files and don't depend on unfinished tasks.
- Every schema, validation or export-format change must be flagged in the change description (constitution "Development Workflow & Quality Gates").
- Commit after each task or logical group. The project isn't a git repository yet, so run `git init` before T001 if you want history from the start.
- Stop at any checkpoint to validate a story on its own.
