package dev.bplog.app.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/**
 * Default measurement time for a newly chosen image (specs/002-reading-photo research P8,
 * FR-009): when the photo was taken, if the image says so and it isn't in the future.
 */
object MeasuredAtDefaults {

    private val exifFormat = DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss")

    /**
     * [exifDateTime] is EXIF DateTimeOriginal ("yyyy:MM:dd HH:mm:ss") and [exifOffset] is
     * OffsetTimeOriginal ("+01:00"); either may be null or malformed. Without a usable offset
     * the local time is read in [deviceZone]. Falls back to [now].
     */
    fun fromImage(exifDateTime: String?, exifOffset: String?, deviceZone: ZoneId, now: Instant): Instant {
        val local = exifDateTime?.trim()?.let(::parseLocal) ?: return now
        val offset = exifOffset?.trim()?.let(::parseOffset)
        val instant = if (offset != null) local.toInstant(offset) else local.atZone(deviceZone).toInstant()
        if (instant.isAfter(now.plus(ReadingValidator.FUTURE_TOLERANCE))) return now
        return instant.truncatedTo(ChronoUnit.SECONDS)
    }

    private fun parseLocal(text: String): LocalDateTime? = try {
        LocalDateTime.parse(text, exifFormat)
    } catch (e: DateTimeParseException) {
        null // includes the "0000:00:00 00:00:00" that some cameras write for "unknown"
    }

    private fun parseOffset(text: String): ZoneOffset? = try {
        ZoneOffset.of(text)
    } catch (e: java.time.DateTimeException) {
        null
    }
}
