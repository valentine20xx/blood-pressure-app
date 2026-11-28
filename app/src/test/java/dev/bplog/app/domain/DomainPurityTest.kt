package dev.bplog.app.domain

import java.io.File
import org.junit.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Constitution III: domain logic must be plain Kotlin with no Android framework dependency,
 * so it can run as fast JVM unit tests. Fails if any domain source imports android.* or androidx.*.
 */
class DomainPurityTest {

    private val domainDir = File("src/main/java/dev/bplog/app/domain")

    @Test
    fun domainSourcesDoNotImportAndroid() {
        if (!domainDir.isDirectory) fail("Domain source folder not found at ${domainDir.absolutePath}")
        val sources = domainDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(sources.isNotEmpty(), "No domain sources found")

        val offenders = sources.flatMap { file ->
            file.readLines()
                .filter { it.trimStart().startsWith("import android.") || it.trimStart().startsWith("import androidx.") }
                .map { "${file.relativeTo(domainDir)}: ${it.trim()}" }
        }
        assertTrue(offenders.isEmpty(), "Android imports in domain layer:\n" + offenders.joinToString("\n"))
    }
}
