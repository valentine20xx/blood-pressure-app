# Quickstart & Validation Guide: Photo of the Monitor Display

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)

Build and check commands, prerequisites and `JAVA_HOME` are the same as in
[001 quickstart.md](../001-bp-reading-log/quickstart.md). This guide lists only what this
feature adds. Formats and rules are in [data-model.md](./data-model.md) and
[contracts/](./contracts/).

## Prerequisites (additions)

- An emulator with a virtual back camera (default for the Pixel AVDs; in the AVD settings,
  **Back camera: VirtualScene** or **Emulated**). For SC-003, a physical phone and a real
  blood pressure monitor are needed.
- A few images in the emulator's gallery, for example pushed with
  `adb push some.jpg /sdcard/Pictures/` and then opened in the Photos app so the media store
  indexes them.

## Automated checks

```bash
./gradlew :app:testDebugUnitTest
```

Expected: all pass, including every case in [contracts/domain-api.md](./contracts/domain-api.md).

```bash
./gradlew :app:connectedDebugAndroidTest
```

Expected: all pass, including `MigrationTest` (v1 → v2, every v1 field unchanged), the photo
processing test (upright, ≤ 2048 px, no EXIF), and the photo UI flows.

```bash
./gradlew :app:lintDebug :app:assembleRelease
```

Expected: no lint errors, and a release build.

## Privacy checks (Constitution I, SC-006, SC-007)

1. `aapt2 dump permissions app/build/outputs/apk/release/app-release.apk`: the 001 list plus
   `CAMERA`, and still no `INTERNET`.
2. Take, choose, view and replace photos. Then open the device's Photos/Gallery app:
   nothing new from BP Log appears. `adb shell content query --uri
   content://media/external/images/media --projection _display_name` shows no new
   `<uuid>.jpg`.
3. `adb shell run-as dev.bplog.app ls files/photos` lists one file per stored photo reading.
4. Pull one stored photo with `adb shell run-as dev.bplog.app cat files/photos/<name>.jpg >
   p.jpg`, then check with `exiftool p.jpg` (or `identify -verbose`): no GPS, make, model or
   date tags. The longest edge is at most 2048 px.
5. `dumpsys netstats detail` during the session: no traffic for the app's UID.
6. About → **Delete all data** → `run-as … ls files/photos` is empty or missing.

## Manual scenarios

### US1: Save a reading as a photo

1. History → **Add reading** → **Take photo**: the camera permission prompt appears now, not
   earlier. Allow it.
2. Point at a display and tap the shutter: the form is back with the preview. Tap **Save**:
   History shows the reading with "Values not entered" and the camera icon. Count the
   interactions: Add reading, Take photo, Save.
3. Add another photo reading, type only systolic 128, and save: the row shows `128/–` with no
   category.
4. Photo plus systolic 300: the range error appears and the form keeps the photo.
5. No photo and empty diastolic: "Diastolic is required", as before.
6. Open the camera and close it without a photo: the form is unchanged.
7. Deny the camera permission: the message with **Open settings** appears, and **Choose
   image** still works.

### US2: Fill in values later

1. Open a photo-only reading → tap the preview: the viewer opens. Pinch zoom, double-tap, and
   the zoom buttons all work. Close it.
2. Type 135/86 and save: the row shows 135/86 with "High normal" and the camera icon. The time
   is unchanged.

### US3: Manage the photo

1. Edit a typed reading → **Choose image** → pick a gallery image → save: the photo is added
   and the values and time are unchanged.
2. New reading → **Choose image** with an image taken yesterday: the time is set to the
   image's capture time, and "Time set from the photo" appears.
3. **Retake** on a reading with a photo → save: `run-as … ls files/photos` still has one file
   for that reading (the old one is gone).
4. Reading with photo and values → **Remove photo** → save: the camera icon is gone and the
   file is deleted.
5. Photo-only reading → **Remove photo**: blocked with "Enter systolic and diastolic before
   removing the photo".
6. Delete a photo reading → **Undo**: it returns with its photo. Delete again and let the
   snackbar time out: the file is gone.

### US4: Summary and export

1. Enter 120/80, 140/90 and one photo-only reading today → Summary, 7 days: 130/85 and "1
   reading without values isn't included". The chart has 2 points.
2. Export today → the CSV matches [contracts/csv-export.md](./contracts/csv-export.md) v3: an
   empty systolic, diastolic and category for the photo reading, and `has_photo` `yes`/`no`.
   No image is attached.

### Edge cases

1. With the camera open (or the Photo Picker open), run `adb shell am kill dev.bplog.app`
   from another shell after sending the app to the background (Home), then reopen: the
   form and any draft photo are restored.
2. Choose a non-image file through the document picker fallback (API ≤ 29): "This file can't
   be used as a photo."
3. Choose a 50 MP image (e.g. 8000×6000): it is stored at 2048×1536 with no crash.
4. A photo taken in portrait shows upright in the preview, the viewer and the pulled file.
5. Update from the committed 001 build with readings → install this build: every reading is
   unchanged (also covered by `MigrationTest`).

### Accessibility

1. TalkBack: the preview reads "Photo of the monitor display, taken …". History rows read
   "values not entered, has photo". The zoom buttons are reachable.
2. 200% font and dark theme: the form's photo section, the camera screen and the viewer have
   no clipped text.

### Performance (SC-005)

1. Debug "Seed 10,000 readings" (which adds photo readings, see research testing notes) →
   History and Summary each open within 1 second.
2. Taking a photo → back on the form with the preview within 2 seconds on the emulator.
