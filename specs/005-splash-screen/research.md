# Research: Splash Screen

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Date**: 2026-12-07

Decisions are numbered S1–S11 (001 used R, 002 P, 003 B, 004 D). Each gives the decision, the
reason, and the alternatives that were rejected.

## Starting point (what the app does today)

- `Theme.BpLog` is the window theme for `MainActivity`, with parent
  `android:Theme.Material.Light.NoActionBar` and no night variant. Before Compose draws, the
  window background is therefore white, also in dark mode: a white flash on every dark start
  (SC-007 would fail today).
- On Android 12+ the system already shows its own starting window: the launcher icon (with its
  pale pink `#FDECEC` icon background) on the window background, dismissed at the first frame.
  On Android 8–11 the user sees the plain white window background.
- `HistoryState.isLoading` starts `true` and becomes `false` with the first list from the
  database, so "the first screen is ready" can be read from existing state.
- `MainActivity` already handles the reminder shortcut (`openAddReading`), and only on a fresh
  launch (`savedInstanceState == null`).

## S1. Splash engine: Jetpack `androidx.core:core-splashscreen` 1.2.0

- **Decision**: install the splash with `installSplashScreen()` from `core-splashscreen`
  (latest stable 1.2.0, checked on Google Maven on 2026-12-07). Its theme attributes give the
  starting window on every API level from 26 up, with the same look as the Android 12+ system
  splash (FR-004).
- **Rationale**: a Jetpack library, so Constitution V needs no Complexity Tracking entry. It
  is the only way to control the Android 12+ system splash and back-port the same look to
  8–11. Its `SplashScreenViewProvider.iconView` reports where the icon is actually drawn, on
  every API level, which S3 needs.
- **Alternatives rejected**:
  - *Platform `android.window.SplashScreen` only*: API 31+; Android 8–11 would still show a
    white window.
  - *Hand-made `windowBackground` layer-list for 8–11 plus platform attributes for 12+*: two
    code paths that look different, and no icon position to align with.
  - *A separate `SplashActivity`*: an extra activity start, on 12+ it shows after the system
    splash (two splashes), and it breaks the reminder intent handling in `MainActivity`.

## S2. Showing the name: system splash (icon) hands over to an in-app overlay (icon + name)

- **Decision**: the system starting window shows the mark only. At the first frame it is
  removed and, in the same frame, a Compose overlay in `MainActivity` takes over: the same mark
  at the same place and size, the same background, plus the text "BP Log" below it. The name
  fades in over 150 ms, so the change looks like the name appearing, not like a new screen.
- **Rationale**: Android cannot draw text on its starting window. Its only extra element, the
  branding image (`windowSplashScreenBrandingImage`), is API 31+ only, not supported by
  `core-splashscreen`, a fixed image that does not follow font size or language, and placed at
  the bottom edge, not under the mark. An overlay gives real text: translated with the app,
  read by TalkBack, scaled with the font (FR-002, FR-012).
- **Alternatives rejected**:
  - *Branding image with the name*: API 31+ only, not real text, does not scale (FR-004,
    FR-012).
  - *Name drawn into a bitmap in the icon*: the system crops the icon to a circle and fixes its
    size; at 200% font it would not grow, and it is not translatable.
  - *Overlay only, with a blank system window*: Android 12+ always shows its own starting
    window, so the user would see two different screens.

## S3. Aligning the overlay mark with the system mark

- **Decision**: use `setOnExitAnimationListener`. In it, read `iconView`'s position and size on
  screen, pass them to the overlay, and call `remove()` once the overlay has drawn one frame.
  If the icon view is missing or has no size (some OEM builds), the overlay centres a 288 × 288
  dp mark, the size `core-splashscreen` uses for an icon without a background.
- **Found during implementation**: on Android 12+ `iconView` is the 192 dp visible circle, and
  the system draws the 288 dp drawable 1.5 times larger than the view, centred on it (measured
  on API 37: a 504 px view at density 2.625). The overlay therefore draws the drawable at 1.5 ×
  the view size, centred on the view. Below API 31 the factor is 1 (not verified: no Android
  8–11 emulator image is installed).
- **Rationale**: the system decides the icon size and position (status and navigation bars,
  display cutouts, OEM changes). Measuring it removes the jump between the two (spec
  Assumptions, "no visible jump").
