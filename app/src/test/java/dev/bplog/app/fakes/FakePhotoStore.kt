package dev.bplog.app.fakes

import dev.bplog.app.domain.ImportedPhoto
import dev.bplog.app.domain.PhotoError
import dev.bplog.app.domain.PhotoStore
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.util.Result
import java.time.Instant
import java.util.UUID

/** In-memory [PhotoStore]: "imports" create refs, deletes are recorded. */
class FakePhotoStore : PhotoStore {

    /** Photos currently stored. */
    val stored = mutableSetOf<PhotoRef>()

    /** Every photo deleted, in order (a photo may appear once per delete call). */
    val deleted = mutableListOf<PhotoRef>()

    /** Source URIs passed to [import]. */
    val imported = mutableListOf<String>()

    /** When set, [import] fails with this error. */
    var importError: PhotoError? = null

    /** EXIF values returned by the next imports. */
    var exifDateTime: String? = null
    var exifOffset: String? = null

    fun newRef(): PhotoRef = PhotoRef("${UUID.randomUUID()}.jpg")

    override suspend fun import(sourceUri: String): Result<ImportedPhoto, PhotoError> {
        imported += sourceUri
        importError?.let { return Result.Error(it) }
        val photo = newRef()
        stored += photo
        return Result.Success(ImportedPhoto(photo, exifDateTime, exifOffset))
    }

    override suspend fun delete(photo: PhotoRef) {
        deleted += photo
        stored -= photo
    }

    override suspend fun deleteOrphans(keep: Set<PhotoRef>, olderThan: Instant) {
        stored.retainAll(keep)
    }
}
