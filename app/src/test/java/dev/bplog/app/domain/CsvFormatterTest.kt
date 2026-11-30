package dev.bplog.app.domain

import dev.bplog.app.domain.model.Arm
import dev.bplog.app.domain.model.PhotoRef
import dev.bplog.app.domain.model.Position
import dev.bplog.app.domain.model.Reading
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** contracts/csv-export.md, contracts/domain-api.md required cases for `format`. */
class CsvFormatterTest {

    private val berlin = ZoneId.of("Europe/Berlin")
    private val header = "measured_at,time_zone,systolic_mmhg,diastolic_mmhg,pulse_bpm,arm,position,category,note,has_photo"

    private fun reading(
        id: Long,
        at: String,
        systolic: Int = 128,
        diastolic: Int = 82,
        pulse: Int? = 70,
        zone: ZoneId = berlin,
        arm: Arm? = Arm.LEFT,
        position: Position? = Position.SITTING,
        note: String? = null,
        photo: PhotoRef? = null,
    ) = Reading(
        id = id, systolic = systolic, diastolic = diastolic, pulse = pulse, measuredAt = Instant.parse(at),
        zoneId = zone, arm = arm, position = position, note = note,
        createdAt = Instant.parse(at), updatedAt = Instant.parse(at), photo = photo,
    )

