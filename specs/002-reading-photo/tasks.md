---

description: "Task list for feature 002: photo of the monitor display"
---

# Tasks: Photo of the Monitor Display

**Input**: Design documents from `/specs/002-reading-photo/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md),
[data-model.md](./data-model.md), [contracts/](./contracts/), [quickstart.md](./quickstart.md)

**Tests**: Included. Constitution Principle III makes them mandatory. In each phase, write
the test tasks first and confirm they fail before starting the implementation tasks.

**Organization**: Tasks are grouped by user story so each story can be built and tested on
its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: Which user story the task belongs to (US1–US4)
- Field citations such as `data-model.md Reading.photoFileName` point to the canonical rule
  in [data-model.md](./data-model.md). Implement exactly that rule; it is not repeated here.
- Research decisions are cited as P1–P12 ([research.md](./research.md)). Feature 001
  decisions are cited as 001 R1–R18.

## Path Conventions

Single Android module `:app`, Kotlin package `dev.bplog.app` (plan.md "Project Structure").

- Main code: `app/src/main/java/dev/bplog/app/`
- JVM unit tests: `app/src/test/java/dev/bplog/app/`
- Instrumented tests: `app/src/androidTest/java/dev/bplog/app/`
- Resources: `app/src/main/res/`

Builds need `JAVA_HOME=~/.local/share/JetBrains/Toolbox/apps/android-studio/jbr` (001
tasks.md "Implementation Notes").

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: New libraries, the camera permission, and backup rules that cover photos.

- [X] T001 Add the latest stable Jetpack CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-compose`, one shared version) and `androidx.exifinterface:exifinterface` to `gradle/libs.versions.toml`, looked up at this point (P1, P3), and add them to `app/build.gradle.kts` dependencies
- [X] T002 In `app/src/main/AndroidManifest.xml`, add `<uses-permission android:name="android.permission.CAMERA" />` and `<uses-feature android:name="android.hardware.camera.any" android:required="false" />`, with a comment that the camera is asked for only on the first **Take photo** (P1, contracts/ui-navigation.md "Permissions UI")
- [X] T003 [P] In `app/src/main/res/xml/data_extraction_rules.xml`, exclude `<… domain="file" path="photos/" />` from `cloud-backup` and include it in `device-transfer`. In `app/src/main/res/xml/backup_rules.xml`, exclude it (P4, data-model.md "Reading photo" Backup)
- [X] T004 Run `./gradlew :app:assembleDebug :app:lintDebug` and fix until both pass

**Checkpoint**: The app builds with the new libraries and behaves exactly as before.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Schema v2, the domain model with optional values and a photo, the photo store
and processing pipeline, and cleanup. Every story needs these.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

### Tests for Foundational (write first, see them fail)

- [X] T005 [P] Write `app/src/test/java/dev/bplog/app/domain/PhotoRefTest.kt`: the cases for `PhotoRef` in contracts/domain-api.md "Required test cases" (data-model.md "Reading photo" Location name pattern)
- [X] T006 [P] Write `app/src/test/java/dev/bplog/app/domain/ReadingTest.kt`: `hasValues` and `category` for complete, systolic-only, diastolic-only and photo-only readings (data-model.md Reading "Derived, not stored")
- [X] T007 [P] Extend `app/src/test/java/dev/bplog/app/domain/ReadingValidatorTest.kt` with every `validate` and `canRemovePhoto` case in contracts/domain-api.md (data-model.md "Validation rules" for Reading.systolic, Reading.diastolic, ReadingInput.hasPhoto). Existing cases run with `hasPhoto = false` and must pass unchanged
- [X] T008 [P] Write `app/src/test/java/dev/bplog/app/domain/PhotoSizingTest.kt`: the `PhotoSizing` cases in contracts/domain-api.md (data-model.md "Reading photo" Format: longest edge ≤ 2048)
- [X] T009 [P] Extend `app/src/androidTest/java/dev/bplog/app/data/MigrationTest.kt`: create schema 1 with three readings (one with every optional field set, one with none, one with a note containing quotes and a newline), migrate to 2 with `MigrationTestHelper`, and assert every v1 column is unchanged and `photoFileName` is null (FR-020, SC-008, P5)
- [X] T010 [P] Extend `app/src/androidTest/java/dev/bplog/app/data/ReadingDaoTest.kt`: round-trip a photo-only reading (null `systolic`/`diastolic`, set `photoFileName`) and a systolic-only one, and check the new photo file names query (data-model.md Reading.systolic, Reading.diastolic, Reading.photoFileName)
- [X] T011 [P] Create `app/src/androidTest/java/dev/bplog/app/photo/TestImages.kt`: generates JPEG files in a test cache folder with a drawn "128 / 82 / 70" display, a chosen size, an EXIF orientation, GPS tags, Make/Model, and optional DateTimeOriginal/OffsetTimeOriginal (`Bitmap` + `ExifInterface`; no binary fixtures, research "Testing notes")
- [X] T012 [P] Write `app/src/androidTest/java/dev/bplog/app/data/PhotoProcessorTest.kt` using T011 images: a 6000×8000 input with orientation 90° and GPS gives an upright 2048×1536 JPEG; a 1000×800 input isn't upscaled; the output has no GPS, Make, Model or DateTime tags; a text file gives `PhotoError.Unreadable` (data-model.md "Reading photo" Format; FR-017)
- [X] T013 [P] Write `app/src/androidTest/java/dev/bplog/app/data/FilePhotoStoreTest.kt`: `import` writes one `<uuid>.jpg` into `filesDir/photos/` and returns the source's raw EXIF date and offset; `delete` removes it; `deleteOrphans` keeps referenced files and files newer than the cutoff and deletes the rest (P9); a file name outside the pattern is never resolved to a path (P4)
- [X] T014 [P] Extend `app/src/androidTest/java/dev/bplog/app/data/DataWiperTest.kt`: after `wipeAll`, `filesDir/photos/` has no files and the camera temp file in `cacheDir` is gone (FR-019, SC-007)

