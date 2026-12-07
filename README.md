# BP Log

A private, offline Android app for logging home blood pressure readings.

- **Record** systolic and diastolic pressure (mmHg), with optional pulse, arm, body position and
  a note. The time defaults to now and invalid values are rejected, never changed.
- **Photo of the monitor**: take a photo of the display (or choose an existing image) and save
  the reading without typing anything. With a photo, every field is optional. Later, open the
  photo full screen, zoom in, and type the values.
- **Review** your history, newest first, with each reading labelled using the 2023 European
  Society of Hypertension (ESH) categories. Readings without values are marked "Values not
  entered" and have no category. Edit, delete with undo, or delete all data.
- **Summary**: averages for the last 7, 30 or 90 days or all time, a trend chart and how many
  readings fall into each category. Readings without values are left out, and the summary
  says how many.
- **Export** a date range to a CSV file you can save or share, for example with your doctor.
  The file says which readings have a photo; the photos themselves stay on your phone.
- **PDF report** for printing or sending to your doctor: a summary with averages, a blood
  pressure chart, a pulse chart and the readings per category, then a table of every reading
  in the dates you choose (all readings by default).
- **Reminders** at the times and weekdays you choose. Tapping one opens the add-reading form.
- **Back up & restore** everything (readings, photos, reminders) in one password-protected
  file, for example before changing phones.

When the app starts, a short splash shows the heart-and-pulse mark and the name "BP Log" in
your phone's light or dark theme, for about 1 to 2 seconds, until your readings are ready.

Categories are for information only and are not a diagnosis.

## Privacy

- Readings stay on your phone. The app has **no internet permission** and contains no
  analytics, advertising or crash-reporting libraries.
- Data only leaves the phone when you export it and choose where to save it or which app to
  send it with.
- Readings are excluded from cloud backup. They can move to a new phone through Android's
  device-to-device transfer.
- The app asks for notification permission only when you create your first reminder, and
  offers optional "precise reminders" so reminders aren't delayed.
- The PDF report is not password protected, so the app says so before you save or share it.
  It contains no photos (only whether a reading has one) and nothing about you or your phone
  beyond your readings.
- Backups are encrypted with a password you choose. Without it, nothing in the file can be
  read, and any change to the file is detected. The app never uploads a backup and never stores
  the password; screenshots are blocked while you type it.
- The app asks for camera access only the first time you tap **Take photo**. The camera runs
  inside the app, so no other app sees the photo. Choosing an existing image uses the system
  photo picker and needs no permission.
- Photos are kept in the app's private storage, never in your gallery. Each one is saved as a
  new, upright copy (at most 2048 pixels) without location or device information. Photos are
  excluded from cloud backup like the readings, and are deleted with their reading or with
  "Delete all data".

## Back up and restore

History ⋮ → **Back up & restore**:

- **Back up** saves one `.bplog` file with all readings (every field, including time zones),
  their photos and your reminders. You choose a password (at least 8 characters), then where to
  save the file: the phone, a USB stick or your own cloud storage. **Share backup…** sends the
  same file with another app.
- **Restore from file** asks for the backup's password, checks the whole file, shows its date
  and contents, and then **replaces** all data on this phone. If the phone already has data,
  you can back it up first. If anything goes wrong, nothing on the phone changes.
- **Keep your password safe.** It can't be recovered, and without it the backup can't be
  restored.
- The CSV export is for doctors and spreadsheets. The `.bplog` backup is for this app only.

## PDF report

History ⋮ → **PDF report**: choose the dates (from your first reading to today by default),
then **Save to device** or **Share**.

- Page 1: the period, the number of readings, averages, lowest and highest values, a blood
  pressure chart with the ESH 140/90 thresholds, a pulse chart and the readings per category,
  calculated exactly as on the Summary screen. Readings without values are listed in the table
  but left out of these, and the report says how many.
- Then a table of every reading, newest first: date and time, systolic, diastolic, pulse,
  category, arm, position, whether it has a photo, and the note, exactly as stored. A reading
  taken in another time zone shows its UTC offset.
