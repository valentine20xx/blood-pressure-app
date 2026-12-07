# Validation Record: Splash Screen

**Date**: 2026-12-07 | **Guide**: [quickstart.md](../quickstart.md) | **Build**: debug and signed release (R8), `versionName 0.4.0`

**Device**: Android emulator "Pixel_10", API 37.2. **No tests ran on the physical phone**
(`RF8M722FR5W`): the tests clear BP Log's data, which could hold the owner's real readings.

Legend: ✅ passed · ⚠️ passed with a note · ⬜ not run

## Automated checks

| Check | Result | Evidence |
|-------|--------|----------|
| Unit tests | ✅ | 377 / 377, including `SplashPolicyTest` (16: P1–P14 and edge cases) and `SplashViewModelTest` (13: V1–V7 and the name minimum) |
| Instrumented tests | ⚠️ | Full run 160 / 161. The one failure was `PhotoReadingFlowTest.photoOnlyReadingIsSavedInThreeInteractions`: the emulator camera preview timed out after 20 s. The splash overlay is off in that test. It passed 4 / 4 when the class was run again. Splash tests: `SplashOverlayTest` 7, `SplashFlowTest` 3, `NotificationEntryTest` 3, `FontScaleAndThemeTest` 44 (2 new) |
| Android Lint | ✅ | 0 errors. 5 warnings, none new: newer AGP, Gradle dependency and plugin versions, and the existing `UsableSpace` hint |
| Release build (R8, throwaway key deleted afterwards) | ✅ | 2.93 MB, `apksigner verify` OK, versionCode 4 / versionName 0.4.0 |
| R8 rules for `core-splashscreen` | ✅ | None needed. The release build shows the same splash as the debug build (below) |

## Privacy checks (Constitution I, FR-005, FR-013)

| Check | Result | Evidence |
|-------|--------|----------|
| Release APK permissions | ✅ | `aapt2 dump permissions`: `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM` and `CAMERA`, plus the signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` from `androidx.core:core:1.19.1`, a dependency the app already had (manifest merger report). No `INTERNET` |
| Splash shows no health data | ✅ | `SplashOverlayTest.showsNothingButTheMarkAndTheName`; every recording below shows only the mark and "BP Log" |

## Timing checks (screen recordings, `screenrecord` at 10–20 frames/s)

| Run | Result | Evidence |
|-----|--------|----------|
| Release, light, empty history | ✅ | From the system splash to History: 1.3 s. Mark only 0.8 s, then the mark with the name 0.5 s and the fade. No blank window first |
| Release, dark | ✅ | 1.1 s; the splash and History are dark; no white frame |
| Debug, light and dark | ✅ | 1.6–1.7 s. The debug build's first frame comes 0.9–1.1 s after the tap |
| Debug, 10,000 readings | ⚠️ | Gone at 1.8 s, and History already showed readings. The name was on screen only ~0.3 s, because the first frame took ~1.4 s and the 1.75 s deadline won (research S6) |
| The mark does not move at the hand-off | ✅ | After the fix in research S3 (1.5 × the icon view on Android 12+): same size and place in every recording. Before the fix the mark shrank by a third |
| History never empty first (SC-004) | ✅ | `SplashFlowTest`; recordings with 10,000 readings |

## Manual scenarios

### US1: Calm start

| Step | Result | Evidence |
|------|--------|----------|
| Force-stop, start from the icon | ✅ | Recordings above |
| Leave with Back, start again | ✅ | `SplashFlowTest` launches after earlier activities in the same process: the splash shows, timed from the activity's creation |
| Home, then back from recents | ✅ | No `onCreate`, so no splash; seen during the recordings |
| Rotate during the splash | ✅ | `SplashFlowTest.rotationDuringTheSplashDoesNotRestartIt` |
| "Don't keep activities": leave and return | ✅ | Recording: back to History with readings and no overlay |

### US2: Theme and accessibility

| Step | Result | Evidence |
|------|--------|----------|
| Dark mode, no white frame (SC-007) | ✅ | Release and debug dark recordings |
| Light mode | ✅ | Recordings |
| Largest font, portrait and landscape | ✅ | `FontScaleAndThemeTest.splashPortrait`, `splashLandscapeSmallPhone` (800 × 360 dp, name beside the mark) |
| TalkBack: one "BP Log" node, nothing behind reachable | ✅ | `SplashOverlayTest.talkBackSeesOneNodeNamedAfterTheApp`, `SplashFlowTest` |
| TalkBack walkthrough by hand | ⬜ | Not run by hand |
| Animations off | ✅ | Recording with all three animation scales at 0: no fade-in or fade-out; gone at 1.65 s |
| Name contrast ≥ 4.5:1 | ✅ | `SplashOverlayTest.nameContrastIsAtLeast4_5In_lightAndDark` |
| Android 8–11 look | ⬜ | No Android 8–11 emulator image is installed. The icon scale below API 31 (factor 1, research S3) is not verified |

### US3: Reminder

| Step | Result | Evidence |
|------|--------|----------|
| Cold start from the notification: splash, then the form | ✅ | `NotificationEntryTest.coldStartFromTheNotificationShowsTheSplashThenTheForm` |
| Notification while the app is open: form, no splash | ✅ | `NotificationEntryTest.notificationWhileTheAppIsOpenOpensTheFormWithoutTheSplash` |

### Release build

| Step | Result | Evidence |
|------|--------|----------|
| Same splash as debug, light and dark | ✅ | Release recordings above |

## Notes

- The 10,000 readings were seeded with a temporary instrumented test calling
  `DebugTools.seed`, which was not committed. The History ⋮ debug items mentioned in
  quickstart.md and the README are commented out in `HistoryRoot`, as they have been since
  commit 9b20e79 (002 polish).
