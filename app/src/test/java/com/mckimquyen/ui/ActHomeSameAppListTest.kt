package com.mckimquyen.ui

import com.mckimquyen.app.RApplication
import com.mckimquyen.model.App
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = RApplication::class)
class ActHomeSameAppListTest {
    private val home = Robolectric.buildActivity(ActHome::class.java).get()

    private fun app(lensId: String = "default", iconCacheKey: String = "key#1") = App(
        id = 1, packageName = "com.same.app", name = "Main", label = "Same", iconCacheKey = iconCacheKey, lensId = lensId
    )

    @Test
    fun identicalListsAreTheSame() {
        assertTrue(home.isSameAppList(listOf(app()), listOf(app())))
    }

    @Test
    fun aLensSwitchThatOnlyChangesTheLensIdIsNotTheSameList() {
        assertFalse(home.isSameAppList(listOf(app(lensId = "a")), listOf(app(lensId = "b"))))
    }

    @Test
    fun anIconCacheKeyChangeIsNotTheSameList() {
        assertFalse(home.isSameAppList(listOf(app(iconCacheKey = "pack1#1")), listOf(app(iconCacheKey = "pack2#1"))))
    }
}
