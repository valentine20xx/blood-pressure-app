# Research: Blood Pressure Reading Log

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Date**: 2026-11-28

Each entry records the decision, why it was made, and what else was considered. Versions
marked "installed" were found in this machine's Android SDK and Gradle caches on 2026-11-28.

## R1. Build toolchain and SDK levels

- **Decision**: Android Gradle Plugin 9.4.1, Gradle 9.9.1 (wrapper), Kotlin 2.4.21, all
  installed locally. `compileSdk = 37`, `targetSdk = 37` (the `android-37.0` platform is
  installed), `minSdk = 26`. Builds use a JDK 21 toolchain (Android Studio's bundled JBR);
  the system JDK 25 only runs Gradle itself.
- **Rationale**: The constitution requires the latest stable API level at release and
  `minSdk 26`. With AGP 9, Kotlin support is built in, so only the Kotlin Compose compiler
  plugin and KSP need adding. Pinning to versions already on the machine avoids extra
  downloads and keeps the first build offline-friendly.
- **Alternatives considered**: AGP 8.x with the separate `kotlin-android` plugin (older, more
  moving parts). Building with JDK 25 as the toolchain (rejected: AGP and Android Lint
  support for the newest JDKs lags, and JDK 21 is the safer LTS).
- **Follow-up**: When `tasks.md` is run, the first task resolves the latest stable
  versions of Compose BOM, Room, Navigation, Lifecycle and Activity, and pins them in
  `gradle/libs.versions.toml`. Lifecycle 2.11.0 is already installed.

## R2. App structure and dependency injection

- **Decision**: One Gradle module (`:app`) with packages `domain`, `data`, `reminders`,
  `export` and `ui`. Wire dependencies by hand through an `AppContainer` created in the
  `Application` class. No Hilt or Koin.
- **Rationale**: Constitution V (YAGNI, justify every non-Jetpack dependency). The app has
  about 6 screens and 2 repositories, so a hand-written container is a few dozen lines.
  Keeping `domain` free of Android imports satisfies Constitution III (plain JVM tests).
- **Alternatives considered**: Hilt (Jetpack-endorsed, but adds kapt/KSP processing, a
  Gradle plugin and test rules for little gain at this size). Multi-module split (useful for
  large teams and build speed; premature here).

## R3. UI and navigation

- **Decision**: Jetpack Compose with Material 3 (via Compose BOM), dynamic color on Android
  12+, light and dark themes. Navigation Compose with type-safe routes, which needs the
  `kotlinx-serialization` plugin and runtime.
- **Rationale**: Constitution mandates Compose + Material 3. Type-safe routes stop
  argument-passing bugs (e.g. reading id for the edit screen) at compile time.
  `kotlinx-serialization` is a first-party JetBrains Kotlin library; it is recorded in the
  plan's Complexity Tracking table as required by Constitution V.
- **Alternatives considered**: String routes (no extra plugin, but argument parsing errors
  appear at runtime). Navigation 3 (newer API, also needs serializable keys; less sample
  material and no benefit for a 6-screen app).

## R4. Storage

- **Decision**: Room (SQLite) with KSP, schema export to `app/schemas/` so migrations can be
  tested from version 1. Readings and reminders are two tables in one database. No DataStore
  in v1, because the spec has no user preferences yet.
- **Rationale**: Constitution requires Room, and migration tests need exported schemas.
  Leaving out DataStore follows YAGNI; it can be added the first time a setting is needed.
- **Alternatives considered**: Storing reminders in DataStore (a second persistence
  mechanism for data that is really a small table, and harder to delete atomically with
  "delete all data").

## R5. Time and time zone handling

- **Decision**: Store `measuredAt` as epoch milliseconds (UTC instant) and `zoneId` as the
  IANA zone string (e.g. `Europe/Berlin`) captured when the reading is created. Display uses
  `ZonedDateTime(instant, zoneId)`; a zone label is shown only when it differs from the
  device's current zone. `java.time` is available natively from API 26, so no desugaring is
  needed.
- **Rationale**: Spec FR-005 and the travel edge case need the local time of recording to
  survive zone changes. An instant plus zone also produces exact ISO 8601 offsets for CSV
  (FR-016), including the right offset on daylight-saving boundaries.
- **Alternatives considered**: Storing only the offset (loses DST rules for later display).
  Storing local date-time text (ambiguous during DST changes, cannot be sorted reliably).

## R6. Future-time validation

- **Decision**: A reading is rejected if `measuredAt` is more than 60 seconds after the
  current time.
- **Rationale**: The spec rejects future readings. A small tolerance avoids false rejections
  when the user saves in the same minute the clock ticks over, or the picker rounds up.
- **Alternatives considered**: Zero tolerance (flaky at minute boundaries).

## R7. ESH 2023 classification

- **Decision**: A pure function `classify(systolic, diastolic): BpCategory`, implementing
  the table in spec FR-011. Rules, in order:
  1. If systolic ≥ 140 and diastolic < 90 → Isolated systolic hypertension, with grade 1/2/3
     from systolic (140–159 / 160–179 / ≥ 180).
  2. Otherwise take the band for systolic and the band for diastolic separately, and
     return the higher of the two.
- **Rationale**: This matches ESH 2023 "and/or" semantics and makes the boundaries
  table-testable (every boundary value ±1 gets a unit test). The guideline name, a short
  explanation, the home-reading threshold of 135/85, and the "not a diagnosis" text live in
  string resources shown on an information screen and next to category labels.
- **Alternatives considered**: Storing category in the database (would go stale if the
  table is corrected; spec says category is derived).

## R8. Charts

- **Decision**: Draw the trend chart with Compose `Canvas`: two lines (systolic, diastolic)
  with point markers that differ in shape as well as color, light reference lines at 140 and
  90, and date axis labels. For accessibility, the chart has a content description with a
  plain-text summary (period, number of readings, min/max/average), and the summary screen
  also shows the averages and category counts as text.
- **Rationale**: A single simple chart does not justify a charting library (Constitution V).
  Owning the drawing makes it easy to meet "color is not the only signal" (Constitution IV).
- **Alternatives considered**: Vico or MPAndroidChart (extra dependency, harder to make
  fully accessible, more than needed for one line chart).

## R9. Statistics

- **Decision**: Averages are computed in the domain layer from the readings in the chosen
  period, rounded half-up to whole numbers. Pulse average uses only readings that have a
  pulse. Periods are "last N days" counted back from now (7, 30, 90) and "all time".
  Category counts use the same period. "Not enough data" is shown when the period has fewer
  than 2 readings.
- **Rationale**: Pure functions are easy to test first (Constitution III). 10,000 readings
  fit comfortably in memory (each is ~100 bytes), so SQL aggregates are not needed for
  performance.
- **Alternatives considered**: SQL `AVG()` queries (faster for huge data, but splits logic
  between SQL and Kotlin and complicates testing rounding and pulse handling).

## R10. History list at scale

- **Decision**: The DAO exposes `Flow<List<ReadingEntity>>` ordered by `measuredAt DESC, id
  DESC`, shown in a `LazyColumn` with stable keys. An index on `measuredAt` supports the
  ordering and date-range queries. A seeded 10,000-reading test checks SC-004.
- **Rationale**: 10,000 rows load in well under a second, and `LazyColumn` only composes
  visible rows. Paging 3 would add a dependency and complexity for no measurable benefit at
  this size.
- **Alternatives considered**: Paging 3 (revisit if a performance test fails).

## R11. Delete and undo

- **Decision**: Deleting a reading removes it from the database straight away and keeps the
  removed entity in the ViewModel. A snackbar offers "Undo" for its default duration;
  undo re-inserts the same entity with the same id, so it is restored unchanged. "Delete all
  data" uses two confirmation dialogs, then in one transaction clears both tables, cancels all
  scheduled alarms, and deletes any export files left in the cache.
- **Rationale**: Simple and reliable: there is no "pending delete" state to persist if the
  app is killed. Re-inserting with the same id keeps the reading identical (FR-009).
- **Alternatives considered**: Soft delete with a flag (adds a column and filters on every
  query; leaves deleted health data on the device, which conflicts with Constitution I).

## R12. Reminder scheduling

- **Decision**: `AlarmManager`. For each enabled reminder, schedule one alarm at its next
  trigger time. If `canScheduleExactAlarms()` is true, use `setExactAndAllowWhileIdle`;
  otherwise use `setWindow` with a 5-minute window. When an alarm fires, the receiver posts
  the notification and schedules that reminder's next occurrence. Alarms are rescheduled on
  `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED` and the exact-alarm
  permission change broadcast. The next-trigger calculation (time of day + weekdays, local
  time) is a pure domain function with unit tests, including DST changes.
- **Rationale**: FR-018c needs firing within 5 minutes; WorkManager periodic work can drift
  by much more. Exact alarms need `SCHEDULE_EXACT_ALARM`, which is granted on Android 8–13
  and must be turned on by the user from Android 14. Without it, Android may stretch the
  requested 5-minute window to 10 minutes (observed on the API 37 emulator, 2026-11-28), so
  FR-018c can only be met with precise reminders. The app therefore asks once: right after the
  notification prompt for the first reminder, a dialog explains the delay and offers to open the
  system setting ("Not now" is allowed). Afterwards an optional "Allow precise reminders"
  notice stays on the Reminders screen until the setting is on.
- **Alternatives considered**: WorkManager (unreliable timing). `USE_EXACT_ALARM` (Play
  policy reserves it for alarm-clock and calendar apps). `setAlarmClock` (shows an alarm
  icon in the status bar, which is wrong for a gentle reminder).
- **Permissions**: `POST_NOTIFICATIONS` (runtime, Android 13+, requested when the first
  reminder is created), `RECEIVE_BOOT_COMPLETED` (install-time), `SCHEDULE_EXACT_ALARM`
  (declared; user-controlled on 14+). No `INTERNET`.

## R13. Reminder notification

- **Decision**: One notification channel "Measurement reminders" (default importance).
  Text: "Time to measure your blood pressure", with no reading values (FR-018c). Tapping it
  opens `MainActivity` with an intent extra that navigates to the add-reading screen. One
  notification id per reminder so they replace rather than stack.
- **Rationale**: Meets FR-018b and keeps health data off the lock screen.

## R14. CSV export and sharing

- **Decision**: The domain `CsvFormatter` turns readings into UTF-8 CSV text per
  [contracts/csv-export.md](./contracts/csv-export.md): RFC 4180 quoting, comma separator,
  a byte-order mark so Excel detects UTF-8, ISO 8601 timestamps with offset. Two ways out:
  - **Save to device**: Storage Access Framework (`ACTION_CREATE_DOCUMENT`); the user picks
    the location. No storage permission is needed.
  - **Share**: write to `cacheDir/exports/`, share through a `FileProvider` URI with
    `ACTION_SEND` in the system chooser, and delete old export files the next time the export
    screen opens and on "delete all data".
- **Rationale**: Meets FR-016/FR-017 and Constitution I (nothing leaves the device until the
  user picks a destination). No storage permissions are needed.
- **Alternatives considered**: Semicolon separator for German-locale Excel (rejected as the
  default because comma is the standard and LibreOffice and Google Sheets handle it; Excel
  users in semicolon locales can use "Data > From Text"). This can become a setting later.

## R15. Backup

- **Decision**: `android:allowBackup="true"` with:
  - `dataExtractionRules` (Android 12+): `cloud-backup` excludes the database and shared
    preferences; `device-transfer` includes them.
  - `fullBackupContent` (Android 8–11): excludes the database, because older versions cannot
    tell cloud backup apart from device transfer.
- **Rationale**: Constitution requires that readings never upload silently to cloud backup,
  while device-to-device transfer to a new phone is allowed and useful.
- **Alternatives considered**: `allowBackup="false"` (simplest, but users would lose data on
  phone migration without an import feature).

## R16. Testing stack

- **Decision**:
  - JVM unit tests (`src/test`): JUnit 4 with `kotlin.test` assertions and
    `kotlinx-coroutines-test`. They cover validator, classifier, statistics, CSV formatter,
    next-reminder calculation and ViewModels (with fake repositories).
  - Instrumented tests (`src/androidTest`): Room `MigrationTestHelper` (`room-testing`),
    DAO tests on an in-memory database, and Compose UI tests (`ui-test-junit4`) for add,
    edit, delete/undo, history, export and reminders flows.
  - Android Lint runs on every build check; release builds use R8.
- **Rationale**: Constitution III. JUnit 4 is still required for instrumented tests, so one
  framework is used everywhere. All test libraries are Jetpack or Kotlin first-party.
- **Alternatives considered**: JUnit 5 (needs a third-party Android plugin), Robolectric
  (third-party; UI and DAO tests on an emulator are closer to reality), Turbine and Truth
  (nice to have, but `first()`/`toList()` and `kotlin.test` are enough).

## R17. Accessibility

- **Decision**: Material 3 components (48dp minimum touch targets by default), every icon
  button has a content description, numeric fields use the number keyboard and labels
  stating the unit ("Systolic (mmHg)"). Category chips show text plus an icon, never color
  alone. Layouts use `sp` text and scroll so content isn't cut off at 200% font scale. UI
  tests run at font scale 2.0, and the Accessibility Scanner is part of the release
  checklist in [quickstart.md](./quickstart.md).
- **Rationale**: Constitution IV and SC-007.

## R18. Application ID

- **Decision**: `applicationId` and package `dev.bplog.app`, app name "BP Log".
- **Rationale**: A neutral placeholder that doesn't imitate an existing product. It must be
  confirmed before the first Play Store upload, because the application ID cannot change
  after publishing.
