# Validation Record: Back Up and Restore All Data

**Date**: 2026-12-06 | **Guide**: [quickstart.md](../quickstart.md) | **Build**: debug and signed release (R8), `versionName 0.2.0`

**Device**: Android emulator "Pixel_10", API 37.2, 1080×2424. A physical phone (`RF8M722FR5W`)
was connected and authorized at times, but **no tests ran on it**: the tests clear BP Log's
data, which could hold the owner's real readings.

Legend: ✅ passed · ⚠️ passed with a note · ⬜ not run

## Automated checks

| Check | Result | Evidence |
|-------|--------|----------|
| Unit tests | ✅ | 281 / 281 (250 after the MVP, plus validator, restore and privacy tests) |
| Instrumented tests | ⚠️ | 129 tests, 128 passed in the full run. `PerformanceTest` (feature 001/002 History and Summary timing) took 1,887 ms while the machine's load average was about 9; run alone it passed twice (Summary 684 and 470 ms) |
| Android Lint | ✅ | 0 errors. Warnings: newer Gradle, Compose BOM and Kotlin plugin versions, and the existing `UsableSpace` hint |
| Release build (R8, throwaway key deleted afterwards) | ✅ | 2.85 MB, `apksigner verify` OK, versionCode 2 / versionName 0.2.0 |
| Key derivation | ✅ | PBKDF2-HMAC-SHA256 matches the RFC 7914 section 11 test vector |

## Privacy checks (Constitution I, SC-005, SC-007)

| Check | Result | Evidence |
|-------|--------|----------|
| Release APK permissions | ✅ | `aapt2 dump permissions`: the same as 0.1.x/002 (`POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`, `CAMERA`); no `INTERNET`, no storage permission |
| Backup unreadable without the password | ✅ | Real backup: `strings` and `grep` show only `BPLOGBAK`. `BackupPrivacyTest`: 100 random backups contain no values, notes, zone ids, entry names or photo data |
| Tampering detected | ✅ | One byte changed by hand → "This backup is damaged" with the right password and the data kept. `BackupPrivacyTest`: 100 random single-byte changes, all refused, nothing changed |
| Wrong passwords harmless | ✅ | By hand and in 20 repeats in `BackupPrivacyTest`: file byte-identical, data unchanged |
| No network traffic | ✅ | `dumpsys netstats detail`: no records for BP Log's UID (10258) after backing up and restoring |
| No screenshots of passwords | ✅ | Screenshot with the password dialog open shows the dialog as a black box. `BackupFlowTest` reads `FLAG_SECURE` on both password dialog windows |
| Passwords not kept | ✅ | No `SavedStateHandle` in `BackupViewModel` (reflection test), no logging (`BackupSourceHygieneTest`), password arrays cleared after every attempt |
| Staging and share files removed | ✅ | Device tests check staging after cancel, failure and success; `DataWiperTest` checks both folders on "Delete all data" |

## Manual scenarios

### US1: Back up
| Step | Result | Evidence |
|------|--------|----------|
| History ⋮ → Back up & restore → Back up → password twice → system "save as" → Downloads | ✅ | "Backup saved: 2 readings, 1 photo, 0 reminders"; `bp-log-backup_2026-12-06.bplog` |
| Password rules (8 characters, entered twice) and warning text | ✅ | Emulator; `BackupFlowTest`, `BackupViewModelTest` |
| Cancel at the system screen writes nothing | ✅ | `BackupViewModelTest` |
| Share backup… opens the chooser with one file | ✅ | `BackupFlowTest` |
| Nothing to back up → buttons off | ✅ | Emulator ("There is nothing to back up yet") and `BackupFlowTest` |

### US2: Restore
| Step | Result | Evidence |
|------|--------|----------|
| New phone (app data cleared) → Restore from file → wrong password → right password → confirmation → Replace | ✅ | Emulator: "Wrong password. Try again.", then "Backup from Dec 6, 2026, 5:44 PM", "2 readings, 1 photo, 0 reminders", then "Restore finished"; History matched the original |
| Replace warning and "Back up current data first" when the phone has data | ✅ | `BackupFlowTest.backingUpCurrentDataFirstThenReplacing` |
| Every field, photo byte and reminder identical after a round trip | ✅ | `BackupRoundTripTest` |
| Not a backup / newer version / damaged / truncated → refused, nothing changed | ✅ | `BackupRoundTripTest.refusedFilesChangeNothing`; by hand for a damaged copy |
| Interrupted restore keeps the old data and alarms | ✅ | `BackupRoundTripTest.anInterruptedRestoreLeavesTheOldDataAndAlarms` (failure forced between moving photos and the database step) |
| `am kill` during "Restoring…" | ⬜ | Not done by hand; covered by the interrupted-restore test |
| Release build restores a backup made by the debug build, and writes its own | ✅ | Emulator: 131/84 "High normal" and the photo reading restored with their times; new backup saved; 0 BP Log crashes |

### Accessibility (FR-019)
| Step | Result | Evidence |
|------|--------|----------|
| 200% font, light and dark: screen idle, saving, result, both password dialogs, confirmation | ✅ | `FontScaleAndThemeTest` (17 screens × 2 themes = 34 checks) |
| Labels, headings, live-region progress, 48dp targets, destructive button in words | ✅ | Code review (T045) |
| TalkBack walk-through on a device | ⬜ | Not run |

### Performance (SC-002)
| Step | Result | Evidence |
|------|--------|----------|
| 10,000 readings, 1,000 with photos, production key derivation (600,000 rounds) | ✅ | `BackupPerformanceTest`: backup 4.5 s (10 MB file), restore 5.2 s; limits 60 s / 120 s |

## Not yet validated

1. **Independent review of the encryption**. It is AES-256-GCM in chunks (the published
   STREAM construction) with PBKDF2 from the Java standard library, not a ready-made library.
   The tests cover tampering, truncation, reordering and wrong passwords, but a review by
   someone with cryptography experience is advised before release.
2. **Physical phone**: nothing ran on a real device; in particular backups to a cloud provider
   through the system "save as" screen were not tried.
3. **TalkBack** on the new screen and dialogs.
4. **API 26**: not run (no system image), same as 001 and 002.
5. **Debug menu**: commit `9b20e79` commented out the debug "Seed sample data" items in
   `HistoryScreen.kt`, but the README still describes them. Either restore the line or update
   the README.
