package dev.bplog.app.domain

import org.junit.Test
import kotlin.test.assertEquals

/** specs/002-reading-photo contracts/domain-api.md "PhotoSizing"; research P3. */
class PhotoSizingTest {

    private val max = PhotoSizing.MAX_EDGE

    @Test
    fun maxEdgeIs2048() = assertEquals(2048, max)

    @Test
    fun largeLandscapeIsSampledAndScaledDown() {
        assertEquals(2, PhotoSizing.sampleSize(8000, 6000, max))
        assertEquals(2048 to 1536, PhotoSizing.targetSize(8000, 6000, max))
    }

    @Test
    fun smallImageIsNotUpscaled() {
        assertEquals(1, PhotoSizing.sampleSize(1000, 800, max))
        assertEquals(1000 to 800, PhotoSizing.targetSize(1000, 800, max))
    }

    @Test
    fun portraitKeepsAspectRatio() {
        assertEquals(1536 to 2048, PhotoSizing.targetSize(3000, 4000, max))
        assertEquals(1, PhotoSizing.sampleSize(3000, 4000, max))
    }

    @Test
    fun exactlyMaxEdgeIsUnchanged() {
        assertEquals(1, PhotoSizing.sampleSize(2048, 1000, max))
        assertEquals(2048 to 1000, PhotoSizing.targetSize(2048, 1000, max))
    }

    @Test
    fun sampledDecodeStaysAtLeastTargetSize() {
        // 4096 / 2 = 2048 is still >= 2048, 4096 / 4 would be too small.
        assertEquals(2, PhotoSizing.sampleSize(4096, 3072, max))
        assertEquals(4, PhotoSizing.sampleSize(9000, 9000, max))
    }

    @Test
    fun extremeStripNeverGoesBelowOnePixel() {
        assertEquals(1 to 2048, PhotoSizing.targetSize(1, 10000, max))
        assertEquals(4, PhotoSizing.sampleSize(1, 10000, max))
    }
}
