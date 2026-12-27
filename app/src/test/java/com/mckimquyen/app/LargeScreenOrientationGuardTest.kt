package com.mckimquyen.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Android 17 with targetSdk 37 ignores orientation and resizability locks on screens of 600dp and wider. This app sets none,
 * so it already behaves that way; the guard stops one from being added later and quietly breaking tablet and foldable layouts.
 */
class LargeScreenOrientationGuardTest {

    private val appDir: File
        get() {
            val wd = File(System.getProperty("user.dir") ?: ".")
            return if (File(wd, "src/main").isDirectory) wd else File(wd, "app")
        }

    private companion object {
        val MANIFEST_LOCK_ATTRIBUTES = listOf(
            "android:screenOrientation",
            "android:resizeableActivity",
            "android:minAspectRatio",
            "android:maxAspectRatio",
        )
        val SOURCE_LOCK_TOKENS = listOf(
            "requestedOrientation",
            "setRequestedOrientation",
            "PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY",
            "SCREEN_ORIENTATION_",
        )
        const val ELEMENT_NODE: Short = 1
    }

    /** Names of `<application>` and `<activity>` elements that carry a lock attribute, as "element:name:attribute". */
    private fun manifestLocks(manifestXml: String): List<String> {
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
            .newDocumentBuilder().parse(manifestXml.byteInputStream())
        val found = ArrayList<String>()
        for (tag in listOf("application", "activity", "activity-alias")) {
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node.nodeType != ELEMENT_NODE) continue
                val element = node as org.w3c.dom.Element
                for (attribute in MANIFEST_LOCK_ATTRIBUTES) {
                    if (element.hasAttribute(attribute)) found += "$tag:${element.getAttribute("android:name")}:$attribute"
                }
            }
        }
        return found
    }

    /** Lines of [text] that use a lock API outside a comment line. */
    private fun sourceLocks(text: String): List<String> = text.lines().withIndex()
        .filter { (_, line) -> line.trim().let { !it.startsWith("//") && !it.startsWith("*") && !it.startsWith("/*") } }
        .filter { (_, line) -> SOURCE_LOCK_TOKENS.any { line.contains(it) } }
        .map { (index, line) -> "${index + 1}: ${line.trim()}" }

    @Test
    fun `the manifest sets no orientation or resizability lock`() {
        val locks = manifestLocks(File(appDir, "src/main/AndroidManifest.xml").readText())
        assertEquals("manifest locks: $locks", emptyList<String>(), locks)
    }

    @Test
    fun `the app code requests no fixed orientation`() {
        val offenders = File(appDir, "src/main/java").walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .flatMap { file -> sourceLocks(file.readText()).map { "${file.relativeTo(appDir)}:$it" } }
            .toList()
        assertEquals("orientation locks in code: $offenders", emptyList<String>(), offenders)
    }

    @Test
    fun `the scanner finds a manifest lock when one is present`() {
        val xml = """<manifest xmlns:android="http://schemas.android.com/apk/res/android"><application>
            <activity android:name=".A" android:screenOrientation="portrait"/>
            <activity android:name=".B"/>
            <activity-alias android:name=".C" android:resizeableActivity="false"/>
            </application></manifest>"""
        assertEquals(listOf("activity:.A:android:screenOrientation", "activity-alias:.C:android:resizeableActivity"), manifestLocks(xml))
    }

    @Test
    fun `the scanner finds a code lock and ignores comments`() {
        val code = """
            // never call setRequestedOrientation here
            * requestedOrientation is documented in this line
            fun lock(a: Activity) { a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        """.trimIndent()
        val hits = sourceLocks(code)
        assertEquals(1, hits.size)
        assertTrue(hits.single().startsWith("3:"))
    }
}
