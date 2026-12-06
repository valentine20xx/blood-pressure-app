package dev.bplog.app.domain.report

import org.junit.Test
import java.io.File
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * specs/004-pdf-report: the report holds health data, so report code must never log or print
 * it (Constitution I). Fails if any report source logs or prints at all.
 */
class ReportSourceHygieneTest {

    private val dirs = listOf("domain/report", "data/report", "ui/report").map { File("src/main/java/dev/bplog/app/$it") }
    private val forbidden = listOf("Log.", "println(", "printStackTrace(", "Timber")

    @Test
    fun reportSourcesDontLogOrPrint() {
        dirs.forEach { if (!it.isDirectory) fail("missing ${it.absolutePath}") }
        val offenders = dirs.flatMap { dir ->
            dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { file ->
                file.readLines().withIndex()
                    .filter { (_, line) -> line.trimStart().let { !it.startsWith("*") && !it.startsWith("/*") && !it.startsWith("//") } }
                    .filter { (_, line) -> forbidden.any { it in line } }
                    .map { (i, line) -> "${file.name}:${i + 1}: ${line.trim()}" }
            }
        }
        assertTrue(offenders.isEmpty(), "Report code must not log or print:\n" + offenders.joinToString("\n"))
    }
}
