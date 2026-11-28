package dev.bplog.app.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.data.db.BpDatabase
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Constitution II: every schema version must be tested. Version 1 is created from the exported
 * schema JSON and opened with Room. Add a test per migration here when the schema changes.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        BpDatabase::class.java,
    )

    @Test
    fun version1SchemaOpensWithRoomAndKeepsData() = runTest {
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO readings (id, systolic, diastolic, pulse, measuredAt, zoneId, arm, position, note, createdAt, updatedAt) " +
                    "VALUES (7, 128, 82, NULL, 1764316800000, 'Europe/Berlin', 'LEFT', NULL, 'after coffee', 1764316800000, 1764316800000)",
            )
            execSQL("INSERT INTO reminders (id, hour, minute, daysOfWeek, enabled) VALUES (3, 7, 30, 127, 1)")
            close()
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, BpDatabase::class.java, dbName).build()
        try {
            val reading = assertNotNull(db.readingDao().getById(7))
            assertEquals(128, reading.systolic)
            assertEquals(82, reading.diastolic)
            assertNull(reading.pulse)
            assertEquals("Europe/Berlin", reading.zoneId)
            assertEquals("LEFT", reading.arm)
            assertEquals("after coffee", reading.note)

            val reminder = assertNotNull(db.reminderDao().getById(3))
            assertEquals(7, reminder.hour)
            assertEquals(30, reminder.minute)
            assertEquals(127, reminder.daysOfWeek)
            assertEquals(true, reminder.enabled)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}
