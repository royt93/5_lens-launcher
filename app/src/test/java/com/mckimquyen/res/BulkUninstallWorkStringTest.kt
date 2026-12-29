package com.mckimquyen.res

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Bulk uninstall skips work-profile rows (they would hit the personal copy), so a selection with only such rows must say why nothing happens. */
class BulkUninstallWorkStringTest {
    private companion object {
        const val KEY = "bulk_uninstall_work_profile"
        const val LOCALE_COUNT = 17
        const val DEFAULT_LOCALE_DIR = "values"
    }

    private val documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()

    private fun root(): File {
        val wd = File(requireNotNull(System.getProperty("user.dir")))
        return sequenceOf(wd, File(wd, "app")).first { File(it, "src/main").isDirectory }
    }

    private fun strings(): Map<String, String?> =
        File(root(), "src/main/res").listFiles { f -> f.isDirectory && (f.name == DEFAULT_LOCALE_DIR || Regex("^values-[a-z]{2}$").matches(f.name)) }
            .orEmpty().filter { File(it, "strings.xml").isFile }.associate { dir ->
                val nodes = documentBuilder.parse(File(dir, "strings.xml")).getElementsByTagName("string")
                dir.name to (0 until nodes.length).map { nodes.item(it) as org.w3c.dom.Element }
                    .firstOrNull { it.getAttribute("name") == KEY }?.textContent
            }

    @Test
    fun everyLocaleHasTheMessage() {
        val byLocale = strings()
        assertEquals(LOCALE_COUNT, byLocale.size)
        byLocale.forEach { (dir, text) -> assertTrue("$dir: $KEY missing", !text.isNullOrBlank()) }
    }

    @Test
    fun translatedLocalesDoNotKeepTheEnglishSentence() {
        val byLocale = strings()
        val english = byLocale.getValue(DEFAULT_LOCALE_DIR)
        byLocale.filterKeys { it != DEFAULT_LOCALE_DIR }.forEach { (dir, text) -> assertFalse("$dir is still English", text == english) }
    }

    @Test
    fun theFragmentTellsTheUserWhenNothingCanBeUninstalled() {
        val source = File(root(), "src/main/java/com/mckimquyen/ui/FrmApps.kt").readText()
        assertTrue("positive control: the personal-only filter is there", source.contains("uninstallablePackages"))
        assertTrue("an empty result must show R.string.$KEY", source.contains("R.string.$KEY"))
    }
}
