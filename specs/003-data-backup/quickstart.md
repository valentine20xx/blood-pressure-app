# Quickstart & Validation Guide: Back Up and Restore All Data

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)

Build commands, prerequisites and `JAVA_HOME` are as in
[001 quickstart.md](../001-bp-reading-log/quickstart.md). Formats and rules are in
[data-model.md](./data-model.md) and [contracts/](./contracts/).

## Automated checks

```bash
./gradlew :app:testDebugUnitTest
```

Expected: all pass, including every case in [contracts/domain-api.md](./contracts/domain-api.md).

```bash
./gradlew :app:connectedDebugAndroidTest
```

Expected: all pass, including the round trip (back up → delete all → restore → identical),
the interrupted restore, the wrong password, and the UI flow.

```bash
./gradlew :app:lintDebug :app:assembleRelease
```

Expected: no lint errors and a release build.

## Privacy checks (Constitution I, SC-005, SC-007)

1. `aapt2 dump permissions` on the release APK: unchanged from 002 (no `INTERNET`, and no
   storage permission).
2. Save a backup to the emulator's Downloads folder, then pull it:
   `adb pull /sdcard/Download/bp-log-backup_<date>.bplog`.
3. `xxd bp-log-backup_<date>.bplog | head -5` shows `BPLOGBAK` and binary data.
   `strings -n 6 bp-log-backup_<date>.bplog` shows no readings, notes, zone ids, `JFIF` or
   `Exif`.
4. Change one byte in the middle of the file (`printf '\x00' | dd of=… bs=1 seek=5000
   conv=notrunc`), push it back and try to restore it: "This backup is damaged", and the data
   is unchanged.
5. `dumpsys netstats detail` during backup and restore: no traffic for the app's UID.
6. During a restore, after "Checking backup…" and before confirming, run `adb shell run-as
   dev.bplog.app ls no_backup/restore-staging` to see the staging files. After **Cancel**,
   the folder is gone.

## Manual scenarios

### US1: Back up

1. Debug "Seed sample data" (20 readings + 5 with photos) and add 2 reminders.
2. History ⋮ → **Back up & restore** → **Back up**: the password dialog explains the risk of a
   forgotten password. A 7-character password is refused, and so are mismatched entries.
3. Enter a valid password twice → **Continue** → save to Downloads: "Backup saved: 25
   readings, 5 photos, 2 reminders".
4. **Back up** again and cancel the system screen: no new file.
5. **Share backup…**: the share sheet shows one `.bplog` file. Close it without sending.
6. After **Delete all data**, the Back up buttons are disabled with "There is nothing to back
   up yet".

### US2: Restore

1. With the backup from US1 saved: About → **Delete all data**.
2. **Restore from file** → pick the backup → wrong password: "Wrong password. Try again." →
   correct password.
3. The confirmation shows the backup date and "25 readings, 5 photos, 2 reminders" →
   **Replace my data**.
4. History matches the original, including photos, which open in the viewer. Summary and
   Reminders match too, and the notification permission is asked (Android 13+) if the
   reminders were on.
5. Add a reading, then restore the same backup again. The confirmation warns "This replaces
   the 26 readings…". **Back up current data first** saves a second file, then returns to the
   confirmation. **Replace my data** leaves 25 readings.
6. Pick a CSV export or a photo as the backup file: "This file isn't a BP Log backup."
7. Restore a damaged file (privacy check 4): "damaged", nothing changed.
8. Run `adb shell am kill dev.bplog.app` while "Restoring…" is shown, then reopen: either
   all the old data or all the new data, never a mix. The staging folder is gone.

### US3: Privacy

Privacy checks 2–4 above. Also check that no screen shows a stored password, and that a
restart forgets anything typed.

### Accessibility

TalkBack reads the dialog titles, field labels, show/hide buttons and progress. At 200% font
in dark theme, all buttons on the screen and in the dialogs can be reached.

### Performance (SC-002)

Debug "Seed 10,000 readings (1,000 with photos)", then back up to Downloads (target ≤ 60 s on
the emulator) and restore (≤ 120 s). Record the times.
