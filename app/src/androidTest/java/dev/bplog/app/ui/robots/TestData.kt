package dev.bplog.app.ui.robots

import androidx.test.core.app.ApplicationProvider
import dev.bplog.app.BpLogApplication
import dev.bplog.app.data.photo.FilePhotoStore
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.photo.TestImages
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Direct access to the app's real database for UI test setup and checks. */
class TestData {
    private val container get() = ApplicationProvider.getApplicationContext<BpLogApplication>().container
    val now: Instant = Instant.now().truncatedTo(ChronoUnit.SECONDS)

    fun clear() = container.database.clearAllTables()

    fun seed(systolic: Int, diastolic: Int, ago: Long, unit: ChronoUnit, zone: ZoneId = ZoneId.systemDefault()): Long =
        runBlocking {
            val at = now.minus(ago, unit)
            val result = container.readingDataSource.add(
                Reading(
                    systolic = systolic, diastolic = diastolic, pulse = null, measuredAt = at, zoneId = zone,
                    arm = null, position = null, note = null, createdAt = at, updatedAt = at,
                ),
            )
            (result as Result.Success).data
        }

    fun stored(): List<Reading> = runBlocking { container.readingDataSource.observeAll().first() }

    /**
     * Adds a reading with a generated photo of a monitor display (feature 002) and returns its
     * id. Values are optional with a photo.
     */
    fun seedWithPhoto(systolic: Int? = null, diastolic: Int? = null, ago: Long = 1, unit: ChronoUnit = ChronoUnit.HOURS): Long =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<BpLogApplication>()
            val photo = PhotoRef("${UUID.randomUUID()}.jpg")
            TestImages.jpeg(FilePhotoStore.photosDir(context), name = photo.fileName)
            val at = now.minus(ago, unit)
            val result = container.readingDataSource.add(
                Reading(
                    systolic = systolic, diastolic = diastolic, pulse = null, measuredAt = at,
                    zoneId = ZoneId.systemDefault(), arm = null, position = null, note = null,
                    createdAt = at, updatedAt = at, photo = photo,
                ),
            )
            (result as Result.Success).data
        }
}
