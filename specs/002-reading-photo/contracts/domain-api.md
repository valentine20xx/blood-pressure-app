# Contract: Domain Layer API (changes)

**Requirements**: FR-005 to FR-009, FR-013 to FR-017, FR-019 | **Constitution**: II, III

Changes and additions to [001 domain-api.md](../../001-bp-reading-log/contracts/domain-api.md).
Everything stays plain Kotlin in `dev.bplog.app.domain` with no Android imports
(`DomainPurityTest`). Names may change during implementation; behaviour and tests may not.

```kotlin
data class Reading(
    // ...as in 001, except:
    val systolic: Int?,          // null only when photo != null
    val diastolic: Int?,         // null only when photo != null
    val photo: PhotoRef?,        // new
) {
    val hasValues: Boolean       // systolic != null && diastolic != null
    val category: BpCategory?    // EshClassifier.classify(...) when hasValues, else null
}

/** A stored photo's file name; the constructor rejects anything but "<uuid>.jpg" (P4). */
@JvmInline value class PhotoRef(val fileName: String)

data class ReadingInput(/* ...as in 001... */, val hasPhoto: Boolean)

object ReadingValidator {
    /** Rules in data-model.md "Validation rules"; every broken rule at once. */
    fun validate(input: ReadingInput, now: Instant): List<ReadingError>
    /** False unless systolic and diastolic are both non-blank (FR-008). */
    fun canRemovePhoto(input: ReadingInput): Boolean
}

object ReadingStats {
    /** Uses complete readings only; excludedCount counts the rest in the period (P7). */
    fun summarize(readings: List<Reading>, period: Period, now: Instant): ReadingSummary
}

object CsvFormatter {
    /** Contract version 3 (contracts/csv-export.md). */
    fun format(readings: List<Reading>): String
}

object PhotoSizing {
    /** Largest power of two that keeps both decoded edges >= the target's (BitmapFactory). */
    fun sampleSize(width: Int, height: Int, maxEdge: Int): Int
    /** Final size with the longest edge <= maxEdge, aspect ratio kept, never upscaled. */
    fun targetSize(width: Int, height: Int, maxEdge: Int): Pair<Int, Int>
    const val MAX_EDGE = 2048
}

object MeasuredAtDefaults {
    /**
     * Measurement time for a newly chosen image (P8). [exifDateTime] is EXIF
     * DateTimeOriginal ("yyyy:MM:dd HH:mm:ss"), [exifOffset] OffsetTimeOriginal ("+01:00"),
     * either may be null or malformed.
     */
    fun fromImage(exifDateTime: String?, exifOffset: String?, deviceZone: ZoneId, now: Instant): Instant
}

/** Stored photos. Implemented in data/ with files; faked in tests. */
interface PhotoStore {
    /**
     * Runs research P3 on [sourceUri] ("content://" or "file://") and stores the result.
     * Also returns the source's raw EXIF DateTimeOriginal / OffsetTimeOriginal (read before
     * P3 strips them) for MeasuredAtDefaults (P8).
     */
    suspend fun import(sourceUri: String): Result<ImportedPhoto, PhotoError>
    suspend fun delete(photo: PhotoRef)
    /** Deletes files no reading in [keep] uses and older than [olderThan] (P9 sweep). */
    suspend fun deleteOrphans(keep: Set<PhotoRef>, olderThan: Instant)
}

data class ImportedPhoto(val photo: PhotoRef, val exifDateTime: String?, val exifOffset: String?)

sealed interface PhotoError : Error { Unreadable, DiskFull, CameraUnavailable, Unknown }
```

`ReadingLocalDataSource` keeps its signatures; it now stores and returns `photo`. It gains
`suspend fun photoRefs(): Set<PhotoRef>` for the orphan sweep.

## Required test cases (minimum, written first)

| Function | Cases |
|----------|-------|
| `validate` | photo + all blank → valid; photo + systolic only → valid; photo + systolic 300 → out of range; photo + "12a" → out of range; photo + 80/120 → not above; no photo + blank systolic → `SystolicRequired` (001 unchanged); no photo + "12a" → `SystolicRequired` (001 unchanged); every 001 case still passes with `hasPhoto = false` |
| `canRemovePhoto` | both filled → true; either blank or whitespace → false |
| `Reading.category` | both values → category; either missing → null |
| `summarize` | US4 example (120/80, 140/90, one photo-only → 130/85, excluded 1); only incomplete readings → count 0, averages null, excluded > 0; incomplete readings don't count toward `enoughForTrend`; pulse from an incomplete reading is ignored |
| `format` | v3 header; photo-only row has empty values and category and `yes`; partial (systolic only) row has empty category; `has_photo` `no` for typed readings; all v2 cases still pass |
| `PhotoSizing` | 8000×6000 → sample 2, target 2048×1536; 1000×800 → sample 1, no upscale; portrait 3000×4000 → 1536×2048; exactly 2048 edge unchanged; 1×10000 strip |
| `fromImage` | with offset; without offset (device zone); null; malformed; 59 s vs 61 s in the future → now; DST gap local time |
| `PhotoRef` | valid uuid name accepted; `../x.jpg`, `a/b.jpg`, `.jpg`, upper-case `.JPG` rejected |
