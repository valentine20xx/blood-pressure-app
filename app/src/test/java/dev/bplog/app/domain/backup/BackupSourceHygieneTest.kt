package dev.bplog.app.domain.backup

import org.junit.Test
import java.io.File
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * FR-016a: backup code must never log, print or persist passwords. Fails if any backup source
 * logs or prints at all, or keeps state across process death with rememberSaveable or
 * SavedStateHandle (password fields must not survive a restart).
 */
class BackupSourceHygieneTest {

    private val dirs = listOf("domain/backup", "data/backup", "ui/backup").map { File("src/main/java/dev/bplog/app/$it") }
    private val forbidden = listOf("Log.", "println(", "printStackTrace(", "rememberSaveable", "SavedStateHandle", "Timber")

    @Test
    fun backupSourcesDontLogOrSaveState() {
        dirs.forEach { if (!it.isDirectory) fail("missing ${it.absolutePath}") }
        val offenders = dirs.flatMap { dir ->
            dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { file ->
                file.readLines().withIndex()
                    .filter { (_, line) -> line.trimStart().let { !it.startsWith("*") && !it.startsWith("/*") && !it.startsWith("//") } }
                    .filter { (_, line) -> forbidden.any { it in line } }
                    .map { (i, line) -> "${file.name}:${i + 1}: ${line.trim()}" }
            }
        }
        assertTrue(offenders.isEmpty(), "Backup code must not log or save state:\n" + offenders.joinToString("\n"))
    }
}
