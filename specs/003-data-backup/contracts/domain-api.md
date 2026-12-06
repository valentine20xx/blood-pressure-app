# Contract: Domain Layer API (backup)

**Requirements**: FR-001 to FR-018 | **Constitution**: II, III

Plain Kotlin in `dev.bplog.app.domain.backup`. It uses only the JDK (`javax.crypto`,
`java.util.zip`, `java.io`) and kotlinx-serialization, with no Android imports
(`DomainPurityTest`). Names may change during implementation; behaviour and tests may not.

```kotlin
/** Header of a backup file (contracts/backup-file.md). */
data class BackupHeader(val containerVersion: Int, val iterations: Int, val salt: ByteArray,
                        val noncePrefix: ByteArray, val chunkSize: Int, val passwordCheck: ByteArray)

object BackupCrypto {
    const val ITERATIONS = 600_000
    /** Derives keys and builds a new header with fresh salt and nonce prefix. */
    fun newSession(password: CharArray, random: SecureRandom, iterations: Int = ITERATIONS): Pair<BackupHeader, Keys>
    fun readHeader(input: InputStream): Result<BackupHeader, BackupError>       // NotABackup, NewerVersion
    fun unlock(header: BackupHeader, password: CharArray): Result<Keys, BackupError> // WrongPassword
    /** Chunked AES-GCM writer; close() writes the final chunk. */
    fun encryptingStream(out: OutputStream, header: BackupHeader, keys: Keys): OutputStream
    /** Throws BackupDamagedException on any authentication or framing failure. */
    fun decryptingStream(input: InputStream, header: BackupHeader, keys: Keys): InputStream
}

object BackupArchive {
    /** Writes manifest, readings, reminders, then each photo from [openPhoto]. */
    fun write(out: OutputStream, content: BackupContent, openPhoto: (PhotoRef) -> InputStream?,
              onProgress: (done: Int, total: Int) -> Unit): BackupStats
    /** Reads entries; photos go to [savePhoto]. Unknown or unsafe entries → Damaged. */
    fun read(input: InputStream, savePhoto: (PhotoRef, InputStream) -> Unit): Result<BackupContent, BackupError>
}

data class BackupContent(val manifest: BackupManifest, val readings: List<Reading>, val reminders: List<Reminder>)

object BackupValidator {
    /** All problems in [content] (data-model.md rules); empty = valid. [photosPresent] = staged photo names. */
    fun validate(content: BackupContent, photosPresent: Set<PhotoRef>, now: Instant): List<BackupProblem>
}

object BackupPasswordRules {
    const val MIN_LENGTH = 8
    fun validate(password: CharArray, repeat: CharArray): List<BackupPasswordError>
}

/** Device-side orchestration, implemented in data/backup/ (files, SAF streams, Room); faked in tests. */
interface BackupRepository {
    suspend fun counts(): Result<BackupCounts, DataError.Local>
    suspend fun createBackup(targetUri: String, password: CharArray, onProgress: (Int, Int) -> Unit): Result<BackupStats, BackupError>
    suspend fun createShareFile(password: CharArray, onProgress: (Int, Int) -> Unit): Result<Pair<String, BackupStats>, BackupError>
    suspend fun readHeader(sourceUri: String): Result<BackupHeader, BackupError>
    suspend fun stage(sourceUri: String, password: CharArray, onProgress: (Int, Int) -> Unit): Result<StagedRestore, BackupError>
    suspend fun commit(staged: StagedRestore): Result<RestoreResult, BackupError>
    suspend fun discard(staged: StagedRestore)
    suspend fun cleanLeftovers()
}
```

## Required test cases (minimum, written first)

| Unit | Cases |
|------|-------|
| `BackupCrypto` | round trip for empty, 1-byte, exactly-one-chunk, chunk+1 and 5-chunk bodies; changed byte in a chunk → Damaged; swapped chunks → Damaged; last chunk removed → Damaged; bytes appended → Damaged; changed salt or iterations → WrongPassword; wrong password → WrongPassword; bad magic → NotABackup; container version 2 → NewerVersion; same password twice gives different salt, nonce and ciphertext; `ITERATIONS == 600_000` |
| `BackupArchive` | round trip of manifest, readings (photo-only, partial, full, every enum, zones on both sides of UTC), reminders and photo bytes; entry order manifest first; unknown entry → Damaged; `../x` entry → Damaged; unknown JSON field ignored; missing photo counted in `photosMissing` |
| `BackupValidator` | each data-model rule at its boundary; reading with photo not staged; duplicate ids; counts not matching the manifest; future time 59 s vs 61 s against `now`; content major version 2 → NewerVersion; problems name the reading's local time and the rule |
| `BackupPasswordRules` | 7 vs 8 characters; different repeats; both errors at once |
| `BackupViewModel` | backup happy path with progress; cancel at the destination picker writes nothing; restore: wrong password then right; invalid content shows the first problem; confirm shows counts and the replace warning when data exists; "back up first" returns to the confirmation; done asks for notification permission only with enabled reminders; leaving the screen discards staging |
