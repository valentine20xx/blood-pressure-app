# Research: Photo of the Monitor Display

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Date**: 2026-11-30

Decisions are numbered P1–P12 so they don't clash with feature 001's R1–R18, which still
apply unless a decision here replaces one.

## P1. Taking the photo: in-app camera (CameraX)

- **Decision**: A full-screen in-app camera screen built with Jetpack CameraX (`camera-core`,
  `camera-camera2`, `camera-lifecycle`, `camera-compose` for the viewfinder). The app
  declares `CAMERA` and asks for it only when the user first taps **Take photo**. The camera
  writes to a temporary file in the app's cache, which then goes through P3.
- **Rationale**:
  - **Privacy (FR-016, SC-006)**: the photo never passes through another app, so no camera
    app can also save a copy to the gallery, which some phone makers' camera apps do.
  - **Process death (FR-004)**: the camera runs inside the app, so Android doesn't kill the
    app in the background while the camera is open. The common "photo lost after returning
    from the camera" failure doesn't happen.
  - **Fast entry (FR-003)**: shutter → straight back to the form with the photo, with no
    extra "OK / Retry" screen from a camera app.
  - CameraX is Jetpack, so Constitution V needs no Complexity Tracking entry.
- **Alternatives considered**:
  - System camera through `ActivityResultContracts.TakePicture()`: needs no `CAMERA`
    permission and less code, but can't guarantee the photo stays out of the gallery, and
    the app is often killed while the camera app is open. Rejected because of Principle I
    (non-negotiable) and FR-004.
  - Camera2 directly: much more code than CameraX for the same result.
- **No camera**: `<uses-feature android:name="android.hardware.camera.any"
  android:required="false"/>` keeps the app installable without a camera. Without one, the
  **Take photo** button is hidden and **Choose image** stays.

## P2. Choosing an existing image: Photo Picker

- **Decision**: `ActivityResultContracts.PickVisualMedia(ImageOnly)`. On Android 11+ this is
  the system Photo Picker. On older versions AndroidX falls back to the document picker.
- **Rationale**: FR-018: the user picks one image, and the app gets read access to only that
  image. It needs no `READ_MEDIA_IMAGES` or storage permission. The launcher's result is
  delivered again after the app is recreated, and the form draft lives in `SavedStateHandle`
  (001), so process death while the picker is open loses nothing.
- **Alternatives considered**: `READ_MEDIA_IMAGES` with a custom gallery (asks for the whole
  library, which FR-018 forbids).

## P3. One pipeline for stored photos: decode, upright, scale, re-encode

- **Decision**: Every photo, taken or chosen, goes through the same `PhotoProcessor` before it
  is kept:
  1. Read width, height and EXIF orientation (AndroidX `exifinterface`).
  2. Decode with `BitmapFactory` and an `inSampleSize` so memory stays bounded, even for
     50 MP images.
  3. Rotate or mirror upright, and scale so the longest edge is at most **2048 px**.
  4. Write a new JPEG at **quality 85** to `filesDir/photos/<uuid>.jpg`.
- **Rationale**:
  - **No metadata (FR-017)**: a freshly encoded JPEG from `Bitmap.compress` has no EXIF, so
    location, device model and serial numbers are gone, whatever the source had.
  - **Upright (edge case)**: the orientation is applied to the pixels rather than stored as
    a flag.
  - **Size and legibility (SC-003, SC-004)**: 2048 px keeps 7-segment digits sharp when
    zoomed, and a JPEG at quality 85 is typically 0.3–0.8 MB.
  - Unreadable or non-image input fails decoding and becomes `PhotoError.Unreadable`.
- **Pure parts**: the sample-size and target-size arithmetic is pure Kotlin
  (`PhotoSizing`), tested first on the JVM.
- **Alternatives considered**:
  - Keeping originals: 3–15 MB each, location data included. Rejected because of SC-004 and
    FR-017.
  - WebP: smaller, but encoding is slower on old devices, and JPEG is universally viewable.
  - `ImageDecoder`: only on API 28+, so it can't serve minSdk 26 alone.

## P4. Where photos live, and backup

- **Decision**: `filesDir/photos/`, one file per reading, named `<random UUID>.jpg`. The
  database stores only the file name. Backup rules add the `file` domain path `photos/`:
  - `data_extraction_rules.xml`: excluded from `cloud-backup`, included in
    `device-transfer`.
  - `backup_rules.xml` (Android 8–11): excluded.
