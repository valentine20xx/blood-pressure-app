# Contract: Backup File Format

**Container version**: 1 | **Content version**: 1.0 | **Requirements**: FR-001, FR-005,
FR-013, FR-016, FR-018 | **Research**: B1–B3, B5, B6

This is the format the app promises to read back in every later version. Changing it needs a
version bump here (B6) and a review against Constitution I and II.

## File

- **Name**: `bp-log-backup_<yyyy-MM-dd>.bplog`, e.g. `bp-log-backup_2026-12-06.bplog`.
- **MIME type**: `application/octet-stream`.
- **Byte order**: big-endian for every integer.

## Header (plain, readable without the password)

| Offset | Size | Field | Value |
|--------|------|-------|-------|
| 0 | 8 | magic | ASCII `BPLOGBAK` |
| 8 | 2 | containerVersion | `1` |
| 10 | 1 | kdf | `1` = PBKDF2-HMAC-SHA256 |
| 11 | 4 | iterations | `600000` for files written by this version |
| 15 | 16 | salt | random per file |
| 31 | 7 | noncePrefix | random per file |
| 38 | 4 | chunkSize | `65536` (plaintext bytes per chunk) |
| 42 | 32 | passwordCheck | HMAC-SHA256(checkKey, bytes 0–41) |

Header length: 74 bytes.

**Keys**: `PBKDF2-HMAC-SHA256(password UTF-8, salt, iterations, 64 bytes)`. Bytes 0–31 are the
AES-256 key, and bytes 32–63 are the check key.

## Body (encrypted)

A sequence of chunks, each written as:

| Size | Field |
|------|-------|
| 4 | `n` = length of the following ciphertext, including the 16-byte tag |
| n | AES-256-GCM(key, nonce, plaintext chunk, aad = header bytes 0–73) |

- **Nonce** (12 bytes): `noncePrefix (7) ‖ chunkIndex (4, from 0) ‖ last (1: 0x00, or 0x01 for
  the final chunk)`.
- **Chunk size**: every chunk except the last holds exactly `chunkSize` plaintext bytes. The
  last holds 0–`chunkSize` bytes and is always present, even if empty.
- **End of file**: no bytes follow the last chunk. Extra bytes make the file `Damaged`.

## Plaintext: a ZIP archive

| Entry | Content |
|-------|---------|
| `manifest.json` | `BackupManifest` (data-model.md), always the first entry |
| `readings.json` | array of `BackupReading` |
| `reminders.json` | array of `BackupReminder` |
| `photos/<uuid>.jpg` | the stored JPEG of each reading with a photo (002 data-model.md "Reading photo"), unchanged |

- **Encoding**: JSON is UTF-8, without pretty-printing. Unknown fields are ignored when
  reading. Entries are stored with DEFLATE, except photos, which are STORED because JPEG
  doesn't compress further.
- **Entry names**: anything outside this table, or an entry name containing `..` or starting
  with `/`, makes the file `Damaged`. Names are never used as paths.

## Example manifest

```json
{"contentVersion":"1.0","createdAt":"2026-12-06T09:14:03Z","appVersion":"0.2.0","readingCount":120,"photoCount":15,"reminderCount":2,"photosMissing":0}
```

## Guarantees (testable)

1. Without the password, the file reveals only the header fields above. It contains no
   reading values, notes, zone ids, reminder times or JPEG data in readable form (SC-007).
2. Changing, removing, adding or reordering any byte after the header, or any header byte,
   makes the restore fail with `WrongPassword` (header bytes 0–41 or the check) or `Damaged`,
   and never changes stored data.
3. Back up, then restore, gives back every reading field, every photo byte for byte, and
   every reminder field (SC-003).
4. A file with `containerVersion` > 1 or content major version > 1 is refused with
   `NewerVersion`.

## Change log

| Version | Date | Change |
|---------|------|--------|
| container 1 / content 1.0 | 2026-12-06 | First version |
