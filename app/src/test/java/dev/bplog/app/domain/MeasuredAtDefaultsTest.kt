package dev.bplog.app.domain

import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals

/** Default measurement time for a chosen image (specs/002-reading-photo research P8, FR-009). */
class MeasuredAtDefaultsTest {

    private val berlin = ZoneId.of("Europe/Berlin")
    private val now = Instant.parse("2026-11-30T12:00:00Z")

    private fun fromImage(dateTime: String?, offset: String? = null, zone: ZoneId = berlin, at: Instant = now) =
        MeasuredAtDefaults.fromImage(dateTime, offset, zone, at)

    @Test
    fun usesTheOffsetWhenThePhotoHasOne() {
        assertEquals(Instant.parse("2026-11-29T07:15:00Z"), fromImage("2026:11:29 08:15:00", "+01:00"))
        assertEquals(Instant.parse("2026-11-29T13:15:00Z"), fromImage("2026:11:29 08:15:00", "-05:00"))
    }

    @Test
    fun withoutOffsetTheLocalTimeIsReadInTheDeviceZone() {
        assertEquals(Instant.parse("2026-11-29T07:15:00Z"), fromImage("2026:11:29 08:15:00"))
        assertEquals(Instant.parse("2026-11-28T23:15:00Z"), fromImage("2026:11:29 08:15:00", zone = ZoneId.of("Asia/Tokyo")))
    }

    @Test
    fun missingOrMalformedValuesFallBackToNow() {
        assertEquals(now, fromImage(null))
        assertEquals(now, fromImage(""))
        assertEquals(now, fromImage("yesterday"))
        assertEquals(now, fromImage("2026-11-29 08:15:00"))
        assertEquals(now, fromImage("0000:00:00 00:00:00"))
        // A malformed offset is ignored, the local time is still used.
        assertEquals(Instant.parse("2026-11-29T07:15:00Z"), fromImage("2026:11:29 08:15:00", "+1h"))
    }

    @Test
    fun aTimeInTheFutureFallsBackToNowWithTheUsualTolerance() {
        // now is 13:00 in Berlin.
        assertEquals(Instant.parse("2026-11-30T12:00:59Z"), fromImage("2026:11:30 13:00:59"))
        assertEquals(now, fromImage("2026:11:30 13:01:01"))
    }

    @Test
    fun aLocalTimeInTheSpringForwardGapMovesToTheFirstValidInstant() {
        // 2026-03-29 02:30 doesn't exist in Berlin (clocks jump from 02:00 to 03:00).
        assertEquals(
            Instant.parse("2026-03-29T01:30:00Z"),
            fromImage("2026:03:29 02:30:00", at = Instant.parse("2026-04-01T00:00:00Z")),
        )
    }
}
