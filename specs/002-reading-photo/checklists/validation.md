# Validation Record: Photo of the Monitor Display

**Date**: 2026-11-30 | **Guide**: [quickstart.md](../quickstart.md) | **Build**: debug and signed release (R8)

**Device**: Android emulator "Pixel_10", API 37.2 (Google Play image), 1080×2424, back camera
"VirtualScene" (960×1280 captures). **No physical phone and no real blood pressure monitor**
(see "Not yet validated").

Legend: ✅ passed · ⚠️ passed with a note · ⬜ not run

## Automated checks

| Check | Result | Evidence |
|-------|--------|----------|
| Unit tests (`testDebugUnitTest`) | ✅ | 205 / 205 (135 from 001 + 70 new) |
| Instrumented tests (`connectedDebugAndroidTest`) | ✅ | 95 / 95 (57 from 001 + 38 new), none skipped, including the camera tests on the virtual camera |
| Android Lint (`lintDebug`) | ✅ | 0 errors. 2 warnings: a newer Gradle version, and `UsableSpace` in `PhotoProcessor` (it only picks the "storage full" message) |
| Release build (`assembleRelease`, R8, throwaway key deleted afterwards) | ✅ | 2.8 MB APK (001: 2.0 MB; the difference is CameraX); `apksigner verify` OK |
| Migration v1 → v2 | ✅ | `MigrationTest.migrate1To2KeepsEveryReadingUnchanged`, plus a real upgrade (below) |

## Privacy checks (Constitution I, SC-006, SC-007)

| Check | Result | Evidence |
|-------|--------|----------|
| Release APK permissions | ✅ | `aapt2 dump permissions`: the 001 list plus `CAMERA`; no `INTERNET`. `PermissionsTest` also checks that the camera `uses-feature` is not required |
| Camera permission only on first **Take photo** | ✅ | Fresh install: no prompt until **Take photo** was tapped |
| Choosing an image needs no permission | ✅ | System Photo Picker opened with no prompt; `CAMERA` stayed not granted; no media permission is declared |
| No photo in the gallery | ✅ | After taking, choosing, viewing, replacing and saving photos, `content query` on the media store showed no app images (only the test image pushed for the picker check) |
| Stored copy has no metadata | ✅ | Camera photo: no EXIF segment. Chosen image: source had 3 EXIF tags (model, capture date, GPS), stored copy 0. Also `PhotoProcessorTest` |
| Raw camera capture not left behind | ✅ | `cache/camera/` empty after saving; `PhotoReadingFlowTest` |
| Delete all data removes every photo | ✅ | `DataWiperTest` (photos folder and camera temp file) |
| Photos excluded from cloud backup | ⬜ | Rules in `data_extraction_rules.xml` and `backup_rules.xml` (`file` domain `photos/`). Inspecting a cloud backup needs a rootable image, as in 001 |
| No network traffic | ⚠️ | Not measured again for 002. No `INTERNET` permission, and CameraX and ExifInterface open no network connections; 001's `netstats` check still applies |

## Manual scenarios

### US1: Save a reading as a photo
| Step | Result | Evidence |
|------|--------|----------|
| Add reading → Take photo → shutter → Save (3 in-app taps) | ✅ | Emulator; `PhotoReadingFlowTest.photoOnlyReadingIsSavedInThreeInteractions` |
| History shows "Values not entered" and "Photo" | ✅ | Screenshot |
| Photo upright, keyboard stays down after the camera | ✅ | Screenshot (keyboard bug found and fixed during US1) |
| Systolic only → `128/–`, no category | ✅ | `HistoryViewModelTest`, `FontScaleAndThemeTest.historyWithPhotoReadings` |
| Photo + systolic 300 → range error, photo kept | ✅ | `EditReadingViewModelPhotoTest` |
| Closing the camera leaves the form unchanged | ✅ | `PhotoReadingFlowTest` |
| Leaving the form without saving deletes the draft photo | ✅ | `PhotoReadingFlowTest`, `EditReadingViewModelPhotoTest` |

### US2: Fill in values later
| Step | Result | Evidence |
|------|--------|----------|
| Viewer: pinch, double-tap, zoom buttons, Back | ✅ | `PhotoViewerTest`; emulator: 3× sharp on drawn digits |
| Type 135/86 (manual: 138/87) → category, photo and time kept | ✅ | `PhotoReadingFlowTest`; emulator screenshot |