### Implementation for Foundational

- [X] T015 [P] Create `app/src/main/java/dev/bplog/app/domain/model/PhotoRef.kt`: `@JvmInline value class PhotoRef(val fileName: String)` that rejects names outside data-model.md "Reading photo" Location pattern, plus a nullable-returning `PhotoRef.parse` for database values
- [X] T016 Change `app/src/main/java/dev/bplog/app/domain/model/Reading.kt`: `systolic`/`diastolic` nullable (data-model.md Reading.systolic, Reading.diastolic), add `photo: PhotoRef?` (Reading.photoFileName), derived `hasValues` and `category`, and `ReadingInput.hasPhoto` (data-model.md "ReadingInput"). Update KDoc to point at this feature's data-model.md
- [X] T017 Change `app/src/main/java/dev/bplog/app/domain/ReadingValidator.kt` to the data-model.md "Validation rules" table (Reading.systolic, Reading.diastolic, ReadingInput.hasPhoto) and add `canRemovePhoto(input)` (FR-008)
- [X] T018 [P] Create `app/src/main/java/dev/bplog/app/domain/PhotoSizing.kt` per contracts/domain-api.md
- [X] T019 [P] Create `app/src/main/java/dev/bplog/app/domain/PhotoStore.kt`: the `PhotoStore` interface, `ImportedPhoto` and `PhotoError` per contracts/domain-api.md and data-model.md "PhotoError"
- [X] T020 Update `app/src/main/java/dev/bplog/app/data/db/ReadingEntity.kt` (nullable `systolic`/`diastolic`, new `photoFileName`, data-model.md Reading.photoFileName), `app/src/main/java/dev/bplog/app/data/db/ReadingMappers.kt` (an invalid stored name maps to no photo), and `app/src/main/java/dev/bplog/app/data/db/BpDatabase.kt` (version 2, `autoMigrations = [AutoMigration(from = 1, to = 2)]`, KDoc). Build so Room exports `app/schemas/dev.bplog.app.data.db.BpDatabase/2.json`, and commit it (P5)
- [X] T021 Add `@Query("SELECT photoFileName FROM readings WHERE photoFileName IS NOT NULL") suspend fun photoFileNames(): List<String>` to `app/src/main/java/dev/bplog/app/data/db/ReadingDao.kt`, and `photoRefs()` to `ReadingLocalDataSource` in `app/src/main/java/dev/bplog/app/domain/ReadingLocalDataSource.kt` and `app/src/main/java/dev/bplog/app/data/RoomReadingDataSource.kt` (with `safeDbCall`)
- [X] T022 Create `app/src/main/java/dev/bplog/app/data/photo/PhotoProcessor.kt`: read EXIF date, offset and orientation from the input stream; decode with `PhotoSizing.sampleSize`; rotate or mirror upright; scale to `PhotoSizing.targetSize`; `compress(JPEG, 85)` to a temp file, then rename into place; map failures to `PhotoError` (P3). Runs on `Dispatchers.IO`, and recycles bitmaps
- [X] T023 Create `app/src/main/java/dev/bplog/app/data/photo/FilePhotoStore.kt` implementing `PhotoStore` over `filesDir/photos/` with `ContentResolver` input (P4, P9). Add `const val CAPTURE_TEMP = "camera/capture.jpg"` (in `cacheDir`) for the camera screen
- [X] T024 Update `app/src/main/java/dev/bplog/app/data/DeviceDataWiper.kt`: after the tables are cleared, delete `filesDir/photos/` and `cacheDir/camera/` on IO (data-model.md "Delete all data")
- [X] T025 Wire `photoStore: PhotoStore` in `app/src/main/java/dev/bplog/app/AppContainer.kt`, and in `app/src/main/java/dev/bplog/app/BpLogApplication.kt` start the orphan sweep `deleteOrphans(readingDataSource.photoRefs(), now − 24 h)` in a background coroutine (P9)
- [X] T026 Make existing callers compile and stay correct for complete readings, without `!!`: `ui/history/HistoryViewModel.kt` (item values nullable, `category` from `Reading.category`), `domain/ReadingStats.kt` and `ui/summary/SummaryViewModel.kt` (use only `hasValues` readings), `domain/CsvFormatter.kt` (empty cells for null values; category from `Reading.category`), `ui/entry/EditReadingViewModel.kt` (`hasPhoto = false` for now), and `app/src/debug/java/dev/bplog/app/debug/DebugTools.kt`. The full summary and export behaviour comes in US4
- [X] T027 [P] Add `FakePhotoStore` in `app/src/test/java/dev/bplog/app/fakes/FakePhotoStore.kt` (in-memory refs, records deletes, configurable errors and EXIF values), and `photoRefs()` in `FakeReadingLocalDataSource.kt`. Pass the store through `app/src/main/java/dev/bplog/app/ui/ViewModelFactory.kt` where needed
- [X] T028 [P] Add `PhotoError.toUiText()` to `app/src/main/java/dev/bplog/app/ui/util/ErrorMappers.kt`, with the messages in data-model.md "PhotoError" as strings in `app/src/main/res/values/strings.xml`
- [X] T029 [P] Create `app/src/main/java/dev/bplog/app/ui/components/PhotoImage.kt`: shows a stored photo decoded on `Dispatchers.IO` with an `inSampleSize` that fits the measured size, a placeholder while loading, and a `contentDescription` parameter (P10)
- [X] T030 Run `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest`: T005–T014 and all 001 tests pass

