package dev.bplog.app.domain.backup

import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.model.Reminder
import dev.bplog.app.domain.util.Result
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * The plaintext ZIP inside a backup (specs/003-data-backup contracts/backup-file.md "Plaintext",
 * data-model.md BackupManifest, BackupReading, BackupReminder).
 */
class BackupArchiveTest {

    private val created = Instant.parse("2026-12-06T09:14:03Z")
    private val photoA = PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg")
    private val photoB = PhotoRef("0b2c3d4e-5f60-4718-9a2b-3c4d5e6f7a8b.jpg")
    private val photoMissing = PhotoRef("11111111-2222-4333-8444-555555555555.jpg")
    private val photoBytes = mapOf(photoA to ByteArray(3000) { it.toByte() }, photoB to ByteArray(10) { 7 })

    private fun reading(
        id: Long,
        systolic: Int?,
        diastolic: Int?,
        zone: String = "Europe/Berlin",
        photo: PhotoRef? = null,
        pulse: Int? = null,
        arm: Arm? = null,
        position: Position? = null,
        note: String? = null,
    ) = Reading(
        id = id, systolic = systolic, diastolic = diastolic, pulse = pulse,
        measuredAt = Instant.parse("2026-11-2${id % 10}T06:42:00Z"), zoneId = ZoneId.of(zone),
        arm = arm, position = position, note = note,
        createdAt = Instant.parse("2026-11-2${id % 10}T06:43:00Z"), updatedAt = Instant.parse("2026-11-29T10:00:00Z"),
        photo = photo,
    )

    private val readings = listOf(
        reading(1, 128, 82, pulse = 70, arm = Arm.LEFT, position = Position.SITTING, note = "after coffee, \"calm\"\nsecond line"),
        reading(2, null, null, photo = photoA),
        reading(3, 131, null, zone = "America/New_York", photo = photoB, arm = Arm.RIGHT, position = Position.LYING),
        reading(4, 118, 76, zone = "Asia/Tokyo", position = Position.STANDING),
        reading(5, 140, 90, photo = photoMissing),
        reading(6, null, null, photo = photoMissing),
    )
    private val reminders = listOf(
        Reminder(id = 3, hour = 7, minute = 30, daysOfWeek = DayOfWeek.entries.toSet(), enabled = true),
        Reminder(id = 9, hour = 21, minute = 5, daysOfWeek = setOf(DayOfWeek.SATURDAY, DayOfWeek.MONDAY), enabled = false),
    )

    private fun write(onProgress: (Int, Int) -> Unit = { _, _ -> }): Pair<ByteArray, BackupStats> {
        val out = ByteArrayOutputStream()
        val stats = BackupArchive.write(
            out = out,
            snapshot = BackupSnapshot(readings, reminders),
            createdAt = created,
            appVersion = "0.2.0",
            photoAvailable = { it in photoBytes },
            openPhoto = { ByteArrayInputStream(photoBytes.getValue(it)) },
            onProgress = onProgress,
        )
        return out.toByteArray() to stats
    }

    private fun read(bytes: ByteArray, saved: MutableMap<PhotoRef, ByteArray> = mutableMapOf()) =
        BackupArchive.read(ByteArrayInputStream(bytes)) { ref, input -> saved[ref] = input.readBytes() }

