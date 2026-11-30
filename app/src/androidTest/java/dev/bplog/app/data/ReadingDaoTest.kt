package dev.bplog.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.bplog.app.data.db.BpDatabase
import dev.bplog.app.data.db.ReadingDao
import dev.bplog.app.data.db.ReadingEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class ReadingDaoTest {

    private lateinit var db: BpDatabase
    private lateinit var dao: ReadingDao

    private fun entity(measuredAt: Long, systolic: Int = 120, id: Long = 0) = ReadingEntity(
        id = id, systolic = systolic, diastolic = 80, pulse = 70, measuredAt = measuredAt,
        zoneId = "Europe/Berlin", arm = null, position = null, note = null,
        createdAt = measuredAt, updatedAt = measuredAt,
    )

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            BpDatabase::class.java,
        ).build()
        dao = db.readingDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun observeAllIsNewestFirstAndKeepsReadingsWithTheSameTime() = runTest {
        val a = dao.insert(entity(1_000, systolic = 121))
        val b = dao.insert(entity(3_000, systolic = 123))
        val c = dao.insert(entity(3_000, systolic = 124)) // same time as b, entered later

        val ids = dao.observeAll().first().map { it.id }
        assertEquals(listOf(c, b, a), ids)
    }

    @Test
    fun insertWithIdRestoresAnIdenticalRow() = runTest {
        val id = dao.insert(entity(5_000).copy(note = "keep me", arm = "RIGHT"))
        val original = dao.getById(id)!!
        dao.delete(original)
        assertEquals(null, dao.getById(id))

        dao.insertWithId(original)
        assertEquals(original, dao.getById(id))
    }

    @Test
    fun getBetweenIsInclusiveAndOldestFirst() = runTest {
        dao.insert(entity(999))
        val first = dao.insert(entity(1_000))
        val last = dao.insert(entity(2_000))
        dao.insert(entity(2_001))

        assertEquals(listOf(first, last), dao.getBetween(1_000, 2_000).map { it.id })
    }

    @Test
    fun deleteAllEmptiesTheTable() = runTest {
        dao.insert(entity(1_000))
        dao.insert(entity(2_000))
        dao.deleteAll()
        assertTrue(dao.observeAll().first().isEmpty())
    }

    // Feature 002: data-model.md Reading.systolic, Reading.diastolic, Reading.photoFileName.

    @Test
    fun photoOnlyAndPartialReadingsRoundTrip() = runTest {
        val name = "3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg"
        val photoOnly = dao.insert(entity(7_000).copy(systolic = null, diastolic = null, pulse = null, photoFileName = name))
        val systolicOnly = dao.insert(entity(8_000).copy(diastolic = null, photoFileName = "0b2c3d4e-5f60-4718-9a2b-3c4d5e6f7a8b.jpg"))

        val a = dao.getById(photoOnly)!!
        assertEquals(null, a.systolic)
        assertEquals(null, a.diastolic)
        assertEquals(name, a.photoFileName)
        assertEquals(120, dao.getById(systolicOnly)!!.systolic)
        assertEquals(null, dao.getById(systolicOnly)!!.diastolic)
    }

    @Test
    fun photoFileNamesListsOnlyReadingsWithPhotos() = runTest {
        dao.insert(entity(1_000))
        dao.insert(entity(2_000).copy(photoFileName = "3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg"))

        assertEquals(listOf("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg"), dao.photoFileNames())
    }
}
