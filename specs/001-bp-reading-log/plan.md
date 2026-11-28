# Implementation Plan: Blood Pressure Reading Log

**Branch**: `001-bp-reading-log` (no git repository yet) | **Date**: 2026-11-28 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/001-bp-reading-log/spec.md`

## Summary

A private, offline Android app for logging home blood pressure readings. Users record
systolic/diastolic (plus optional pulse, arm, position, note), review and correct their
history, see 7/30/90-day and all-time averages with a trend chart and 2023 ESH category
counts, export a date range to CSV for their doctor, and set reminders at times and weekdays
they choose.

Technical approach: one Kotlin module using Jetpack Compose (Material 3), a hand-wired
MVVM + repository architecture, Room for storage, and AlarmManager for reminders. All
domain rules (validation, ESH classification, statistics, CSV, reminder timing) are pure
Kotlin written test-first. The app has no internet permission, and cloud backup excludes
the database.

## Technical Context

**Language/Version**: Kotlin 2.4.21 (AGP built-in Kotlin), Java/Kotlin bytecode target 17, built
with Android Studio's JBR (see tasks.md "Implementation Notes")

**Primary Dependencies**: Android Gradle Plugin 9.4.1, Gradle 9.9.1; Jetpack Compose (BOM)
with Material 3; Activity Compose; Lifecycle ViewModel/Runtime Compose 2.11.0; Navigation
Compose (type-safe routes); Room with KSP; Core KTX; kotlinx-coroutines;
kotlinx-serialization (navigation routes only). Exact versions of the unpinned libraries
are resolved and pinned in `gradle/libs.versions.toml` by the first task (research R1).

**Storage**: Room (SQLite) database `bplog.db`, tables `readings` and `reminders`, schema
v1 exported to `app/schemas/` ([data-model.md](./data-model.md))

**Testing**: JUnit 4 + `kotlin.test` + `kotlinx-coroutines-test` (JVM); Room
`MigrationTestHelper`, in-memory DAO tests and Compose `ui-test-junit4` (instrumented);
Android Lint (research R16)

**Target Platform**: Android 8.0+ (`minSdk 26`), `compileSdk` 37.2, `targetSdk 37`; phones in
portrait and landscape

**Project Type**: mobile-app (single Android application module, no backend)

**Performance Goals**: History and Summary open within 1 s with 10,000 readings (SC-004);
returning user records a reading in under 15 s (SC-002); smooth 60 fps scrolling

**Constraints**: Fully offline with no `INTERNET` permission; data on device only; no
analytics or ads SDKs; reminders fire within 5 minutes; 200% font scale; TalkBack; 48dp
touch targets

**Scale/Scope**: 1 user per device; up to ~10,000 readings (years of twice-daily use);
6 screens; 5 user stories; 23 functional requirements

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle / constraint | Requirement | Pre-research | Post-design | Evidence |
|------------------------|-------------|--------------|-------------|----------|
| I. Privacy & local-first | No `INTERNET`, no tracking SDKs; data leaves only by user action; minimal permissions requested when needed; delete single/all | ✅ | ✅ | R12 permission list (no `INTERNET`); R14 export only via SAF or user-picked share target; R15 backup rules; data-model "Delete all data" |
| II. Data integrity | Required fields; ranges; sys > dia; never auto-correct; instant + zone; guideline named; tested migrations | ✅ | ✅ | data-model validation table; R5 time storage; R7 ESH rules; R4 schema export from v1 |
| III. Test-first | Domain logic in plain Kotlin, tests first; migration tests; UI test per flow; bug fix starts with a test | ✅ | ✅ | contracts/domain-api.md required test cases; R16 test stack; quickstart automated checks |
| IV. Fast, accessible | ≤ 3 interactions to save; TalkBack; 200% font; 48dp; not color-only; light/dark; offline | ✅ | ✅ | contracts/ui-navigation.md "Fast entry" (2 interactions); R8 accessible chart; R17 |
| V. Simplicity & standards | YAGNI; justify non-Jetpack deps; recommended architecture with StateFlow | ✅ | ✅ | R2 no DI framework or multi-module; R8 no chart library; R10 no Paging; one justified dependency in Complexity Tracking |
| Tech constraints | Kotlin, Compose M3, Room, coroutines/Flow, Gradle KTS + version catalog, minSdk 26, R8, signing key outside repo, CSV export, no silent cloud backup | ✅ | ✅ | Technical Context; R1; R14; R15; quickstart release build |
| Workflow gates | Unit, instrumented and lint pass; release build; schema/validation/export changes flagged | ✅ | ✅ | quickstart "Build and automated checks" |

**Notes**

- The constitution lists DataStore for preferences. v1 has no preferences, so DataStore is
  left out (research R4). This is not a violation: the constitution names what to use for
  preferences, not that preferences must exist.
- `SCHEDULE_EXACT_ALARM` is declared but never prompted for at startup. The user can turn
  it on from the Reminders screen if they want precise timing (research R12), which fits the
  "requested when needed" rule.

**Result**: PASS, before and after design. One dependency outside Jetpack is justified below.

## Project Structure

### Documentation (this feature)

```text
specs/001-bp-reading-log/
├── plan.md              # This file
├── research.md          # Phase 0: decisions R1–R18
├── data-model.md        # Phase 1: entities, validation, state transitions
├── quickstart.md        # Phase 1: build, checks, manual validation
├── contracts/
│   ├── csv-export.md    # Export file format (user-facing contract)
│   ├── ui-navigation.md # Screens, routes, entry points, permission UI
│   └── domain-api.md    # Pure Kotlin domain API and required test cases
├── checklists/
│   └── requirements.md  # Spec quality checklist
└── tasks.md             # Phase 2 output (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
settings.gradle.kts
build.gradle.kts
gradle.properties
gradle/
├── libs.versions.toml
└── wrapper/                         # Gradle 9.9.1 wrapper
app/
├── build.gradle.kts
├── proguard-rules.pro
├── schemas/                         # Room exported schemas (committed)
└── src/
    ├── main/
    │   ├── AndroidManifest.xml      # receivers, FileProvider, backup rules; no INTERNET
    │   ├── java/dev/bplog/app/
    │   │   ├── BpLogApplication.kt  # creates AppContainer, notification channel
    │   │   ├── AppContainer.kt      # manual DI: database, repositories, scheduler
    │   │   ├── MainActivity.kt      # single activity; handles reminder intent extra
    │   │   ├── domain/              # pure Kotlin, no android.* imports
    │   │   │   ├── model/           # Reading, ReadingInput, Reminder, BpCategory, Period, ReadingSummary
    │   │   │   ├── util/            # typed Result<T, E>, Error, DataError
    │   │   │   ├── ReadingLocalDataSource.kt  # interface used by ViewModels
    │   │   │   ├── DataWiper.kt     # interface for "delete all data"
    │   │   │   ├── ReadingValidator.kt
    │   │   │   ├── EshClassifier.kt
    │   │   │   ├── ReadingStats.kt
    │   │   │   ├── CsvFormatter.kt
    │   │   │   └── ReminderSchedule.kt
    │   │   ├── data/
    │   │   │   ├── db/              # BpDatabase, ReadingEntity/Dao, ReminderEntity/Dao, ReadingMappers
    │   │   │   ├── RoomReadingDataSource.kt  # implements domain ReadingLocalDataSource
    │   │   │   ├── RoomReminderDataSource.kt
    │   │   │   └── DeviceDataWiper.kt # implements domain DataWiper: tables, notifications, cache files
    │   │   ├── reminders/
    │   │   │   ├── ReminderScheduler.kt    # AlarmManager exact or windowed
    │   │   │   ├── ReminderReceiver.kt     # posts notification, schedules next
    │   │   │   ├── RescheduleReceiver.kt   # boot, package replaced, time/zone, permission change
    │   │   │   └── ReminderNotifications.kt
    │   │   ├── export/
    │   │   │   └── ExportFiles.kt   # SAF write, cache file + FileProvider share, cleanup
    │   │   └── ui/
    │   │       ├── theme/
    │   │       ├── util/            # UiText, ObserveAsEvents, error → UiText mappers
    │   │       ├── navigation/      # *Route classes, NavHost, bottom bar
    │   │       ├── components/      # CategoryChip, NumberField, ConfirmDialog
    │   │       ├── history/         # HistoryRoot/HistoryScreen + HistoryViewModel (State, Action, Event)
    │   │       ├── entry/           # EditReadingRoot/EditReadingScreen + EditReadingViewModel
    │   │       ├── summary/         # SummaryRoot/SummaryScreen, TrendChart (Canvas), SummaryViewModel
    │   │       ├── export/          # ExportRoot/ExportScreen + ExportViewModel
    │   │       ├── reminders/       # RemindersRoot/RemindersScreen + RemindersViewModel
    │   │       └── about/           # AboutRoot/AboutScreen (ESH table, disclaimer, delete all)
    │   └── res/
    │       ├── values/strings.xml   # all user-visible text, translatable
    │       └── xml/                 # data_extraction_rules.xml, backup_rules.xml, file_paths.xml
    ├── debug/
    │   └── java/dev/bplog/app/debug/ # "Seed sample data" / "Seed 10,000 readings" (debug builds only)
    ├── test/java/dev/bplog/app/
    │   ├── domain/                  # validator, classifier, stats, CSV, schedule tests
    │   └── ui/                      # ViewModel tests with fake repositories
    └── androidTest/java/dev/bplog/app/
        ├── data/                    # DAO tests, MigrationTest, DataWiperTest
        ├── reminders/               # scheduler tests with real AlarmManager
        └── ui/                      # Compose UI tests per user story (robots in ui/robots/)