    private fun entryNames(bytes: ByteArray): List<String> = buildList {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip -> while (true) add((zip.nextEntry ?: break).name) }
    }

    @Test
    fun roundTripKeepsEveryFieldAndPhotoByte() {
        val (bytes, stats) = write()
        val saved = mutableMapOf<PhotoRef, ByteArray>()
        val content = assertIs<Result.Success<BackupContent>>(read(bytes, saved)).data

        // Reading 6 has no values and its photo is missing: nothing is left to back up.
        // Reading 5 keeps its values without the missing photo.
        val expected = readings.filter { it.id != 6L }.map { if (it.id == 5L) it.copy(photo = null) else it }
        assertEquals(expected, content.readings.map { it.toReading() })
        assertEquals(reminders, content.reminders.map { it.toReminder() })
        assertEquals(setOf(photoA, photoB), saved.keys)
        assertContentEquals(photoBytes.getValue(photoA), saved.getValue(photoA))
        assertContentEquals(photoBytes.getValue(photoB), saved.getValue(photoB))

        assertEquals(BackupStats(readings = 5, photos = 2, reminders = 2, photosMissing = 2), stats)
        with(content.manifest) {
            assertEquals("1.0", contentVersion)
            assertEquals(created.toString(), createdAt)
            assertEquals("0.2.0", appVersion)
            assertEquals(5, readingCount)
            assertEquals(2, photoCount)
            assertEquals(2, reminderCount)
            assertEquals(2, photosMissing)
        }
    }

    @Test
    fun entriesAreManifestFirstThenDataThenPhotos() {
        val names = entryNames(write().first)
        assertEquals(listOf("manifest.json", "readings.json", "reminders.json"), names.take(3))
        assertEquals(setOf("photos/${photoA.fileName}", "photos/${photoB.fileName}"), names.drop(3).toSet())
    }

    @Test
    fun jsonUsesTheContractFieldNamesAndKeys() {
        val json = ZipInputStream(ByteArrayInputStream(write().first)).use { zip ->
            generateSequence { zip.nextEntry }.first { it.name == "readings.json" }
            zip.readBytes().toString(Charsets.UTF_8)
        }
        listOf(
            "\"measuredAt\":\"2026-11-21T06:42:00Z\"", "\"zoneId\":\"America/New_York\"", "\"arm\":\"left\"",
            "\"position\":\"standing\"", "\"photo\":\"${photoA.fileName}\"", "\"systolic\":null",
        ).forEach { assert(it in json) { "missing $it in $json" } }
    }

    @Test
    fun progressCountsPhotos() {
        val calls = mutableListOf<Pair<Int, Int>>()
        write { done, total -> calls += done to total }
        assertEquals(listOf(0 to 2, 1 to 2, 2 to 2), calls)
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, data) -> zip.putNextEntry(ZipEntry(name)); zip.write(data); zip.closeEntry() }
        }
    }.toByteArray()

    private fun validEntries(): Array<Pair<String, ByteArray>> {
        val names = mutableListOf<Pair<String, ByteArray>>()
        ZipInputStream(ByteArrayInputStream(write().first)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                names += e.name to zip.readBytes()
            }
        }
        return names.toTypedArray()
    }

    @Test
    fun unknownOrUnsafeEntriesAreDamaged() {
        val ok = validEntries()
        assertEquals(BackupError.Damaged, assertIs<Result.Error<BackupError>>(read(zipOf(*ok, "extra.txt" to byteArrayOf(1)))).error)
        assertEquals(BackupError.Damaged, assertIs<Result.Error<BackupError>>(read(zipOf(*ok, "../x" to byteArrayOf(1)))).error)
        assertEquals(BackupError.Damaged, assertIs<Result.Error<BackupError>>(read(zipOf(*ok, "photos/../../db.jpg" to byteArrayOf(1)))).error)
        assertEquals(BackupError.Damaged, assertIs<Result.Error<BackupError>>(read(zipOf(*ok, "photos/not-a-uuid.jpg" to byteArrayOf(1)))).error)
    }

    @Test
    fun missingRequiredEntriesAreDamaged() {
        val withoutReminders = validEntries().filter { it.first != "reminders.json" }.toTypedArray()
        assertEquals(BackupError.Damaged, assertIs<Result.Error<BackupError>>(read(zipOf(*withoutReminders))).error)
        assertEquals(BackupError.Damaged, assertIs<Result.Error<BackupError>>(read(byteArrayOf(1, 2, 3))).error)
    }

    @Test
    fun unknownJsonFieldsAreIgnored() {
        val entries = validEntries().map { (name, data) ->
            if (name == "manifest.json") name to data.toString(Charsets.UTF_8).replace("{", "{\"futureField\":42,").toByteArray()
            else name to data
        }.toTypedArray()
        assertIs<Result.Success<BackupContent>>(read(zipOf(*entries)))
    }

    @Test
    fun newerContentMajorVersionIsRefused() {
        val entries = validEntries().map { (name, data) ->
            if (name == "manifest.json") name to data.toString(Charsets.UTF_8).replace("\"1.0\"", "\"2.0\"").toByteArray()
            else name to data
        }.toTypedArray()
        assertEquals(BackupError.NewerVersion, assertIs<Result.Error<BackupError>>(read(zipOf(*entries))).error)
        val minor = validEntries().map { (name, data) ->
            if (name == "manifest.json") name to data.toString(Charsets.UTF_8).replace("\"1.0\"", "\"1.7\"").toByteArray()
            else name to data
        }.toTypedArray()
        assertIs<Result.Success<BackupContent>>(read(zipOf(*minor)), "a newer minor version still restores")
    }

    @Test
    fun emptyDataRoundTrips() {
        val out = ByteArrayOutputStream()
        val stats = BackupArchive.write(out, BackupSnapshot(emptyList(), emptyList()), created, "0.2.0", { false }, { error("none") }) { _, _ -> }
        assertEquals(BackupStats(0, 0, 0, 0), stats)
        val content = assertIs<Result.Success<BackupContent>>(read(out.toByteArray())).data
        assertEquals(0, content.readings.size)
    }
}
