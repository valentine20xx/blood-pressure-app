package dev.bplog.app.domain

import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Reading
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** specs/002-reading-photo data-model.md Reading "Derived, not stored". */
class ReadingTest {

    private val photo = PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg")
    private val t = Instant.parse("2026-11-30T07:00:00Z")

    private fun reading(systolic: Int?, diastolic: Int?, photo: PhotoRef? = this.photo) = Reading(
        systolic = systolic, diastolic = diastolic, pulse = null, measuredAt = t,
        zoneId = ZoneId.of("Europe/Berlin"), arm = null, position = null, note = null,
        createdAt = t, updatedAt = t, photo = photo,
    )

    @Test
    fun completeReadingHasValuesAndCategory() {
        val r = reading(128, 82, photo = null)
        assertTrue(r.hasValues)
        assertEquals(BpCategory.Normal, r.category)
    }

    @Test
    fun readingWithPhotoAndBothValuesHasCategory() {
        assertEquals(BpCategory.HighNormal, reading(135, 86).category)
    }

    @Test
    fun incompleteReadingsHaveNoCategory() {
        listOf(reading(128, null), reading(null, 82), reading(null, null)).forEach {
            assertFalse(it.hasValues)
            assertNull(it.category)
        }
    }
}
