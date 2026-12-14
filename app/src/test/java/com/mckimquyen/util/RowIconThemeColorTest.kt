package com.mckimquyen.util

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Row icons drawn without a tint must follow the theme, or they vanish on one of the two surfaces. */
class RowIconThemeColorTest {
    private val rowIcons = listOf(
        "ic_center_focus_24dp", "ic_apps_24dp", "ic_history_24dp", "ic_policy_24dp", "ic_search_24dp",
        "ic_workspace_premium", "ic_card_giftcard", "ic_confirmation_number", "ic_play_circle", "ic_restore"
    )

    private fun vector(name: String) = File("src/main/res/drawable/$name.xml").readText()

    @Test
    fun `row icons never hardcode white or black`() {
        rowIcons.forEach { name ->
            val xml = vector(name)
            assertFalse("$name hardcodes a fixed colour", Regex("""(fillColor|strokeColor)="(@android:color/(white|black)|#[0-9A-Fa-f]{6,8})"""").containsMatchIn(xml))
            assertTrue("$name must use the theme primary", xml.contains("?attr/colorPrimary"))
        }
    }

    @Test
    fun `row icons do not bake a grey colorControlNormal tint`() {
        rowIcons.forEach { assertFalse("$it carries a baked grey tint", vector(it).contains("colorControlNormal")) }
    }
}