### US3: Manage the photo
| Step | Result | Evidence |
|------|--------|----------|
| Choose image sets the time from the image's capture time | ✅ | Real Photo Picker on the emulator: Nov 29, 7:40 AM and "Time set from the photo"; `PhotoManageFlowTest` |
| Add image to a typed reading keeps values and time | ✅ | `PhotoManageFlowTest` |
| Replace leaves exactly one file | ✅ | `PhotoManageFlowTest.replacingThePhotoLeavesExactlyOneFile` |
| Remove photo with values → file deleted after save | ✅ | `PhotoManageFlowTest` |
| Remove photo without values → blocked with message | ✅ | `PhotoManageFlowTest` |
| Delete → Undo keeps photo; file goes when Undo ends | ✅ | `PhotoManageFlowTest`, `HistoryViewModelTest` (including overlapping deletes) |

### US4: Summary and export
| Step | Result | Evidence |
|------|--------|----------|
| 120/80, 140/90 + photo-only → 130/85 and "1 reading without values isn't included" | ✅ | `SummaryFlowTest` |
| Seeded data: "Based on 11 readings" and "3 readings without values aren't included"; chart only complete readings | ✅ | Emulator screenshot |
| Only photo readings → "No readings with values in this period." | ✅ | Release build on the emulator; `SummaryViewModelTest` |
| CSV v3: empty values and category, `has_photo`, no image data | ✅ | `ExportFlowTest` reads the saved file back; `CsvFormatterTest` |

### Edge cases
| Step | Result | Evidence |
|------|--------|----------|
| Non-image file → "This file can't be used as a photo." | ✅ | `PhotoProcessorTest` (Unreadable) and `EditReadingViewModelPhotoTest` (message) |
| Large image scaled to ≤ 2048 px, upright | ✅ | `PhotoProcessorTest` (4000×3000 rotated 90° → 1536×2048) |
| Draft survives process death | ✅ | `EditReadingViewModelPhotoTest.draftPhotoSurvivesProcessDeath`. The camera runs in-app, so the common "killed while in the camera app" case doesn't arise; not tested with `am kill` while the picker was open |
| Update from the committed 001 build keeps readings | ✅ | 001 debug build (commit 8a34500) installed, reading 142/88/74 added, new build installed over it: reading unchanged, photo buttons offered, no crash |

### Accessibility
| Step | Result | Evidence |
|------|--------|----------|
| 200% font, light and dark: form with photo, viewer, camera screen, history photo rows, summary line | ✅ | `FontScaleAndThemeTest` (11 screens × 2 themes) |
| Labels and 48dp targets | ✅ | Code pass (T073): shutter 72dp "Take photo", zoom buttons 56dp, close 48dp, preview "Photo of the monitor display, taken …" with click label "Enlarge photo", history "Has photo" next to the visible word "Photo" |
| TalkBack on a device | ⬜ | Not run with TalkBack switched on |

### Performance (SC-005)
| Step | Result | Evidence |
|------|--------|----------|
| 10,000 readings, 1,000 with photos: History and Summary within 1 s | ✅ | `PerformanceTest`: Summary 584 ms, History 738 ms. Once 2,755 ms under heavy machine load (load average about 8); 467–871 ms in every other run |
| Shutter to preview within 2 s | ⚠️ | Looked well under 2 s on the emulator; not timed |

### Release build smoke test (T075)
| Step | Result | Evidence |
|------|--------|----------|
| Camera permission, capture, preview, viewer, save, History, Summary, Export after R8 | ✅ | Emulator, 0 `FATAL EXCEPTION` in logcat |

## Not yet validated

1. **SC-003 on real hardware**: digits of a real monitor photographed at arm's length on a
   physical phone. The emulator camera only shows a virtual room.
2. **Average photo size on a real phone** (SC-004): emulator photos were about 100 KB at
   960×1280; a 12 MP phone photo is scaled to 2048 px and is expected at 0.3–0.8 MB.
3. **Cloud backup exclusion** of `photos/` (needs a rootable image), as for 001.
4. **TalkBack** walk-through of the photo screens on a device.
5. **API 26**: not run, same as 001 (no system image installed).
6. **Version number**: `versionCode` is still 1 and `versionName` 0.1.0. Bump them before
   publishing a build with schema v2.
