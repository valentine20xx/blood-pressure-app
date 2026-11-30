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

    /**
     * Feature 002 (research P5): systolic/diastolic become nullable and photoFileName is added.
     * Every v1 column must survive unchanged (FR-020, SC-008).
     */
    @Test
    fun migrate1To2KeepsEveryReadingUnchanged() {
        helper.createDatabase(dbName2, 1).apply {
            execSQL(
                "INSERT INTO readings (id, systolic, diastolic, pulse, measuredAt, zoneId, arm, position, note, createdAt, updatedAt) " +
                    "VALUES (1, 142, 88, 74, 1764316800000, 'Europe/Berlin', 'LEFT', 'SITTING', 'all set', 1764316800000, 1764320400000)",
            )
            execSQL(
                "INSERT INTO readings (id, systolic, diastolic, pulse, measuredAt, zoneId, arm, position, note, createdAt, updatedAt) " +
                    "VALUES (2, 118, 76, NULL, 1764403200000, 'America/New_York', NULL, NULL, NULL, 1764403200000, 1764403200000)",
            )
            execSQL(
                "INSERT INTO readings (id, systolic, diastolic, pulse, measuredAt, zoneId, arm, position, note, createdAt, updatedAt) " +
                    "VALUES (3, 131, 84, 66, 1764489600000, 'Europe/Lisbon', 'RIGHT', 'LYING', ?, 1764489600000, 1764489600000)",
                arrayOf<Any>("said \"hi\"\nsecond line"),
            )
            execSQL("INSERT INTO reminders (id, hour, minute, daysOfWeek, enabled) VALUES (5, 21, 0, 31, 0)")
            close()
        }

        val db = helper.runMigrationsAndValidate(dbName2, 2, true)

        val rows = mutableListOf<List<Any?>>()
        db.query("SELECT id, systolic, diastolic, pulse, measuredAt, zoneId, arm, position, note, createdAt, updatedAt, photoFileName FROM readings ORDER BY id").use { c ->
            while (c.moveToNext()) {
                rows += listOf(
                    c.getLong(0), c.getInt(1), c.getInt(2), if (c.isNull(3)) null else c.getInt(3), c.getLong(4),
                    c.getString(5), c.getString(6), c.getString(7), c.getString(8), c.getLong(9), c.getLong(10),
                    c.getString(11),
                )
            }
        }
        assertEquals<List<List<Any?>>>(
            listOf(
                listOf(1L, 142, 88, 74, 1764316800000L, "Europe/Berlin", "LEFT", "SITTING", "all set", 1764316800000L, 1764320400000L, null),
                listOf(2L, 118, 76, null, 1764403200000L, "America/New_York", null, null, null, 1764403200000L, 1764403200000L, null),
                listOf(3L, 131, 84, 66, 1764489600000L, "Europe/Lisbon", "RIGHT", "LYING", "said \"hi\"\nsecond line", 1764489600000L, 1764489600000L, null),
            ),
            rows,
        )
        db.query("SELECT hour, minute, daysOfWeek, enabled FROM reminders WHERE id = 5").use { c ->
            c.moveToFirst()
            assertEquals(listOf(21, 0, 31, 0), listOf(c.getInt(0), c.getInt(1), c.getInt(2), c.getInt(3)))
        }
        db.close()
    }

    private val dbName2 = "migration-1-2-test.db"
}
