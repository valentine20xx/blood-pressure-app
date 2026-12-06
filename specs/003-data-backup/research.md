# Research: Back Up and Restore All Data

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Date**: 2026-12-06

Decisions are numbered B1–B13. Feature 001 decisions (R1–R18) and 002 decisions (P1–P12)
still apply unless replaced here.

## B1. File layout: encrypted container around a ZIP

- **Decision**: A backup is one file, `bp-log-backup_<yyyy-MM-dd>.bplog`, with:
  1. A short **plain header**: magic bytes, container version, key-derivation settings
     (algorithm, iterations, salt), the stream's nonce prefix, and a password check value
     (B3). The header holds no user data.
  2. An **encrypted body** in fixed-size chunks (B2). Decrypted, the body is a standard ZIP
     with `manifest.json`, `readings.json`, `reminders.json` and `photos/<uuid>.jpg`.

  The exact byte layout is in [contracts/backup-file.md](./contracts/backup-file.md).
- **Rationale**:
  - ZIP (`java.util.zip`) streams entries one by one, so photos never need to be in memory
    together.
  - JSON keeps the content readable to future versions of the app (B6).
  - Everything in this format comes from the JDK and an existing dependency (B5).
  - Only the header can be read without the password, as the spec says (Key Entities).
- **Alternatives considered**:
  - SQLite database copy: it ties the format to the Room schema version, and photos would
    still be separate.
  - Encrypting each ZIP entry (ZIP AES): `java.util.zip` doesn't support it, and the entry
    names and sizes would leak.

## B2. Encryption: AES-256-GCM in authenticated chunks (STREAM construction)

- **Decision**:
  - **Chunks**: the body is split into 64 KiB plaintext chunks, each encrypted with
    AES-256-GCM (`javax.crypto`, 128-bit tag).
  - **Nonce**: 96 bits = a 7-byte random prefix (per file, from the header), a 4-byte chunk
    counter, and a 1-byte "last chunk" flag.
  - **Associated data**: the full header, so changing any header byte fails decryption.
  - **Framing**: each chunk is written as a 4-byte length followed by ciphertext and tag.
- **Rationale**:
  - SC-007 and FR-016 require that changed, reordered, truncated or appended data is
    detected. The counter catches reordering, the last-chunk flag catches truncation and
    appended data, and GCM catches changes.
  - Android's GCM implementation buffers the whole message before releasing plaintext. A
    single GCM message over a 500 MB backup would run out of memory, but 64 KiB chunks keep
    memory constant.
  - This is the published "STREAM" online-AEAD construction (Hoang, Reyhanitabar, Rogaway,
    Vizár 2015), also used by Tink's streaming AEAD.
  - It lives in plain Kotlin (`domain/backup/`), so it is tested first on the JVM
    (Constitution III).
- **Alternatives considered**:
  - Tink `StreamingAead`: a third-party library needing a Complexity Tracking entry, and it
    has no password-based key derivation, so B3 would still be needed.
  - One GCM message: runs out of memory, as above.
  - AES-CBC with HMAC: more parts to get right, with no benefit over GCM.
  - Jetpack Security (`security-crypto`): deprecated, and built on Android Keystore keys
    bound to one device. A backup must open on a new phone.

## B3. Password → key: PBKDF2-HMAC-SHA256, 600,000 iterations

- **Decision**:
  - `SecretKeyFactory("PBKDF2WithHmacSHA256")` (available from API 26), with a 16-byte random
    salt per file and 600,000 iterations (the 2023 OWASP guidance for PBKDF2-SHA256).
  - It derives 64 bytes: 32 for the AES key and 32 for an HMAC-SHA256 **password check** over
    the header, stored in the header.
  - The iteration count is stored in the header, so later versions can raise it and still
    open old files.
  - **Restore checks**: a wrong check value means "wrong password" (FR-016a). A correct check
    value followed by a failing chunk means "damaged file".
- **Rationale**:
  - PBKDF2 is the only memory-light password KDF built into every Android version from 26.
  - 600,000 iterations take about 0.5–2 s on a phone. That is acceptable for an action done
    rarely, and the app shows "Preparing…" meanwhile.
  - The check value lets the app tell a wrong password from a damaged file, as the spec's
    messages need.
- **Alternatives considered**:
  - Argon2id: memory-hard and stronger, but there is no platform implementation; a native
    third-party library would need justification. Worth revisiting if Android adds it.
  - scrypt: same problem.