- **Alternatives rejected**: *fixed 288 dp centred everywhere*: right on stock Android, but
  shifts on devices that size the icon differently; kept only as the fallback.

## S4. Icon and background resources

- **Decision**:
  - Splash icon: `@drawable/ic_launcher_foreground` (the 108-unit heart with pulse line) with
    no icon background, so the mark stands on the splash background like the overlay's.
  - Background: a new color `splash_background` with four values. Default: a light neutral
    close to the M3 light background. `values-night`: a dark neutral close to the M3 dark
    background. `values-v31` and `values-night-v31`: `@android:color/system_neutral1_10` and
    `system_neutral1_900`, near the dynamic-color backgrounds the app uses on 12+.
  - The system splash and the overlay both use `splash_background`, so they match exactly. The
    overlay's fade-out (S6) covers the small difference to the History screen's background.
  - The name uses a matching color `splash_on_background` (the opposite end of the same
    neutral scale), not the theme's `onBackground`, so its contrast with `splash_background`
    is fixed by resources. A test checks it is at least 4.5:1 in both themes (FR-003).
- **Rationale**: the red heart (`#C62828`) with white line is readable on both light and dark
  neutrals; FR-003 requires it to be "clearly visible". A text label means color is not the
  only signal (FR-012).
- **Alternatives rejected**: *the launcher's pale pink icon background*: looks like a pink
  circle on a light screen and glows on a dark one.

## S5. Theme: fix the white window and hand over to the app theme

- **Decision**: add `Theme.BpLog.Starting` (parent `Theme.SplashScreen`) with the S4
  attributes and `postSplashScreenTheme = @style/Theme.BpLog`; make it the activity theme in
  the manifest. Give `Theme.BpLog` a night variant (`values-night/themes.xml`, parent
  `android:Theme.Material.NoActionBar`) and `windowBackground = @color/splash_background`, so
  no white window shows in dark mode before or after the overlay (SC-007).
- **Rationale**: the white flash comes from the window theme, not from Compose. A night
  variant is the standard, dependency-free fix on API 26+.
- **Alternatives rejected**: *`Theme.DeviceDefault.DayNight`*: API 29+.

## S6. Timing: at least 1 s, until ready, gone by 2 s

- **Decision**: a pure Kotlin `SplashPolicy` (`domain/SplashPolicy.kt`) decides when the
  overlay starts to hide:
  - **Origin**: when this is the first `MainActivity` in the process and it was created
    within 1.75 s of the process start, the origin is the process start
    (`Process.getStartUptimeMillis()`), when the system splash first appeared. Otherwise
    (the app reopened after Back while the process lived on) it is the activity's creation
    time.
  - **Start hiding** at `max(origin + 1000 ms, readyAt)`, but never later than
    `origin + 1750 ms`.
  - **Name minimum** (added during implementation): once the overlay with the name appears,
    it stays at least 500 ms, still within the 1.75 s deadline. The system splash shows only
    the mark, and on the emulator's debug build the app's first frame came 0.9–1.1 s after the
    tap, so without this the name showed for 0.1–0.3 s, or not at all in dark mode.
  - **Fade-out** 250 ms, so the splash is gone by 2.0 s at the latest (FR-008, SC-003).
  - With animations off (`ValueAnimator.areAnimatorsEnabled() == false`) there is no fade-in
    or fade-out, and the overlay disappears at the hide time (FR-009).
- **Rationale**: the 1 s minimum is the user's choice (clarification Q2). Counting from the
  process start, not from `onCreate`, makes 1 s what the user actually sees, because the system
  splash is on screen before `onCreate`. The 1.75 s window for the process-start origin keeps
  this from applying when the process was started long before the activity (an instrumented
  test, or a process woken by a reminder broadcast before the user taps).
- **Alternatives rejected**:
  - *`setKeepOnScreenCondition` holding the system splash*: it can show only the mark, not the
    name, and on 8–11 it blocks the first frame, so the overlay could not draw underneath.
  - *A fixed `delay(1000)` in `onCreate`*: delays the first frame, and the History screen
    would load later.

## S7. "The first screen is ready"