**Checkpoint**: The database is on v2, existing data is intact, photos can be stored and
cleaned up, and the app looks unchanged.

---

## Phase 3: User Story 1 - Save a reading as a photo (Priority: P1) 🎯 MVP

**Goal**: Add reading → Take photo → Save stores a reading with only a photo and a time.
History shows it as "Values not entered" with a photo label.

**Independent Test**: Add a reading by taking a photo only, close and reopen the app, and
check that the reading is in History with its photo label and time (spec US1).

### Tests for User Story 1 (write first, see them fail)

- [X] T031 [P] [US1] Write `app/src/test/java/dev/bplog/app/ui/camera/CapturePhotoViewModelTest.kt`: a captured temp file → `photoStore.import` → `Captured(ref)` event; an import error → error state and the shutter enabled again; the shutter is disabled while processing (contracts/ui-navigation.md "New route")
- [X] T032 [P] [US1] Write `app/src/test/java/dev/bplog/app/ui/entry/EditReadingViewModelPhotoTest.kt`:
  - With a captured photo and all fields blank, Save stores a reading with that `photo` and null values (FR-005).
  - With a photo and systolic 300, the range error appears and the photo is kept.
  - Without a photo, the 001 required errors appear (FR-006).
  - Retake deletes the previous draft file.
  - Leaving without saving deletes the draft.
  - The draft photo name survives a recreated `SavedStateHandle` (FR-004).
  - A camera permission denial sets the denied state (data-model.md ReadingInput.hasPhoto).
- [X] T033 [P] [US1] Extend `app/src/test/java/dev/bplog/app/ui/history/HistoryViewModelTest.kt`: a photo-only reading maps to an item with no values, no category and `hasPhoto`; a systolic-only reading shows `128/–` (contracts/ui-navigation.md "History")
- [X] T034 [US1] Write `app/src/androidTest/java/dev/bplog/app/ui/PhotoReadingFlowTest.kt` with `GrantPermissionRule(CAMERA)` and `assumeTrue(camera present)`:
  - Add reading → Take photo → shutter on the emulator's virtual camera → preview shown → Save → History row shows "Values not entered" and "Photo".
  - The stored reading has a photo file in `filesDir/photos/`.
  - Closing the camera without a photo leaves the form unchanged.

  Add `CameraRobot` and photo helpers to `app/src/androidTest/java/dev/bplog/app/ui/robots/`.

### Implementation for User Story 1

- [X] T035 [P] [US1] Add US1 strings to `app/src/main/res/values/strings.xml`:
  - "Take photo", "Retake", "Photo", "Values not entered".
  - "With a photo, all fields are optional".
  - "Fit the monitor's display in the frame".
  - The camera permission notice and "Open settings".
  - "Photo of the monitor display, taken %1$s".
- [X] T036 [US1] Create `app/src/main/java/dev/bplog/app/ui/camera/CapturePhotoViewModel.kt` (State with `isProcessing` and `error: UiText?`, Actions `OnShutterClick`, `OnCaptured(tempUri)`, `OnCaptureFailed`, `OnCloseClick`, Events `Captured(PhotoRef)`, `Closed`) using `PhotoStore.import` (P1, P3)
- [X] T037 [US1] Create `app/src/main/java/dev/bplog/app/ui/camera/CapturePhotoScreen.kt`:
  - `CapturePhotoRoot` binds `Preview` + `ImageCapture` to the lifecycle with `ProcessCameraProvider` and the back camera, falling back to any camera.
  - The shutter calls `takePicture` into `cacheDir/camera/capture.jpg`.
  - A stateless `CapturePhotoScreen` shows the `CameraXViewfinder`, the hint, a 72dp shutter labelled "Take photo", a Close button, a progress indicator and the error text.
  - Previews with a placeholder viewfinder.
  - Matches contracts/ui-navigation.md "New route".
- [X] T038 [US1] Add `CapturePhotoRoute` to `app/src/main/java/dev/bplog/app/ui/navigation/Routes.kt`, and wire it in `BpLogNavHost.kt`. On `Captured`, set `previousBackStackEntry.savedStateHandle["captured_photo"] = ref.fileName` and pop. The edit route collects that key once and clears it (P11)
- [X] T039 [US1] Extend `app/src/main/java/dev/bplog/app/ui/entry/EditReadingViewModel.kt`:
  - State: `photo: PhotoRef?`, `originalPhoto`, `cameraPermissionDenied`, `hasCamera`.
  - Actions: `OnTakePhotoClick`, `OnCameraPermissionResult(granted, canAskAgain)`, `OnPhotoCaptured(ref)`, `OnOpenSettingsClick`.
  - Event: `OpenCamera`.
  - Save passes `hasPhoto` and stores `photo`.
  - The draft photo name is kept in `SavedStateHandle`.
  - Leaving without saving deletes a draft that isn't `originalPhoto` (`onCleared` when not saved).
  - Retake deletes the previous draft.
  - Follows data-model.md "Lifecycle (additions)".
