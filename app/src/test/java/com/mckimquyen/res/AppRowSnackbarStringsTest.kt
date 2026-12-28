package com.mckimquyen.res

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The hide and lock snackbars of the apps list are resources in every locale, each carrying the app label. */
class AppRowSnackbarStringsTest {
    private companion object {
        const val LOCALE_COUNT = 17
        const val DEFAULT_LOCALE_DIR = "values"
        const val LABEL_PLACEHOLDER = "%1\$s"
        val KEYS = listOf("app_now_hidden", "app_now_visible", "app_now_locked", "app_now_unlocked")
    }

    private val documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()

    private fun resDirectory(): File {
        val wd = File(requireNotNull(System.getProperty("user.dir")))
        return sequenceOf(File(wd, "src/main/res"), File(wd, "app/src/main/res")).first { it.isDirectory }
    }

    private fun stringsByLocale(): Map<String, Map<String, String>> =
        resDirectory().listFiles { f -> f.isDirectory && (f.name == DEFAULT_LOCALE_DIR || Regex("^values-[a-z]{2}$").matches(f.name)) }
            .orEmpty().filter { File(it, "strings.xml").isFile }.associate { dir ->
                val nodes = documentBuilder.parse(File(dir, "strings.xml")).getElementsByTagName("string")
                dir.name to (0 until nodes.length).map { nodes.item(it) as org.w3c.dom.Element }
                    .associate { it.getAttribute("name") to it.textContent }
            }

    @Test
    fun everyLocaleTranslatesAllFourMessagesAndKeepsTheLabel() {
        val byLocale = stringsByLocale()
        assertEquals(LOCALE_COUNT, byLocale.size)
        byLocale.forEach { (dir, strings) ->
            KEYS.forEach { key ->
                val text = strings[key]
                assertTrue("$dir: $key missing", !text.isNullOrBlank())
                assertTrue("$dir: $key must carry the app label", text!!.contains(LABEL_PLACEHOLDER))
            }
        }
    }

    @Test
    fun translatedLocalesDoNotKeepTheEnglishSentence() {
        val byLocale = stringsByLocale()
        val english = byLocale.getValue(DEFAULT_LOCALE_DIR)
        byLocale.filterKeys { it != DEFAULT_LOCALE_DIR }.forEach { (dir, strings) ->
            KEYS.forEach { key -> assertFalse("$dir: $key is still English", strings[key] == english[key]) }
        }
    }

    @Test
    fun theAdapterBuildsNoMessageFromAnEnglishLiteral() {
        val wd = File(requireNotNull(System.getProperty("user.dir")))
        val adapter = sequenceOf(File(wd, "src/main/java/com/mckimquyen/adt/AppAdapter.java"), File(wd, "app/src/main/java/com/mckimquyen/adt/AppAdapter.java"))
            .first { it.isFile }.readText()
        assertTrue("positive control: the adapter reads the resources", adapter.contains("R.string.app_now_hidden"))
        assertFalse("English literal left in AppAdapter", Regex("\" is now (hidden|visible|locked|unlocked)\"").containsMatchIn(adapter))
    }
}
