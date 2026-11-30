# Blood Pressure Log Constitution

## Core Principles

### I. Privacy & Local-First Health Data (NON-NEGOTIABLE)

- All blood pressure readings and related health data MUST be stored on the device only.
- The app MUST NOT request the `INTERNET` permission or include any analytics, crash-reporting,
  advertising, or tracking SDK unless a constitution amendment explicitly allows it.
- Data MUST leave the device only through an explicit, user-initiated action (e.g. export or
  share), and the user MUST see what is being shared before it is sent.
- The app MUST ask only for permissions a shipped feature needs, at the moment it is needed.
- Users MUST be able to delete individual readings and all their data from within the app.
- Photos attached to readings are health data. They MUST be kept in the app's private
  storage, MUST NOT be written to the device's shared photo gallery, and MUST NOT keep
  location or device-identifying metadata. Deleting a reading or all data MUST delete its
  photos too.

Rationale: blood pressure readings are sensitive personal health data. Keeping them on the
device removes whole classes of breach, consent, and compliance risk. Photos can show more
than the monitor, such as the room or a face, so they need at least the same protection.

### II. Data Integrity & Measurement Accuracy

- Each reading MUST record a timestamp stored as an instant plus the time zone it was
  recorded in, and MUST contain either systolic and diastolic (mmHg) or a photo of the
  monitor display, or both. With a photo, systolic and diastolic are optional. Pulse (bpm),
  arm, position, and notes are always optional.
- Input MUST be validated before saving: every value that is entered MUST be in range
  (systolic 60–260, diastolic 30–160, pulse 30–220), and systolic MUST be greater than
  diastolic when both are entered. Out-of-range values MUST be rejected with a clear
  message, never silently clamped or corrected.
- Stored values MUST never be changed by the app without an explicit user edit, and missing
  values MUST NOT be estimated or filled in automatically. Edits MUST keep the original
  recording timestamp.
- Any category labels (e.g. "elevated", "stage 1") MUST follow a single, named, published
  guideline cited in the app, and MUST be presented as informational, not as a diagnosis.
  A category MUST be shown only for readings that have both systolic and diastolic.
- Averages, trends, and category counts MUST use only readings that have the values they
  need, and MUST tell the user when readings were left out.
- Database schema changes MUST ship with a tested migration; data loss on upgrade is a
  release blocker.

Rationale: a log is only useful to a user and their clinician if every value is exactly what
was measured, when it was measured. A photo of the display is an exact record of the
measurement, so it may stand in for typed values until the user enters them; a guessed value
would not be.

### III. Test-First Domain Logic

- Validation, classification, statistics (averages, trends), and export formatting MUST be
  written test-first: tests are written, seen to fail, then the code is implemented.
- Domain logic MUST live in plain Kotlin classes with no Android framework dependency so it
  can run as fast JVM unit tests.
- Every Room migration MUST have a migration test. Every user-facing flow covered by a spec
  (add, edit, delete, view history, export) MUST have at least one UI or integration test.
- Bug fixes MUST start with a test that reproduces the bug.

Rationale: errors in health numbers are costly and silent; tests are the main safeguard.

### IV. Fast, Accessible Logging

- Recording a new reading from app launch MUST take no more than three interactions and
  default the timestamp to "now". Typing values and the camera's own shutter and confirm
  controls are not counted as interactions.
- All screens MUST work with TalkBack, support system font scaling up to 200% without
  clipped content, and use touch targets of at least 48dp.
- Color MUST NOT be the only way information is conveyed (e.g. category labels need text or
  icons as well as color).
- The app MUST support light and dark themes and work fully offline.

Rationale: many people who track blood pressure are older or have limited vision. If logging
is slow or hard to read, people stop doing it.

### V. Simplicity & Modern Android Standards

- Build the smallest feature set that meets the current spec (YAGNI). Speculative features,
  abstractions, and settings MUST NOT be added.
- Every third-party dependency beyond the Android Jetpack and Kotlin standard libraries MUST
  be justified in the feature plan's Complexity Tracking table.
- The architecture MUST follow Google's recommended app architecture: UI layer (Compose +
  ViewModel), optional domain layer, and data layer (repository + Room), with one-way data
  flow and state exposed as `StateFlow`.

Rationale: a small, conventional codebase is easier to verify, maintain, and keep private.

## Technology & Platform Constraints

- Language: Kotlin (latest stable). Java MUST NOT be used for new code.
- UI: Jetpack Compose with Material 3. No XML layouts for new screens.
- Persistence: Room (SQLite). Preferences via Jetpack DataStore.
- Concurrency: Kotlin coroutines and Flow. No RxJava.
- Build: Gradle Kotlin DSL with a version catalog (`libs.versions.toml`).
- SDK levels: `minSdk` 26 (Android 8.0); `targetSdk` and `compileSdk` set to the latest
  stable API level when each release is cut.
- Release builds MUST enable R8 minification and MUST be signed with a key kept out of the
  repository.
- Export MUST include at least CSV, using ISO 8601 timestamps with offsets, so data stays
  portable to spreadsheets and clinicians.
- Android Auto Backup MUST either be disabled for the health database and reading photos or
  limited to the user's encrypted device-to-device transfer; it MUST NOT silently upload
  readings or photos to cloud backup.

## Development Workflow & Quality Gates

- Features follow the Spec Kit flow: specify → clarify (when needed) → plan → tasks →
  implement. Each plan MUST pass the "Constitution Check" gate before design and again after
  design.
- Before merging, all of the following MUST pass: unit tests, instrumented/UI tests for
  touched flows, Android Lint with no new errors, and a successful release build.
- Any change to the database schema, data validation rules, or export format MUST be called
  out in the change description and reviewed against Principles I and II.
- Commits SHOULD be small and focused; each commit message describes the user-visible or
  structural change.

## Governance

- This constitution overrides other project practices and guidance. Where a spec, plan, or
  task conflicts with it, the constitution wins until it is amended.
- Amendments are made by updating this file through `/speckit-constitution`, with a Sync
  Impact Report, a version bump, and a note of any templates or code that must follow.
- Versioning follows semantic versioning:
  - MAJOR: a principle is removed or redefined in an incompatible way.
  - MINOR: a principle or section is added or materially expanded.
  - PATCH: clarifications and wording fixes with no change in meaning.
- Every feature plan and code review MUST check compliance with these principles. Any
  deviation MUST be recorded with its justification in the plan's Complexity Tracking table.

**Version**: 1.1.0 | **Ratified**: 2026-11-28 | **Last Amended**: 2026-11-30
