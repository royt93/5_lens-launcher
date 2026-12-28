package com.mckimquyen.util

import android.graphics.Color
import com.mckimquyen.enums.SortType
import com.mckimquyen.model.App
import com.mckimquyen.model.PinnedZone
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Pins the order each SortType label promises in strings.xml ("Newest First", "Most Opened", ...).
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UtilAppSorterTest {
    private fun app(
        label: String,
        installDate: Long = 0,
        openCount: Long = 0,
        color: Int = Color.RED,
        zone: PinnedZone = PinnedZone.NONE,
        favorite: Boolean = false,
        order: Int = -1,
        folder: String? = null
    ) = App(
        label = label, packageName = "pkg.$label", name = label, installDate = installDate, openCount = openCount,
        paletteColor = color, pinnedZone = zone, isFavorite = favorite, orderNumber = order, folderName = folder
    )

    private fun sorted(type: SortType, vararg apps: App): List<String> {
        val list = arrayListOf(*apps)
        UtilAppSorter.sort(list, type)
        return list.map { it.label.toString() }
    }

    private val plain = arrayOf(
        app("Beta", installDate = 20, openCount = 5, color = Color.GREEN),
        app("alpha", installDate = 30, openCount = 1, color = Color.RED),
        app("Gamma", installDate = 10, openCount = 9, color = Color.BLUE)
    )

    @Test
    fun `app name ascending ignores case`() =
        assertEquals(listOf("alpha", "Beta", "Gamma"), sorted(SortType.LABEL_ASCENDING, *plain))

    @Test
    fun `app name ascending puts an accented letter next to its base letter`() {
        val previous = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.FRANCE)
        try {
            assertEquals(
                listOf("Apple", "Élan", "Zoom"),
                sorted(SortType.LABEL_ASCENDING, app("Zoom"), app("Élan"), app("Apple"))
            )
        } finally {
            java.util.Locale.setDefault(previous)
        }
    }

    @Test
    fun `app name ascending keeps a Turkish dotless i in its alphabetical place`() {
        val previous = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"))
        try {
            assertEquals(
                listOf("Ibis", "Jazz"),
                sorted(SortType.LABEL_ASCENDING, app("Jazz"), app("Ibis"))
            )
        } finally {
            java.util.Locale.setDefault(previous)
        }
    }

    @Test
    fun `app name descending is the reverse`() =
        assertEquals(listOf("Gamma", "Beta", "alpha"), sorted(SortType.LABEL_DESCENDING, *plain))

    @Test
    fun `install date ascending is labelled Newest First`() =
        assertEquals(listOf("alpha", "Beta", "Gamma"), sorted(SortType.INSTALL_DATE_ASCENDING, *plain))

    @Test
    fun `install date descending is labelled Oldest First`() =
        assertEquals(listOf("Gamma", "Beta", "alpha"), sorted(SortType.INSTALL_DATE_DESCENDING, *plain))

    @Test
    fun `open count ascending is labelled Most Opened`() =
        assertEquals(listOf("Gamma", "Beta", "alpha"), sorted(SortType.OPEN_COUNT_ASCENDING, *plain))

    @Test
    fun `open count descending is labelled Least Opened`() =
        assertEquals(listOf("alpha", "Beta", "Gamma"), sorted(SortType.OPEN_COUNT_DESCENDING, *plain))

    @Test
    fun `icon colour sorts by hue in both directions`() {
        // Hue: red 0, green 120, blue 240. Ascending is the current "Light to Dark" order, i.e. highest hue first.
        assertEquals(listOf("Gamma", "Beta", "alpha"), sorted(SortType.ICON_COLOR_ASCENDING, *plain))
        assertEquals(listOf("alpha", "Beta", "Gamma"), sorted(SortType.ICON_COLOR_DESCENDING, *plain))
    }

    @Test
    fun `pinned start zone comes first and end zone last whatever the base sort`() {
        val result = sorted(
            SortType.LABEL_ASCENDING,
            app("a-end", zone = PinnedZone.END), app("b-mid"), app("c-start", zone = PinnedZone.START)
        )

        assertEquals(listOf("c-start", "b-mid", "a-end"), result)
    }

    @Test
    fun `favorites lead their zone and the base sort decides inside each group`() {
        val result = sorted(SortType.LABEL_ASCENDING, app("a"), app("c", favorite = true), app("b", favorite = true))

        assertEquals(listOf("b", "c", "a"), result)
    }

    @Test
    fun `an explicit custom order beats the base sort and unordered apps go last`() {
        val result = sorted(SortType.LABEL_ASCENDING, app("a"), app("b", order = 1), app("c", order = 0))

        assertEquals(listOf("c", "b", "a"), result)
    }

    @Test
    fun `apps without a folder sort before foldered apps and folders compare ignoring case`() {
        val result = sorted(
            SortType.LABEL_ASCENDING,
            app("a", folder = "Work"), app("b"), app("c", folder = "games")
        )

        assertEquals(listOf("b", "c", "a"), result)
    }

    @Test
    fun `an empty list and a single app are left alone`() {
        assertEquals(emptyList<String>(), sorted(SortType.LABEL_ASCENDING))
        assertEquals(listOf("only"), sorted(SortType.OPEN_COUNT_ASCENDING, app("only")))
    }
}
