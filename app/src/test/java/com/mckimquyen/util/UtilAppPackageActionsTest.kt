package com.mckimquyen.util

import androidx.appcompat.view.SupportMenuInflater
import androidx.appcompat.view.menu.MenuBuilder
import com.mckimquyen.R
import com.mckimquyen.model.App
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * App info, Uninstall and the shortcut chips are addressed by package name, which the system resolves for the personal user only.
 * A row of another profile (work, clone) must not offer them, or the action lands on the personal copy of the same package.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UtilAppPackageActionsTest {
    private companion object {
        const val WORK_USER = 10
        const val PACKAGE = "com.example.mail"
    }

    private fun app(pkg: String = PACKAGE, userId: Int = 0) =
        App(packageName = pkg, name = "$pkg.Main", label = pkg, userId = userId)

    private fun inflate(menuRes: Int): MenuBuilder {
        val context = RuntimeEnvironment.getApplication()
        return MenuBuilder(context).also { SupportMenuInflater(context).inflate(menuRes, it) }
    }

    private val menus = listOf(R.menu.menu_app, R.menu.menu_search_result)

    @Test
    fun `only the personal user may use package based actions`() {
        assertTrue(UtilApp.canUsePackageActions(app()))
        assertFalse(UtilApp.canUsePackageActions(app(userId = WORK_USER)))
    }

    @Test
    fun `a work row loses App info and Uninstall in every row menu`() {
        menus.forEach { res ->
            val menu = inflate(res)
            assertTrue("positive control: $res offers both before the guard", menu.findItem(R.id.menuItemElementAppInfo).isVisible && menu.findItem(R.id.menuItemElementUninstall).isVisible)
            UtilApp.hidePackageActionsForOtherUsers(menu, app(userId = WORK_USER))
            assertFalse(menu.findItem(R.id.menuItemElementAppInfo).isVisible)
            assertFalse(menu.findItem(R.id.menuItemElementUninstall).isVisible)
        }
    }

    @Test
    fun `a personal row keeps both entries`() {
        menus.forEach { res ->
            val menu = inflate(res)
            UtilApp.hidePackageActionsForOtherUsers(menu, app())
            assertTrue(menu.findItem(R.id.menuItemElementAppInfo).isVisible)
            assertTrue(menu.findItem(R.id.menuItemElementUninstall).isVisible)
        }
    }

    @Test
    fun `bulk uninstall names only personal packages once`() {
        val selected = listOf(
            app("com.a"), app("com.a", WORK_USER), app("com.work.only", WORK_USER), app("com.c"), app("com.c")
        )
        assertEquals(listOf("com.a", "com.c"), UtilApp.uninstallablePackages(selected))
    }

    @Test
    fun `bulk uninstall of work apps alone names nothing`() {
        assertEquals(emptyList<String>(), UtilApp.uninstallablePackages(listOf(app("com.work.only", WORK_USER))))
    }

    private fun source(path: String): String {
        val wd = File(requireNotNull(System.getProperty("user.dir")))
        return sequenceOf(File(wd, path), File(wd, "app/$path")).first { it.isFile }.readText()
    }

    @Test
    fun `every call site goes through the guard`() {
        val base = "src/main/java/com/mckimquyen"
        assertTrue(source("$base/adt/AppAdapter.java").contains("hidePackageActionsForOtherUsers"))
        assertTrue(source("$base/search/SearchResultAdapter.kt").contains("hidePackageActionsForOtherUsers"))
        assertTrue(source("$base/views/LensView.kt").contains("hidePackageActionsForOtherUsers"))
        assertTrue("shortcut chips are built for the personal user only", source("$base/search/SearchResultAdapter.kt").contains("canUsePackageActions"))
        assertTrue(source("$base/ui/FrmApps.kt").contains("uninstallablePackages"))
    }
}
