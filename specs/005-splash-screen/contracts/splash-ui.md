# Contract: Splash Screen (UI and domain API)

**Feature**: [spec.md](../spec.md) | **Plan**: [plan.md](../plan.md) | **Research**: S1–S10

This is what the user sees and what the tests check. Values come from
[data-model.md](../data-model.md).

## When the splash appears

| Situation | System splash (mark) | Overlay (mark + name) |
|-----------|----------------------|-----------------------|
| Tap the icon, app not running | Yes | Yes, 1.0–2.0 s in total |
| Tap the icon after leaving with Back (process still alive) | Yes, if the system shows it | Yes, timed from the activity's creation |
| Tap a reminder, app not running | Yes | Yes, then the add-reading form (no History stop) |
| Tap a reminder, app open | No | No |
| Return from the background / recents, activity alive | No | No |
| Rotation or window resize during the splash | — | Continues; does not restart |
| Rotation or window resize after the splash | — | No |
| Activity restored after process death | Maybe (system) | No |

## What it shows

1. Background: `splash_background`, filling the whole window, edge to edge.
2. The mark (`ic_launcher_foreground`, heart with pulse line), at the position and size the
   system splash used (`iconView` bounds), or centred at 288 × 288 dp if unknown.
3. The text "BP Log" (`@string/app_name`, translated with the app) in `splash_on_background`,
   24 dp below the mark's visible circle (two thirds of the icon size, centred), horizontally
   centred. If it does not fit vertically, it is placed 24 dp after the mark's visible circle
   on the end side, vertically centred.
4. Nothing else: no readings, numbers, photos, version, tagline, progress indicator or button.

## Timing

1. The system splash hands over to the overlay at the first frame. The mark does not move or
   change size (≤ 1 dp difference). The name fades in over 150 ms.
2. The overlay starts to fade out at `SplashPolicy.hideAt(origin, readyAt, nameShownAt)` and
   the fade takes 250 ms. With the name shown at once, hence:
   - ready at 300 ms → fade starts at 1000 ms, gone at 1250 ms;
   - ready at 1400 ms → fade starts at 1400 ms, gone at 1650 ms;
   - never ready → fade starts at 1750 ms, gone at 2000 ms;
   - name shown at 900 ms (slow first frame), ready at 950 ms → fade starts at 1400 ms.
   The name stays at least 500 ms once shown, within the 1750 ms deadline.
3. With animations off: no fades; the overlay is removed at `hideAt`.
4. When the overlay is gone, the first screen already shows its content: History shows the
   readings or "no readings yet", never an empty list being filled.

## Accessibility and input

1. TalkBack: the overlay is one node labelled "BP Log". Nothing underneath can be reached
   while it is shown. After it is gone, TalkBack moves into the History screen (or the form).
2. Touches on the overlay are consumed. Back leaves the app as usual.
3. At 200% font and the largest display size, in portrait and landscape, nothing is clipped
   or overlaps.
4. The name's contrast with the background is at least 4.5:1 in light and dark.

## Domain API: `dev.bplog.app.domain.SplashPolicy`

```kotlin
object SplashPolicy {
    const val MIN_VISIBLE_MS = 1000L
    const val HIDE_DEADLINE_MS = 1750L
    const val FADE_OUT_MS = 250L
    const val NAME_FADE_IN_MS = 150L
    const val NAME_MIN_VISIBLE_MS = 500L
    const val PROCESS_ORIGIN_WINDOW_MS = 1750L

    fun origin(firstActivityInProcess: Boolean, processStartMs: Long, activityCreatedMs: Long): Long
    fun hideAt(originMs: Long, readyAtMs: Long?, nameShownAtMs: Long?): Long
}
```

No Android types; covered by `DomainPurityTest`.

### Required test cases (`SplashPolicyTest`, written first)

| # | Input | Expected |
|---|-------|----------|
| P1 | first activity, process start 10 000, created 10 300 | origin 10 000 |
| P2 | first activity, process start 10 000, created 12 000 (> 1750 later) | origin 12 000 |
| P3 | not the first activity, process start 10 000, created 50 000 | origin 50 000 |
| P4 | first activity, created before process start (clock oddity) | origin = created |
| P5 | origin 0, ready 300 | hideAt 1000 |
| P6 | origin 0, ready 1000 | hideAt 1000 |
| P7 | origin 0, ready 1400 | hideAt 1400 |
| P8 | origin 0, ready 1900 | hideAt 1750 |
| P9 | origin 0, never ready (null) | hideAt 1750 |
| P10 | hideAt + FADE_OUT never exceeds origin + 2000 for any ready and name time | holds |
| P11 | origin 0, name 900, ready 950 | hideAt 1400 |
| P12 | origin 0, name 1400, ready 1300 | hideAt 1750 |
| P13 | origin 0, name never shown, ready 300 | hideAt 1750 |
| P14 | origin 0, name 200, ready 300 | hideAt 1000 |

P5–P9 use name shown at the origin.

### Required test cases (`SplashViewModelTest`, fake clock)

| # | Scenario | Expected |
|---|----------|----------|
| V1 | fresh start, ready at 300 | `Showing` until 1000, `Hiding` until 1250, then `Gone` |
| V2 | fresh start, never ready | `Hiding` at 1750, `Gone` at 2000 |
| V3 | `ContentReady` sent twice (300 and 900) | first one counts; `Hiding` at 1000 |
| V4 | animations off, ready at 300 | `Gone` at 1000 with no `Hiding` |
| V5 | restored after process death (saved "done" or restored instance state) | `Gone` at once |
| V6 | same ViewModel used after a configuration change at 500 | no restart; `Hiding` at 1000 |
| V7 | `Gone` reached | "splash done" written to the `SavedStateHandle` |