- **Decision**: `BpLogNavHost` gets an `onFirstContentReady` callback.
  - `HistoryRoot` calls it once when `state.isLoading` becomes `false` (readings or the "no
    readings yet" message are composed).
  - `EditReadingRoot` calls it on first composition, for the reminder path (US3). A new reading
    has nothing to load.
  - Load errors: the History screen handles them as today. If `isLoading` never ends, the
    1.75 s deadline (S6) applies (spec edge case "Start fails").
  - The overlay is drawn over the whole `BpLogNavHost`, so the History screen composes and
    loads underneath it, and the readings are in place before the overlay fades (FR-007,
    SC-004).
- **Rationale**: uses state that already exists; no new loading flag in the data layer.
- **Alternatives rejected**: *preloading readings in `AppContainer` before the first frame*:
  duplicates the History ViewModel's loading and slows the first frame.

## S8. State holder: `SplashViewModel`, activity-scoped

- **Decision**: `ui/splash/SplashViewModel` holds `SplashState(phase = Showing | Hiding |
  Gone, nameVisible)`. It takes `SplashPolicy`, a monotonic clock and the origin, and receives
  `SplashAction.ContentReady`. It stores "splash done" in its `SavedStateHandle`.
  - A fresh launch (`savedInstanceState == null`) starts in `Showing`.
  - Rotation or a window resize keeps the same ViewModel, so the splash continues and is not
    restarted (FR-011). The pending `openAddReading` request lives in `MainActivity` as today
    and is not touched.
  - Recreation after process death (`savedInstanceState != null`) starts in `Gone`: the user
    returns to their screen without the overlay (spec edge case).
  - Return from the background (no `onCreate`) and a reminder tap while the app is open
    (`onNewIntent`) never reach the ViewModel's start, so no splash (FR-011, US3 scenario 2).
- **Rationale**: the project's MVI pattern with `StateFlow`; the timing logic is JVM-testable
  with a fake clock (Constitution III).
- **Alternatives rejected**: *state in `MainActivity` fields*: lost on rotation, so the
  overlay would restart or vanish mid-way.

## S9. Accessibility and input while the splash is shown

- **Decision**:
  - The overlay has one semantics node with the content description "BP Log" (the app name
    string) and consumes all touches, so taps do not reach the History screen underneath.
  - While the overlay shows, the content underneath gets `clearAndSetSemantics {}`, so
    TalkBack cannot move into it. When the overlay is gone, TalkBack goes on to the History
    screen (FR-012, US2 scenario 4).
  - Back during the splash leaves the app as usual.
  - The name is a `Text` in `sp` with no fixed height. It is placed 24 dp below the icon's
    visible circle (two thirds of the icon view's size). If that does not fit, at 200% font in
    landscape on a small phone, it goes to the end side of the icon instead. Tested at 200%
    font, in both orientations and in both themes.
- **Rationale**: Constitution IV and FR-012.

## S10. Testing

- **JVM, written first** (Constitution III):
  - `SplashPolicyTest`: origin selection (first activity, quickly after process start or not)
    and hide times (ready before 1 s, between 1 and 1.75 s, never; repeated "ready").
  - `SplashViewModelTest`: fake clock and test dispatcher; phases, rotation (same ViewModel),
    restore after process death, animations off.
  - `DomainPurityTest` already covers `domain/`.
- **Instrumented**, on the Pixel_10 emulator, not on the physical phone:
  - `SplashOverlayTest`: name and mark shown, TalkBack label, touches blocked, alignment to
    given icon bounds, 200% font in portrait and landscape, light and dark, contrast ≥ 4.5:1.
  - `SplashFlowTest`: launch `MainActivity` and check the overlay is gone and History shows
    readings without an empty list in between; recreate (rotation) without the overlay
    restarting; recreate with saved state and no overlay.
  - `NotificationEntryTest`: extended so a cold start from the notification still reaches the
    form with no extra taps (SC-005).
- **Manual and measured** (quickstart.md): cold starts with `adb shell am start -W` and a
  screen recording, for the 1–2 s window, no white flash in dark mode and no empty list.

## S11. Version and branch

- **Decision**: `versionCode 4`, `versionName 0.4.0`. The branch `005-splash-screen` starts
  from `004-pdf-report`, because 003 and 004 are not merged into `main` yet.
- **Rationale**: a user-visible change after 0.3.0 (004). It changes files 004 also changed
  (`MainActivity`, `BpLogNavHost`, `FontScaleAndThemeTest`).