    /** Minimal RFC 4180 parser, to prove the file reads back to the same values. */
    private fun parse(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var i = 0
        var quoted = false
        while (i < csv.length) {
            val c = csv[i]
            when {
                quoted && c == '"' && i + 1 < csv.length && csv[i + 1] == '"' -> { field.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == ',' -> { row += field.toString(); field.clear() }
                !quoted && c == '\r' && i + 1 < csv.length && csv[i + 1] == '\n' -> {
                    row += field.toString(); field.clear(); rows += row; row = mutableListOf(); i++
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) { row += field.toString(); rows += row }
        return rows
    }

    @Test
    fun startsWithByteOrderMarkAndHeaderAndUsesCrlf() {
        val csv = CsvFormatter.format(listOf(reading(1, "2026-11-28T06:42:00Z")))
        assertTrue(csv.startsWith("\uFEFF$header\r\n"))
        assertTrue(csv.endsWith("\r\n"))
        assertTrue(!csv.replace("\r\n", "").contains('\n'), "no bare LF line endings")
    }

    @Test
    fun headerOnlyForNoReadings() {
        assertEquals("\uFEFF$header\r\n", CsvFormatter.format(emptyList()))
    }

    @Test
    fun contractExampleRows() {
        val csv = CsvFormatter.format(
            listOf(
                reading(2, "2026-11-28T06:42:00Z", 128, 82, 70, note = "after coffee, slight headache"),
                reading(1, "2026-11-27T20:05:00Z", 142, 88, 74),
            ),
        )
        val lines = csv.removePrefix("\uFEFF").split("\r\n")
        assertEquals(header, lines[0])
        assertEquals("2026-11-27T21:05:00+01:00,Europe/Berlin,142,88,74,left,sitting,isolated_systolic_grade_1,,no", lines[1])
        assertEquals("2026-11-28T07:42:00+01:00,Europe/Berlin,128,82,70,left,sitting,normal,\"after coffee, slight headache\",no", lines[2])
    }

    @Test
    fun rowsAreOldestFirstWithTiesById() {
        val csv = CsvFormatter.format(
            listOf(
                reading(3, "2026-11-28T08:00:00Z", systolic = 130),
                reading(1, "2026-11-20T08:00:00Z", systolic = 110),
                reading(2, "2026-11-28T08:00:00Z", systolic = 120),
            ),
        )
        val rows = parse(csv.removePrefix("\uFEFF")).drop(1)
        assertEquals(listOf("110", "120", "130"), rows.map { it[2] })
    }

    @Test
    fun emptyOptionalFieldsAreEmpty() {
        val csv = CsvFormatter.format(listOf(reading(1, "2026-11-28T06:42:00Z", pulse = null, arm = null, position = null)))
        val row = parse(csv.removePrefix("\uFEFF"))[1]
        assertEquals(listOf("", "", ""), listOf(row[4], row[5], row[6]))
        assertEquals("", row[8])
        assertEquals(10, row.size)
        assertEquals("no", row[9])
    }

    @Test
    fun quotesCommasQuotesAndNewlinesInNotes() {
        val note = "said \"stay calm\", then\nmeasured again"
        val csv = CsvFormatter.format(listOf(reading(1, "2026-11-28T06:42:00Z", note = note)))
        assertTrue(csv.contains("\"said \"\"stay calm\"\", then\nmeasured again\""))
        assertEquals(note, parse(csv.removePrefix("\uFEFF"))[1][8])
    }

    @Test
    fun offsetsFollowDaylightSavingTime() {
        // Berlin switches to summer time on 2026-03-29.
        val csv = CsvFormatter.format(
            listOf(reading(1, "2026-03-28T12:00:00Z"), reading(2, "2026-03-29T12:00:00Z")),
        )
        val rows = parse(csv.removePrefix("\uFEFF")).drop(1)
        assertEquals("2026-03-28T13:00:00+01:00", rows[0][0])
        assertEquals("2026-03-29T14:00:00+02:00", rows[1][0])
    }

    @Test
    fun utcIsWrittenWithANumericOffset() {
        val csv = CsvFormatter.format(listOf(reading(1, "2026-11-28T06:42:00Z", zone = ZoneId.of("UTC"))))
        assertEquals("2026-11-28T06:42:00+00:00", parse(csv.removePrefix("\uFEFF"))[1][0])
    }

    @Test
    fun timestampAndZoneIdentifyTheStoredInstant() {
        val r = reading(1, "2026-07-14T23:59:30Z", zone = ZoneId.of("America/New_York"))
        val row = parse(CsvFormatter.format(listOf(r)).removePrefix("\uFEFF"))[1]
        assertEquals(r.measuredAt, java.time.OffsetDateTime.parse(row[0]).toInstant())
        assertEquals("America/New_York", row[1])
    }

    @Test
    fun everyColumnReadsBack() {
        val r = reading(1, "2026-11-28T06:42:00Z", 165, 104, 81, arm = Arm.RIGHT, position = Position.LYING, note = "ok")
        val row = parse(CsvFormatter.format(listOf(r)).removePrefix("\uFEFF"))[1]
        assertEquals(
            listOf("2026-11-28T07:42:00+01:00", "Europe/Berlin", "165", "104", "81", "right", "lying", "grade_2", "ok", "no"),
            row,
        )
    }

    @Test
    fun standingPositionAndAllCategoryKeys() {
        val csv = CsvFormatter.format(
            listOf(
                reading(1, "2026-11-01T08:00:00Z", 118, 76, position = Position.STANDING),
                reading(2, "2026-11-02T08:00:00Z", 132, 80),
                reading(3, "2026-11-03T08:00:00Z", 185, 115),
                reading(4, "2026-11-04T08:00:00Z", 185, 80),
            ),
        )
        val rows = parse(csv.removePrefix("\uFEFF")).drop(1)
        assertEquals("standing", rows[0][6])
        assertEquals(listOf("optimal", "high_normal", "grade_3", "isolated_systolic_grade_3"), rows.map { it[7] })
    }

    @Test
    fun notesThatCouldRunAsSpreadsheetFormulasGetAQuotePrefix() {
        // contracts/csv-export.md version 2: =, +, -, @, tab and CR at the start of a note.
        val risky = listOf("=HYPERLINK(\"http://x\")", "+1 after walk", "-5 min rest", "@home", "\tindented", "\rodd")
        val csv = CsvFormatter.format(risky.mapIndexed { i, note -> reading(i + 1L, "2026-11-0${i + 1}T08:00:00Z", note = note) })
        val notes = parse(csv.removePrefix("\uFEFF")).drop(1).map { it[8] }
        assertEquals(risky.map { "'$it" }, notes)
    }

    @Test
    fun ordinaryNotesAreUnchanged() {
        val safe = listOf("after coffee", "1 = fine", "felt ok - slight headache", "'already quoted")
        val csv = CsvFormatter.format(safe.mapIndexed { i, note -> reading(i + 1L, "2026-11-0${i + 1}T08:00:00Z", note = note) })
        assertEquals(safe, parse(csv.removePrefix("\uFEFF")).drop(1).map { it[8] })
    }

    @Test
    fun onlyTheNoteColumnIsEverPrefixed() {
        // Other columns are generated by the app and never start with a formula character.
        val row = parse(CsvFormatter.format(listOf(reading(1, "2026-11-28T06:42:00Z", note = "=1+1"))).removePrefix("\uFEFF"))[1]
        assertTrue(row.filterIndexed { i, _ -> i != 8 }.none { it.startsWith("'") })
        assertEquals("'=1+1", row[8])
    }

    @Test
    fun fileNameUsesIsoDates() {
        assertEquals("bp-log_2026-10-29_2026-11-28.csv", CsvFormatter.fileName(LocalDate.of(2026, 10, 29), LocalDate.of(2026, 11, 28)))
    }

    // Contract version 3 (specs/002-reading-photo/contracts/csv-export.md).

    private val photo = PhotoRef("3f2b8c1e-9a4d-4c7e-8b21-0d5e6f7a8b9c.jpg")

    @Test
    fun photoOnlyReadingHasEmptyValuesAndCategoryAndYes() {
        val r = reading(1, "2026-11-28T20:10:00Z", pulse = null, arm = null, position = null)
            .copy(systolic = null, diastolic = null, photo = photo)
        val line = CsvFormatter.format(listOf(r)).removePrefix("\uFEFF").split("\r\n")[1]
        assertEquals("2026-11-28T21:10:00+01:00,Europe/Berlin,,,,,,,,yes", line)
    }

    @Test
    fun partialReadingHasNoCategory() {
        val r = reading(1, "2026-11-29T06:30:00Z", pulse = null, arm = null, position = null)
            .copy(systolic = 131, diastolic = null, photo = photo)
        val row = parse(CsvFormatter.format(listOf(r)).removePrefix("\uFEFF"))[1]
        assertEquals("131", row[2])
        assertEquals("", row[3])
        assertEquals("", row[7], "category is empty exactly when a value is empty (guarantee 4)")
        assertEquals("yes", row[9])
    }

    @Test
    fun typedReadingWithAPhotoIsMarkedButHasNoPhotoData() {
        val csv = CsvFormatter.format(listOf(reading(1, "2026-11-28T06:42:00Z", photo = photo)))
        val row = parse(csv.removePrefix("\uFEFF"))[1]
        assertEquals("normal", row[7])
        assertEquals("yes", row[9])
        assertTrue(!csv.contains(photo.fileName) && !csv.contains(".jpg"), "no file names or paths (guarantee 5)")
    }

    @Test
    fun contractVersion3ExampleRows() {
        val csv = CsvFormatter.format(
            listOf(
                reading(1, "2026-11-27T20:05:00Z", 142, 88, 74),
                reading(2, "2026-11-28T06:42:00Z", 128, 82, 70, note = "after coffee, slight headache", photo = photo),
                reading(3, "2026-11-28T20:10:00Z", pulse = null, arm = null, position = null).copy(systolic = null, diastolic = null, photo = photo),
                reading(4, "2026-11-29T06:30:00Z", pulse = null, arm = null, position = null).copy(systolic = 131, diastolic = null, photo = photo),
            ),
        )
        assertEquals(
            listOf(
                header,
                "2026-11-27T21:05:00+01:00,Europe/Berlin,142,88,74,left,sitting,isolated_systolic_grade_1,,no",
                "2026-11-28T07:42:00+01:00,Europe/Berlin,128,82,70,left,sitting,normal,\"after coffee, slight headache\",yes",
                "2026-11-28T21:10:00+01:00,Europe/Berlin,,,,,,,,yes",
                "2026-11-29T07:30:00+01:00,Europe/Berlin,131,,,,,,,yes",
                "",
            ),
            csv.removePrefix("\uFEFF").split("\r\n"),
        )
    }
}