- Pages fit both A4 and US Letter at 100%, print clearly in black and white, and every page
  shows the period and "Page n of m". With many readings, the charts show daily, weekly or
  monthly averages and say so.

These rules come from the project constitution, [.specify/memory/constitution.md](.specify/memory/constitution.md).

## Requirements

- Android 8.0 (API 26) or newer.
- To build: the Android SDK with platform `android-37.2` (Android Gradle Plugin installs it if
  missing) and a full JDK. On a machine whose system Java is only a runtime, use Android
  Studio's bundled JDK:

  ```bash
  export JAVA_HOME=~/.local/share/JetBrains/Toolbox/apps/android-studio/jbr
  ```

## Build and test

```bash
./gradlew :app:testDebugUnitTest
```

```bash
./gradlew :app:connectedDebugAndroidTest
```

```bash
./gradlew :app:lintDebug
```

```bash
./gradlew :app:installDebug
```

The instrumented tests need a running emulator or device. The camera tests use the emulator's
virtual back camera and are skipped on devices without a camera. Debug builds have two extra
items in the History ⋮ menu that add sample data (20 readings plus 5 with drawn monitor
photos, or 10,000 readings of which 1,000 have photos, for performance checks); they are not
in release builds.

The full validation guides, including privacy checks and manual scenarios, are in
[specs/001-bp-reading-log/quickstart.md](specs/001-bp-reading-log/quickstart.md) and
[specs/002-reading-photo/quickstart.md](specs/002-reading-photo/quickstart.md) (photos) and
[specs/003-data-backup/quickstart.md](specs/003-data-backup/quickstart.md) (backups),
[specs/004-pdf-report/quickstart.md](specs/004-pdf-report/quickstart.md) (PDF report) and
[specs/005-splash-screen/quickstart.md](specs/005-splash-screen/quickstart.md) (splash screen).

Instrumented tests run with `BpLogTestRunner`, which turns the splash overlay off for tests
that are not about the splash.

## Release builds

```bash
./gradlew :app:assembleRelease
```

Release builds are minified with R8. Signing values are **never** stored in this repository.
Provide them either in `~/.gradle/gradle.properties`:

```properties
bplog.signing.storeFile=/path/to/your-release.jks
bplog.signing.storePassword=…
bplog.signing.keyAlias=…
bplog.signing.keyPassword=…
```

or as environment variables `BPLOG_SIGNING_STOREFILE`, `BPLOG_SIGNING_STOREPASSWORD`,
`BPLOG_SIGNING_KEYALIAS` and `BPLOG_SIGNING_KEYPASSWORD`. Without them, the release APK is
built unsigned.

The application ID is `dev.bplog.app`, which is a placeholder. Choose the final ID before the first
Play Store upload, because it can't be changed afterwards.

## Project layout

- `app/src/main/java/dev/bplog/app/`
  - `domain/`: pure Kotlin rules (validation, ESH classification, statistics, CSV format,
    reminder timing) and the interfaces the screens use.
  - `data/`: Room database and the implementations of those interfaces.
  - `ui/`: Jetpack Compose screens, one ViewModel each.
  - `reminders/`: alarms, notification, receivers.
  - `export/`: saving and sharing CSV files.
  - `data/photo/`: storing photos (upright, scaled, without metadata) in private storage.
  - `ui/camera/`: the in-app camera screen.
  - `domain/backup/`, `data/backup/`, `ui/backup/`: the backup file format and encryption,
    saving and restoring, and the Back up & restore screen.
  - `domain/report/`, `data/report/`, `ui/report/`: the PDF report's content and page layout,
    drawing it as a PDF, and the PDF report screen.
  - `domain/SplashPolicy.kt`, `ui/splash/`: when the splash hides, and the overlay that adds
    the app name to the system splash.
- `specs/001-bp-reading-log/`, `specs/002-reading-photo/`, `specs/003-data-backup/`,
  `specs/004-pdf-report/` and `specs/005-splash-screen/`: the specifications, plans,
  research, data models, contracts and task lists this app was built from (Spec Kit).
