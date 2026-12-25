package com.mckimquyen.views

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.widget.PopupMenu
import com.mckimquyen.R
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.model.PinnedZone
import com.mckimquyen.util.BitmapCache
import com.mckimquyen.util.LensAppScope
import com.mckimquyen.util.UtilSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** The long-press app menu: which entries it offers and what each one does, through the real view. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewQuickActionsMenuTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 4
        const val ICON_PX = 48
        const val PINNED_INDEX = 1
        const val FIRST = 0
    }

    private lateinit var activity: Activity
    private lateinit var parent: FrameLayout
    private lateinit var view: LensView
    private lateinit var settings: UtilSettings

    private fun appsWithPinnedSecond() = ArrayList((0 until APP_COUNT).map { i ->
        App(
            id = i, packageName = "com.qa.t$i", name = "T$i", label = "T $i", iconCacheKey = "qat#$i",
            pinnedZone = if (i == PINNED_INDEX) PinnedZone.START else PinnedZone.NONE
        )
    })

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val apps = appsWithPinnedSecond()
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        apps.forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setTheme(R.style.AppTheme_NoActionBar)
        parent = FrameLayout(activity)
        activity.setContentView(parent)
        settings = UtilSettings(activity)
        view = LensView(activity).apply {
            setPackageManager(activity.packageManager)
            setApps(apps)
        }
        parent.addView(view, FrameLayout.LayoutParams(SIZE_PX, SIZE_PX))
        view.measure(
            View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, SIZE_PX, SIZE_PX)
        view.draw(Canvas())
    }

    private fun openMenu(index: Int): PopupMenu {
        assertTrue("positive control: the menu opened for $index", view.showAppOptionsAtIndex(index))
        return requireNotNull(view.quickActionsMenuForTest) { "no popup was shown" }
    }

    private fun PopupMenu.click(id: Int) {
        val item = requireNotNull(menu.findItem(id)) { "no item $id" }
        assertTrue("item $id must be enabled and visible", item.isEnabled && item.isVisible)
        assertTrue("the click was handled", (menu as androidx.appcompat.view.menu.MenuBuilder).performItemAction(item, 0))
    }

    @Test
    fun aPlainAppOffersInfoUninstallPinAndHideButNotUnpinMoveOrRemove() {
        val menu = openMenu(FIRST).menu
        assertTrue(menu.findItem(R.id.menuItemElementAppInfo).isVisible)
        assertTrue(menu.findItem(R.id.menuItemElementUninstall).isVisible)
        assertTrue(menu.findItem(R.id.menuItemHideFromLens).isVisible)
        assertFalse("not pinned, so nothing to unpin", menu.findItem(R.id.menuItemUnpin).isVisible)
        assertFalse("a single lens has nowhere to move to", menu.findItem(R.id.menuItemMoveToLens).isVisible)
        assertFalse("an all-apps lens has no per-lens list to remove from", menu.findItem(R.id.menuItemRemoveFromLens).isVisible)
    }

    @Test
    fun aPinnedAppOffersUnpin() {
        assertTrue(openMenu(PINNED_INDEX).menu.findItem(R.id.menuItemUnpin).isVisible)
    }

    @Test
    fun anotherLensAddsMoveAndASelectedLensAddsRemove() {
        view.setHasOtherLenses(true)
        settings.saveLensAppScope(view.lensId, LensAppScope.SELECTED)
        val menu = openMenu(FIRST).menu
        assertTrue(menu.findItem(R.id.menuItemMoveToLens).isVisible)
        assertTrue(menu.findItem(R.id.menuItemRemoveFromLens).isVisible)
    }

    @Test
    fun anIndexOutsideTheListOpensNothing() {
        assertFalse(view.showAppOptionsAtIndex(-1))
        assertFalse(view.showAppOptionsAtIndex(APP_COUNT))
        assertNull(view.quickActionsMenuForTest)
    }

    @Test
    fun appInfoAndUninstallStartTheSystemScreensForThatPackage() {
        openMenu(FIRST).click(R.id.menuItemElementAppInfo)
        val info = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertNotNull(info)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, info.action)
        assertEquals("package:com.qa.t0", info.dataString)
        openMenu(FIRST).click(R.id.menuItemElementUninstall)
        val delete = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals(Intent.ACTION_DELETE, delete.action)
        assertEquals("package:com.qa.t0", delete.dataString)
    }

    @Test
    fun hidingAnAppStoresItsIdentifierForThisLensOnly() {
        val hidden = view.displayedApps[FIRST].identifier
        assertFalse("positive control: nothing hidden yet", hidden in settings.getLensHiddenAppIds(view.lensId))
        openMenu(FIRST).click(R.id.menuItemHideFromLens)
        assertTrue(hidden in settings.getLensHiddenAppIds(view.lensId))
        assertTrue("another lens is untouched", settings.getLensHiddenAppIds("other").isEmpty())
    }

    @Test
    fun pinningTellsTheRestOfTheAppAndConfirmsToTheUser() {
        openMenu(FIRST).click(R.id.menuItemPinStart)
        assertEquals(RuntimeEnvironment.getApplication().getString(R.string.organization_saved), ShadowToast.getTextOfLatestToast())
        val broadcasts = shadowOf(RuntimeEnvironment.getApplication()).broadcastIntents
        assertTrue("the apps-edited receiver was told", broadcasts.any { it.component?.className?.contains("AppsEditedReceiver") == true })
    }

    @Test
    fun anUnknownItemIsNotHandled() {
        val popup = openMenu(FIRST)
        val foreign = popup.menu.add("x")
        assertFalse("an unknown id is left to the system", (popup.menu as androidx.appcompat.view.menu.MenuBuilder).performItemAction(foreign, 0))
    }

    @Test
    fun aSecondMenuReplacesTheFirstAndDismissingItLeavesNoAnchorBehind() {
        val childrenBefore = parent.childCount
        val first = openMenu(FIRST)
        val second = openMenu(PINNED_INDEX)
        assertNotSame(first, second)
        assertEquals("one anchor at a time", childrenBefore + 1, parent.childCount)
        second.dismiss()
        assertEquals("the anchor is removed with its menu", childrenBefore, parent.childCount)
    }
}
