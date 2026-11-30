package dev.bplog.app.domain

import dev.bplog.app.domain.model.PhotoRef
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** specs/002-reading-photo data-model.md "Reading photo" Location name pattern (research P4). */
class PhotoRefTest {

    private val valid = "3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg"

    @Test
    fun acceptsUuidJpegName() {
        assertEquals(valid, PhotoRef(valid).fileName)
        assertEquals(PhotoRef(valid), PhotoRef.parse(valid))
    }

    @Test
    fun rejectsNamesThatCouldLeaveThePhotoFolderOrAreMalformed() {
        val bad = listOf(
            "../x.jpg",
            "a/b.jpg",
            ".jpg",
            "3F2B8C1E-9A4D-4C7E-8B21-0D5E6F7A8B9C.JPG",
            "3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg/../../db",
            "3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.png",
            "",
        )
        bad.forEach { name ->
            assertNull(PhotoRef.parse(name), "parse should reject \"$name\"")
            assertFailsWith<IllegalArgumentException>("constructor should reject \"$name\"") { PhotoRef(name) }
        }
        assertNull(PhotoRef.parse(null))
    }
}
