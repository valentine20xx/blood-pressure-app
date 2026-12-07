# Quickstart & Validation Guide: Splash Screen

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)

Build commands, prerequisites and `JAVA_HOME` are as in
[001 quickstart.md](../001-bp-reading-log/quickstart.md). What the splash shows and its timing
are in [contracts/splash-ui.md](./contracts/splash-ui.md).

Run instrumented tests and manual checks on the **Pixel_10 emulator**, not on the physical
phone, unless the user asks.

## Automated checks

```bash
./gradlew :app:testDebugUnitTest
```

Expected: all pass, including every P and V case in
[contracts/splash-ui.md](./contracts/splash-ui.md).

```bash
./gradlew :app:connectedDebugAndroidTest
```

Expected: all pass, including `SplashOverlayTest`, `SplashFlowTest`, the extended
`NotificationEntryTest` and the splash cases in `FontScaleAndThemeTest`.

```bash
./gradlew :app:lintDebug :app:assembleRelease
```

Expected: no lint errors and a release build.

## Privacy checks

1. `aapt2 dump permissions` on the release APK: unchanged from 004 (no `INTERNET`).
2. The splash shows only the mark and "BP Log" in every manual scenario below.

## Timing checks

Cold start, measured on the emulator with a screen recording:

```bash
adb shell am force-stop dev.bplog.app
```

```bash
adb shell screenrecord --time-limit 5 /sdcard/splash.mp4
```

While recording, in a second terminal:

```bash
adb shell am start -W -n dev.bplog.app/.MainActivity
```

Then pull `/sdcard/splash.mp4` and step through it frame by frame. Expected:
- the first app frame is the splash, not a blank window;
- the mark does not move when the name appears;
- the splash is on screen for 1.0–2.0 s (SC-003);
- the History screen appears with its readings, with no empty list first (SC-004).

Repeat with Debug "Seed 10,000 readings": still gone by 2.0 s, and History shows its loading
state or the readings, never a frozen splash.

## Manual scenarios

### US1: Calm start

1. Force-stop, tap the icon: splash with mark and "BP Log", then History with readings.
2. Press Back to leave, tap the icon again: the same splash, about 1 s.
3. Open the app, press Home, open it from recents: no splash, same screen as before.
4. Rotate the emulator during the splash: it continues and ends on time, no second splash.
5. Developer options → "Don't keep activities", leave and return: no overlay; History shows.

### US2: Theme and accessibility

1. Dark mode on, force-stop, start: dark splash, no white frame anywhere in the recording
   (SC-007), dark History.
2. Light mode: light splash.
3. Font size and display size at maximum, portrait and landscape: the name is not clipped.
4. TalkBack on, start: "BP Log" is announced, then focus moves into History; nothing behind
   the splash can be reached while it shows.
5. Developer options → animator duration scale off: the splash appears and disappears without
   fading.
6. Android 8.0 or 11 emulator image (if installed): same look as on Pixel_10.

### US3: Reminder

1. Force-stop, trigger a reminder (Debug or a 1-minute reminder), tap the notification: the
   splash, then the add-reading form directly (SC-005).
2. With the app open, tap a reminder notification: the form opens, no splash.

### Release build

Install the release APK on the emulator, force-stop, start in light and dark: the same
splash as the debug build (R8 does not strip the splash resources).
