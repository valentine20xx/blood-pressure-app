# Quickstart & Validation Guide: Blood Pressure Reading Log

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)

How to build the app, run the checks, and prove each user story works end to end. Details of
formats and rules live in [data-model.md](./data-model.md) and [contracts/](./contracts/).

## Prerequisites

- Android SDK with platform `android-37.2` and build-tools 36.x (`~/Android/Sdk`). AGP
  installs the platform automatically if it is missing.
- A full JDK for Gradle. On this machine the system JDK is a JRE only, so use Android Studio's
  bundled JBR: `export JAVA_HOME=~/.local/share/JetBrains/Toolbox/apps/android-studio/jbr`.
- An emulator or device on Android 8.0 or newer. For full coverage, use one emulator on API
  26 and one on API 37.
- `local.properties` containing `sdk.dir=/path/to/Android/Sdk` (created by Android Studio,
  not committed).

## Build and automated checks

Run from the repository root.

```bash
./gradlew :app:testDebugUnitTest
```

Domain and ViewModel unit tests. Expected: all pass, including every case listed in
[contracts/domain-api.md](./contracts/domain-api.md).

```bash
./gradlew :app:connectedDebugAndroidTest
```

Room migration and DAO tests, plus Compose UI tests, on a connected emulator. Expected: all
pass.

```bash
./gradlew :app:lintDebug
```

Expected: no errors. The report is at `app/build/reports/lint-results-debug.html`.

```bash
./gradlew :app:assembleRelease
```

Expected: a minified (R8) release APK. Signing values come from `~/.gradle/gradle.properties`
or environment variables, never from the repository.

```bash
./gradlew :app:installDebug
```

Installs the debug build to try the scenarios below by hand.

## Privacy checks (Constitution I, SC-008)

1. `aapt2 dump permissions app/build/outputs/apk/release/app-release.apk` lists only
   `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED` and `SCHEDULE_EXACT_ALARM`. There is no
   `INTERNET`.
2. Use the app for a few minutes with the emulator's network inspector (or `adb shell
   dumpsys netstats detail`). Expected: zero traffic from `dev.bplog.app`.
3. `adb shell bmgr backupnow dev.bplog.app` on a test device with cloud backup on, then
   inspect the transport log. Expected: no database file is included.

## Manual validation scenarios

### US1 – Record a reading

1. Fresh install, open the app → the empty History invites you to add a reading.
2. Tap **Add reading**, type 128, 82, 70, tap **Save** → the reading appears at the top with
   the current time and the label "Normal". Count interactions: 2 besides typing.
3. Try 80 / 120 → error "Systolic must be higher than diastolic"; values stay in the fields.
4. Try systolic 300 → error with the range 60–260.
5. Boundaries 60/30 and 260/159 save successfully.
6. Pick a time tomorrow → error "Time can't be in the future".
7. Force-stop the app and reopen it → all saved readings are still there.

### US2 – Review, correct, delete

1. Seed 20 readings (debug menu "Seed sample data", debug builds only) → the list is newest
   first and shows a category label with an icon on every row.
2. Edit a reading's diastolic → the new value shows and the measurement time is unchanged.
3. Delete a reading, confirm, tap **Undo** → it returns with identical values.
4. About → **Delete all data**, confirm twice → the app looks like a fresh install, and the
   reminders list is empty.

### US3 – Averages and trends

1. Enter 120/80, 130/85, 140/90 within the last 7 days → the 7-day average shows 130/85.
2. Seed 60 days of data, select 30 days → the chart and averages cover only the last 30
   days.
3. With 1 reading in the period → "Not enough data for a trend".
4. With TalkBack on, focus the chart → it reads a summary with the number of readings and
   the averages.

### US4 – Export

1. Export the last 30 days → **Save to device** → open the file in LibreOffice Calc and
   Google Sheets. Rows and columns match [contracts/csv-export.md](./contracts/csv-export.md),
   including a note that contains a comma.
2. **Share** → the system chooser appears, and nothing is sent until a target is picked.
3. Choose a range with no readings → "Nothing to export"; no file is created.

### US5 – Reminders

1. Add a reminder 2 minutes from now (Android 13+): the notification permission prompt
   appears now, not earlier. Allow it.
2. On Android 14+, the "Get reminders on time?" dialog follows. Tap **Allow**, switch on
   "Allow setting alarms and reminders" for BP Log, and go back → the "may be a few minutes
   late" notice is gone.
3. Wait → the notification "Time to measure your blood pressure" appears within 5 minutes
   and shows no values. Tap it → the add-reading form opens, and Back goes to History.
4. Weekday-only reminder: set the emulator date to a Saturday → no notification.
5. Turn a reminder off → no notification; it stays in the list.
6. `adb reboot` → reminders still fire.
7. Deny notification permission → the Reminders screen explains this and links to settings.

### Time zone and accessibility

1. Record a reading, change the emulator zone from `Europe/Berlin` to `America/New_York` →
   the reading still shows its Berlin time with a zone label.
2. Set font size to the maximum (200%) → every screen can be read and scrolled; nothing is
   cut off.
3. Run the Accessibility Scanner on each screen → no touch-target or contrast errors.
4. Switch to dark theme → all screens are legible.

### Performance (SC-004)

1. Debug menu "Seed 10,000 readings" → History and Summary each open in under 1 second on
   the API 26 emulator, and scrolling stays smooth.