- **Password rules**: at least 8 characters, entered twice (FR-016). No composition rules.
  The password is kept in a `CharArray`, cleared after key derivation, and never put in
  `SavedStateHandle`, logs or crash output.

## B4. Creating a backup: stream straight to the destination

- **Decision**:
  1. **Read**: in one database transaction, read all readings and reminders, so the backup is
     a consistent snapshot.
  2. **Destination**: the user picks it through the Storage Access Framework
     (`CreateDocument("application/octet-stream")`).
  3. **Pipeline**: ZIP writer → chunked encrypter → the document's `OutputStream`, on
     `Dispatchers.IO`. Photos are streamed from `filesDir/photos/` one by one.
  4. **Progress**: shown as photos done out of photos total.
  5. **Missing photos**: a photo missing on disk is skipped. The reading keeps no photo in the
     backup, and the missing ones are counted for FR-004.
  6. **Failure**: the half-written document is deleted (`DocumentsContract.deleteDocument`)
     and the error is shown.
  7. **Share**: writes the same stream to `cacheDir/backup/`, offers it through the existing
     FileProvider and `ACTION_SEND`, and deletes it the next time the screen opens and on
     "Delete all data" (as for CSV, 001 R14). Only sharing needs a second copy on the phone
     (spec edge case "Large backups").
- **Rationale**: there is no temporary copy when saving (spec edge case), memory use is
  constant, and SAF lets the user pick local storage, USB or a cloud provider without any
  storage permission (FR-002, Constitution I).
- **Alternatives considered**:
  - Building the file in the cache first: doubles the storage needed.
  - WorkManager: it would let a backup continue after the app is closed. That isn't needed
    here: a backup takes seconds, and an interrupted one is simply deleted.

## B5. JSON with kotlinx-serialization (already a dependency)

- **Decision**:
  - `@Serializable` backup DTOs in `domain/backup/` (`BackupManifest`, `BackupReading`,
    `BackupReminder`), with explicit field names, separate from Room entities and domain
    models.
  - Times are written as ISO-8601 instants, zones as IANA ids, and enums as stable lowercase
    keys (as in the CSV).
  - Unknown fields are ignored when reading (`ignoreUnknownKeys`), so a newer **minor**
    version still restores.
- **Rationale**:
  - The library is already in the build (001 Complexity Tracking, used for navigation
    routes); the plan's Complexity Tracking records this wider use.
  - DTOs keep the file format independent of database and model changes.
- **Alternatives considered**:
  - `org.json`: an Android framework class, so it isn't usable in pure-Kotlin domain tests.
  - Moshi or Gson: new third-party dependencies.

## B6. Versions

- **Decision**: two numbers.
  - **Container version** (header, starts at 1): changes only when the encryption or framing
    changes.
  - **Content version** (`manifest.json`, starts at 1): its major part changes when the
    meaning of existing fields changes, its minor part when fields are added.
- **Restore rule**: refuse when the container version or the content's major version is newer
  than the app knows (FR-013, "update the app first"). Older versions are always read.
- **Other contents**: the manifest also records `createdAt`, the counts (FR-008), the app's
  `versionName` (for support only) and the number of photos missing at backup time.

## B7. Restore: check everything, then swap in one step

- **Decision**: restoring is staged.
  1. **Open**: open the document (SAF `OpenDocument`), read and parse the header.
     - A bad magic value means "not a backup".
     - A newer version means "update the app".
  2. **Password**: the user enters the password, and the app checks the check value. A wrong
     password lets them try again.
  3. **Decrypt into staging**: decrypt and unzip into `noBackupFilesDir/restore-staging/`.
     - JSON is parsed in memory; it is at most a few MB for 10,000 readings.
     - Photos are written to staging files.
     - Any chunk failure means a damaged file, and staging is deleted.
  4. **Validate** everything with `BackupValidator` (B8). Any error rejects the whole backup
     and names the problem (FR-010).
  5. **Confirm**: show the summary and "replace current data", with the offer to back up
     first (FR-008, FR-014).
  6. **Commit**:
     1. Cancel all reminder alarms.
     2. Move the staged photos into `filesDir/photos/` (rename on the same file system, so no
        copy). A name that already exists comes from this same install, so it is the same
        photo and is replaced.
     3. In one Room transaction, delete all readings and reminders and insert those from the
        backup, with their ids.
     4. Delete photo files no restored reading uses.
     5. Schedule the restored reminders that are on, and ask for notification permission if
        needed (FR-012).
     6. Delete staging.