```

**Structure Decision**: One Android application module, `:app`. Code follows the project's
`.claude/skills` conventions where they fit the constitution: ViewModels depend only on
`domain` interfaces, data sources return a typed `Result<T, DataError>`, and each screen has
State/Action/Event, a `*Root` composable (ViewModel, events, navigation) and a stateless,
previewable `*Screen` composable. The skills' multi-module layout, Koin, and JUnit5/AssertK/
Turbine are not used, because research R2 and R16 rule them out (see tasks.md notes). Layers are packages
(`domain` → `data` → `ui`, plus `reminders` and `export` for the platform integrations).
The `domain` package must not import `android.*`, which lint/review enforces. This keeps
the build simple (Constitution V) while keeping domain logic testable on the JVM
(Constitution III). Debug-only seeding code lives in the `debug` source set, so it never
ships in release builds.

## Complexity Tracking

> **Fill ONLY if Constitution Check has violations that must be justified**

No violations. The one dependency outside Jetpack and the Kotlin standard library is
recorded here as Constitution V requires:

| Dependency | Why Needed | Simpler Alternative Rejected Because |
|------------|------------|-------------------------------------|
| `kotlinx-serialization` (plugin + JSON runtime) | Navigation Compose type-safe routes serialize route arguments (e.g. `readingId`) | String routes move argument errors from compile time to runtime; it is a first-party JetBrains Kotlin library with no network or tracking code |
