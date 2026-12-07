# Data Model: Splash Screen

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Date**: 2026-12-07

Nothing is stored in the database or on disk. The entities below are in-memory values used to
decide when the splash hides (research S6–S8).

## SplashPolicy (domain, pure Kotlin)

Constants (milliseconds):

| Name | Value | Source |
|------|-------|--------|
| `MIN_VISIBLE` | 1000 | FR-006, clarification Q2 |
| `HIDE_DEADLINE` | 1750 | FR-008: 2000 minus the fade |
| `FADE_OUT` | 250 | FR-009 (≤ 300) |
| `NAME_FADE_IN` | 150 | S2 |
| `NAME_MIN_VISIBLE` | 500 | S6 (added during implementation) |
| `PROCESS_ORIGIN_WINDOW` | 1750 | S6 |

Functions:

- `origin(firstActivityInProcess: Boolean, processStartMs: Long, activityCreatedMs: Long): Long`
  - Returns `processStartMs` when `firstActivityInProcess` is true and
    `activityCreatedMs - processStartMs` is between 0 and `PROCESS_ORIGIN_WINDOW`.
  - Otherwise returns `activityCreatedMs`.
- `hideAt(originMs: Long, readyAtMs: Long?, nameShownAtMs: Long?): Long`
  - Returns `min(max(originMs + MIN_VISIBLE, readyAtMs ?: ∞, (nameShownAtMs ?: ∞) + NAME_MIN_VISIBLE), originMs + HIDE_DEADLINE)`.
  - `readyAtMs` is null while the first screen is not ready; `nameShownAtMs` is null until the
    overlay with the name has appeared.

All times are on one monotonic clock (`SystemClock.uptimeMillis()`, which is also the clock of
`Process.getStartUptimeMillis()`).

## SplashState (UI)

| Field | Type | Meaning |
|-------|------|---------|
| `phase` | `Showing` \| `Hiding` \| `Gone` | Overlay drawn opaque, fading out, or removed |
| `nameVisible` | Boolean | The name has faded in (set at the first overlay frame) |
| `animate` | Boolean | `false` when the phone's animations are off: no fades |

Transitions:

```text
start (fresh launch) ──► Showing ──(clock ≥ hideAt)──► Hiding ──(FADE_OUT elapsed, or at once if !animate)──► Gone
start (restored after process death, or "splash done" in SavedStateHandle) ──► Gone
```

- `Showing → Hiding` happens exactly once. `hideAt` is recomputed when `ContentReady` arrives.
- `Gone` is final. "Splash done" is written to the `SavedStateHandle` when `Gone` is reached.
- Rotation keeps the ViewModel and its phase; nothing restarts.

## SplashAction (UI)

| Action | From | Effect |
|--------|------|--------|
| `ContentReady` | `HistoryRoot` when `isLoading` turns false; `EditReadingRoot` on first composition | Sets `readyAt` to now the first time; later calls are ignored |
| `IconBoundsKnown(bounds)` | `MainActivity` exit listener (S3) | Stores where to draw the whole icon drawable; null means the centred 288 dp fallback |
| `NameShown` | `SplashOverlay` first composition | Sets `nameShownAt` to now the first time; the name fades in |

## Resources

| Resource | Light | Dark | API 31+ light | API 31+ dark |
|----------|-------|------|---------------|--------------|
| `splash_background` | light neutral, near M3 light background | dark neutral, near M3 dark background | `@android:color/system_neutral1_10` | `@android:color/system_neutral1_900` |
| Splash icon | `@drawable/ic_launcher_foreground`, no icon background | same | same | same |
| `splash_on_background` (name text) | dark neutral | light neutral | `@android:color/system_neutral1_900` | `@android:color/system_neutral1_10` |

The name is `@string/app_name` ("BP Log") in `splash_on_background`; its contrast with
`splash_background` is at least 4.5:1 in every column.
