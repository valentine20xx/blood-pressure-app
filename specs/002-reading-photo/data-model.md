# Data Model: Photo of the Monitor Display

**Feature**: [spec.md](./spec.md) | **Research**: [research.md](./research.md) | **Date**: 2026-11-30

Changes to [001 data-model.md](../001-bp-reading-log/data-model.md). Anything not mentioned
here is unchanged. Database `bplog.db` goes from schema **version 1 to 2** (research P5).

## Reading (changed)

Table `readings`. Changed and new fields only:

| Field | Type | Null | Before | Notes |
|-------|------|------|--------|-------|
| `systolic` | Int | **yes** | not null | mmHg, 60–260. Null only when `photoFileName` is set |
| `diastolic` | Int | **yes** | not null | mmHg, 30–160. Null only when `photoFileName` is set |
| `photoFileName` | String | yes | new | `<uuid>.jpg` in `filesDir/photos/` (P4); null = no photo |

**Invariant**: `photoFileName != null` OR (`systolic != null` AND `diastolic != null`). The
validator enforces it, and the database doesn't (Room has no CHECK constraints).

**Derived, not stored**:

- `hasValues` = `systolic != null && diastolic != null`.
- `category` = `EshClassifier.classify(systolic, diastolic)` when `hasValues`, else none.

### Validation rules (replaces the 001 table)

Blank means the field is empty after trimming. A value that isn't a whole number counts as
entered and invalid.

| Rule | Error | Change |
|------|-------|--------|
| `systolic` blank and no photo | `SystolicRequired` | only without photo |
| `systolic` entered and not a whole number, or < 60, or > 260 | `SystolicOutOfRange(60, 260)` | non-numbers were `SystolicRequired` before; with a photo a blank is fine but junk is not |
| `diastolic` blank and no photo | `DiastolicRequired` | only without photo |
| `diastolic` entered and not a whole number, or < 30, or > 160 | `DiastolicOutOfRange(30, 160)` | as for systolic |
| both entered and in range, and `systolic` ≤ `diastolic` | `SystolicNotAboveDiastolic` | — |
| `pulse` entered and not 30–220 | `PulseOutOfRange(30, 220)` | — |
| `measuredAt` > now + 60 s | `MeasuredInFuture` | — |
| `note` longer than 500 characters | `NoteTooLong(500)` | — |

Without a photo, a non-number keeps its 001 error, `SystolicRequired` or `DiastolicRequired`,
so existing behaviour and tests stay the same. With a photo it is reported as out of range,
because "required" would be wrong there.

**Photo removal** (`canRemovePhoto`): allowed only when systolic and diastolic are both
non-blank. Otherwise the form shows "Enter systolic and diastolic before removing the
photo" (FR-008). Range errors are still caught on save.

### Lifecycle (additions)

```text
form: no photo --take/choose--> draft photo (file written, name in SavedStateHandle)
draft photo --take/choose again--> new draft (previous draft file deleted)
draft photo --remove (canRemovePhoto)--> no photo (draft file deleted if not the saved one)
form --save--> Stored with photoFileName; a replaced or removed old file is deleted after commit
form --leave without saving--> draft file deleted; the stored reading keeps its old photo
Stored --delete--> Removed (file kept) --undo--> Stored (same row, same file)
Removed --snackbar ends without undo--> file deleted
Any --delete all data--> filesDir/photos/ deleted
app start --> files in photos/ that no reading references and are older than 24 h deleted
```

## Reading photo (new, file only)

| Property | Value |
|----------|-------|
| Location | `filesDir/photos/<uuid>.jpg`. The name matches `^[0-9a-f-]{36}\.jpg$` |
| Format | JPEG, quality 85, longest edge ≤ 2048 px, upright pixels, **no EXIF** (P3) |
| Owner | Exactly one reading, through `readings.photoFileName` |
| Backup | Cloud backup: excluded. Device transfer: included (P4) |

## Domain value types

### ReadingInput (changed)

Gains `hasPhoto: Boolean`. The form sets it from its draft or stored photo.

### ReadingSummary (changed)

| Field | Change |
|-------|--------|
| `count` | Complete readings in the period (both values) |
| `excludedCount` | **New**: readings in the period without both values |
| averages, min/max, `categoryCounts` | Computed from complete readings only |
| `enoughForTrend` | `count >= 2` (complete readings) |

`ReadingSummary.EMPTY` has `excludedCount = 0`. When the period has only incomplete
readings, `count = 0`, the averages are null and `excludedCount > 0`.

### PhotoError (new)

| Error | When | User message |
|-------|------|--------------|
| `Unreadable` | The input can't be decoded as an image | "This file can't be used as a photo." |
| `DiskFull` | Writing the JPEG fails for lack of space | "Not enough storage to save the photo." |
| `CameraUnavailable` | No camera, or the camera failed to open | "The camera isn't available. You can choose an image instead." |
| `Unknown` | Anything else | "The photo couldn't be saved." |

## Export row (changed)

See [contracts/csv-export.md](./contracts/csv-export.md), version 3: empty `systolic_mmhg`,
`diastolic_mmhg` and `category` when missing, and a new last column `has_photo`.

## Delete all data (changed)

In addition to 001: after the tables are cleared, delete `filesDir/photos/` recursively and
the camera's temporary capture file in `cacheDir`.
