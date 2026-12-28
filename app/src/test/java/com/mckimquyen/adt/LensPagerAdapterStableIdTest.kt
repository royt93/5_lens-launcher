package com.mckimquyen.adt

import com.mckimquyen.model.LensWorkspace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class LensPagerAdapterStableIdTest {

    @Test
    fun `lens ids with the same hashCode still get different item ids`() {
        // "Aa" and "BB" share hashCode 2112: an edited backup can carry such ids.
        assertEquals("Aa".hashCode(), "BB".hashCode())
        val adapter = LensPagerAdapter { _, _ -> }
        adapter.submitLenses(listOf(LensWorkspace(id = "Aa", name = "A"), LensWorkspace(id = "BB", name = "B", orderIndex = 1)))

        assertNotEquals(adapter.getItemId(0), adapter.getItemId(1))
    }

    @Test
    fun `an item id follows its lens when the list changes`() {
        val adapter = LensPagerAdapter { _, _ -> }
        val first = LensWorkspace(id = "one", name = "1")
        val second = LensWorkspace(id = "two", name = "2", orderIndex = 1)
        adapter.submitLenses(listOf(first, second))
        val secondId = adapter.getItemId(1)

        adapter.submitLenses(listOf(second))

        assertEquals(secondId, adapter.getItemId(0))
    }
}
