package dev.bplog.app.domain

import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.util.Error
import dev.bplog.app.domain.util.Result
import java.time.Instant

/**
 * Photos of the monitor display kept on the device (specs/002-reading-photo research P3, P4,
 * P9; contracts/domain-api.md). Implemented with files in the data layer; faked in tests.
 */
interface PhotoStore {
    /**
     * Makes an upright, scaled, metadata-free copy of the image at [sourceUri] ("content://" or
     * "file://") and stores it. Also returns the source's raw EXIF capture date and offset, read
     * before they are stripped, for the default measurement time (research P8).
     */
    suspend fun import(sourceUri: String): Result<ImportedPhoto, PhotoError>

    /** Deletes the stored photo; deleting a missing photo does nothing. */
    suspend fun delete(photo: PhotoRef)

    /** Deletes stored files that no reading in [keep] uses and that are older than [olderThan]. */
    suspend fun deleteOrphans(keep: Set<PhotoRef>, olderThan: Instant)
}

/** A photo just stored by [PhotoStore.import]. EXIF values are raw strings, null if absent. */
data class ImportedPhoto(val photo: PhotoRef, val exifDateTime: String?, val exifOffset: String?)

/** Why a photo couldn't be taken or stored (specs/002-reading-photo data-model.md "PhotoError"). */
sealed interface PhotoError : Error {
    data object Unreadable : PhotoError
    data object DiskFull : PhotoError
    data object CameraUnavailable : PhotoError
    data object Unknown : PhotoError
}
