# Data Model: Back Up and Restore All Data

**Feature**: [spec.md](./spec.md) | **Research**: [research.md](./research.md) | **Date**: 2026-12-06

No database schema change: the database stays at version 2 (002 data-model.md). This feature
adds a file format and some transient state. The byte layout is in
[contracts/backup-file.md](./contracts/backup-file.md).

## Backup (file)

| Part | Readable without password | Content |
|------|---------------------------|---------|
| Header | yes | magic `BPLOGBAK`, container version, KDF id, iterations, salt, nonce prefix, password check |
| Body | no | encrypted chunks; decrypted, a ZIP (below) |

### BackupManifest (`manifest.json`)

| Field | Type | Rules |
|-------|------|-------|
| `contentVersion` | String `"major.minor"` | `"1.0"` for this feature; restore refuses a newer major version |
| `createdAt` | ISO-8601 instant | When the snapshot was read |
| `appVersion` | String | `versionName`, for support only, never checked |
| `readingCount` | Int ≥ 0 | Must equal the number of entries in `readings.json` |
| `photoCount` | Int ≥ 0 | Must equal the number of `photos/` entries and of readings with `photo` |
| `reminderCount` | Int ≥ 0 | Must equal the number of entries in `reminders.json` |
| `photosMissing` | Int ≥ 0 | Photos that were missing on disk at backup time (FR-004). A reading whose photo is missing keeps its values without the photo; one that then has no values is left out, since it would fail validation |

### BackupReading (`readings.json`, array)

Maps one-to-one to `Reading` (001 and 002 data-model.md). Each field keeps its canonical rule.

| Field | Type | Canonical rule |
|-------|------|----------------|
| `id` | Long > 0 | unique in the file; kept on restore |
| `systolic` | Int or null | 002 data-model.md Reading.systolic |
| `diastolic` | Int or null | 002 data-model.md Reading.diastolic |
| `pulse` | Int or null | 001 data-model.md Reading.pulse |
| `measuredAt` | ISO-8601 instant | 001 Reading.measuredAt (future-time rule uses the restoring phone's clock) |
| `zoneId` | IANA id | 001 Reading.zoneId; must parse |
| `arm` | `"left"`, `"right"` or null | 001 Reading.arm |
| `position` | `"sitting"`, `"standing"`, `"lying"` or null | 001 Reading.position |
| `note` | String or null | 001 Reading.note (≤ 500 characters after trimming) |
| `createdAt`, `updatedAt` | ISO-8601 instants | `createdAt` ≤ `updatedAt` |
| `photo` | `"<uuid>.jpg"` or null | 002 data-model.md "Reading photo" Location pattern; `photos/<name>` must exist |

### BackupReminder (`reminders.json`, array)

| Field | Type | Canonical rule |
|-------|------|----------------|
| `id` | Long > 0 | unique in the file; kept on restore |
| `hour`, `minute` | Int | 001 data-model.md Reminder.hour / Reminder.minute |
| `days` | array of `"monday"` … `"sunday"` | 001 Reminder.daysOfWeek: at least one, no duplicates |
| `enabled` | Boolean | 001 Reminder.enabled |

## BackupPassword (transient)

| Rule | Error |
|------|-------|
| fewer than 8 characters | `PasswordTooShort(8)` |
| the two entries differ | `PasswordsDiffer` |

The password is held as a `CharArray` and cleared after key derivation. It is never stored,
logged or put in `SavedStateHandle` (FR-016a).

## BackupError (domain)

| Error | When | User message |
|-------|------|--------------|
| `NotABackup` | wrong magic value, or the header can't be parsed | "This file isn't a BP Log backup." |
| `NewerVersion` | container or content major version is newer than this app knows | "This backup was made by a newer version of BP Log. Update the app first." |
| `WrongPassword` | the password check doesn't match | "Wrong password. Try again." |
| `Damaged` | a chunk fails authentication, the file is truncated or the ZIP is broken | "This backup is damaged and can't be restored." |
| `InvalidContent(problems)` | `BackupValidator` found problems | "This backup contains invalid data: {first problem}" (+ "and n more") |
| `NothingToBackUp` | no readings and no reminders | "There is nothing to back up yet." |
| `DiskFull` | out of storage while staging or writing | "Not enough storage." |
| `Unknown` | anything else | "Something went wrong. Nothing was changed." |

## Restore lifecycle

```text
Idle --pick file--> HeaderRead --(NotABackup | NewerVersion)--> Failed (nothing changed)
HeaderRead --password--> (WrongPassword: stay, retry) | Staging
Staging --(Damaged | InvalidContent | DiskFull)--> Failed (staging deleted, nothing changed)
Staging --ok--> AwaitingConfirm (summary, "replace" warning, "back up first")
AwaitingConfirm --cancel--> Idle (staging deleted)
AwaitingConfirm --back up first--> backup flow --done--> AwaitingConfirm
AwaitingConfirm --replace--> Committing --> Done (counts; notification permission if needed)
Committing --failure before DB transaction commits--> Failed (old data intact)
app start --> leftover restore-staging/ and cacheDir/backup/ deleted
```

## Backup lifecycle

```text
Idle --Back up--> PasswordEntry --valid--> PickDestination --cancel--> Idle (no file)
PickDestination --uri--> Writing (progress) --ok--> Done (counts, photos missing)
Writing --failure or screen left--> Failed (half-written document deleted)
```

## Delete all data (additions)

Also delete `cacheDir/backup/` and `noBackupFilesDir/restore-staging/` (FR-017).
