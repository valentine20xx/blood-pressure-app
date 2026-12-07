---

description: "Task list for the splash screen"
---

# Tasks: Splash Screen

**Input**: Design documents from `/specs/005-splash-screen/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md),
[data-model.md](./data-model.md), [contracts/](./contracts/), [quickstart.md](./quickstart.md)

**Tests**: Required. Constitution III makes domain logic test-first in plain Kotlin and asks
for a UI test per flow. Write each test task first and see it fail before the matching
implementation task.

**Organization**: Tasks are grouped by user story so each story can be built and checked on
its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on unfinished tasks)
- **[Story]**: The user story the task belongs to (US1, US2, US3)

## Path Conventions

Single `:app` module. Abbreviations used below:
- `main/` = `app/src/main/java/dev/bplog/app/`
- `test/` = `app/src/test/java/dev/bplog/app/`
- `androidTest/` = `app/src/androidTest/java/dev/bplog/app/`
- `res/` = `app/src/main/res/`

---

## Phase 1: Setup

**Purpose**: Version, dependency and the light splash colors

- [x] T001 Bump `versionCode` to 4 and `versionName` to 0.4.0 in `app/build.gradle.kts` (research S11)
- [x] T002 Add `coreSplashscreen = "1.2.0"` and `androidx-core-splashscreen` to `gradle/libs.versions.toml`, and `implementation(libs.androidx.core.splashscreen)` to `app/build.gradle.kts` (research S1)
- [x] T003 [P] Create `res/values/splash_colors.xml` with the light values of data-model.md "Resources" `splash_background` and `splash_on_background` (research S4)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: The timing rule every story depends on

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

- [x] T004 [P] Write `test/domain/SplashPolicyTest.kt` with cases P1–P10 from contracts/splash-ui.md "Required test cases (`SplashPolicyTest`)"; run it and see it fail
- [x] T005 Implement `main/domain/SplashPolicy.kt` with the constants and functions of data-model.md "SplashPolicy" (`SplashPolicy.MIN_VISIBLE`, `.HIDE_DEADLINE`, `.FADE_OUT`, `.NAME_FADE_IN`, `.PROCESS_ORIGIN_WINDOW`, `SplashPolicy.origin`, `SplashPolicy.hideAt`); no Android imports, so `test/domain/DomainPurityTest.kt` stays green
- [x] T006 [P] Add `SPLASH_OVERLAY`, `SPLASH_MARK` and `SPLASH_NAME` to `main/ui/TestTags.kt`

**Checkpoint**: `./gradlew :app:testDebugUnitTest` green, including `SplashPolicyTest`

---

## Phase 3: User Story 1 - Branded, calm app start (Priority: P1) 🎯 MVP

**Goal**: Tapping the icon shows the mark, then the mark with "BP Log", for 1–2 s, and then the
History screen with its readings already in place.

**Independent Test**: Force-stop, start from the icon on the Pixel_10 emulator in light mode:
the splash with mark and name, no blank window, no jump of the mark, gone within 2 s, and
History shows its readings with no empty list first (quickstart.md "US1").

### Tests for User Story 1 ⚠️

- [x] T007 [P] [US1] Write `test/ui/splash/SplashViewModelTest.kt` with cases V1, V2, V3, V5, V6 and V7 from contracts/splash-ui.md, using a fake monotonic clock, `MainDispatcherRule` and a `SavedStateHandle`; see them fail
- [x] T008 [P] [US1] Write `androidTest/ui/SplashOverlayTest.kt` (Compose test rule, overlay shown directly): mark and name are displayed; the mark is drawn at given icon bounds and at the centred 288 dp fallback when bounds are null; a click on the overlay does not reach a clickable underneath; the overlay has no text other than the app name (contracts/splash-ui.md "What it shows" 1–4)
- [x] T009 [P] [US1] Write `androidTest/ui/SplashFlowTest.kt` with `ActivityScenario<MainActivity>` and seeded readings: the overlay (tag `SPLASH_OVERLAY`) disappears within 2 s; from its first frame without the overlay, History shows the seeded readings, never the empty state; `scenario.recreate()` during the splash does not restart it and it still ends by 2 s from launch; a relaunch with saved instance state shows no overlay (contracts/splash-ui.md "When the splash appears")

### Implementation for User Story 1

- [x] T010 [US1] Add `Theme.BpLog.Starting` (parent `Theme.SplashScreen`, `windowSplashScreenBackground = @color/splash_background`, `windowSplashScreenAnimatedIcon = @drawable/ic_launcher_foreground`, no icon background, `postSplashScreenTheme = @style/Theme.BpLog`) to `res/values/themes.xml`, and set `android:theme="@style/Theme.BpLog.Starting"` on `MainActivity` in `app/src/main/AndroidManifest.xml` (research S1, S4, S5)
- [x] T011 [US1] Implement `main/ui/splash/SplashViewModel.kt`: `SplashState` (data-model.md `SplashState.phase`, `SplashState.nameVisible`, `SplashState.animate`), `SplashAction` (data-model.md `SplashAction.ContentReady`, `SplashAction.IconBoundsKnown`), the transitions of data-model.md "SplashState" using `SplashPolicy.hideAt`, and the "splash done" flag in `SavedStateHandle`; a factory entry in `main/ui/ViewModelFactory.kt` taking the clock and origin (research S8); make T007 pass
- [x] T012 [US1] Implement `main/ui/splash/SplashOverlay.kt`: full-window `splash_background`, the mark at the icon bounds or the 288 dp fallback, "BP Log" (`@string/app_name`) in `splash_on_background` 24 dp below the mark's visible circle with a 150 ms fade-in, a 250 ms fade-out in `Hiding`, and a pointer input that consumes all touches (contracts/splash-ui.md "What it shows" and "Timing"; research S2, S3, S9); make T008 pass
- [x] T013 [US1] In `main/MainActivity.kt`: call `installSplashScreen()` before `super.onCreate`; compute the origin with `SplashPolicy.origin` from `Process.getStartUptimeMillis()`, `SystemClock.uptimeMillis()` and a process-wide "first activity" flag; in `setOnExitAnimationListener` send `IconBoundsKnown` with `iconView`'s on-screen bounds and call `remove()` after the overlay's first frame; draw `SplashOverlay` over `BpLogNavHost` while `SplashState.phase != Gone`; start in `Gone` when `savedInstanceState != null` (research S3, S6, S8)
- [x] T014 [US1] Add an `onFirstContentReady: () -> Unit` parameter to `BpLogNavHost` in `main/ui/navigation/BpLogNavHost.kt` and pass it to `HistoryRoot`; in `main/ui/history/HistoryScreen.kt` call it once when `state.isLoading` becomes false; wire it to `SplashAction.ContentReady` in `main/MainActivity.kt` (research S7)
- [x] T015 [US1] Run T007–T009 on the emulator (`ANDROID_SERIAL=emulator-5554`) and make `SplashFlowTest` pass; check that existing `HistoryFlowTest` and `AddReadingFlowTest` still pass with the overlay (wait for the overlay to be gone in `androidTest/ui/robots/Robots.kt` if needed)

**Checkpoint**: US1 works on its own: branded splash, 1–2 s, readings in place, light mode

**US1 notes**:
- T011: the factory is a `viewModelFactory` in `MainActivity`, not `AppViewModelFactory`,
  because it needs the origin computed in `onCreate`.
- T015: a test runner, `androidTest/BpLogTestRunner.kt`, turns the overlay off for tests that
  are not about the splash, so `Robots.kt` needed no change. `SplashFlowTest` turns it on.
- T009: "relaunch with saved state shows no overlay" cannot be set up with `ActivityScenario`
  (`recreate()` keeps the ViewModel). It is covered by `SplashViewModelTest` V5 and the manual
  "Don't keep activities" check in quickstart.md.
- Screen recordings on the emulator found two problems, now fixed (research S3, S6): the
  system draws the icon 1.5 × its view size on Android 12+, and on a slow first frame the name
  showed only briefly. The fix added `SplashPolicy.NAME_MIN_VISIBLE_MS` and cases P11–P14.

---

## Phase 4: User Story 2 - Matches the phone's theme and accessibility settings (Priority: P2)

**Goal**: Dark splash in dark mode with no white flash, dynamic-color backgrounds on 12+,
TalkBack, 200% font and animations off all handled.

**Independent Test**: Start in dark mode, light mode, at maximum font and display size in both
orientations, with TalkBack and with animations off (quickstart.md "US2").

### Tests for User Story 2 ⚠️

- [x] T016 [P] [US2] Add case V4 (animations off: `Gone` at `hideAt` with no `Hiding`) to `test/ui/splash/SplashViewModelTest.kt`; see it fail
- [x] T017 [P] [US2] Extend `androidTest/ui/SplashOverlayTest.kt`: the overlay is one semantics node with content description "BP Log" and nodes underneath are not in the semantics tree while it shows; the name's contrast with the background is ≥ 4.5:1 for data-model.md "Resources" `splash_on_background` against `splash_background` in light and dark (contracts/splash-ui.md "Accessibility and input" 1, 2, 4)
- [x] T018 [P] [US2] Add the splash overlay to `androidTest/ui/FontScaleAndThemeTest.kt` at 200% font, light and dark, portrait and a landscape-sized window: mark and name displayed and not clipped (contracts/splash-ui.md "Accessibility and input" 3)

### Implementation for User Story 2

- [x] T019 [P] [US2] Create `res/values-night/splash_colors.xml`, `res/values-v31/splash_colors.xml` and `res/values-night-v31/splash_colors.xml` with the dark, API 31+ light and API 31+ dark values of data-model.md "Resources" `splash_background` and `splash_on_background` (research S4)
- [x] T020 [P] [US2] Set `android:windowBackground` to `@color/splash_background` in `Theme.BpLog` in `res/values/themes.xml`, and create `res/values-night/themes.xml` with a dark `Theme.BpLog` (parent `android:Theme.Material.NoActionBar`, same window background) so no white window shows in dark mode (research S5, SC-007)
- [x] T021 [US2] Read `ValueAnimator.areAnimatorsEnabled()` in `main/MainActivity.kt` into data-model.md `SplashState.animate`, and skip the fades in `main/ui/splash/SplashOverlay.kt` and the `Hiding` phase in `main/ui/splash/SplashViewModel.kt` when it is false (FR-009); make T016 pass
- [x] T022 [US2] In `main/ui/splash/SplashOverlay.kt`: `clearAndSetSemantics { contentDescription = app name }` on the overlay; in `main/MainActivity.kt` wrap the content underneath in `clearAndSetSemantics {}` while the overlay shows; place the name on the end side of the mark when it does not fit below (research S9); make T017 and T018 pass

**Checkpoint**: US1 and US2 work; dark mode has no white frame in a screen recording

**US2 notes**: T016 and T021 needed no new code; US1 already built the `animate` flag, so V4
passed when written. T018: the landscape case uses `DeviceConfigurationOverride.ForcedSize`
(800 × 360 dp), because a plain sized box was clipped to the emulator's portrait width. T022:
the name-beside-the-mark fallback was already in `SplashOverlay` from T012.

---

## Phase 5: User Story 3 - Straight to the form from a reminder (Priority: P3)

**Goal**: A reminder tap with the app closed shows the splash and then the add-reading form;
with the app open, the form opens with no splash.

**Independent Test**: Force-stop, tap a reminder notification: splash, then the form with no
extra tap. With the app open, tap one: the form, no splash (quickstart.md "US3").

### Tests for User Story 3 ⚠️

- [x] T023 [P] [US3] Extend `androidTest/ui/NotificationEntryTest.kt`: a cold start from the notification shows the overlay, which is gone within 2 s, and then the add-reading form with History behind it and no extra tap (SC-005); a notification intent delivered to the running activity (`onNewIntent`) opens the form without the overlay (contracts/splash-ui.md "When the splash appears")

### Implementation for User Story 3

- [x] T024 [US3] Pass `onFirstContentReady` from `BpLogNavHost` to `EditReadingRoot` in `main/ui/navigation/BpLogNavHost.kt`, and call it once on first composition in `main/ui/entry/EditReadingScreen.kt` (research S7); confirm `main/MainActivity.kt` `onNewIntent` never starts the splash; make T023 pass

**Checkpoint**: all three stories work on their own

**US3 notes**: T023 passed before T024. On a cold start from a notification, History composes
first behind the form and its ready signal already ended the splash. T024 still adds the form's
own signal, so the reminder path does not depend on History loading.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [x] T025 [P] Update `README.md`: the splash with the app name, light and dark, 1–2 s
- [x] T026 [P] Check `app/proguard-rules.pro` needs nothing for `core-splashscreen` (it ships its own consumer rules); note the result in the polish notes
- [x] T027 Run `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug :app:assembleRelease` on the emulator only (`ANDROID_SERIAL=emulator-5554`); release smoke test with a throwaway key, deleted afterwards
- [x] T028 Run [quickstart.md](./quickstart.md): privacy checks, timing checks with screen recordings (light, dark, 10,000 readings), manual scenarios US1–US3, an Android 8–11 emulator image if installed, release build; record results in `specs/005-splash-screen/checklists/validation.md`

**Polish notes**: T026: no R8 rules needed; the release build shows the same splash. T027: 377
unit tests pass. The instrumented run passed 160 of 161; the one failure was an emulator camera
timeout in `PhotoReadingFlowTest`, which passed when run again. Lint 0 errors; signed release
2.93 MB with a throwaway key, deleted afterwards. T028: see
[checklists/validation.md](./checklists/validation.md). Not run: a TalkBack walkthrough by hand,
and Android 8–11 (no system image installed).

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: none.
- **Foundational (Phase 2)**: after Setup; blocks all stories.
- **US1 (Phase 3)**: after Foundational.
- **US2 (Phase 4)** and **US3 (Phase 5)**: after US1, because they extend the overlay,
  ViewModel and `MainActivity` that US1 creates. US2 and US3 touch different files except
  `MainActivity.kt` (US3 only reads it), so they can follow US1 in either order.
- **Polish (Phase 6)**: after the stories you want to ship.

### Within Each Story

- Tests first and failing, then implementation.
- Policy before ViewModel, ViewModel before overlay, overlay before `MainActivity` wiring.

### Parallel Opportunities

- T003 alongside T001–T002.
- T004 and T006.
- US1 tests T007, T008, T009.
- US2 tests T016, T017, T018; implementation T019 and T020.
- Polish T025 and T026.

---

## Parallel Example: User Story 1

```text
Task: "SplashViewModelTest V1, V2, V3, V5, V6, V7 in test/ui/splash/SplashViewModelTest.kt"
Task: "SplashOverlayTest in androidTest/ui/SplashOverlayTest.kt"
Task: "SplashFlowTest in androidTest/ui/SplashFlowTest.kt"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Phase 1 and Phase 2.
2. Phase 3 (US1): system splash hands over to the overlay with the name; 1–2 s; History ready.
3. **Stop and validate**: cold start on the emulator in light mode with a screen recording.

### Incremental Delivery

1. Setup + Foundational.
2. US1 → validate → commit (MVP).
3. US2 → dark, dynamic color, TalkBack, 200% font, animations off → validate → commit.
4. US3 → reminder path → validate → commit.
5. Polish → full test run, quickstart, validation record → commit.

## Notes

- Branch `005-splash-screen` already exists, created from `004-pdf-report` (research S11).
- Never commit or discard the user's uncommitted change to
  `app/src/main/java/dev/bplog/app/domain/PhotoSizing.kt`.
- Device tests run on the Pixel_10 emulator only, never on the physical phone without asking;
  they clear the app's data.
- Commit after each phase.
