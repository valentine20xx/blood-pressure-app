# Contract: Screens and Navigation (backup)

**Requirements**: FR-002 to FR-004, FR-006 to FR-008, FR-012, FR-014, FR-016, FR-019 |
**Research**: B4, B7, B9, B10

## New route

| Route | Screen | Reached from |
|-------|--------|--------------|
| `BackupRoute` | "Back up & restore" | History ⋮ menu, item "Back up & restore", next to "Export" |

## Screen layout

- **Top bar**: title and a back button.
- **"Back up" card**:
  - Text: "Saves all readings, photos and reminders in one file protected by a password."
  - Buttons: **Back up** (primary) and **Share backup…**.
  - When there is no data, the buttons are disabled and the card says "There is nothing to
    back up yet."
- **"Restore" card**:
  - Text: "Replaces all data on this phone with a backup."
  - Button: **Restore from file**.
- **Progress**: while an operation runs, a determinate progress indicator with text such as
  "Saving photos: 12 of 15". Other buttons are disabled.
- **Result**: a card such as "Backup saved: 120 readings, 15 photos, 2 reminders" (plus
  "2 photos were missing" if any), or the error message from data-model.md "BackupError".

## Back up flow (FR-002, FR-003, FR-016)

1. **Back up** opens the password dialog:
   - Text: "Your backup contains your blood pressure readings and photos. Choose a password
     to protect it. If you forget it, the backup can't be restored."
   - Fields **Password** and **Repeat password**, each with a show/hide button.
   - Buttons **Continue** and **Cancel**.
   - Errors appear under the fields (data-model.md BackupPassword).
2. **Continue** opens the system "save as" screen (`CreateDocument`), with the file name from
   contracts/backup-file.md.
3. **Cancel** on the system screen writes nothing and returns to the screen.
4. After writing, the result card appears.

**Share backup…** follows the same password step, then writes a temporary file and opens the
system share sheet. Nothing is sent until a target is picked.

**Interactions** (SC-001): History ⋮ (1) → Back up & restore (2) → Back up (3) → Continue (4),
then the system's save button. Typing is not counted.

## Restore flow (FR-007, FR-008, FR-014, FR-012)

1. **Restore from file** opens the system file picker (`OpenDocument`, all files).
2. The header is read:
   - "not a backup" or "newer version" ends the flow with a message;
   - otherwise the password dialog opens (one field, **Restore** and **Cancel**).
3. A wrong password shows "Wrong password. Try again." and the field stays open.
4. Progress is shown while checking ("Checking backup…").
5. The confirmation dialog shows:
   - "Backup from {date, time}";
   - "{n} readings, {p} photos, {r} reminders";
   - when the phone has data: "This replaces the {n2} readings and {r2} reminders on this
     phone.";
   - buttons **Replace my data** (destructive colour), **Back up current data first** and
     **Cancel**.
6. **Back up current data first** runs the back up flow, then returns to this dialog. If that
   save is cancelled, the dialog is shown again unchanged.
7. On success:
   - "Restore finished: n readings, p photos, r reminders".
   - If an enabled reminder was restored and notifications aren't allowed (Android 13+), the
     notification permission prompt appears.

## Accessibility

- Every dialog title is a heading, and the password fields have labels.
- The show/hide buttons say "Show password" or "Hide password".
- Progress text is announced (polite live region).
- The confirmation dialog's destructive button is labelled in words, not by colour alone.
- Everything works at 200% font and in both themes (FR-019).