- [X] T040 [US1] Extend `app/src/main/java/dev/bplog/app/ui/entry/EditReadingScreen.kt`:
  - A **Photo** section at the top: **Take photo** (hidden when `hasCamera` is false), or a `PhotoImage` preview (about 200dp) with **Retake** and the "all fields optional" line.
  - Request the `CAMERA` permission with `rememberLauncherForActivityResult(RequestPermission)` only when it isn't granted. Show the denied notice with **Open settings**.
  - Close the keyboard before opening the camera.
  - Add previews with and without a photo.
  - Matches contracts/ui-navigation.md "Edit form".
- [X] T041 [US1] Update `app/src/main/java/dev/bplog/app/ui/history/HistoryScreen.kt` rows per contracts/ui-navigation.md "History": "Values not entered" text, `128/–`, a camera icon with the "Photo" text, no chip without a category, and merged semantics such as "21:10, values not entered, has photo" (FR-012, FR-021)
- [X] T042 [US1] Run the US1 tests (T031–T034) and the 001 `AddReadingFlowTest` and `HistoryFlowTest`, and try US1 by hand on the emulator (quickstart.md "US1" steps 1–6)

**Checkpoint**: Photo-only readings can be saved and appear in History. This is the MVP.

---

## Phase 4: User Story 2 - Fill in values later from the photo (Priority: P2)

**Goal**: Open a photo reading, zoom into the photo, type the values and save; the reading
then has a category.

**Independent Test**: With a photo-only reading stored, open it, enlarge the photo, type
135/86, save, and check that it shows "High normal", keeps its photo and keeps its time (spec
US2).

### Tests for User Story 2 (write first, see them fail)

- [X] T043 [P] [US2] Extend `app/src/test/java/dev/bplog/app/ui/entry/EditReadingViewModelPhotoTest.kt`: editing a photo-only reading and adding 135/86 keeps `photo`, `measuredAt`, `zoneId` and `createdAt` (FR-011); `OnPhotoClick` and `OnViewerDismiss` toggle the viewer
- [X] T044 [P] [US2] Write `app/src/androidTest/java/dev/bplog/app/ui/PhotoViewerTest.kt` for `PhotoViewerDialog` with a T011 image: the zoom buttons change the zoom shown in the state description (1× → 2× → 1×); double-tap toggles 1× and 3×; Close and Back dismiss; the content description includes the time (FR-010, FR-021)
- [X] T045 [US2] Extend `PhotoReadingFlowTest.kt`: seed a photo-only reading through `TestData` with a T011 image → open it from History → tap the preview → viewer → close → type 135/86 → Save → the row shows 135/86 and "High normal" with "Photo"

### Implementation for User Story 2

- [X] T046 [P] [US2] Create `app/src/main/java/dev/bplog/app/ui/components/PhotoViewerDialog.kt`: a full-screen `Dialog` (`usePlatformDefaultWidth = false`) with `PhotoImage` at a higher sample size; pinch zoom 1×–6× and pan via `detectTransformGestures`; double-tap toggling 1× and 3×; 48dp **Zoom in**, **Zoom out** and **Close** buttons with labels; a zoom-level state description; and a preview (contracts/ui-navigation.md "Photo viewer")
- [X] T047 [US2] Add `showPhotoViewer` with the `OnPhotoClick` and `OnViewerDismiss` actions to `EditReadingViewModel.kt`, and open the viewer from the preview in `EditReadingScreen.kt`. The preview's `contentDescription` uses "Photo of the monitor display, taken {date time}" from the reading's time and zone
- [X] T048 [P] [US2] Add US2 strings ("Zoom in", "Zoom out", "Close photo", the zoom state "Zoom %1$d×") to `app/src/main/res/values/strings.xml`
- [X] T049 [P] [US2] Extend `app/src/debug/java/dev/bplog/app/debug/DebugTools.kt` "Seed sample data" with 3 photo-only readings and 2 complete readings with photos, using images generated at run time (a drawn display with digits, saved through `PhotoStore.import` from a cache file)
- [X] T050 [US2] Run the US2 tests (T043–T045) and quickstart.md "US2" by hand

**Checkpoint**: US1 and US2 work. Photos can be turned into values.

---

## Phase 5: User Story 3 - Manage the photo on any reading (Priority: P3)

**Goal**: Choose an existing image (with its capture time as the default time), add a photo
to a typed reading, replace it, or remove it. Deleting and undoing handle the photo file.

**Independent Test**: Attach an existing image to a stored typed reading, replace it with a
new photo, then remove it. Check that the reading's values never change and that exactly
one file or no file is left (spec US3).

### Tests for User Story 3 (write first, see them fail)

