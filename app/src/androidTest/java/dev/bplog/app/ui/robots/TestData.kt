package dev.bplog.app.ui.robots

import androidx.test.core.app.ApplicationProvider
import dev.bplog.app.BpLogApplication
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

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
}
