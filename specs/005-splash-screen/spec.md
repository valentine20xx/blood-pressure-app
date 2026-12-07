# Feature Specification: Splash Screen

**Feature Branch**: `005-splash-screen`

**Created**: 2026-12-07

**Status**: Draft

**Input**: User description: "Create a splash screen for the app."

**Builds on**: [001-bp-reading-log](../001-bp-reading-log/spec.md) (History screen as the first
screen, light and dark theme, opening the add-reading form from a reminder) and the app icon
(heart with a pulse line).

## Clarifications

### Session 2026-12-07

- Q: What does the splash show? → A: The app's mark (heart with a pulse line) with the app
  name "BP Log" under it.
- Q: How long does the splash stay? → A: At least about 1 second, even when the app is ready
  sooner, and until the first screen is ready (still capped at 2 seconds).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Branded, calm app start (Priority: P1)

When the person taps the BP Log icon, they see the app's heart-and-pulse mark with the name
"BP Log" on a plain background straight away, instead of a blank white or black window, and then the History
screen appears with their readings already in place.

**Why this priority**: The start is the first thing the person sees every time they log a
reading. A blank flash or a list that pops in empty and then fills looks broken and makes the
app feel slow. This story alone is the whole feature.

**Independent Test**: Close the app fully, tap its icon, and watch: the splash appears at
once, then the History screen appears with its readings already shown, with no blank window,
no empty list flashing before the readings, and no visible jump between the two.

**Acceptance Scenarios**:

1. **Given** the app is not running, **When** the user taps the app icon, **Then** the splash
   with the app's mark and name is shown at once, with no blank window before it.