- [X] T051 [P] [US3] Write `app/src/test/java/dev/bplog/app/domain/MeasuredAtDefaultsTest.kt`: every `fromImage` case in contracts/domain-api.md (P8)
- [X] T052 [P] [US3] Extend `EditReadingViewModelPhotoTest.kt`:
  - Choosing an image for a new reading sets `measuredAt` from its EXIF and emits "Time set from the photo", unless the user picked a time first.
  - Choosing an image while editing never changes the time.
  - Replacing a photo while editing deletes the old file only after a successful save; cancelling keeps the old one and deletes the draft.
  - **Remove photo** is blocked with the FR-008 message when `canRemovePhoto` is false.
  - Removing the photo and saving deletes the file.
  - An import error shows the `PhotoError` message.
- [X] T053 [P] [US3] Extend `app/src/test/java/dev/bplog/app/ui/history/HistoryViewModelTest.kt`: deleting a photo reading doesn't delete the file; Undo restores the same `photo`; the undo window ending (`OnUndoExpired`) deletes the file exactly once (FR-019, P9)
- [X] T054 [US3] Write `app/src/androidTest/java/dev/bplog/app/ui/PhotoManageFlowTest.kt` with espresso-intents stubbing `MediaStore.ACTION_PICK_IMAGES` (and `ACTION_OPEN_DOCUMENT` below API 30) to return a T011 image URI with DateTimeOriginal yesterday 08:15:
  - A new reading → **Choose image** → the time shows 08:15 → Save.
  - Edit a typed reading → **Choose image** → Save keeps its values.
  - **Remove photo** on a photo-only reading shows the blocking message.
  - Delete → Undo → the photo label is back.

### Implementation for User Story 3

- [X] T055 [P] [US3] Create `app/src/main/java/dev/bplog/app/domain/MeasuredAtDefaults.kt` per contracts/domain-api.md and P8
- [X] T056 [P] [US3] Add US3 strings ("Choose image", "Remove photo", "Enter systolic and diastolic before removing the photo", "Time set from the photo") to `app/src/main/res/values/strings.xml`
- [X] T057 [US3] Extend `EditReadingViewModel.kt`:
  - `OnImagePicked(uri)` → `PhotoStore.import`. For a new reading whose time the user hasn't changed (a `timeChangedByUser` flag saved in `SavedStateHandle`), apply `MeasuredAtDefaults.fromImage` and send `ShowMessage("Time set from the photo")`.
  - `OnRemovePhotoClick` is guarded by `ReadingValidator.canRemovePhoto`.
  - After a successful save, delete a replaced or removed `originalPhoto`.
  - Follows data-model.md "Lifecycle (additions)".
- [X] T058 [US3] Extend `EditReadingScreen.kt`:
  - A **Choose image** button using `rememberLauncherForActivityResult(PickVisualMedia())` with `ImageOnly`, also shown when there is no camera.
  - A **Remove photo** button in the photo state.
  - The import progress indicator, with Save disabled while it runs.
  - The snackbar for messages.
- [X] T059 [US3] Change `app/src/main/java/dev/bplog/app/ui/history/HistoryViewModel.kt` and `HistoryScreen.kt` so the undo snackbar's dismissal without Undo sends `OnUndoExpired(readingId)`, which deletes the deleted reading's photo through `PhotoStore` (P9). This also covers deletes requested from the edit screen
- [X] T060 [US3] Run the US3 tests (T051–T054) and quickstart.md "US3" by hand, including `run-as … ls files/photos` after replace, remove and delete

**Checkpoint**: US1–US3 work. Every photo path leaves exactly the files that stored readings
reference.

---

## Phase 6: User Story 4 - Photo readings in summary and export (Priority: P4)

**Goal**: The summary uses only complete readings and says how many it left out. The export
has one row per reading, with empty value cells and a `has_photo` column (contract v3).

**Independent Test**: With typed and photo-only readings, the 7-day summary shows 130/85 and
"1 reading without values isn't included", and the export has one row per reading with
`has_photo` (spec US4).

### Tests for User Story 4 (write first, see them fail)

