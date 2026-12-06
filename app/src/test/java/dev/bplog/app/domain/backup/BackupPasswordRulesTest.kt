package dev.bplog.app.domain.backup

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** specs/003-data-backup data-model.md "BackupPassword". */
class BackupPasswordRulesTest {

    private fun check(pw: String, repeat: String = pw) =
        BackupPasswordRules.validate(pw.toCharArray(), repeat.toCharArray())

    @Test
    fun eightCharactersEnteredTwiceIsValid() {
        assertTrue(check("abcdefgh").isEmpty())
        assertTrue(check("pässwörd").isEmpty(), "counts characters, not bytes")
    }

    @Test
    fun sevenCharactersIsTooShort() {
        assertEquals(listOf<BackupPasswordError>(BackupPasswordError.TooShort(8)), check("abcdefg"))
    }

    @Test
    fun differentRepeatsAreReported() {
        assertEquals(listOf<BackupPasswordError>(BackupPasswordError.Differ), check("abcdefgh", "abcdefgi"))
    }

    @Test
    fun bothErrorsAtOnce() {
        assertEquals(
            listOf(BackupPasswordError.TooShort(8), BackupPasswordError.Differ),
            check("abc", "abd"),
        )
    }
}