2. **Given** the splash is shown, **When** about 1 second has passed and the first screen is
   ready, **Then** the splash
   gives way to the History screen, which already shows the stored readings (or its "no
   readings yet" message), never an empty list that fills in afterwards.
3. **Given** the app is already running in the background, **When** the user returns to it,
   **Then** they see the screen they left, without waiting through the splash again for longer
   than the system needs to bring it back.
4. **Given** the History screen is open, **When** the user presses Back to leave and opens the
   app again, **Then** the splash behaves the same as on a first start.

---

### User Story 2 - Matches the phone's theme and accessibility settings (Priority: P2)

The person uses dark mode at night, or large text. The splash follows the phone's light or
dark setting, so it never flashes bright white in a dark room, and it looks right at every
display and font size.

**Why this priority**: A bright flash at night is unpleasant, and the constitution requires
light and dark themes (Principle IV). The splash from story 1 still works without this, just
less comfortably.

**Independent Test**: Start the app with the phone in light mode, then in dark mode, then
with font and display size at their largest; check that the splash matches the theme and that
the History screen that follows uses the same theme without a flash of the other one.

**Acceptance Scenarios**:

1. **Given** the phone is in dark mode, **When** the app starts, **Then** the splash has a
   dark background and the mark and name are clearly visible on it, and the History screen that follows
   is dark too, with no white flash in between.
2. **Given** the phone is in light mode, **When** the app starts, **Then** the splash has a
   light background matching the app's light theme.
3. **Given** the largest font and display size, **When** the app starts, **Then** nothing on
   the splash is cut off or overlapping; the app name grows with the font size and still fits.
4. **Given** TalkBack is on, **When** the app starts, **Then** TalkBack announces the app (for
   example "BP Log") and then the History screen, without getting stuck on the splash.

---

### User Story 3 - Straight to the form from a reminder (Priority: P3)

A reminder notification says it is time to measure. When the person taps it and the app was
not running, the splash is shown briefly as usual and then the add-reading form opens, just
as it does today.

**Why this priority**: It keeps an existing shortcut working; the reminder path is used less
often than the icon.

**Independent Test**: With the app closed, trigger a reminder, tap the notification, and check
that the splash is shown and then the add-reading form opens, with no stop on the History
screen that needs another tap.

**Acceptance Scenarios**:

1. **Given** the app is not running, **When** the user taps a reminder notification, **Then**
   the splash is shown and then the add-reading form opens directly, as before this feature.
2. **Given** the app is open, **When** the user taps a reminder notification, **Then** the
   add-reading form opens without showing the splash.

---

### Edge Cases

- **Slow start**: if the readings take unusually long to load (very old phone, 10,000
  readings, storage busy), the splash is not shown for more than 2 seconds; after that the
  History screen appears with its own loading indicator.
- **Start fails**: if the stored readings cannot be read, the splash does not stay forever; the
  History screen appears and shows its usual error message.
- **Rotation and resize**: turning the phone or changing window size while the splash is
  showing does not restart it, show it twice or lose a pending "open the form" request.
- **Recreated after the system freed memory**: when the app is brought back after the system
  closed it in the background, the user returns to where they were; the splash shows no
  longer than on a normal start.
- **Theme changed while the app is closed**: the next start uses the new theme.
- **Older Android versions**: the splash looks and behaves the same on every Android version
  the app supports (8.0 and later), not only on newer phones.
- **Animations turned off**: with the phone's "remove animations" setting on, the splash
  appears and disappears without any animation.
- **No health data**: the splash never shows readings, numbers, names or photos, so nothing
  private is visible on the screen before the app is fully open, or in the recent-apps view.

## Requirements *(mandatory)*

### Functional Requirements

**Look**

- **FR-001**: On a start from the app icon while the app is not running, the app MUST show a
  splash with the app's mark (the heart with a pulse line used by the app icon), centered on a
  plain background, before any other screen and without a blank window before it.
- **FR-002**: The splash MUST show the app name "BP Log" as text below the mark, in the app's
  language, and nothing else (no tagline, version or other content).
- **FR-003**: The splash MUST follow the phone's light or dark setting, with a background
  matching the app's own theme for that setting, and the mark and name MUST stay clearly visible on
  both backgrounds, with the name meeting normal text contrast (at least 4.5:1).
- **FR-004**: The splash MUST look the same on every Android version the app supports.
- **FR-005**: The splash MUST NOT show any health data: no readings, values, notes, photos or
  counts.

**Timing**

- **FR-006**: The splash MUST stay visible for at least 1 second (±0.2 s) from the moment it
  appears, even when the first screen is ready sooner, so the mark and name can be seen.
- **FR-007**: The splash MUST stay until the first screen can show its content (on the History
  screen: the stored readings or the "no readings yet" message), so that the user never sees
  an empty list that fills in afterwards.
- **FR-008**: The splash MUST NOT be shown for more than 2 seconds in total, even if loading is
  slower or fails; the 1-second minimum (FR-006) and this cap together mean the splash is
  shown for 1 to 2 seconds on every start where it appears; after that the first screen MUST appear and handle loading or errors as it
  does today.
- **FR-009**: The change from the splash to the first screen MUST be immediate or a short fade
  of no more than 300 ms, and MUST be immediate when the phone's animations are turned off.

**When it shows**

- **FR-010**: Starting from a reminder notification while the app is not running MUST show the
  splash (with the same 1-second minimum) and then open the add-reading form directly, as
  before this feature (001 reminders).
- **FR-011**: Returning to the app while it is still running, rotating the phone or resizing
  its window MUST NOT show the splash again or restart it, and MUST keep the user's place and
  any pending request to open the add-reading form.

**Accessibility and privacy**

- **FR-012**: The splash MUST be usable with TalkBack (announces the app name, then hands over
  to the first screen), MUST NOT clip anything at the largest font and display size, and MUST
  NOT rely on color alone to convey anything.
- **FR-013**: The splash MUST NOT need any new permission or use the network.

### Key Entities

No new data is stored. The splash only reads whether the first screen is ready.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: On 100% of starts from the icon while the app is not running, the first frame the
  user sees is the splash, never a blank window, in both light and dark mode.
- **SC-002**: On a mid-range phone with 1,000 stored readings, the History screen with readings
  is on screen within 1.5 seconds of tapping the icon (the 1-second minimum included).
- **SC-003**: The splash is on screen for at least 0.8 and at most 2 seconds on every start
  where it appears, including on a slow phone with 10,000 readings.
- **SC-004**: In 0 of the tested starts does the History screen appear with an empty list that
  then fills with readings.
- **SC-005**: Starting from a reminder notification reaches the add-reading form with 0 extra
  taps, as before this feature.
- **SC-006**: Recording a new reading still takes no more than 3 interactions from app launch
  (Constitution IV); the splash adds none.
- **SC-007**: In dark mode, 0 starts show a white flash between the splash and the History
  screen.

## Assumptions

- The mark on the splash is the existing launcher icon artwork (red heart with a white pulse
  line); no new logo is designed. The name is the app's existing name text, so it is
  translated wherever the app is.
- Not every Android version can show text on the system's own starting window. The plan
  decides how to show the name the same way on all supported versions (FR-004) without a
  blank window or a visible jump between two splash screens. Backgrounds use the app's existing light and dark theme
  colors.
- The splash is shown on cold starts (the app was not running). On warm starts the system may
  briefly show its own starting window; that is acceptable as long as FR-011 holds.
- The 2-second cap (FR-008) is a reasonable default for a utility app: long enough to cover a
  normal start, short enough that a slow start never looks frozen.
- The 1-second minimum is a deliberate choice for brand visibility. It adds up to about 1
  second to a fast start, which does not count as an interaction under Constitution IV.
- No sound, no animation beyond the optional fade (FR-009), no tips, ads or "what's new"
  content on the splash; those would slow down logging (Constitution IV, V).
- No setting to turn the splash off is added (Constitution V, YAGNI).
- Startup clean-up work that already runs when the app starts (leftover photos, backup and
  report files) is not made slower or faster by this feature and is not something the splash
  waits for unless the first screen needs it.
- **Constitution**: no amendment is expected. Principle I is kept by showing no health data;
  Principle IV by following light and dark themes, TalkBack and font scaling and by adding no
  interactions; Principle V by adding no settings. The plan must record any library beyond
  Android Jetpack in Complexity Tracking.
