# Implementation Plan: Splash Screen

**Branch**: `005-splash-screen` (from `004-pdf-report`, research S11) | **Date**: 2026-12-07 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/005-splash-screen/spec.md`

## Summary

When the app starts, the user sees the heart-and-pulse mark with the name "BP Log" on a plain
light or dark background, for at least about 1 second and until the History screen has its
readings, and never longer than 2 seconds. A reminder tap still goes straight to the form.

Technical approach:
- **Starting window from Jetpack `core-splashscreen`** (S1): the same mark-only splash on
  Android 8 to 17, with theme colors for light, dark and dynamic color (S4, S5). This also
  fixes today's white window in dark mode.
- **Compose overlay for the name** (S2, S3): at the first frame the system splash hands over
  to an overlay in `MainActivity` that draws the same mark in the same place, adds "BP Log"
  below it as real text, and fades out over the app.
- **Timing in pure Kotlin** (S6): `SplashPolicy` counts from the process start: hide at the
  later of 1 s and "content ready", at the latest at 1.75 s, then a 250 ms fade, so it is gone
  by 2 s. It is JVM-tested first.
- **Ready signal from existing state** (S7): the History screen reports when `isLoading` ends;
  the add-reading form reports at once for the reminder path.
- **Activity-scoped `SplashViewModel`** (S8): survives rotation, is skipped after process
  death and is never started by returning to the app or by `onNewIntent`.

## Technical Context

**Language/Version**: Kotlin 2.4.21, bytecode target 17. Unchanged.

**Primary Dependencies**: as in 001–004, plus `androidx.core:core-splashscreen:1.2.0`
(Jetpack, S1).

**Storage**: none. No database change (schema v2). No new files on disk. One `SavedStateHandle`
flag ("splash done").

**Testing**:
- JVM tests, written first: `SplashPolicyTest`, `SplashViewModelTest` (fake clock).
- Instrumented, on the Pixel_10 emulator: `SplashOverlayTest`, `SplashFlowTest`,
  `NotificationEntryTest` and `FontScaleAndThemeTest` extended.
- Measured by hand: cold starts with `am start -W` and a screen recording (quickstart.md).

**Target Platform**: Android 8.0+ (`minSdk 26`), `compileSdk` 37.2, `targetSdk 37`.

**Project Type**: mobile-app (single `:app` module)

**Performance Goals**:
- Splash on screen for 1.0–2.0 s (SC-003).
- History with readings within 1.5 s of tapping the icon on a mid-range phone with 1,000
  readings (SC-002).
- No extra work before the first frame: the overlay is composed with the app, not before it.

**Constraints**:
- No network, no new permission (FR-013).
- No health data on the splash (FR-005).
- TalkBack, 200% font, light and dark, not color-only (FR-012).
- Recording a reading still takes ≤ 3 interactions from launch (SC-006).

**Scale/Scope**:
- 3 user stories, 13 functional requirements.
- No new screen or route: one overlay in `MainActivity`.
- 1 domain class, 1 ViewModel and 1 composable in a new `ui/splash/` package.
- Theme and color resources.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.* Constitution
**v1.1.0**.

| Principle / constraint | Requirement | Pre-research | Post-design | Evidence |
|------------------------|-------------|--------------|-------------|----------|
| I. Privacy & local-first | No network; permissions only when needed; data leaves only by user action | ✅ | ✅ | The splash reads no readings; the overlay shows only the mark and the app name (FR-005, contracts/splash-ui.md); no permission; `core-splashscreen` makes no network calls |
| II. Data integrity | Values never changed or estimated; schema changes need a migration | ✅ | ✅ | No data access or schema change. The ready signal only reads `HistoryState.isLoading` (S7) |
| III. Test-first | Domain logic in plain Kotlin, tests first; a UI test per flow | ✅ | ✅ | `SplashPolicy` in `domain/` (`DomainPurityTest`) with the cases in contracts/splash-ui.md, written first; `SplashViewModelTest` with a fake clock; `SplashFlowTest` for the start flow, `NotificationEntryTest` for the reminder flow |
| IV. Fast, accessible | ≤ 3 interactions; TalkBack; 200% font; 48 dp; not color-only; light and dark; offline | ✅ | ✅ | The splash needs no interaction and hides by itself (SC-006); S9: one TalkBack label, content underneath hidden from TalkBack, text in `sp`, layout falls back beside the icon; S4/S5: light, dark and dynamic backgrounds, no white flash; name contrast ≥ 4.5:1 tested. The 1 s minimum is the user's choice (clarification Q2) and is not an interaction |
| V. Simplicity & standards | YAGNI; justify non-Jetpack dependencies; recommended architecture | ✅ | ✅ | `core-splashscreen` is Jetpack, so no Complexity Tracking entry. No setting, no animation beyond fades, no second activity (S1). MVI ViewModel with `StateFlow` |
| Tech constraints | Kotlin, Compose M3, no XML layouts for screens; R8; CSV export kept; no silent cloud backup | ✅ | ✅ | The overlay is Compose; XML is only theme and color resources, which a starting window needs. Release build smoke test of the splash (quickstart.md) |
| Workflow gates | Unit, instrumented, lint, release build; call out schema, validation and export changes | ✅ | ✅ | Called out below |

**Changes the constitution requires to be called out**:
- **Database schema**: none.
- **Validation rules**: none.
- **Export format**: none (CSV, backup and PDF report unchanged).

**Result**: PASS, before and after design. No Complexity Tracking entries.

## Project Structure

### Documentation (this feature)

```text
specs/005-splash-screen/
├── plan.md              # This file
├── research.md          # Phase 0: decisions S1–S11
├── data-model.md        # Phase 1: policy inputs, splash state, actions
├── quickstart.md        # Phase 1: checks and manual validation
├── contracts/
│   └── splash-ui.md     # What the user sees, timing, accessibility, domain API and test cases
├── checklists/
│   └── requirements.md  # Spec quality checklist
└── tasks.md             # Phase 2 output (/speckit-tasks, not created here)
```

### Source Code (repository root)

New files are marked `+`, changed ones `~`.

```text
gradle/libs.versions.toml            ~ coreSplashscreen = "1.2.0"
app/
├── build.gradle.kts                 ~ dependency; versionCode 4, versionName 0.4.0 (S11)
└── src/
    ├── main/
    │   ├── AndroidManifest.xml      ~ MainActivity theme = Theme.BpLog.Starting
    │   ├── java/dev/bplog/app/
    │   │   ├── MainActivity.kt      ~ installSplashScreen(), exit listener (S3), origin (S6), overlay
    │   │   ├── domain/
    │   │   │   └── SplashPolicy.kt  + pure Kotlin: origin and hide times (S6)
    │   │   └── ui/
    │   │       ├── splash/          +
    │   │       │   ├── SplashViewModel.kt  + SplashState, SplashAction (S8)
    │   │       │   └── SplashOverlay.kt    + mark, name, fades, semantics, touch blocking (S2, S9)
    │   │       ├── navigation/BpLogNavHost.kt ~ onFirstContentReady (S7)
    │   │       ├── history/HistoryScreen.kt   ~ report ready when isLoading ends
    │   │       ├── entry/EditReadingScreen.kt ~ report ready on first composition
    │   │       └── TestTags.kt                ~ splash tags
    │   └── res/
    │       ├── values/themes.xml          ~ Theme.BpLog.Starting; Theme.BpLog windowBackground
    │       ├── values-night/themes.xml    + dark Theme.BpLog (S5)
    │       ├── values/splash_colors.xml   + splash_background, splash_on_background (light)
    │       ├── values-night/splash_colors.xml     + dark
    │       ├── values-v31/splash_colors.xml       + system_neutral1_10
    │       └── values-night-v31/splash_colors.xml + system_neutral1_900
    ├── test/java/dev/bplog/app/
    │   ├── domain/SplashPolicyTest.kt     +
    │   └── ui/splash/SplashViewModelTest.kt +
    └── androidTest/java/dev/bplog/app/ui/
        ├── SplashOverlayTest.kt           +
        ├── SplashFlowTest.kt              +
        ├── NotificationEntryTest.kt       ~ cold start still opens the form
        └── FontScaleAndThemeTest.kt       ~ splash overlay at 200%, light and dark
```

**Structure Decision**: same single module and layering as 001–004. The timing rule is the
only logic and lives in `domain/` as plain Kotlin so it is tested first on the JVM. The
overlay is a UI-layer concern in a new `ui/splash/` package with an MVI ViewModel; there is no
data-layer change. Theme and color resources stay in XML because the starting window is drawn
by the system before any Compose code runs.

## Complexity Tracking

> **Fill ONLY if Constitution Check has violations that must be justified**

No violations. The one new dependency, `core-splashscreen`, is an Android Jetpack library.
