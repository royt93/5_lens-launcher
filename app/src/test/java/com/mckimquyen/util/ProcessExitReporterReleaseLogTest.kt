package com.mckimquyen.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Logcat is the only sink of the memory-limiter report, and release R8 removes the Log calls named in `-assumenosideeffects class android.util.Log`.
 * R8 cannot run on the host, so this reads both files: the call that writes the kill line must not be one of the stripped ones.
 */
class ProcessExitReporterReleaseLogTest {
    private val projectRoot: File
        get() {
            val workingDir = File(System.getProperty("user.dir") ?: ".")
            return if (File(workingDir, "app").isDirectory) workingDir else workingDir.parentFile
        }

    private fun strippedLogMethods(): Set<String> {
        val lines = File(projectRoot, "app/proguard-rules.pro").readLines().map { it.trim() }
        val start = lines.indexOfFirst { it.startsWith("-assumenosideeffects class android.util.Log") }
        assertTrue("positive control: the Log strip rule exists", start >= 0)
        return lines.drop(start + 1).takeWhile { it != "}" }
            .mapNotNull { Regex("""public static int (\w+)\(""").find(it)?.groupValues?.get(1) }
            .toSet()
    }

    private fun killLineLogCall(): String {
        val source = File(projectRoot, "app/src/main/java/com/mckimquyen/util/ProcessExitReporter.kt").readText()
        val marker = source.indexOf("killed by the memory limiter")
        assertTrue("positive control: the kill line is in the source", marker >= 0)
        val call = Regex("""Log\.(\w+)\(""").findAll(source.substring(0, marker)).last()
        return call.groupValues[1]
    }

    @Test
    fun `the strip rule is read and covers the usual log levels`() {
        assertEquals(setOf("v", "d", "i", "w", "e"), strippedLogMethods())
    }

    @Test
    fun `the memory limiter line is written with a call release R8 keeps`() {
        val call = killLineLogCall()
        assertTrue("Log.$call is removed from release builds, so the kill would never be logged", call !in strippedLogMethods())
    }
}
