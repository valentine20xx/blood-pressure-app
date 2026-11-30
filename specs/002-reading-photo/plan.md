# Implementation Plan: Photo of the Monitor Display

**Branch**: `002-reading-photo` (not created; work is on `001-bp-reading-log`) | **Date**: 2026-11-30 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/002-reading-photo/spec.md`

## Summary

A reading can carry one photo of the monitor's display. With a photo, every field is
optional, so a person can save a reading with three taps and type the numbers later while
zooming into the photo. Readings without both values get no category, are left out of
averages and the chart (the summary says how many), and appear in the export with empty value
fields and `has_photo = yes`.

Technical approach:
- **Camera**: photos are taken with an in-app CameraX camera screen and chosen through the
  system Photo Picker.
- **Storage**: each photo is re-encoded to an upright JPEG with no metadata and a longest edge
  of at most 2048 px, then stored in `filesDir/photos/`. The photo files are excluded from
  cloud backup.
- **Database**: the `readings` table moves to schema v2. Systolic and diastolic become
  nullable and a `photoFileName` column is added, with a tested auto-migration.
- **Domain rules**: validation, statistics, CSV (contract v3), image sizing and the capture
  time of a chosen image are pure Kotlin, written test-first.

## Technical Context

**Language/Version**: Kotlin 2.4.21, bytecode target 17. Unchanged from 001.

**Primary Dependencies**: as in 001, plus Jetpack **CameraX** (`camera-core`,
`camera-camera2`, `camera-lifecycle`, `camera-compose`) and Jetpack **ExifInterface**
(`androidx.exifinterface`). Latest stable versions are pinned in `gradle/libs.versions.toml`
by the first task. Photo Picker comes from Activity, which is already a dependency.

**Storage**: Room `bplog.db` schema **v1 → v2** (auto-migration, research P5). Photos are
files in `filesDir/photos/<uuid>.jpg` (P4).

**Testing**: as in 001:
- JVM tests for the new domain rules.
- `MigrationTestHelper` for v1 → v2.
- An instrumented test of photo processing, with test images generated in code.
- Compose UI tests with a fake `PhotoStore`.
- One camera smoke test on the emulator's virtual camera.

**Target Platform**: Android 8.0+ (`minSdk 26`), `compileSdk` 37.2, `targetSdk 37`. A camera
is optional (`uses-feature required="false"`).

**Project Type**: mobile-app (single `:app` module)

**Performance Goals**:
- Photo reading saved within 15 s of launch (SC-001).
- Back on the form with the preview within 2 s of the shutter.
- History and Summary within 1 s with 10,000 readings, 1,000 with photos (SC-005).

**Constraints**:
- No `INTERNET`; photos never in shared storage; no EXIF in stored photos.
- At most 1 MB per photo on average (SC-004).
- `CAMERA` requested only on first **Take photo**.
- TalkBack, 200% font, 48dp targets.
- Memory bounded when decoding 50 MP images.

**Scale/Scope**:
- 4 user stories, 22 functional requirements.
- 1 new screen (camera), 1 new dialog (viewer); the form, History, Summary, Export and About
  logic change.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.* Constitution
**v1.1.0**.

| Principle / constraint | Requirement | Pre-research | Post-design | Evidence |
|------------------------|-------------|--------------|-------------|----------|
| I. Privacy & local-first | No `INTERNET` or tracking; permissions only when needed; photos in private storage, not in the gallery, no location/device metadata, deleted with their reading | ✅ | ✅ | P1 in-app camera (no third-party camera app can copy the photo); P2 Photo Picker (no media permission); P3 re-encode strips EXIF; P4 `filesDir/photos`; P9 delete, undo, wipe and orphan sweep; ui-navigation "Permissions UI" (`CAMERA` on first Take photo) |
| II. Data integrity | Systolic + diastolic OR photo; entered values range-checked; systolic > diastolic only if both; no estimating; category only with both; statistics skip incomplete and say so; tested migration | ✅ | ✅ | data-model validation table and invariant; P6; P7 `excludedCount`; P5 `MigrationTest` 1 → 2; csv-export v3 guarantee 4 |
| III. Test-first | Domain rules in plain Kotlin, tests first; migration test; UI test per flow | ✅ | ✅ | contracts/domain-api.md required cases (validator, stats, CSV v3, `PhotoSizing`, `MeasuredAtDefaults`, `PhotoRef`); research "Testing notes" |
| IV. Fast, accessible | ≤ 3 interactions (typing and camera controls not counted); TalkBack; 200% font; 48dp; not color-only | ✅ | ✅ | ui-navigation "Fast photo entry" (3 interactions); viewer zoom buttons; history "Photo" text and "Values not entered" text, not icon only |
| V. Simplicity & standards | YAGNI; non-Jetpack dependencies justified; recommended architecture | ✅ | ✅ | Only Jetpack libraries added (CameraX, ExifInterface); no Coil (P10); no separate photo table (P5); no thumbnails or OCR; `PhotoStore` interface in domain, implementation in data |
| Tech constraints | Kotlin, Compose M3, Room, coroutines; R8; CSV with ISO 8601; backup: database **and photos** not in cloud backup | ✅ | ✅ | P4 backup rules for `file` domain `photos/`; csv-export v3 keeps timestamps; R8 keep rules checked by the release smoke test |
| Workflow gates | Unit, instrumented and lint pass, release build; schema, validation and export changes called out | ✅ | ✅ | Called out here: **schema v1 → v2**, **validation rules** (data-model table), **export format v3**. Each is reviewed against I and II in this table |

**Changes that the constitution requires to be called out** (Development Workflow):

1. **Database schema**: `readings.systolic` and `readings.diastolic` become nullable, and
   `readings.photoFileName` is added. The migration is tested and existing rows are
   unchanged.
2. **Validation rules**: with a photo, systolic and diastolic are not required. With a photo,
   a non-number counts as out of range rather than required. Readings without a photo behave
   exactly as before.
3. **Export format**: CSV contract version 3. Value and category cells may be empty, and a
   last column `has_photo` is added. Columns 1–9 keep their positions.

**Result**: PASS, before and after design. No violations, and no new non-Jetpack dependency,
so Complexity Tracking stays empty.

## Project Structure

### Documentation (this feature)

```text
specs/002-reading-photo/
├── plan.md              # This file
├── research.md          # Phase 0: decisions P1–P12
├── data-model.md        # Phase 1: schema v2, validation, photo lifecycle
├── quickstart.md        # Phase 1: checks and manual validation
├── contracts/
│   ├── csv-export.md    # Export format version 3 (replaces 001's v2)
│   ├── domain-api.md    # Domain changes and required test cases
│   └── ui-navigation.md # Camera route, form photo section, viewer, History/Summary changes
├── checklists/
│   └── requirements.md  # Spec quality checklist
└── tasks.md             # Phase 2 output (/speckit-tasks, not created here)
```

### Source Code (repository root)

New files are marked `+`, changed ones `~`. Everything else is unchanged from 001.

```text
gradle/libs.versions.toml            ~ CameraX, ExifInterface
app/
├── build.gradle.kts                 ~ dependencies
├── schemas/…/2.json                 + exported schema v2
└── src/
    ├── main/
    │   ├── AndroidManifest.xml      ~ CAMERA permission, camera.any uses-feature (required=false)
    │   ├── java/dev/bplog/app/
    │   │   ├── AppContainer.kt      ~ PhotoStore; orphan sweep at start; wiper cleanup
    │   │   ├── BpLogApplication.kt  ~ starts the orphan sweep in the background
    │   │   ├── domain/
    │   │   │   ├── model/Reading.kt ~ nullable values, photo, hasValues, category
    │   │   │   ├── model/PhotoRef.kt        +
    │   │   │   ├── model/ReadingSummary.kt  ~ excludedCount
    │   │   │   ├── PhotoStore.kt    + interface + PhotoError
    │   │   │   ├── PhotoSizing.kt   +
    │   │   │   ├── MeasuredAtDefaults.kt    +
    │   │   │   ├── ReadingValidator.kt      ~ hasPhoto rules, canRemovePhoto
    │   │   │   ├── ReadingStats.kt  ~ complete readings only
    │   │   │   └── CsvFormatter.kt  ~ contract v3
    │   │   ├── data/
    │   │   │   ├── db/BpDatabase.kt ~ version 2, AutoMigration(1, 2)
    │   │   │   ├── db/ReadingEntity.kt      ~ nullable values, photoFileName
    │   │   │   ├── db/ReadingDao.kt ~ photo file names query
    │   │   │   ├── db/ReadingMappers.kt     ~
    │   │   │   ├── RoomReadingDataSource.kt ~ photoRefs()
    │   │   │   ├── DeviceDataWiper.kt       ~ deletes photos/ and the capture temp file
    │   │   │   └── photo/
    │   │   │       ├── FilePhotoStore.kt    + PhotoStore over filesDir/photos
    │   │   │       └── PhotoProcessor.kt    + decode, orient, scale, re-encode (P3)
    │   │   └── ui/
    │   │       ├── navigation/      ~ CapturePhotoRoute, result hand-off
    │   │       ├── camera/          + CapturePhotoRoot/Screen + CapturePhotoViewModel
    │   │       ├── components/
    │   │       │   ├── PhotoImage.kt        + sampled decode on IO
    │   │       │   └── PhotoViewerDialog.kt + zoom/pan, zoom buttons
    │   │       ├── entry/           ~ photo section, picker, permission, draft cleanup
    │   │       ├── history/         ~ nullable values, "Values not entered", photo label
    │   │       ├── summary/         ~ excluded line; chart gets complete readings only
    │   │       └── export/          ~ (format via CsvFormatter only)
    │   └── res/
    │       ├── values/strings.xml   ~ photo strings, plurals
    │       └── xml/                 ~ data_extraction_rules.xml, backup_rules.xml
    ├── debug/…/DebugTools.kt        ~ seed photo readings with generated display images
    ├── test/java/dev/bplog/app/
    │   ├── domain/                  ~ validator, stats, CSV v3; + PhotoSizing, MeasuredAtDefaults, PhotoRef tests
    │   ├── ui/                      ~ EditReading/History/Summary VM tests with photos
    │   └── fakes/FakePhotoStore.kt  +
    └── androidTest/java/dev/bplog/app/
        ├── data/                    ~ MigrationTest 1→2; + PhotoProcessorTest, FilePhotoStoreTest; DataWiperTest
        └── ui/                      + PhotoReadingFlowTest, CapturePhotoScreenTest; ~ ExportFlowTest
```

**Structure Decision**: Same single `:app` module and package layering as 001. Photo file
handling sits behind a domain `PhotoStore` interface, implemented in `data/photo/`, as
`ReadingLocalDataSource` is, so ViewModels stay testable with a fake. The camera screen is a
new `ui/camera/` package with the usual State/Action/Event, Root and Screen split.
`DomainPurityTest` continues to forbid `android.*` in `domain/`.

## Complexity Tracking

> **Fill ONLY if Constitution Check has violations that must be justified**

No violations. The new libraries, CameraX and ExifInterface, are Jetpack libraries, so
Constitution V needs no justification entry. Coil was considered and not added (research P10).
