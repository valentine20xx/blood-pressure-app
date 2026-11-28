# Data Model: Blood Pressure Reading Log

**Feature**: [spec.md](./spec.md) | **Research**: [research.md](./research.md) | **Date**: 2026-11-28

Database: one Room database, `bplog.db`, schema version 1. Schemas are exported to
`app/schemas/` (research R4).

## Reading

One blood pressure measurement. Table `readings`.

| Field | Type | Null | Notes |
|-------|------|------|-------|
| `id` | Long | no | Primary key, auto-generated |
| `systolic` | Int | no | mmHg, 60–260 |
| `diastolic` | Int | no | mmHg, 30–160, less than `systolic` |
| `pulse` | Int | yes | bpm, 30–220 |
| `measuredAt` | Long | no | Epoch milliseconds (UTC instant) of the measurement |
| `zoneId` | String | no | IANA zone at time of recording, e.g. `Europe/Berlin` (R5) |
| `arm` | String | yes | Enum name: `LEFT`, `RIGHT` |
| `position` | String | yes | Enum name: `SITTING`, `STANDING`, `LYING` |
| `note` | String | yes | Up to 500 characters; trimmed; blank stored as null |
| `createdAt` | Long | no | Epoch millis when the row was first saved |
| `updatedAt` | Long | no | Epoch millis of the last edit; equals `createdAt` until edited |

**Index**: `index_readings_measuredAt` on `measuredAt` (history order and range queries, R10).

**Ordering**: `measuredAt DESC, id DESC`. Two readings with the same time are both kept and
the newer row is listed first (spec edge case).

**Derived, not stored**: `category` = `EshClassifier.classify(systolic, diastolic)` (R7).

### Validation rules (FR-004, R6)

Applied by the domain `ReadingValidator` on create and on edit. All failures are reported
together, so the user sees every problem at once. Values are never changed automatically.

| Rule | Error |
|------|-------|
| `systolic` missing or not a whole number | `SystolicRequired` |
| `systolic` < 60 or > 260 | `SystolicOutOfRange(60, 260)` |
| `diastolic` missing or not a whole number | `DiastolicRequired` |
| `diastolic` < 30 or > 160 | `DiastolicOutOfRange(30, 160)` |
| `systolic` ≤ `diastolic` (checked only when both are in range) | `SystolicNotAboveDiastolic` |
| `pulse` given and < 30 or > 220 | `PulseOutOfRange(30, 220)` |
| `measuredAt` > now + 60 s | `MeasuredInFuture` |
| `note` longer than 500 characters | `NoteTooLong(500)` |

Boundaries are inclusive (e.g. systolic 60 and 260 are valid).

### Lifecycle

```text
(entry form) --save, valid--> Stored --edit, valid--> Stored (updatedAt changes;
                                                             measuredAt and zoneId kept
                                                             unless the user edits them)
Stored --delete--> Removed --undo within snackbar--> Stored (same id, all fields equal)
Removed --snackbar dismissed--> gone for good
Any --delete all data--> gone for good
```

Editing always keeps the original `zoneId`. The edit form shows and changes the time in that
zone, and says so when it differs from the device's current zone.

## Reminder

A repeating prompt to measure. Table `reminders`.

| Field | Type | Null | Notes |
|-------|------|------|-------|
| `id` | Long | no | Primary key, auto-generated; also the notification id and alarm request code |
| `hour` | Int | no | 0–23, device local time |
| `minute` | Int | no | 0–59 |
| `daysOfWeek` | Int | no | Bit mask, Monday = bit 0 … Sunday = bit 6; at least one bit set |
| `enabled` | Boolean | no | Disabled reminders stay in the list but have no alarm |

### Validation rules

| Rule | Error |
|------|-------|
| `hour` not 0–23 or `minute` not 0–59 | `InvalidTime` |
| `daysOfWeek` has no day set | `NoDaysSelected` |

Duplicate reminders (same time and days) are allowed but pointless; the UI warns, it does
not block.

### State transitions

```text
created (enabled) --> scheduled alarm at next trigger
enabled --toggle off--> disabled: alarm cancelled
disabled --toggle on--> enabled: alarm scheduled at next trigger
enabled --alarm fires--> notification posted, next trigger scheduled
any --delete--> alarm cancelled, row removed
boot / app update / time or zone change / exact-alarm permission change
    --> all enabled reminders rescheduled
```

**Next trigger** (`ReminderSchedule.nextTrigger(reminder, now, zone)`): the earliest local
date-time strictly after `now` whose weekday is in `daysOfWeek` and whose time is
`hour:minute`. If that local time doesn't exist because of a DST jump forward, use the first
valid instant after it. If it occurs twice (DST fall back), use the earlier one.

## Domain value types (not stored)

### BpCategory

Order (lowest to highest): `OPTIMAL`, `NORMAL`, `HIGH_NORMAL`, `GRADE_1`, `GRADE_2`,
`GRADE_3`, plus `ISOLATED_SYSTOLIC(grade: 1 | 2 | 3)`. Thresholds are in spec FR-011, and
the rule order is in research R7. Each category has a label string, a short description
string and an icon. Color is only an extra signal.

### Period

`LAST_7_DAYS`, `LAST_30_DAYS`, `LAST_90_DAYS`, `ALL_TIME`. "Last N days" means
`measuredAt >= now − N × 24 h`.

### ReadingSummary

Result of `ReadingStats.summarize(readings, period, now)`:

| Field | Notes |
|-------|-------|
| `count` | Readings in period |
| `avgSystolic`, `avgDiastolic` | Rounded half-up; null when `count` is 0 |
| `avgPulse` | Over readings with a pulse; null if none |
| `minSystolic`/`maxSystolic`, `minDiastolic`/`maxDiastolic` | For the chart description |
| `categoryCounts` | Map of `BpCategory` to count; ISH grades counted separately |
| `enoughForTrend` | `count >= 2` |

### ExportRequest

`from: LocalDate`, `to: LocalDate` (inclusive). A reading is included when its local
measurement date, in its own `zoneId`, is within the range, so a reading made at 23:30 in
Lisbon stays on that date after travel. Defaults to the last 30 days.
`from` after `to` is rejected (`InvalidRange`). An empty result is reported as
`NothingToExport` and no file is created (spec US4 scenario 3).

## Delete all data (FR-010)

One transaction deletes all rows from `readings` and `reminders`. After it commits: cancel
every reminder alarm, cancel posted notifications, and delete `cacheDir/exports/`. The app
then looks the same as a fresh install.
