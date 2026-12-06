package dev.bplog.app.domain.backup

import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.model.Reminder
import dev.bplog.app.domain.util.Result
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Everything a backup is made from, read in one transaction. */
data class BackupSnapshot(val readings: List<Reading>, val reminders: List<Reminder>)

/** The decoded content of a backup, still in file form so it can be validated before use. */
data class BackupContent(
    val manifest: BackupManifest,
    val readings: List<BackupReading>,
    val reminders: List<BackupReminder>,
)

/**
 * The ZIP inside a backup (specs/003-data-backup contracts/backup-file.md "Plaintext"):
 * `manifest.json` first, then `readings.json`, `reminders.json` and `photos/<uuid>.jpg`.
 * Streams one photo at a time, so memory use doesn't grow with the backup.
 */
object BackupArchive {
    const val MANIFEST = "manifest.json"
    const val READINGS = "readings.json"
    const val REMINDERS = "reminders.json"
    const val PHOTO_PREFIX = "photos/"

    private const val MAX_JSON_BYTES = 64L * 1024 * 1024
    private const val MAX_PHOTO_BYTES = 32L * 1024 * 1024

    /**
     * Writes the archive to [out] (not closed). A reading whose photo file is missing is kept
     * without the photo; one that would then have no values left is left out. Both count as a
     * missing photo (FR-004).
     */
    fun write(
        out: OutputStream,
        snapshot: BackupSnapshot,
        createdAt: Instant,
        appVersion: String,
        photoAvailable: (PhotoRef) -> Boolean,
        openPhoto: (PhotoRef) -> InputStream,
        onProgress: (done: Int, total: Int) -> Unit,
    ): BackupStats {
        val kept = ArrayList<Reading>(snapshot.readings.size)
        val photos = ArrayList<PhotoRef>()
        var missing = 0
        for (reading in snapshot.readings) {
            val photo = reading.photo
            when {
                photo == null -> kept += reading
                photoAvailable(photo) -> {
                    kept += reading
                    photos += photo
                }
                else -> {
                    missing++
                    if (reading.hasValues) kept += reading.copy(photo = null)
                }
            }
        }
        val manifest = BackupManifest(
            contentVersion = BackupManifest.CONTENT_VERSION,
            createdAt = createdAt.toString(),
            appVersion = appVersion,
            readingCount = kept.size,
            photoCount = photos.size,
            reminderCount = snapshot.reminders.size,
            photosMissing = missing,
        )

        val zip = ZipOutputStream(out)
        zip.putJson(MANIFEST, backupJson.encodeToString(BackupManifest.serializer(), manifest))
        zip.putJson(READINGS, backupJson.encodeToString(ListSerializer(BackupReading.serializer()), kept.map { it.toBackupReading() }))
        zip.putJson(REMINDERS, backupJson.encodeToString(ListSerializer(BackupReminder.serializer()), snapshot.reminders.map { it.toBackupReminder() }))
        onProgress(0, photos.size)
        photos.forEachIndexed { i, photo ->
            // JPEG doesn't compress further, so photos are STORED, which needs size and CRC first.
            val data = openPhoto(photo).use { it.readBytes() }
            val crc = CRC32().apply { update(data) }
            zip.putNextEntry(
                ZipEntry(PHOTO_PREFIX + photo.fileName).apply {
                    method = ZipEntry.STORED
                    size = data.size.toLong()
                    compressedSize = data.size.toLong()
                    this.crc = crc.value
                },
            )
            zip.write(data)
            zip.closeEntry()
            onProgress(i + 1, photos.size)
        }
        zip.finish()
        return BackupStats(kept.size, photos.size, snapshot.reminders.size, missing)
    }

    /**
     * Reads an archive. Photos are handed to [savePhoto] as they come. Unknown or unsafe entry
     * names, missing entries and unreadable JSON give [BackupError.Damaged]; a newer content
     * major version gives [BackupError.NewerVersion]. Other I/O errors (e.g. storage full while
     * saving a photo) are thrown to the caller.
     */
    fun read(input: InputStream, savePhoto: (PhotoRef, InputStream) -> Unit): Result<BackupContent, BackupError> {
        var manifest: BackupManifest? = null
        var readings: List<BackupReading>? = null
        var reminders: List<BackupReminder>? = null
        val seenPhotos = HashSet<PhotoRef>()
        try {
            val zip = ZipInputStream(input)
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                when {
                    name == MANIFEST && manifest == null -> {
                        val m = backupJson.decodeFromString(BackupManifest.serializer(), zip.readLimited(MAX_JSON_BYTES))
                        val major = m.contentMajor ?: return Result.Error(BackupError.Damaged)
                        if (major > BackupManifest.CONTENT_MAJOR) return Result.Error(BackupError.NewerVersion)
                        manifest = m
                    }
                    name == READINGS && readings == null ->
                        readings = backupJson.decodeFromString(ListSerializer(BackupReading.serializer()), zip.readLimited(MAX_JSON_BYTES))
                    name == REMINDERS && reminders == null ->
                        reminders = backupJson.decodeFromString(ListSerializer(BackupReminder.serializer()), zip.readLimited(MAX_JSON_BYTES))
                    name.startsWith(PHOTO_PREFIX) -> {
                        val photo = PhotoRef.parse(name.removePrefix(PHOTO_PREFIX)) ?: return Result.Error(BackupError.Damaged)
                        if (!seenPhotos.add(photo)) return Result.Error(BackupError.Damaged)
                        savePhoto(photo, LimitedInputStream(zip, MAX_PHOTO_BYTES))
                    }
                    else -> return Result.Error(BackupError.Damaged)
                }
            }
        } catch (e: ZipException) {
            return Result.Error(BackupError.Damaged)
        } catch (e: BackupDamagedException) {
            return Result.Error(BackupError.Damaged)
        } catch (e: SerializationException) {
            return Result.Error(BackupError.Damaged)
        } catch (e: IllegalArgumentException) {
            return Result.Error(BackupError.Damaged)
        }
        return Result.Success(
            BackupContent(
                manifest = manifest ?: return Result.Error(BackupError.Damaged),
                readings = readings ?: return Result.Error(BackupError.Damaged),
                reminders = reminders ?: return Result.Error(BackupError.Damaged),
            ),
        )
    }

    private fun ZipOutputStream.putJson(name: String, json: String) {
        putNextEntry(ZipEntry(name).apply { method = ZipEntry.DEFLATED })
        write(json.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun InputStream.readLimited(max: Long): String =
        LimitedInputStream(this, max).readBytes().toString(Charsets.UTF_8)

    /** Refuses entries larger than [max] (protects against oversized or crafted archives). */
    private class LimitedInputStream(input: InputStream, private val max: Long) : FilterInputStream(input) {
        private var count = 0L

        override fun read(): Int {
            val b = super.read()
            if (b >= 0 && ++count > max) throw BackupDamagedException("entry larger than $max bytes")
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                count += n
                if (count > max) throw BackupDamagedException("entry larger than $max bytes")
            }
            return n
        }

        // The zip stream is read entry by entry; closing one entry must not close the archive.
        override fun close() = Unit
    }
}