- [X] T061 [P] [US4] Extend `app/src/test/java/dev/bplog/app/domain/ReadingStatsTest.kt` with the `summarize` cases in contracts/domain-api.md (data-model.md ReadingSummary.excludedCount, ReadingSummary.count)
- [X] T062 [P] [US4] Extend `app/src/test/java/dev/bplog/app/domain/CsvFormatterTest.kt` with the v3 `format` cases in contracts/domain-api.md and guarantees 4–5 in contracts/csv-export.md. Update the header and existing expected rows to v3
- [X] T063 [P] [US4] Extend `app/src/test/java/dev/bplog/app/ui/summary/SummaryViewModelTest.kt`: chart points only for complete readings; the excluded-count text; the "No readings with values in this period" state when only incomplete readings exist
- [X] T064 [US4] Extend `app/src/androidTest/java/dev/bplog/app/ui/SummaryFlowTest.kt` (120/80, 140/90 plus one photo-only reading → 130/85 and the excluded line) and `app/src/androidTest/java/dev/bplog/app/ui/ExportFlowTest.kt` (the saved file's header ends with `,has_photo`, and the photo row has empty values and `yes`)

### Implementation for User Story 4

- [X] T065 [US4] Add `excludedCount` to `app/src/main/java/dev/bplog/app/domain/model/ReadingSummary.kt`, and finish `app/src/main/java/dev/bplog/app/domain/ReadingStats.kt` per data-model.md ReadingSummary (P7)
- [X] T066 [US4] Finish `app/src/main/java/dev/bplog/app/domain/CsvFormatter.kt` for contract v3: the `has_photo` column last, and KDoc pointing to `specs/002-reading-photo/contracts/csv-export.md` (P12)
- [X] T067 [US4] Update `app/src/main/java/dev/bplog/app/ui/summary/SummaryViewModel.kt` and `SummaryScreen.kt`: the excluded line as a plural resource "%d reading(s) without values aren't included", the new empty state, and the chart's text description counting complete readings only (contracts/ui-navigation.md "Summary")
- [X] T068 [P] [US4] Add a pointer to the v3 contract at the top of `specs/001-bp-reading-log/contracts/csv-export.md` ("Superseded by version 3 in specs/002-reading-photo/contracts/csv-export.md")
- [X] T069 [US4] Run the US4 tests (T061–T064) and quickstart.md "US4" by hand, including reading the exported file back

**Checkpoint**: All four stories work on their own and together.

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: Privacy, accessibility, performance and release checks, and documentation.

- [X] T070 [P] Update `app/src/androidTest/java/dev/bplog/app/PermissionsTest.kt`: the merged manifest has `CAMERA` and still no `INTERNET`, and the camera `uses-feature` is not required
- [X] T071 [P] Extend `app/src/androidTest/java/dev/bplog/app/ui/FontScaleAndThemeTest.kt` with the edit form with a photo, the photo viewer and `CapturePhotoScreen` (placeholder viewfinder) at 200% in light and dark: no clipped text, all controls reachable
- [X] T072 [P] Extend "Seed 10,000 readings" in `app/src/debug/java/dev/bplog/app/debug/DebugTools.kt` so 1,000 of them have photos (small generated images), and `app/src/androidTest/java/dev/bplog/app/PerformanceTest.kt` to the same mix: History and Summary within 1 s (SC-005)
- [X] T073 Accessibility pass over `ui/camera/`, `ui/components/PhotoViewerDialog.kt`, `ui/entry/EditReadingScreen.kt` and the history rows: TalkBack labels and order, 48dp targets, text next to every icon (FR-021, Constitution IV)
- [X] T074 [P] Update `README.md`: photo readings in the feature list; Privacy now covers the camera permission asked on first use, photos kept in private storage, not in the gallery, no location data, and excluded from cloud backup; the CSV `has_photo` column
- [X] T075 Build a signed release with a throwaway local key (deleted afterwards). On the emulator: the camera, Photo Picker, viewer and migration from a 001 build all work after R8, with no crashes in logcat. Add keep rules to `app/proguard-rules.pro` only if needed
- [X] T076 Run `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug :app:assembleRelease` and fix until everything passes
- [X] T077 Run every check and scenario in [quickstart.md](./quickstart.md) and record the results in `specs/002-reading-photo/checklists/validation.md` (same format as 001's validation record), listing what couldn't be checked (e.g. SC-003 with a real monitor on a physical phone)

---

## Implementation Notes (MVP: Setup, Foundational, US1, 2026-11-30)

- **Versions** (T001): CameraX 1.7.0 (`camera-core`, `camera-camera2`, `camera-lifecycle`,
  `camera-compose`) and ExifInterface 1.4.2, the latest stable versions on Google Maven at
  this date. Built with AGP 9.5.3, from the uncommitted change in `gradle/libs.versions.toml`.
- **Test results**: 171 unit tests (135 from 001 + 36 new) and 71 instrumented tests (57 + 14)
  pass on the Pixel_10 emulator (API 37.2, virtual back camera). Lint: 0 errors. 2 warnings: a
  newer Gradle version, and a `UsableSpace` hint in `PhotoProcessor` (it only chooses the
  "storage full" message).
- **Bugs found by the tests**:
  - `BitmapFactory.decodeStream` with `inJustDecodeBounds` always returns null, and the first
    `PhotoProcessor` version treated that as "unreadable". Fixed and covered by
    `PhotoProcessorTest`.
  - CameraX `bindToLifecycle`/`unbind` must run on the main thread. They now run in
    `withContext(Dispatchers.Main)`, with `NonCancellable` for unbinding.
  - Coming back from the camera re-ran the form's auto-focus, so the keyboard covered the
    photo and Back only closed the keyboard. Auto-focus now happens only the first time the
    form opens (`rememberSaveable` flag).
  - Opening a stored reading without values would have shown "null" in the fields
    (`Int?.toString()`). Fixed with `?.toString().orEmpty()`.
- **Test helper**: `successOrFail()` in `androidTest/.../photo/TestImages.kt` names the
  `PhotoError` when a photo call fails, which `assertIs` would hide.
- **Manual check on the emulator** (T042, quickstart "US1"):
  - On a fresh install, the camera permission prompt appeared on the first **Take photo**,
    not before.
  - The in-app camera showed the virtual scene with the hint. Taking the picture returned to
    the form with the photo upright and no keyboard over it.
  - **Save** → History showed "Values not entered" and "Photo".
  - The stored file was 102 KB, 960×1280 (the emulator camera's resolution), with no EXIF
    segment and no GPS data. `cache/camera/` was empty, and the media store had no images.
  - Opening the reading again showed the photo and empty fields.
- **Not yet done**:
  - Photo viewer and zoom (US2), Choose image / Remove / delete cleanup (US3), and summary and
    export v3 (US4).
  - `CsvFormatter` already writes empty cells and no category for incomplete readings (needed
    to compile), but the `has_photo` column and contract v3 come in US4.
  - `ReadingStats` already skips incomplete readings, but `excludedCount` comes in US4.

## Implementation Notes (US2, 2026-11-30)

- **Test results**: 174 unit tests and 77 instrumented tests pass on the Pixel_10 emulator.
  Lint: 0 errors.
- **Viewer** (`ui/components/PhotoViewerDialog.kt`):
  - A full-screen `Dialog` that decodes the photo at up to 2048 px.
  - Pinch zoom is 1×–6×, double-tap switches between 1× and 3×, and the pan is clamped so the
    image always covers the screen.
  - 56dp **Zoom in** and **Zoom out** buttons, and a **Close photo** button.
  - The zoom level is exposed as a state description ("Zoom 2×") for screen readers and tests.
- **Form**: the preview opens the viewer, with the click label "Enlarge photo".
  `PhotoReadingFlowTest` now skips only its camera tests when there is no camera, so the US2
  flow test runs on any device.
- **Debug seeding**: "Seed sample data" also adds 3 photo-only readings and 2 typed readings
  with a photo. The images are drawn at run time (SYS/DIA/PUL digits) and stored through the
  real `PhotoStore`. `AppContainer.cacheDir` was added for the temporary source images.
- **Manual check** (T050, quickstart "US2"):
  - Seeded the sample data, opened a photo-only reading and tapped the preview: the viewer
    showed the display.
  - Two taps on **Zoom in** gave a sharp 3× view of the digits.
  - Back closed the viewer and kept the form. Typed 138/87 → Save → the row shows
    "138/87 mmHg", "High normal" and "Photo", with the time unchanged.
- **Known behaviour, unchanged from 001**: opening a stored reading focuses **Systolic**,
  because the reading loads after the first frame. For filling in values from a photo this is
  convenient.

## Implementation Notes (US3, 2026-11-30)

- **Test results**: 192 unit tests and 83 instrumented tests. All pass, but
  `PerformanceTest` failed once inside the full run: Summary took 2,755 ms while the machine's
  load average was about 8. Run on its own it passed twice (Summary 601 and 655 ms, History
  651 and 571 ms), so this is emulator load, not a slowdown. Lint: 0 errors.
- **Undo is now per reading**:
  - `HistoryEvent.ReadingDeleted(id)`, `HistoryAction.OnUndoClick(id)` and `OnUndoTimeout(id)`
    replace the single "last deleted" slot.
  - Before, a second delete while the first Undo snackbar was still queued made the first
    snackbar's timeout clear the second delete's Undo. With photos, that would also have
    deleted the wrong file.
  - `overlappingDeletesEachKeepTheirOwnUndo` covers this.
- **Form**:
  - The `timeChangedByUser` flag is saved in `SavedStateHandle`.
  - A chosen image's EXIF time is applied only to a new reading whose time the user hasn't
    picked, with the snackbar "Time set from the photo".
  - Save is disabled while an image is being stored.
  - **Remove photo** deletes a draft at once; a stored photo is deleted only after saving.
- **Picker test**: espresso-intents answers `MediaStore.ACTION_PICK_IMAGES`, the AndroidX
  backport action and `ACTION_OPEN_DOCUMENT` with a generated image dated yesterday at 08:15.
- **Manual check** (T060, quickstart "US3"):
  - Pushed a generated monitor photo (EXIF: model, capture date yesterday at 07:40, GPS) into
    the emulator gallery.
  - **Choose image** opened the system Photo Picker with no permission prompt. This picker
    version asks for **Done** even for one image.
  - The form showed the photo, the time changed to yesterday 7:40 AM, and "Time set from the
    photo" appeared. **Remove photo** was offered.
  - Saved. The stored copy had 0 EXIF tags (the source had 3: model, date, GPS), and the
    gallery still held only the pushed image.
  - `CAMERA` stayed not granted and was never asked for.
  - Afterwards the test image was removed from the emulator gallery and the app data cleared.

## Implementation Notes (US4, 2026-11-30)

- **Test results**: 205 unit tests and 85 instrumented tests pass. `PerformanceTest`:
  Summary 871 ms, History 566 ms. Lint: 0 errors.
- **Export format change (constitution call-out)**: CSV contract version 3 is implemented.
  `has_photo` (`yes`/`no`) is the last column; value and category cells are empty when
  missing; columns 1–9 keep their positions. The 001 contract file now points to v3.
  `CsvFormatterTest.onlyTheNoteColumnIsEverPrefixed` assumed the note was the last column, so
  it now checks every column except the note.
- **Summary**:
  - `ReadingSummary.excludedCount` counts readings in the period without both values.
  - `SummaryState.excludedMessage` shows as "n reading(s) without values aren't included"
    under the averages.
  - With only photo readings in the period, the summary says "No readings with values in
    this period." plus that line.
- **Emulator**: the emulator was shut down from outside during this phase. It was restarted
  headless with the virtual camera and the suite ran on it.
- **Manual check** (T069, quickstart "US4"): with seeded sample data, the 30-day Summary
  showed "Based on 11 readings", "3 readings without values aren't included", and a chart of
  the 11 complete readings only. The saved CSV is covered by
  `ExportFlowTest.photoReadingsAreExportedWithEmptyValuesAndHasPhoto` (reads the saved file
  back).

## Implementation Notes (Polish, 2026-11-30)

- **Final test results**: 205 unit tests and 95 instrumented tests pass, none skipped. Lint: 0
  errors. Full record: [checklists/validation.md](./checklists/validation.md).
- **T070**: `PermissionsTest` was already updated during the MVP (CAMERA expected; the camera
  `uses-feature` is checked to be optional).
- **T071**: `FontScaleAndThemeTest` adds 5 screens: the form with a photo, the History photo
  rows, the viewer, the camera screen and the summary line. That is 11 screens × light/dark.
- **T072**: debug "Seed 10,000 readings (1,000 with photos)". Every 10th reading gets its own
  small photo through the real `PhotoStore`, and half of those have no values.
  `PerformanceTest` uses the same mix: Summary 584 ms, History 738 ms.
- **T073**: the code review found every photo control labelled and at least 48dp, with text
  next to every icon, so no code changes were needed. A TalkBack walk-through on a device is
  still open.
- **T074**: README covers photo readings, camera and photo privacy, the CSV `has_photo` column
  and the debug seeding.
- **T075**:
  - Built a signed release with a throwaway key (deleted afterwards): 2.8 MB.
  - R8 smoke test on the emulator: camera, viewer, save, History and Summary worked, with 0
    crashes. No keep rules were needed; CameraX ships its own.
  - Upgrade path: built commit 8a34500 (feature 001) in a temporary worktree and added a
    reading. Installing this build over it left the reading unchanged.
- **Open**:
  - Real-monitor legibility on a physical phone (SC-003) and real photo sizes.
  - Cloud backup inspection, TalkBack, and API 26.
  - `versionCode`/`versionName` are unchanged (1 / 0.1.0); bump them before publishing.

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependencies.
- **Foundational (Phase 2)**: depends on Setup. Blocks all user stories.
- **User stories (Phases 3–6)**: depend on Foundational. They are built in priority order
  (P1 → P4), one developer.
- **Polish (Phase 7)**: depends on the stories it covers. T072 and T075–T077 need all of them.

### User Story Dependencies

- **US1 (P1)**: only Foundational.
- **US2 (P2)**: only Foundational for its logic. Its flow test (T045) seeds a photo reading
  directly, so it doesn't need US1's camera. It reuses US1's photo preview from T040.
- **US3 (P3)**: only Foundational for its logic. It reuses the photo section from T040 and
  adds **Choose image** and **Remove photo** to it.
- **US4 (P4)**: only Foundational. Its tests seed photo readings directly.

### Within Each Phase

- Tests are written first and must fail before the implementation.
- Domain before data, data before ViewModel, ViewModel before Screen.
- `EditReadingViewModel.kt` and `EditReadingScreen.kt` are changed in US1, US2 and US3, so
  those tasks run in order, never in parallel.

### Parallel Opportunities

- Setup: T003 alongside T001–T002.
- Foundational tests: T005–T014 are all in different files.
- Foundational implementation: T015, T018, T019, T027, T028 and T029 run in parallel. T016
  → T017 → T020 → T021 → T022 → T023 → T024 → T025 → T026 run in order.
- In each story, the [P] test tasks run together, and so do the string and debug tasks.
- Polish: T070, T071, T072 and T074 run in parallel.

---

## Parallel Example: Foundational tests

```bash
Task: "Write PhotoRefTest in app/src/test/java/dev/bplog/app/domain/PhotoRefTest.kt"
Task: "Write ReadingTest in app/src/test/java/dev/bplog/app/domain/ReadingTest.kt"
Task: "Extend ReadingValidatorTest for photo rules"
Task: "Write PhotoSizingTest"
Task: "Extend MigrationTest for 1 → 2"
Task: "Write PhotoProcessorTest and FilePhotoStoreTest using TestImages"
```

## Parallel Example: User Story 1

```bash
Task: "Write CapturePhotoViewModelTest"
Task: "Write EditReadingViewModelPhotoTest"
Task: "Extend HistoryViewModelTest for photo-only rows"
Task: "Add US1 strings to strings.xml"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Phase 1 Setup, then Phase 2 Foundational. The database is on v2 and the migration is
   tested.
2. Phase 3, US1: take a photo and save. History shows it.
3. **Stop and validate** with quickstart.md "US1" and the privacy checks 1–3.

### Incremental Delivery

1. Setup + Foundational → nothing visible changes, and existing data is safe.
2. + US1 → photo-only readings (MVP).
3. + US2 → fill in values from the photo with zoom.
4. + US3 → choose existing images, replace and remove photos, file cleanup on delete.
5. + US4 → the summary and export handle incomplete readings (contract v3).
6. Polish → validation record, README, release check.

Each step keeps all earlier stories and every 001 test passing.

---

## Notes

- The constitution requires three changes to be called out in the commit or PR description:
  the **schema** (v1 → v2), the **validation rules** (photo makes values optional) and the
  **export format** (CSV v3). plan.md "Constitution Check" lists them.
- Never use `!!` on `systolic`/`diastolic`. Use `hasValues` or `category`.
- Commit after each phase checkpoint.
