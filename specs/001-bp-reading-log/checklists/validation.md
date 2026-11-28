# Validation Record: Blood Pressure Reading Log

**Date**: 2026-11-28 | **Guide**: [quickstart.md](../quickstart.md) | **Build**: debug and signed release (R8), `versionName 0.1.0`

**Device**: Android emulator "Pixel_10", API 37.2 (Google Play image), 1080×2424. **No API 26
run**: no API 26 system image is installed on this machine (see "Not yet validated").

Legend: ✅ passed · ⚠️ passed with a note · ⬜ not run

## Automated checks

| Check | Result | Evidence |
|-------|--------|----------|
| Unit tests (`testDebugUnitTest`) | ✅ | 135 / 135 pass |
| Instrumented tests (`connectedDebugAndroidTest`) | ✅ | 57 / 57 pass on API 37.2 |
| Android Lint (`lintDebug`) | ✅ | 0 errors; 2 warnings, both "newer Gradle/AGP available" (versions pinned on purpose) |
| Release build (`assembleRelease`, R8, signed with a throwaway local key) | ✅ | 2.0 MB APK; `apksigner verify` OK |

## Privacy checks (Constitution I, SC-008)

| Check | Result | Evidence |
|-------|--------|----------|
| Release APK permissions | ✅ | `aapt2 dump permissions`: `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`, plus AndroidX's private `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. No `INTERNET`. Also enforced by `PermissionsTest` |
| No network traffic during use | ✅ | Seeded data, used every tab, added a reading, opened Export; `dumpsys netstats detail` had no traffic record for the app's UID (10259) |
| Readings excluded from cloud backup | ⬜ | Needs `bmgr` with a local transport and root to inspect; not possible on the Play emulator image. Rules are in `res/xml/data_extraction_rules.xml` and `backup_rules.xml` |

## Manual scenarios

### US1: Record a reading
| Step | Result | Evidence |
|------|--------|----------|
| Empty history invites first reading | ✅ | Screenshot; also `AddReadingFlowTest` |
| Add 128/82/70 in 2 interactions; time defaults to now; "Normal" label | ✅ | Emulator run |
| 80/120 rejected, values kept; systolic 300 shows range | ✅ | `AddReadingFlowTest` |
| Boundaries 60/30 and 260/159 accepted | ✅ | `ReadingValidatorTest` |
| Future time rejected | ✅ | `EditReadingViewModelNewTest` |
| Survives force-stop / process death | ✅ | `am kill` with a half-typed form: values restored in a new process, then saved |

### US2: Review, correct, delete
| Step | Result | Evidence |
|------|--------|----------|
| Seeded list, newest first, category label with icon | ✅ | Debug "Seed sample data"; screenshots |
| Edit keeps measurement time | ✅ | `HistoryFlowTest`, emulator |
| Delete, confirm, Undo restores identical reading | ✅ | `HistoryFlowTest`, emulator screenshot of "Reading deleted · Undo" |
| Delete all data (two confirmations), reminders cleared | ✅ | `HistoryFlowTest`, `DataWiperTest`, `AboutViewModelTest` |

### US3: Averages and trends
| Step | Result | Evidence |
|------|--------|----------|
| 120/80, 130/85, 140/90 → 7-day 130/85 | ✅ | `SummaryFlowTest`, `ReadingStatsTest` |
| 30-day period excludes older readings | ✅ | `SummaryFlowTest` |
| 1 reading → "Not enough data for a trend" | ✅ | `SummaryFlowTest`; release smoke test |
| Chart text description for screen readers | ✅ | `SummaryFlowTest`; manual: 8 readings averaged 131/84, matching a hand calculation |

### US4: Export
| Step | Result | Evidence |
|------|--------|----------|
| Save to device through the system "save as" screen | ✅ | Saved to Downloads; file read back: BOM, CRLF, offsets, category keys as in contracts/csv-export.md |
| Open in LibreOffice Calc and Google Sheets | ⬜ | Not opened in a spreadsheet program; format checked byte by byte and by an RFC 4180 parser in `CsvFormatterTest` |
| Share opens the system chooser; nothing sent until a target is picked | ✅ | Emulator share sheet showed the one CSV file; closed without sending; `ExportFlowTest` |
| Empty range → "Nothing to export", no file | ✅ | `ExportFlowTest`, `ExportViewModelTest` |
| Formula-like notes are prefixed (contract v2) | ✅ | `CsvFormatterTest` |

### US5: Reminders
| Step | Result | Evidence |
|------|--------|----------|
| Notification permission asked only when the first reminder is saved | ✅ | Emulator: prompt appeared on first save |
| "Get reminders on time?" after the prompt; Allow opens the system setting; notice disappears | ✅ | Emulator: alarm switched to exact (`window=0, exactAllowReason=permission`) |
| Notification within 5 minutes, no values; tap opens add form; Back → History | ⚠️ | Emulator: reminder 21:45 delivered 21:49:40 without precise reminders (Android can stretch the window to 10 min, hence the precise-reminders ask); `NotificationEntryTest`, `RemindersFlowTest` |
| Weekday-only reminder doesn't fire on Saturday | ✅ | `ReminderScheduleTest` (not tested by changing the emulator date) |
| Turned-off reminder stays in list, no alarm | ✅ | `RemindersViewModelTest`, `RemindersFlowTest` |
| `adb reboot` → alarm restored | ✅ | Boot broadcast reached `RescheduleReceiver`; alarm back for the next day |
| Denied permission → notice with settings button | ✅ | `RemindersScreenTest` |

### Time zone and accessibility
| Step | Result | Evidence |
|------|--------|----------|
| Reading from another zone shows its zone label | ✅ | `HistoryFlowTest`, `HistoryViewModelTest` (emulator zone not switched by hand) |
| 200% font: everything readable and reachable | ✅ | `FontScaleAndThemeTest` (6 screens × light/dark); emulator screenshots of History, Summary, form at 200% in dark mode |
| Dark theme legible | ✅ | Same |
| Screen reader labels, headings, 48dp targets | ✅ | Code pass (T091): screen titles are headings; date/time buttons say what they are |
| Accessibility Scanner on each screen | ⬜ | Scanner app not installed on the emulator |

### Performance (SC-004)
| Step | Result | Evidence |
|------|--------|----------|
| 10,000 readings: History and Summary open within 1 s | ✅ | `PerformanceTest` on API 37 emulator: Summary 467 ms, History 551 ms |

### Release build smoke test (T092)
| Step | Result | Evidence |
|------|--------|----------|
| All routes after R8 (History, Edit with id, Summary, Export, About, Reminders) | ✅ | Exercised on the emulator; 0 crashes in logcat |
| Room, reminder alarm scheduling | ✅ | Reading saved and listed; alarm registered |
| No debug menu items in release | ✅ | History menu shows only Export and About |

## Not yet validated

1. **API 26 (Android 8.0)**: the minimum supported version has not been run. Install an API 26
   system image and repeat the automated suite and the US1/US5 scenarios.
2. **Cloud backup exclusion**: needs a rootable emulator image to inspect the backup contents.
3. **Spreadsheet programs**: open an export in LibreOffice Calc and Google Sheets.
4. **Accessibility Scanner**: run it on each screen.
5. **Physical device**: everything here ran on an emulator; reminder timing on a real phone in
   deep idle may differ.