- **Why this is all or nothing (FR-009, SC-004)**:
  - Until step 6.3 the database is untouched, and old photos are never deleted before 6.4.
  - If the app dies between steps, the database is either fully old or fully new, because
    6.3 is one transaction.
  - Extra photo files left behind are removed by the orphan sweep (002 P9), and staging is
    deleted on the next start.
  - Low storage during step 3 fails before anything is changed.
- **Alternatives considered**:
  - Swapping the whole database file: Room holds it open, and it is fragile across schema
    versions.
  - Restoring straight into the live tables: not all or nothing.

## B8. Validation of backup content

- **Decision**: a pure `BackupValidator` checks:
  - each reading through `ReadingValidator` (with `hasPhoto` when its photo is in the
    backup), plus:
    - the zone id parses;
    - enum keys are known;
    - `createdAt` ≤ `updatedAt`;
    - the photo name matches the `PhotoRef` pattern and the photo entry exists;
  - each reminder through `ReminderSchedule.validate`;
  - ids are unique;
  - the counts match the manifest.

  Each error names the item, for example "Reading from 2026-11-28 07:42: systolic 300 is out
  of range 60–260". The future-time rule uses the restoring phone's clock, as for typed
  readings.
- **Rationale**: Constitution II says values are rejected, never corrected (FR-010). Reusing
  the existing validators keeps one set of rules.

## B9. Notification permission after restore

- **Decision**: if the restored reminders include one that is on, and `POST_NOTIFICATIONS`
  isn't granted (Android 13+), the backup screen asks right after the restore succeeds. The
  Reminders screen's existing notices cover denial and precise reminders (001 R12).
- **Rationale**: FR-012, and the constitution's "permission at the moment it is needed".

## B10. Screen and navigation

- **Decision**:
  - **Route**: a new `BackupRoute`, the "Back up & restore" screen, reached from the History
    ⋮ menu next to Export (FR-019).
  - **Back up**: the button opens a password dialog (password twice, show/hide, warning
    text), then SAF "save as". A second button, "Share backup…", follows the same steps.
  - **Restore**: the button opens SAF "open", then the password dialog, then the summary with
    **Replace my data**, **Back up current data first** and **Cancel**.
  - **Progress**: a determinate indicator, with screen-reader progress text.
  - **Result**: a card with the counts.
  - **Password fields**: `KeyboardType.Password`, content type "new password" for backup and
    "password" for restore, so password managers can help.
- **Rationale**: one place for the whole feature, with few taps (SC-001: menu → Back up →
  password → save = 3 taps plus typing).

## B11. Process death and leaving the screen

- **Decision**:
  - The operation runs in the ViewModel's scope on IO and continues while the screen is
    open. Leaving the screen cancels it; a cancelled backup deletes its half-written document,
    and a cancelled restore deletes staging.
  - The password isn't kept across process death. After a restart the user starts again.
  - At app start, any leftover `restore-staging/` and `cacheDir/backup/` is deleted.
- **Rationale**: FR-009, FR-017. Simple and secure, and backup and restore are rare actions.

## B12. Delete all data

- **Decision**: `DeviceDataWiper` also deletes `cacheDir/backup/` and
  `noBackupFilesDir/restore-staging/` (FR-017).

## B13. Version number

- **Decision**: bump `versionCode` to 2 and `versionName` to 0.2.0 in this feature's setup,
  because the backup manifest records `versionName` and feature 002's validation listed the
  bump as open.

## Testing notes

- **JVM, written first**:
  - Chunked AEAD: round trip; every single-byte change, a reordered chunk, a truncated file
    and appended bytes are all detected.
  - Wrong-password check.
  - KDF parameters read back from the header.
  - Manifest and DTO JSON round trip, and unknown fields ignored.
  - `BackupValidator`: every rule.
  - Version rules.
  - `BackupViewModel` with fakes.

  The JVM tests use 1,000 KDF iterations through a test parameter, so they run fast. The
  production value is asserted separately.
- **Instrumented**:
  - Full round trip on the emulator: seed readings, photos and reminders; back up to a file;
    delete all data; restore; compare every field and the photo bytes.
  - Interrupted restore: fail on purpose after staging, and check the old data is unchanged.
  - A wrong password changes nothing.
  - UI flow with espresso-intents standing in for the SAF pickers.
  - `PerformanceTest`-style timing for 10,000 readings with 1,000 photos (SC-002).
- **Manual**: open a backup with `xxd`/`strings` and check that no values, notes or JPEG
  markers are visible (SC-007).
