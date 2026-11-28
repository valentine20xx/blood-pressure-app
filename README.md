# BP Log

A private, offline Android app for logging home blood pressure readings.

- **Record** systolic and diastolic pressure (mmHg), with optional pulse, arm, body position and
  a note. The time defaults to now and invalid values are rejected, never changed.
- **Review** your history, newest first, with each reading labelled using the 2023 European
  Society of Hypertension (ESH) categories. Edit, delete with undo, or delete all data.
- **Summary**: averages for the last 7, 30 or 90 days or all time, a trend chart and how many
  readings fall into each category.
- **Export** a date range to a CSV file you can save or share, for example with your doctor.
- **Reminders** at the times and weekdays you choose. Tapping one opens the add-reading form.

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

The instrumented tests need a running emulator or device. Debug builds have two extra items in
the History ⋮ menu that add sample data (20 readings, or 10,000 for performance checks); they
are not in release builds.

The full validation guide, including privacy checks and manual scenarios, is in
[specs/001-bp-reading-log/quickstart.md](specs/001-bp-reading-log/quickstart.md).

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
- `specs/001-bp-reading-log/`: the specification, plan, research, data model, contracts and
  task list this app was built from (Spec Kit).
