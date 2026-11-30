# Contract: Screens and Navigation (changes)

**Requirements**: FR-001 to FR-004, FR-008, FR-010, FR-012, FR-014, FR-018, FR-021 | **Research**: P1, P2, P10, P11

Changes to [001 ui-navigation.md](../../001-bp-reading-log/contracts/ui-navigation.md).

## New route

| Route | Screen | Arguments | Reached from | Returns |
|-------|--------|-----------|--------------|---------|
| `CapturePhotoRoute` | Full-screen camera: viewfinder, shutter, close | — | **Take photo / Retake** on the edit form | The stored photo's file name, through the previous entry's `SavedStateHandle` key `captured_photo`; nothing if closed |

The camera screen shows a short hint ("Fit the monitor's display in the frame"), a shutter
button labelled "Take photo" for screen readers, and a close button. While the photo is
processed, a progress indicator is shown and the shutter is disabled. On success it goes back
at once; there is no review step. On failure it shows the error (data-model `PhotoError`) and
stays open.

## Edit form (changed)

A **Photo** section at the top of the form:

| State | Shows |
|-------|-------|
| No photo | Buttons **Take photo** (hidden without a camera) and **Choose image** |
| Photo | Preview (about 200 dp high, aspect ratio kept, tap → viewer), buttons **Retake**, **Choose image**, **Remove photo** |
| Processing | Progress indicator in the preview area; Save disabled |

- With a photo, the field labels lose their "required" hint. A line under the photo says
  "With a photo, all fields are optional".
- **Remove photo** when `canRemovePhoto` is false shows "Enter systolic and diastolic before
  removing the photo" and keeps the photo (FR-008).
- When a new reading gets a chosen image, the date and time update to the image's capture
  time (P8), unless the user already changed them. A snackbar says "Time set from the photo".
- A new reading opened from History or a reminder still focuses **Systolic** with the
  keyboard up. Tapping **Take photo** closes the keyboard.

**Fast photo entry (FR-003)**: History **Add reading** (1) → **Take photo** (2) → the
camera's shutter (not counted, like typing) → back on the form with the photo → **Save** (3).
On the very first use, the camera permission prompt appears once between steps 2 and 3.

## Photo viewer

A full-screen dialog over the form:
- Pinch to zoom (1×–6×), double-tap toggles 1× and 3×, and drag pans when zoomed.
- **Zoom in**, **Zoom out** and **Close** buttons, each 48 dp with labels (FR-021).
- Screen reader description: "Photo of the monitor display, taken {date time}".
- Back closes the viewer and keeps the form.

## History (changed)

| Reading | Values area | Category | Extra |
|---------|-------------|----------|-------|
| Both values | `128/82` as before | Chip as before | Camera icon + "Photo" if it has one |
| Systolic only, photo | `128/–` | none | Camera icon + "Photo", text "Values not entered" |
| No values, photo | "Values not entered" | none | Camera icon + "Photo" |

Screen readers announce, for example, "21:10, values not entered, has photo".

## Summary (changed)

When `excludedCount > 0`, a line under the averages reads "{n} reading(s) without values
aren't included" (plural resource). With 0 complete readings and some excluded, the empty
state reads "No readings with values in this period" and shows that line too.

## Permissions UI (additions)

- `CAMERA` is requested only when **Take photo** is tapped and not yet granted. It is never
  requested at launch, and never for **Choose image**.
- If permission is denied, a message on the form says "Camera access is off. You can choose an
  image instead or allow the camera in settings", with **Open settings**. **Choose image**
  keeps working.
- Choosing an image needs no permission (Photo Picker, P2).
