# Contract: Screens, Navigation and Entry Points

**Requirements**: FR-006 to FR-020 | **Research**: R3, R13, R17

## Screens and routes

| Route | Screen | Arguments | Reached from |
|-------|--------|-----------|--------------|
| `HistoryRoute` | Start screen: readings list, newest first; empty state when none | — | App launch |
| `EditReadingRoute` | Add or edit form | `readingId: Long?` (null = new) | "Add" button on History; tapping a reading; reminder notification |
| `SummaryRoute` | Averages, chart and category counts with a period selector | — | Bottom navigation |
| `ExportRoute` | Date range, "Save to device", "Share" | — | Top bar menu on History or Summary |
| `RemindersRoute` | List of reminders, add/edit dialog, permission notices | — | Bottom navigation |
| `AboutRoute` | ESH 2023 category table, "not a diagnosis" text, home threshold note, "Delete all data" | — | Top bar menu; "Learn more" in the History list header |

Bottom navigation has three items: **History**, **Summary**, **Reminders**.

## Fast entry (FR-006, SC-001, SC-002)

From launch: (1) tap the "Add reading" button on History → the form opens with the keyboard
up and the cursor in **Systolic**; type values (the keyboard's "Next" moves systolic →
diastolic → pulse); (2) tap **Save**. That is 2 interactions besides typing, within the
limit of 3.

On save: return to History, show the new reading at the top, and show a "Reading saved"
snackbar. On validation failure: stay on the form, show each error under its field, and keep
all entered values.

## Delete and undo (FR-009, R11)

Deleting from the edit screen, or with the delete button on a history row, opens a
confirmation dialog.
After confirming, the snackbar shows "Reading deleted" with **Undo**. The screen reader
announces the snackbar.

## Reminder entry point (FR-018b, R13)

Notification tap → `MainActivity` with extra `dev.bplog.app.extra.OPEN=add_reading` →
the app navigates to `EditReadingRoute(readingId = null)` on top of `HistoryRoute`, so "Back" leads
to History.

## Permissions UI (FR-018a, R12)

- `POST_NOTIFICATIONS` is requested only when the user saves their first reminder (Android
  13+).
- If denied, the Reminders screen shows a notice: reminders won't appear, plus a button that
  opens the app's notification settings.
- Right after the notification prompt for the first reminder (and only then), if notifications
  are allowed but exact alarms aren't, a dialog "Get reminders on time?" explains that reminders
  may be up to 10 minutes late and offers **Allow** (opens the system setting) or **Not now**.
- If exact alarms still aren't allowed, an optional notice "Reminders may be a few minutes
  late" with an "Allow precise reminders" button stays on the Reminders screen.
- The "notifications are off" notice is not shown while the system prompt is still open.

## Accessibility (FR-020, R17)

- Every screen works in light and dark theme and at 200% font scale without clipped text
  (scrolling is allowed).
- Every interactive element is at least 48dp and has a screen reader label.
- Category labels are text plus an icon. The chart has a text description, and the same
  numbers appear as text on the Summary screen.
