# Implementation Plan: Back Up and Restore All Data

**Branch**: `003-data-backup` (not created; current branch `main`) | **Date**: 2026-12-06 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/003-data-backup/spec.md`

## Summary

Users save one password-protected backup file with all readings, photos and reminders, and
restore it later, replacing what is on the phone.

Technical approach:
- **Format**: the backup is a ZIP (JSON plus the stored JPEGs) streamed through a chunked
  AES-256-GCM encrypter (STREAM construction). The key comes from the password via
  PBKDF2-HMAC-SHA256 with 600,000 iterations, and is written straight to a location the user
  picks through the Storage Access Framework.
- **Restore**: the file is decrypted into a staging folder and fully checked with the
  existing validators. After the user confirms, the data is swapped in: photos by rename,
  rows in one Room transaction, then reminders rescheduled. Any failure before the swap
  leaves the old data untouched.
- **No new libraries**: `javax.crypto`, `java.util.zip` and the existing kotlinx-serialization.
  No schema change.

## Technical Context

**Language/Version**: Kotlin 2.4.21, bytecode target 17. Unchanged.

**Primary Dependencies**: as in 001 and 002. No new library: `javax.crypto` (AES-GCM,
PBKDF2WithHmacSHA256, both available from API 26), `java.util.zip`, and kotlinx-serialization
JSON, which is already in the build and now also used for backup content (Complexity
Tracking).

**Storage**: Room `bplog.db` stays at schema v2. New folders: `noBackupFilesDir/restore-staging/`
(restore staging) and `cacheDir/backup/` (share only). Backup files live wherever the user
saves them, through SAF.

**Testing**:
- JVM tests, written first: crypto container, archive, validator, password rules,
  ViewModel. They use 1,000 KDF iterations through a parameter, so they run fast.
- Instrumented tests: full round trip, interrupted restore, wrong password, UI flow with
  espresso-intents in place of the SAF pickers, and performance.

**Target Platform**: Android 8.0+ (`minSdk 26`), `compileSdk` 37.2, `targetSdk 37`.

**Project Type**: mobile-app (single `:app` module)

**Performance Goals**: 10,000 readings with 1,000 photos backed up within 60 s and restored
within 120 s (SC-002). Memory stays constant regardless of backup size (64 KiB chunks,
streamed photos).

**Constraints**:
- No network and no storage permission.
- The password is never stored.
- Restore is all or nothing (FR-009).
- Values are never corrected (FR-010).
- TalkBack, 200% font.

**Scale/Scope**:
- 3 user stories, 20 functional requirements.
- 1 new screen with 3 dialogs, and a menu item on History.
- A new `domain/backup` package and a `data/backup` implementation.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.* Constitution
**v1.1.0**.

| Principle / constraint | Requirement | Pre-research | Post-design | Evidence |
|------------------------|-------------|--------------|-------------|----------|
| I. Privacy & local-first | Data leaves only by explicit user action, and the user sees what is shared; no network; permissions only when needed; photos never in shared storage by the app; delete all | ✅ | ✅ | B4: SAF save or share only after the password step and a pick; the warning text says what the file holds (ui-navigation.md); B2/B3: encrypted with the user's password, so a file on a cloud drive or computer is unreadable; no new permission; B12 and FR-017: temporary files deleted, also by "Delete all data"; backup-file.md guarantee 1 |
| II. Data integrity | Values never changed without a user edit; validation; no silent correction; times and zones kept; tested migrations | ✅ | ✅ | B8 `BackupValidator` reuses `ReadingValidator` and `ReminderSchedule.validate`, rejecting the whole backup and never correcting (FR-010); data-model.md: every field round-trips, including ids, created and edited times, and zones (SC-003); no schema change, so no migration needed; the restore's replacement is an explicit user action with a warning (FR-014) |
| III. Test-first | Domain logic in plain Kotlin, tests first; a UI test per flow | ✅ | ✅ | contracts/domain-api.md required cases; crypto and archive are pure JVM code (`DomainPurityTest`); instrumented round trip and UI flow |
| IV. Fast, accessible | Few interactions; TalkBack; 200% font; 48dp; not colour-only | ✅ | ✅ | ui-navigation.md: 4 taps plus typing; labelled password fields and show/hide; progress live region; destructive button labelled in words |
| V. Simplicity & standards | YAGNI; justify non-Jetpack dependencies; recommended architecture | ✅ | ✅ | No new library (Tink, Argon2 and Moshi considered and rejected in B2, B3, B5); one screen; no WorkManager (B4); `BackupRepository` interface in domain, implementation in data |
| Tech constraints | Kotlin, Compose M3, Room, coroutines; R8; no silent cloud backup | ✅ | ✅ | Staging is in `noBackupFilesDir` and `cacheDir`, never in cloud backup; the backup file goes only where the user saves it; R8: backup DTOs are `@Serializable`, so serialization keep rules apply (release smoke test) |
| Workflow gates | Unit, instrumented and lint; release build; call out schema, validation and export changes | ✅ | ✅ | Called out below |

**Changes the constitution requires to be called out**:
- **Database schema**: none.
- **Validation rules**: none changed. Restored data goes through the existing rules (FR-010).
- **Export format**: the CSV is unchanged. A **new file format** (backup container 1, content
  1.0) is added as a user-facing contract ([contracts/backup-file.md](./contracts/backup-file.md))
  and reviewed against I and II in the table above.

**Result**: PASS, before and after design. One entry in Complexity Tracking records the wider
use of an existing dependency.

## Project Structure

### Documentation (this feature)

```text
specs/003-data-backup/
├── plan.md              # This file
├── research.md          # Phase 0: decisions B1–B13
├── data-model.md        # Phase 1: file content, errors, lifecycles
├── quickstart.md        # Phase 1: checks and manual validation
├── contracts/
│   ├── backup-file.md   # Backup file format (container 1, content 1.0)
│   ├── domain-api.md    # Domain API and required test cases
│   └── ui-navigation.md # Backup & restore screen, dialogs, flows
├── checklists/
│   └── requirements.md  # Spec quality checklist
└── tasks.md             # Phase 2 output (/speckit-tasks, not created here)
```

### Source Code (repository root)

New files are marked `+`, changed ones `~`.

```text
app/
├── build.gradle.kts                 ~ versionCode 2, versionName 0.2.0 (B13)
└── src/
    ├── main/
    │   ├── java/dev/bplog/app/
    │   │   ├── AppContainer.kt      ~ BackupRepository; leftover cleanup at start
    │   │   ├── domain/backup/       + pure Kotlin
    │   │   │   ├── BackupCrypto.kt          + header, PBKDF2, chunked AES-GCM streams
    │   │   │   ├── BackupArchive.kt         + ZIP + JSON writer and reader
    │   │   │   ├── BackupModels.kt          + @Serializable manifest/reading/reminder DTOs, mappers
    │   │   │   ├── BackupValidator.kt       +
    │   │   │   ├── BackupPasswordRules.kt   +
    │   │   │   ├── BackupRepository.kt      + interface, BackupError, results
    │   │   ├── data/
    │   │   │   ├── backup/AndroidBackupRepository.kt + SAF streams, staging, commit (B4, B7)
    │   │   │   ├── db/ReadingDao.kt, ReminderDao.kt  ~ snapshot reads and replace-all in one transaction
    │   │   │   └── DeviceDataWiper.kt       ~ delete staging and share files
    │   │   └── ui/
    │   │       ├── backup/          + BackupRoot/BackupScreen, BackupViewModel, PasswordDialog, RestoreConfirmDialog
    │   │       ├── navigation/      ~ BackupRoute
    │   │       └── history/         ~ menu item "Back up & restore"
    │   └── res/values/strings.xml   ~ backup strings, plurals
    ├── test/java/dev/bplog/app/
    │   ├── domain/backup/           + crypto, archive, validator, password tests
    │   ├── ui/backup/               + BackupViewModelTest
    │   └── fakes/FakeBackupRepository.kt +
    └── androidTest/java/dev/bplog/app/
        ├── data/BackupRoundTripTest.kt     + real files and database, interrupted restore
        └── ui/BackupFlowTest.kt            + SAF pickers faked with espresso-intents
```

**Structure Decision**: Same single module and layering as 001 and 002. The file format and
crypto are pure Kotlin in `domain/backup/`, because they are the user-facing contract and
must be tested first on the JVM. Files, SAF, Room transactions and reminder scheduling sit
behind the `BackupRepository` interface in `data/backup/`. One screen package,
`ui/backup/`, follows the State/Action/Event and Root/Screen pattern.

## Complexity Tracking

> **Fill ONLY if Constitution Check has violations that must be justified**

No violations. One existing dependency gets a wider use, recorded as Constitution V requires:

| Dependency | Why Needed | Simpler Alternative Rejected Because |
|------------|------------|-------------------------------------|
| `kotlinx-serialization-json` (already in the build for navigation routes) now also encodes backup content | A versioned, field-named JSON format that pure-Kotlin domain tests can read and write (B5) | `org.json` is an Android class and can't run in JVM domain tests; Moshi or Gson would be new dependencies |