- **Rationale**: App-private storage that other apps and the gallery can't see (FR-016,
  Principle I). The backup rules match the constitution's 1.1.0 rule and how readings are
  backed up (001 R15). Storing only the name keeps the database valid after a device
  transfer, because the absolute path can differ. A random name shows nothing about the
  reading.
- **Alternatives considered**:
  - `noBackupFilesDir`: would also block device transfer, so photos would be lost on a new
    phone while their readings move.
  - Photos as database BLOBs: makes the database large, slows every query and hits
    `CursorWindow` limits.
  - `MediaStore`: shared storage, forbidden by FR-016.
- **Safety**: a file name read from the database must match `^[0-9a-f-]{36}\.jpg$` before it
  is turned into a path, so a bad value can't point outside `photos/`.

## P5. Data model change and migration (schema v1 → v2)

- **Decision**: In `readings`, `systolic` and `diastolic` become nullable, and a nullable
  `photoFileName TEXT` column is added. Room `@AutoMigration(from = 1, to = 2)` handles this:
  SQLite can't change a column's nullability in place, so Room recreates the table and copies
  the rows. Schema `2.json` is exported. `MigrationTest` creates a v1 database with readings,
  migrates it, and checks every row field by field (FR-020, SC-008).
- **Rationale**: This is the smallest change. A reading has at most one photo, so there's no
  separate table, and Constitution II requires a tested migration.
- **Alternatives considered**:
  - A separate `reading_photos` table: joins and cascading deletes for a strict 1:1
    relationship (YAGNI).
  - A hand-written `Migration`: fine if the generated recreate SQL turns out wrong. The test
    catches either case.

## P6. Required fields and validation

- **Decision**: `ReadingInput` gains `hasPhoto: Boolean`. `ReadingValidator.validate` drops
  `SystolicRequired` and `DiastolicRequired` when `hasPhoto` is true and the field is blank.
  Range checks apply to every value that is entered. `SystolicNotAboveDiastolic` applies only
  when both are entered. A new pure function `ReadingValidator.canRemovePhoto(input)` returns
  false unless both systolic and diastolic are filled in. The form uses it to block removal
  with a message (FR-008).
- **Rationale**: All errors are still reported together, as 001 requires, and the existing
  tests stay valid for readings without a photo (FR-006). Text in a field that isn't a whole
  number is still an error even with a photo. A blank field means "not entered"; anything
  else must be a valid number.
- **Alternatives considered**: a separate "photo reading" type with its own validator. It
  would duplicate the range rules and split the history into two kinds of row.

## P7. Category, summary and chart with missing values

- **Decision**:
  - `Reading.category` is derived only when both values are present: `EshClassifier.classify`
    is unchanged, and callers skip incomplete readings.
  - `ReadingStats.summarize` uses only complete readings and adds `excludedCount` (readings
    in the period without both values). `enoughForTrend` counts complete readings only.
  - The chart gets only complete readings.
  - The Summary screen shows a plural string such as "1 reading without values isn't
    included" when `excludedCount > 0`.
- **Rationale**: FR-013 and FR-014, and Constitution II as amended: never estimate, and say
  what was left out.
- **Alternatives considered**: a systolic-only average from readings that have only systolic.
  It mixes different sets of readings in one "average x/y" line, which is misleading.

## P8. Default time for a chosen image

- **Decision**: For a new reading, after choosing an image, `MeasuredAtDefaults.fromImage(...)`
  (pure Kotlin) picks the time:
  1. EXIF `DateTimeOriginal`, with `OffsetTimeOriginal` when present.
  2. Without an offset, the local time is read in the device's current zone.
  3. Unknown, unparseable or more than 60 s in the future (the 001 R6 tolerance): now.

  The reading's zone stays the device's current zone. Only when the user didn't change the
  time themselves is it replaced. Editing an existing reading never changes its time.
- **Rationale**: FR-009. EXIF is read from the picked URI before P3 strips it. The Photo
  Picker removes location but keeps the dates.
- **Alternatives considered**: `MediaStore.DATE_TAKEN` (only for media-store items, needs a
  query, and is not available from the fallback document picker).

## P9. Photo lifecycle: drafts, replace, delete, undo, orphans

