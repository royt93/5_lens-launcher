package com.mckimquyen.feature.vip

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VipRewardStringsTest {

    private val resDir = File("src/main/res")

    private fun vipStringFiles(): List<File> =
        resDir.listFiles { f -> f.isDirectory && f.name.matches(Regex("values(-[a-z]{2})?")) }
            .orEmpty()
            .map { File(it, "strings_vip.xml") }
            .filter { it.exists() }

    private fun File.stringValue(name: String): String? =
        Regex("""<string name="$name">([^<]*)</string>""").find(readText())?.groupValues?.get(1)

    @Test
    fun `every locale has a reward title that is not the generic failed title`() {
        val files = vipStringFiles()
        assertEquals(17, files.size)
        files.forEach { file ->
            val title = file.stringValue("vip_reward_none_title")
            assertTrue("${file.parentFile.name} lacks vip_reward_none_title", !title.isNullOrBlank())
            assertNotEquals("${file.parentFile.name} reuses the failed title", file.stringValue("vip_failed_title"), title)
        }
    }

    @Test
    fun `reward message no longer claims the video could not load in the source locale`() {
        val message = File(resDir, "values/strings_vip.xml").stringValue("vip_ad_reward_failed_message").orEmpty()
        assertTrue(message.startsWith("Reward not received"))
    }
}
