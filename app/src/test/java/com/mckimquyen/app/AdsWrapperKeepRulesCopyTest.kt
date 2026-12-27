package com.mckimquyen.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The release build ignores the ad wrapper's own consumer rules and uses a copy without five blanket Google keeps (see `proguard-ads-wrapper.pro`).
 * The copy is only valid for the wrapper version it was taken from, so a version bump must come with a fresh copy.
 */
class AdsWrapperKeepRulesCopyTest {

    private val appDir: File
        get() {
            val wd = File(System.getProperty("user.dir") ?: ".")
            return if (File(wd, "src/main").isDirectory) wd else File(wd, "app")
        }

    private companion object {
        val WRAPPER_DEPENDENCY = Regex("""com\.github\.royt93:AdmobApplovinWrapper:([^'"\s]+)""")
        val COPY_VERSION = Regex("""#\s*WRAPPER_VERSION=(\S+)""")
        val BLANKET_KEEPS = listOf(
            "-keep class com.google.android.gms.ads.** { *; }",
            "-keep class com.google.ads.** { *; }",
            "-keep class com.google.android.gms.internal.ads.** { *; }",
            "-keep class com.google.android.gms.common.** { *; }",
            "-keep class com.google.android.gms.ads.identifier.** { *; }",
        )
        const val IGNORE_FROM = "ignoreFrom('com.github.royt93:AdmobApplovinWrapper')"
        const val COPY_FILE = "proguard-ads-wrapper.pro"
    }

    private fun versionIn(text: String, pattern: Regex): String? = pattern.find(text)?.groupValues?.get(1)

    @Test
    fun `the copy was taken from the wrapper version the app depends on`() {
        val gradle = File(appDir, "build.gradle").readText()
        val dependencyVersion = versionIn(gradle, WRAPPER_DEPENDENCY)
        val copyVersion = versionIn(File(appDir, COPY_FILE).readText(), COPY_VERSION)
        assertEquals("wrapper version bumped: re-copy its rules into $COPY_FILE and update WRAPPER_VERSION", dependencyVersion, copyVersion)
    }

    @Test
    fun `the copy has none of the five blanket keeps`() {
        val lines = File(appDir, COPY_FILE).readLines().map { it.trim() }
        assertEquals(emptyList<String>(), BLANKET_KEEPS.filter { it in lines })
    }

    @Test
    fun `the release build uses the copy and ignores the wrapper's own rules`() {
        val gradle = File(appDir, "build.gradle").readText()
        assertTrue("release must list $COPY_FILE", gradle.contains("'$COPY_FILE'"))
        assertTrue("release must ignore the wrapper's rules", gradle.contains(IGNORE_FROM))
    }

    @Test
    fun `the version scanner reads both formats`() {
        assertEquals("9.9.9", versionIn("implementation 'com.github.royt93:AdmobApplovinWrapper:9.9.9'", WRAPPER_DEPENDENCY))
        assertEquals("9.9.9", versionIn("# WRAPPER_VERSION=9.9.9", COPY_VERSION))
    }
}