- **Decision**:
  - **New photo in the form**: P3 writes the processed file to `photos/` at once. The form
    keeps the name in `SavedStateHandle` as the draft photo. Leaving the form without saving
    deletes a draft photo that no saved reading uses.
  - **Replace or remove on edit**: the old file is deleted only after the reading is saved.
    Cancelling keeps the old photo and deletes the new draft.
  - **Delete reading**: the row is deleted at once (001 R11), and the file stays while
    **Undo** is offered. When the snackbar ends without Undo, the file is deleted. Undo
    re-inserts the same row, and its file is still there.
  - **Delete all data**: `DeviceDataWiper` also deletes `filesDir/photos/` (FR-019, SC-007).
  - **Orphan sweep**: at app start, a background job deletes files in `photos/` that no
    reading references and that are older than 24 hours. This covers crashes or process
    death between steps. The 24-hour margin protects a draft restored after process death.
- **Rationale**: Every path ends with exactly the files the stored readings reference, and
  no step can lose a photo the user still sees.
- **Alternatives considered**: a `pending/` folder with moves on save. It adds a state, and
  the sweep is still needed.

## P10. Showing photos: form preview, full-screen viewer, history icon

- **Decision**:
  - **Edit form**: a preview at the top (about 200 dp high, aspect ratio kept) with buttons
    **Take photo / Retake**, **Choose image** and **Remove photo**. Tapping the preview opens
    the viewer.
  - **Viewer**: a full-screen dialog with pinch zoom, double-tap zoom and pan, plus **Zoom
    in** and **Zoom out** buttons for people who can't pinch (FR-010, FR-021).
  - **Decoding**: a small `PhotoImage` composable decodes on `Dispatchers.IO` with an
    `inSampleSize` that fits the displayed size.
  - **History**: a camera icon with a text label ("Photo") on rows with a photo, and "Values
    not entered" in place of the numbers when values are missing. There are no thumbnails in
    the list.
- **Rationale**:
  - No image-loading library is needed (Constitution V).
  - History performance with 10,000 readings is unchanged (SC-005), because the list
    decodes no images.
  - An icon plus text meets FR-012 and the "not color alone" rule.
- **Alternatives considered**:
  - Coil: a third-party dependency that would need justification. One preview and one viewer
    at a time don't need its cache.
  - Thumbnails in the history list: they would need a decode cache or extra thumbnail files,
    and FR-012 only asks to show which readings have a photo.

## P11. Screens and navigation

- **Decision**:
  - **New route** `CapturePhotoRoute`: the camera screen. It returns the processed file name
    to the edit form through the previous back-stack entry's `SavedStateHandle` (the standard
    Navigation result pattern).
  - **Permission**: the `CAMERA` prompt is shown on the form, before navigating. If it was
    denied, the form shows a message with **Open settings**, and **Choose image** stays
    available.
  - **Fast path**: History **Add reading** (1) → **Take photo** (2) → the camera's shutter
    (not counted) → **Save** (3).
- **Rationale**: FR-003 and Constitution IV. The camera needs the whole screen, and a route
  gives it proper Back handling.
- **Alternatives considered**: the camera inside a dialog. It is awkward for Back handling,
  edge-to-edge layout and the camera lifecycle.

## P12. Export column and contract v3

- **Decision**:
  - A new last column, `has_photo`, with `yes` or `no`.
  - `systolic_mmhg`, `diastolic_mmhg` and `category` may now be empty.
  - Columns 1–9 keep their position, so existing spreadsheets and scripts still line up.
  - Contract version 3: [contracts/csv-export.md](./contracts/csv-export.md).
- **Rationale**: matches the clarification "mark only" (FR-015a). Appending the column
  changes the least for existing users of the file.
- **Alternatives considered**:
  - `true`/`false`: less readable for clinicians.
  - Putting the column next to `note`: it would still shift nothing, but readers expect new
    columns at the end.

## Testing notes

- **JVM (written first)**:
  - `ReadingValidator`: the new photo cases.
  - `canRemovePhoto`.
  - `ReadingStats`: `excludedCount`, and a trend with incomplete readings.
  - `CsvFormatter` v3.
  - `PhotoSizing`.
  - `MeasuredAtDefaults`.
  - ViewModel tests with a `FakePhotoStore`.
- **Instrumented**:
  - `MigrationTest` 1 → 2.
  - `PhotoProcessor`: an EXIF-rotated input with GPS tags comes out upright, at most 2048 px,
    with no EXIF. Test images are generated in the test with `Bitmap` and `ExifInterface`;
    no binary fixtures.
  - Compose flows with a test `PhotoStore` that "captures" a generated image of a monitor
    display.
  - One smoke test of the camera screen on the emulator's virtual camera, skipped with
    `assume` when there is no camera.
- **Debug seeding**: "Seed sample data" also adds a few photo readings, using a generated
  image of a display with digits, for manual and performance checks (SC-005).
