package com.mckimquyen.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * UMP debug geography and UMP test-device hashes are for local EEA experiments only. The hash belongs in `umpTestDeviceHashedIds`
 * (not in the AdMob test-device list), and neither field may be committed to app code.
 */
class UmpDebugSettingsGuardTest {

    private val appDir: File
        get() {
            val wd = File(System.getProperty("user.dir") ?: ".")
            return if (File(wd, "src/main").isDirectory) wd else File(wd, "app")
        }

    private companion object {
        val FORBIDDEN_TOKENS = listOf("umpDebugGeography", "umpTestDeviceHashedIds")
    }

    private fun offenders(text: String): List<String> = text.lines().withIndex()
        .filter { (_, line) -> line.trim().let { !it.startsWith("//") && !it.startsWith("*") && !it.startsWith("/*") } }
        .filter { (_, line) -> FORBIDDEN_TOKENS.any { line.contains(it) } }
        .map { (index, line) -> "${index + 1}: ${line.trim()}" }

    @Test
    fun `app code sets no UMP debug geography or UMP test device hashes`() {
        val found = File(appDir, "src/main/java").walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .flatMap { file -> offenders(file.readText()).map { "${file.relativeTo(appDir)}:$it" } }
            .toList()
        assertEquals("UMP debug settings committed in app code: $found", emptyList<String>(), found)
    }

    @Test
    fun `the scanner finds a setting and ignores comments`() {
        val code = """
            // umpDebugGeography is only for local tests
            * umpTestDeviceHashedIds in a doc line
            umpDebugGeography = "EEA"
        """.trimIndent()
        assertEquals(listOf("3: umpDebugGeography = \"EEA\""), offenders(code))
    }
}
