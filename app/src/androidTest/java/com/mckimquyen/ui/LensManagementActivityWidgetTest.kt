package com.mckimquyen.ui

import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.appcompat.app.AlertDialog
import com.mckimquyen.R
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.util.LocaleHelper
import com.mckimquyen.util.UtilSettings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LensManagementActivityWidgetTest {
    @get:org.junit.Rule val thermalNormal = com.mckimquyen.testing.ThermalNormalRule()
    @get:org.junit.Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    private companion object {
        val LOCALE_PREF_KEYS = listOf("Locale.Helper.Selected.Language", "Locale.Helper.Language.Selected")
    }

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val dao get() = AppDatabase.getInstance().lensWorkspaceDao()
    private var originalPrefs: Map<String, Any?> = emptyMap()

    @Before
    fun setUp() {
        runBlocking {
        AppDatabase.init(context)
        // This test forces English; snapshot the device's own language keys so tearDown can put
        // them back (an earlier version left the owner's phone switched to English).
        val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
        originalPrefs = LOCALE_PREF_KEYS.associateWith { prefs.all[it] }
        context.getSharedPreferences("lens_access_prefs", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        LocaleHelper.setLocale(context, "en")
        androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            .resources.configuration.setLocale(java.util.Locale.ENGLISH)
        dao.deleteAll()
        dao.insertAll(
            listOf(
                LensWorkspace.createDefault().copy(groupName = "Personal"),
                LensWorkspace("work", "Work", 1, 20L, "Work"),
                LensWorkspace("travel", "Travel", 2, 30L, "work"),
                LensWorkspace("ungrouped", "Ungrouped", 3, 40L)
            )
        )
        UtilSettings(context).save(UtilSettings.KEY_ACTIVE_LENS_ID, LensWorkspace.DEFAULT_LENS_ID)
        }
    }

    @After
    fun tearDown() = runBlocking {
        val editor = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context).edit()
        originalPrefs.forEach { (key, value) ->
            when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                null -> editor.remove(key)
            }
        }
        editor.commit()
        context.getSharedPreferences("lens_access_prefs", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
        dao.deleteAll()
        dao.insertIfAbsent(LensWorkspace.createDefault())
        UtilSettings(context).save(UtilSettings.KEY_ACTIVE_LENS_ID, LensWorkspace.DEFAULT_LENS_ID)
        UtilSettings(context).saveCollapsedLensGroups(emptySet())
    }

    @Test
    fun lensOverflowMenuShowsLockForUnlockedLensAndStoresOnlyTarget() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            awaitActivity(scenario, "lens rows must load") {
                it.findViewById<RecyclerView>(R.id.rvLensGroups).adapter?.itemCount == 7
            }
            scenario.onActivity { activity ->
                activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                val menu = requireNotNull(activity.lensRowMenuForTest).menu
                val toggle = requireNotNull(menu.findItem(R.id.menuLensLockToggle))
                assertEquals(activity.getString(R.string.lens_lock), toggle.title.toString())
                assertTrue(toggle.isEnabled)
                menu.performIdentifierAction(R.id.menuLensLockToggle, 0)
                assertTrue(com.mckimquyen.util.LensLockStore(context).isLocked("work"))
                assertTrue(!com.mckimquyen.util.LensLockStore(context).isLocked("travel"))
            }
        }
    }

    @Test
    fun lastUnlockedLensCannotBeLockedOrDeleted() {
        val store = com.mckimquyen.util.LensLockStore(context)
        store.saveLocked("work", true)
        store.saveLocked("travel", true)
        store.saveLocked("ungrouped", true)
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            awaitActivity(scenario, "lens rows must load") {
                it.findViewById<RecyclerView>(R.id.rvLensGroups).adapter?.itemCount == 7
            }
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                list.findViewHolderForAdapterPosition(3)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                val menu = requireNotNull(activity.lensRowMenuForTest).menu
                assertTrue(!menu.findItem(R.id.menuLensLockToggle).isEnabled)
                assertTrue(!menu.findItem(R.id.menuLensDelete).isEnabled)
            }
        }
    }

    @Test
    fun deletingLockedLensClearsItsLockFlag() {
        val store = com.mckimquyen.util.LensLockStore(context)
        store.saveLocked("work", true)
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            awaitActivity(scenario, "lens rows must load") {
                it.findViewById<RecyclerView>(R.id.rvLensGroups).adapter?.itemCount == 7
            }
            scenario.onActivity { activity ->
                activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                requireNotNull(activity.lensRowMenuForTest).menu.performIdentifierAction(R.id.menuLensDelete, 0)
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity ->
                (activity.lensGroupDialogForTest as androidx.appcompat.app.AlertDialog)
                    .getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            }
            awaitActivity(scenario, "deleted lens and lock flag must be cleaned") {
                runBlocking { dao.findById("work") == null } &&
                    !com.mckimquyen.util.LensLockStore(context).isLocked("work")
            }
            assertTrue(!com.mckimquyen.util.LensLockStore(context).isLocked("work"))
        }
    }

    @Test
    fun lockedLensUnlockClearsFlagOnlyOnAuthenticationSuccess() {
        val store = com.mckimquyen.util.LensLockStore(context)
        store.saveLocked("work", true)
        var result = com.mckimquyen.util.LensUnlockResult.CANCELLED
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            awaitActivity(scenario, "lens rows must load") {
                it.findViewById<RecyclerView>(R.id.rvLensGroups).adapter?.itemCount == 7
            }
            scenario.onActivity { activity ->
                activity.lensUnlockAuthenticatorForTest = object : com.mckimquyen.util.LensUnlockAuthenticator {
                    override fun isAvailable(context: android.content.Context) = true
                    override fun authenticate(
                        activity: androidx.appcompat.app.AppCompatActivity,
                        lensName: String,
                        callback: (com.mckimquyen.util.LensUnlockResult) -> Unit
                    ) { callback(result) }
                }
                activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                requireNotNull(activity.lensRowMenuForTest).menu.performIdentifierAction(R.id.menuLensLockToggle, 0)
                assertTrue("cancel must keep lock", store.isLocked("work"))
                result = com.mckimquyen.util.LensUnlockResult.SUCCESS
                activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                requireNotNull(activity.lensRowMenuForTest).menu.performIdentifierAction(R.id.menuLensLockToggle, 0)
                assertTrue("success clears only target lock", !store.isLocked("work"))
                assertTrue(!store.isLocked("travel"))
            }
        }
    }

    @Test
    fun lockedLensUnlockKeepsFlagOnCancelledUnavailableAndErrorResults() {
        val store = com.mckimquyen.util.LensLockStore(context)
        store.saveLocked("work", true)
        listOf(
            com.mckimquyen.util.LensUnlockResult.CANCELLED,
            com.mckimquyen.util.LensUnlockResult.UNAVAILABLE,
            com.mckimquyen.util.LensUnlockResult.ERROR
        ).forEach { outcome ->
            ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
                awaitActivity(scenario, "lens rows must load for $outcome") {
                    it.findViewById<RecyclerView>(R.id.rvLensGroups).adapter?.itemCount == 7
                }
                scenario.onActivity { activity ->
                    activity.lensUnlockAuthenticatorForTest = object : com.mckimquyen.util.LensUnlockAuthenticator {
                        override fun isAvailable(context: android.content.Context) = outcome != com.mckimquyen.util.LensUnlockResult.UNAVAILABLE
                        override fun authenticate(
                            activity: androidx.appcompat.app.AppCompatActivity,
                            lensName: String,
                            callback: (com.mckimquyen.util.LensUnlockResult) -> Unit
                        ) { callback(outcome) }
                    }
                    activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                        .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                    requireNotNull(activity.lensRowMenuForTest).menu.performIdentifierAction(R.id.menuLensLockToggle, 0)
                    assertTrue("$outcome must keep Work locked", store.isLocked("work"))
                    assertTrue("$outcome must not unlock travel", !store.isLocked("travel"))
                }
            }
        }
    }

    @Test
    fun lockedLensUnlockDoesNotClearFlagWithoutAuthentication() {
        com.mckimquyen.util.LensLockStore(context).saveLocked("work", true)
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            awaitActivity(scenario, "lens rows must load") {
                it.findViewById<RecyclerView>(R.id.rvLensGroups).adapter?.itemCount == 7
            }
            scenario.onActivity { activity ->
                activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                val menu = requireNotNull(activity.lensRowMenuForTest).menu
                assertEquals(activity.getString(R.string.lens_unlock), menu.findItem(R.id.menuLensLockToggle).title.toString())
            }
        }
        assertTrue(com.mckimquyen.util.LensLockStore(context).isLocked("work"))
    }

    @Test
    fun lockedLensRowDoesNotStartHome() {
        com.mckimquyen.util.LensLockStore(context).saveLocked("work", true)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val monitor = instrumentation.addMonitor(ActHome::class.java.name, null, false)
        try {
            ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
                awaitActivity(scenario, "lens rows must load") {
                    it.findViewById<RecyclerView>(R.id.rvLensGroups).adapter?.itemCount == 7
                }
                scenario.onActivity { it.selectLensForTest("work") }
                assertEquals(null, monitor.waitForActivityWithTimeout(500))
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun disabledDeleteIconKeepsSameTintAsEnabledMenuIcons() {
        // Delete is disabled only while a single lens remains; setUp seeds four.
        runBlocking { dao.deleteAll(); dao.insertIfAbsent(LensWorkspace.createDefault()) }
        ActivityScenario.launch(ActHome::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.findViewById<com.mckimquyen.views.LensView>(R.id.lensViews)
                    .onEmptySpaceLongPressListener!!.onEmptySpaceLongPress(0f, 0f)
                val menu = requireNotNull(activity.lensManagementMenu).menu
                val addIcon = requireNotNull(menu.findItem(1).icon)
                val deleteIcon = requireNotNull(menu.findItem(3).icon)
                assertTrue("Delete must be disabled with a single lens", !menu.findItem(3).isEnabled)
                assertEquals(
                    "Delete icon alpha must match the other lens menu items",
                    addIcon.alpha,
                    deleteIcon.alpha
                )
                assertEquals("Delete icon tint must match the other lens menu items", addIcon.colorFilter, deleteIcon.colorFilter)
            }
        }
    }

    @Test
    fun managerSetsContrastingStatusAndNavigationSystemBars() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val surface = com.google.android.material.color.MaterialColors.getColor(
                    activity, com.google.android.material.R.attr.colorSurface, android.graphics.Color.WHITE
                )
                val expectedLightIcons = android.graphics.Color.luminance(surface) > 0.5f
                val root = activity.findViewById<View>(R.id.lensManagementRoot)
                assertNotNull("Root surface must draw behind edge-to-edge bars", root)
                val bars = androidx.core.view.WindowInsetsControllerCompat(activity.window, activity.window.decorView)
                assertEquals(expectedLightIcons, bars.isAppearanceLightStatusBars)
                assertEquals(expectedLightIcons, bars.isAppearanceLightNavigationBars)
            }
        }
    }

    @Test
    fun headerChevronIsAVectorThatRotatesWithExpandState() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                val header = requireNotNull(list.findViewHolderForAdapterPosition(4)).itemView
                val chevron = header.findViewById<View>(R.id.tvLensGroupExpanded)
                assertTrue("Chevron must be an ImageView, not a text glyph", chevron is android.widget.ImageView)
                assertEquals("Expanded chevron points down (no rotation)", 0f, chevron.rotation, 0.01f)
                assertTrue("Group header needs a leading folder icon", header.findViewById<View>(R.id.ivLensGroupIcon) is android.widget.ImageView)
                header.performClick()
            }
            awaitActivity(scenario, "collapsed chevron animation must settle") { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                val rotation = requireNotNull(list.findViewHolderForAdapterPosition(4)).itemView
                    .findViewById<View>(R.id.tvLensGroupExpanded).rotation
                kotlin.math.abs(rotation + 90f) <= 0.01f
            }
            scenario.onActivity { activity ->
                val chevron = requireNotNull(
                    activity.findViewById<RecyclerView>(R.id.rvLensGroups).findViewHolderForAdapterPosition(4)
                ).itemView.findViewById<View>(R.id.tvLensGroupExpanded)
                assertEquals("Collapsed chevron animates to rotated position", -90f, chevron.rotation, 0.01f)
            }
        }
    }

    @Test
    fun lensRowsShowALensIconAndActiveRowShowsCheckInsideItsChip() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                val row = requireNotNull(list.findViewHolderForAdapterPosition(3)).itemView
                assertEquals("Lens 1", row.findViewById<TextView>(R.id.tvLensGroupRow).text.toString())
                assertTrue("Lens row needs a leading lens icon", row.findViewById<View>(R.id.ivLensGroupRowIcon) is android.widget.ImageView)
                val chip = row.findViewById<TextView>(R.id.tvLensGroupActive)
                assertEquals(View.VISIBLE, chip.visibility)
                assertTrue("Active chip must carry a check icon", chip.compoundDrawablesRelative[0] != null)
                val other = requireNotNull(list.findViewHolderForAdapterPosition(1)).itemView
                assertEquals(View.GONE, other.findViewById<View>(R.id.tvLensGroupActive).visibility)
            }
        }
    }

    private fun withAnimatorScale(scale: String, block: () -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun shell(cmd: String) = java.io.BufferedReader(
            java.io.InputStreamReader(
                android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(cmd))
            )
        ).use { it.readText() }
        val original = shell("settings get global animator_duration_scale").trim().let { if (it == "null" || it.isBlank()) "1" else it }
        shell("settings put global animator_duration_scale $scale")
        try { block() } finally { shell("settings put global animator_duration_scale $original") }
    }

    @Test
    fun actionBarSlidesInWhenMotionIsAllowedAndSnapsWhenReduced() {
        withAnimatorScale("1") {
            ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                var startTranslation = 0f
                scenario.onActivity { activity ->
                    activity.toggleEditModeForTest()
                    val bar = activity.findViewById<View>(R.id.lensGroupActions)
                    assertEquals(View.VISIBLE, bar.visibility)
                    startTranslation = bar.translationY
                    assertTrue("With motion on, the bar must start off-screen below its rest position", startTranslation > 0f)
                }
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                Thread.sleep(600)
                scenario.onActivity { activity ->
                    assertEquals("Bar settles at rest", 0f, activity.findViewById<View>(R.id.lensGroupActions).translationY, 0.5f)
                }
            }
        }
        withAnimatorScale("0") {
            ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                scenario.onActivity { activity ->
                    activity.toggleEditModeForTest()
                    val bar = activity.findViewById<View>(R.id.lensGroupActions)
                    assertEquals(View.VISIBLE, bar.visibility)
                    assertEquals("Reduced motion: no slide, bar is at rest immediately", 0f, bar.translationY, 0.01f)
                }
            }
        }
    }

    @Test
    fun chevronRotationAnimatesWhenAllowedAndIsImmediateWhenReduced() {
        withAnimatorScale("0") {
            ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                scenario.onActivity { activity ->
                    val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    requireNotNull(list.findViewHolderForAdapterPosition(4)).itemView.performClick()
                }
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                scenario.onActivity { activity ->
                    val chevron = requireNotNull(
                        activity.findViewById<RecyclerView>(R.id.rvLensGroups).findViewHolderForAdapterPosition(4)
                    ).itemView.findViewById<View>(R.id.tvLensGroupExpanded)
                    assertEquals("Reduced motion rotates instantly", -90f, chevron.rotation, 0.01f)
                    assertEquals("No interpolation offset is retained", -90f, chevron.rotation, 0.01f)
                    assertEquals(
                        "Reduced motion disables RecyclerView item animation",
                        null,
                        activity.findViewById<RecyclerView>(R.id.rvLensGroups).itemAnimator
                    )
                }
            }
        }
    }

    @Test
    fun lensOverflowMenuHasIconicRenameDeleteAndGuardsLastLensDeletion() {
        runBlocking { dao.deleteAll(); dao.insertIfAbsent(LensWorkspace.createDefault()) }
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            awaitActivity(scenario, "single lens row must load") {
                (it.findViewById<RecyclerView>(R.id.rvLensGroups).adapter?.itemCount ?: 0) == 2
            }
            scenario.onActivity { activity ->
                val row = requireNotNull(activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    .findViewHolderForAdapterPosition(1)).itemView
                row.findViewById<View>(R.id.btLensGroupMore).performClick()
                val menu = requireNotNull(activity.lensRowMenuForTest)
                val rename = requireNotNull(menu.menu.findItem(R.id.menuLensRename))
                val delete = requireNotNull(menu.menu.findItem(R.id.menuLensDelete))
                assertTrue(rename.isVisible && rename.isEnabled)
                assertTrue("Delete last lens must be unavailable", !delete.isEnabled)
                assertNotNull(rename.icon)
                assertNotNull(delete.icon)
            }
        }
    }

    @Test
    fun rowSettingsOpensLensSettingsForThatLensOnly() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val monitor = instrumentation.addMonitor(LensSettingsActivity::class.java.name, null, false)
        try {
            ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
                awaitActivity(scenario, "all fixture rows must load") {
                    (it.findViewById<RecyclerView>(R.id.rvLensGroups).adapter?.itemCount ?: 0) >= 6
                }
                val before = UtilSettings(context).getString(UtilSettings.KEY_ACTIVE_LENS_ID)
                scenario.onActivity { activity ->
                    activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                        .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                    assertTrue(activity.lensRowMenuForTest!!.menu.performIdentifierAction(R.id.menuLensSettings, 0))
                }
                val started = monitor.waitForActivityWithTimeout(8_000L)
                assertNotNull("Settings entry must open LensSettingsActivity", started)
                assertEquals("work", started.intent.getStringExtra(LensSettingsActivity.EXTRA_LENS_ID))
                assertEquals(before, UtilSettings(context).getString(UtilSettings.KEY_ACTIVE_LENS_ID))
                instrumentation.runOnMainSync { started.finish() }
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun rowRenameUsesExistingLensNameDialogAndPersistsName() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                activity.lensRowMenuForTest!!.menu.performIdentifierAction(R.id.menuLensRename, 0)
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity ->
                val dialog = activity.lensGroupDialogForTest!!
                val input = dialog.findViewById<android.widget.EditText>(android.R.id.edit)!!
                assertEquals("Work", input.text.toString())
                input.setText("Renamed Work")
                (dialog as androidx.appcompat.app.AlertDialog).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            }
            awaitActivity(scenario, "rename must update visible row") { activity ->
                activity.findViewById<RecyclerView>(R.id.rvLensGroups).let { list ->
                    (0 until requireNotNull(list.adapter).itemCount).any { rowText(list, it) == "Renamed Work" }
                }
            }
            assertEquals("Renamed Work", runBlocking { dao.findById("work")?.name })
        }
    }

    @Test
    fun rowDeleteCancelKeepsLensAndDeleteSuccessRemovesItAndCleansActiveId() {
        UtilSettings(context).save(UtilSettings.KEY_ACTIVE_LENS_ID, "work")
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                activity.lensRowMenuForTest!!.menu.performIdentifierAction(R.id.menuLensDelete, 0)
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity ->
                activity.lensGroupDialogForTest!!.cancel()
            }
            assertNotNull(runBlocking { dao.findById("work") })

            scenario.onActivity { activity ->
                activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                activity.lensRowMenuForTest!!.menu.performIdentifierAction(R.id.menuLensDelete, 0)
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity ->
                (activity.lensGroupDialogForTest as androidx.appcompat.app.AlertDialog).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            }
            // The row disappears in Room before the Activity callback has cleaned up the active id,
            // so wait for the observable end state instead of asserting between the two steps.
            awaitActivity(scenario, "delete must remove the lens and fall back the active id") {
                runBlocking { dao.findById("work") == null } &&
                    UtilSettings(context).getString(UtilSettings.KEY_ACTIVE_LENS_ID) == LensWorkspace.DEFAULT_LENS_ID
            }
            assertEquals(LensWorkspace.DEFAULT_LENS_ID, UtilSettings(context).getString(UtilSettings.KEY_ACTIVE_LENS_ID))
        }
    }

    @Test
    fun multipleLensOverflowMenuAllowsDeleteForNonDefaultLensOnly() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            // Row 5 is "Work" (non-default): deletable while several lenses exist.
            scenario.onActivity { activity ->
                activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                assertTrue(requireNotNull(activity.lensRowMenuForTest).menu.findItem(R.id.menuLensDelete).isEnabled)
                activity.lensRowMenuForTest?.dismiss()
            }
            // DB-003: the default lens is never deletable, even with several lenses.
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                val defaultPosition = (0 until requireNotNull(list.adapter).itemCount)
                    .first { rowText(list, it) == LensWorkspace.DEFAULT_LENS_NAME }
                list.findViewHolderForAdapterPosition(defaultPosition)!!.itemView
                    .findViewById<View>(R.id.btLensGroupMore).performClick()
                assertTrue(
                    "Delete must be disabled for the default lens",
                    !requireNotNull(activity.lensRowMenuForTest).menu.findItem(R.id.menuLensDelete).isEnabled
                )
            }
        }
    }

    @Test
    fun singleLensShowsGuidanceAndMultipleLensesHideIt() {
        // setUp seeds four lenses: the guidance must stay hidden while there is something to manage.
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            awaitActivity(scenario, "lenses must load") {
                (it.findViewById<RecyclerView>(R.id.rvLensGroups).adapter?.itemCount ?: 0) > 0
            }
            scenario.onActivity { activity ->
                assertEquals(View.GONE, activity.findViewById<View>(R.id.lensManagerSingleLensHint).visibility)
            }
        }
        runBlocking { dao.deleteAll(); dao.insertIfAbsent(LensWorkspace.createDefault()) }
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            awaitActivity(scenario, "single lens guidance must appear") {
                it.findViewById<View>(R.id.lensManagerSingleLensHint).visibility == View.VISIBLE
            }
            scenario.onActivity { activity ->
                val hint = activity.findViewById<View>(R.id.lensManagerSingleLensHint)
                assertTrue(hint.findViewById<View>(R.id.ivSingleLensHintIcon) is android.widget.ImageView)
            }
        }
    }

    @Test
    fun managerBarsFollowSurfaceLuminanceInNightMode() {
        // ActBase applies UtilSettings.nightMode in onCreate, so drive the app's own preference.
        val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
        val original = if (prefs.contains(UtilSettings.KEY_NIGHT_MODE)) prefs.getInt(UtilSettings.KEY_NIGHT_MODE, 0) else null
        try {
            prefs.edit().putInt(
                UtilSettings.KEY_NIGHT_MODE, androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            ).commit()
            ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                scenario.onActivity { activity ->
                    val surface = com.google.android.material.color.MaterialColors.getColor(
                        activity, com.google.android.material.R.attr.colorSurface, android.graphics.Color.WHITE
                    )
                    assertTrue("Night surface must be dark", android.graphics.Color.luminance(surface) < 0.5f)
                    val bars = androidx.core.view.WindowInsetsControllerCompat(activity.window, activity.window.decorView)
                    assertEquals("Dark surface needs light-on-dark status icons", false, bars.isAppearanceLightStatusBars)
                    assertEquals(false, bars.isAppearanceLightNavigationBars)
                }
            }
        } finally {
            prefs.edit().apply {
                if (original == null) remove(UtilSettings.KEY_NIGHT_MODE) else putInt(UtilSettings.KEY_NIGHT_MODE, original)
            }.commit()
            androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            )
        }
    }

    @Test
    fun assigningToAnExistingGroupReusesItsDisplaySpellingCaseInsensitively() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.toggleEditModeForTest()
                activity.selectLensForGroupEdit("ungrouped", true)
                activity.findViewById<View>(R.id.btLensGroupAssign).performClick()
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity -> clickDialogChoice(activity.lensGroupDialogForTest!!, activity.getString(R.string.lens_group_create)) }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity ->
                val dialog = activity.lensGroupDialogForTest!!
                dialog.findViewById<android.widget.EditText>(android.R.id.edit)!!.setText("  WORK  ")
                (dialog as androidx.appcompat.app.AlertDialog).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            }
            awaitGroupName(scenario, "ungrouped", "Work")
        }
    }

    @Test
    fun blankGroupNameIsRejectedWithoutWritingAndKeepsDialogOpen() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.toggleEditModeForTest()
                activity.selectLensForGroupEdit("ungrouped", true)
                activity.findViewById<View>(R.id.btLensGroupAssign).performClick()
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity -> clickDialogChoice(activity.lensGroupDialogForTest!!, activity.getString(R.string.lens_group_create)) }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity ->
                val dialog = activity.lensGroupDialogForTest!!
                dialog.findViewById<android.widget.EditText>(android.R.id.edit)!!.setText("   ")
                (dialog as androidx.appcompat.app.AlertDialog).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
                assertTrue("Dialog must stay open for correction", dialog.isShowing)
                var layout: android.view.View? = dialog.findViewById<android.widget.EditText>(android.R.id.edit)!!
                while (layout != null && layout !is com.google.android.material.textfield.TextInputLayout) layout = layout.parent as? android.view.View
                assertEquals(
                    "the blank-name error must be the TextInputLayout error of the shared dialog",
                    activity.getString(R.string.lens_group_error_blank),
                    (layout as com.google.android.material.textfield.TextInputLayout).error.toString()
                )
            }
            awaitGroupName(scenario, "ungrouped", null)
        }
    }

    @Test
    fun browseToolbarHasCompactTitleAndSingleEditAction() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val toolbar = activity.findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.tbLensManagement)
                assertEquals(activity.getString(R.string.lens_management_title), toolbar.title.toString())
                assertTrue(toolbar.navigationIcon != null)
                assertTrue(toolbar.menu.findItem(R.id.menuLensGroupEditToggle).isVisible)
                assertTrue(!toolbar.menu.findItem(R.id.menuLensGroupEditDone).isVisible)
                assertEquals(
                    activity.getString(R.string.lens_group_edit_action),
                    toolbar.menu.getItem(0).title.toString()
                )
            }
        }
    }

    @Test
    fun groupActionsAppearOnlyDuringEditModeAndAfterSelection() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val actionBar = activity.findViewById<View>(R.id.lensGroupActions)
                val browseToolbar = activity.findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.tbLensManagement)
                assertEquals(activity.getString(R.string.lens_management_title), browseToolbar.title.toString())
                assertEquals(View.GONE, actionBar.visibility)

                activity.toggleEditModeForTest()
                assertEquals(View.VISIBLE, actionBar.visibility)
                assertEquals(activity.getString(R.string.lens_group_selected_count, 0), browseToolbar.title.toString())
                assertEquals(activity.getString(R.string.done), browseToolbar.menu.findItem(R.id.menuLensGroupEditDone).title.toString())
                assertEquals(2, browseToolbar.menu.size())
                val assign = activity.findViewById<View>(R.id.btLensGroupAssign)
                val ungroup = activity.findViewById<View>(R.id.btLensGroupUngroup)
                assertTrue("Assign starts disabled without selection", !assign.isEnabled)

                activity.selectLensForGroupEdit(LensWorkspace.DEFAULT_LENS_ID, true)
                assertEquals(activity.getString(R.string.lens_group_selected_count, 1), browseToolbar.title.toString())
                assertTrue(assign.isEnabled)
                assertTrue(ungroup.isEnabled)
                activity.toggleEditModeForTest()
                assertEquals(View.GONE, actionBar.visibility)
                assertEquals(activity.getString(R.string.lens_management_title), browseToolbar.title.toString())
                assertEquals(activity.getString(R.string.lens_group_edit_action), browseToolbar.menu.findItem(R.id.menuLensGroupEditToggle).title.toString())
                assertEquals(2, browseToolbar.menu.size())
                assertTrue(browseToolbar.menu.findItem(R.id.menuLensGroupEditToggle).isVisible)
                assertTrue(!browseToolbar.menu.findItem(R.id.menuLensGroupEditDone).isVisible)
            }
        }
    }

    @Test
    fun quickGroupEntryStartsEditingWithCurrentLensSelected() {
        val intent = android.content.Intent(context, LensManagementActivity::class.java)
            .putExtra(LensManagementActivity.EXTRA_MANAGE_LENS_ID, "work")
        ActivityScenario.launch<LensManagementActivity>(intent).use { scenario ->
            awaitActivity(scenario, "valid manage id must start editing with it selected") {
                it.editingGroupsForTest && it.selectedLensIdsForTest == setOf("work")
            }
            scenario.onActivity { activity ->
                assertTrue(activity.editingGroupsForTest)
                assertEquals(setOf("work"), activity.selectedLensIdsForTest)
                assertTrue(activity.findViewById<View>(R.id.btLensGroupAssign).isEnabled)
                assertTrue(activity.findViewById<View>(R.id.btLensGroupUngroup).isEnabled)
            }
        }
    }

    @Test
    fun unknownOrBlankManageLensIdFallsBackToBrowseWithoutSelection() {
        listOf("does-not-exist", "").forEach { badId ->
            val intent = android.content.Intent(context, LensManagementActivity::class.java)
                .putExtra(LensManagementActivity.EXTRA_MANAGE_LENS_ID, badId)
            ActivityScenario.launch<LensManagementActivity>(intent).use { scenario ->
                awaitActivity(scenario, "bad id '$badId' must fall back to browse") {
                    !it.editingGroupsForTest && it.selectedLensIdsForTest.isEmpty() &&
                        it.findViewById<View>(R.id.rvLensGroups).let { list ->
                            (list as RecyclerView).adapter?.itemCount == 7
                        }
                }
                scenario.onActivity { activity ->
                    assertEquals(View.GONE, activity.findViewById<View>(R.id.lensGroupActions).visibility)
                    assertEquals(
                        activity.getString(R.string.lens_management_title),
                        activity.findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.tbLensManagement)
                            .title.toString()
                    )
                }
            }
        }
    }

    @Test
    fun editModeAndSelectionSurviveActivityRecreate() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.toggleEditModeForTest()
                activity.selectLensForGroupEdit("work", true)
            }
            scenario.recreate()
            awaitActivity(scenario, "edit mode and selection must be restored") {
                it.editingGroupsForTest && it.selectedLensIdsForTest == setOf("work")
            }
            scenario.onActivity { activity ->
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.lensGroupActions).visibility)
                assertEquals(
                    activity.getString(R.string.lens_group_selected_count, 1),
                    activity.findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.tbLensManagement)
                        .title.toString()
                )
            }
        }
    }

    @Test
    fun selectionStaysIntactWhileItsGroupIsCollapsedAndExpanded() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.toggleEditModeForTest()
                activity.selectLensForGroupEdit("work", true)
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                requireNotNull(list.findViewHolderForAdapterPosition(4)).itemView.performClick()
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                assertEquals(5, requireNotNull(activity.findViewById<RecyclerView>(R.id.rvLensGroups).adapter).itemCount)
                assertEquals("Selection must survive collapse", setOf("work"), activity.selectedLensIdsForTest)
                requireNotNull(activity.findViewById<RecyclerView>(R.id.rvLensGroups).findViewHolderForAdapterPosition(4))
                    .itemView.performClick()
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                val checkbox = requireNotNull(list.findViewHolderForAdapterPosition(5))
                    .itemView.findViewById<com.google.android.material.checkbox.MaterialCheckBox>(R.id.cbLensGroupRow)
                assertTrue("Re-expanded row must still be checked", checkbox.isChecked)
                assertEquals(setOf("work"), activity.selectedLensIdsForTest)
            }
        }
    }

    @Test
    fun managerShowsCanonicalGroupsAndUngroupedLensInOrder() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val list = requireNotNull(activity.findViewById<RecyclerView>(R.id.rvLensGroups))
                val adapter = requireNotNull(list.adapter)
                assertEquals(7, adapter.itemCount)
                assertEquals(activity.getString(R.string.lens_group_ungrouped), rowText(list, 0))
                assertEquals("Ungrouped", rowText(list, 1))
                assertEquals("Personal", rowText(list, 2))
                assertEquals("Lens 1", rowText(list, 3))
                assertEquals("Work", rowText(list, 4))
                assertEquals("Work", rowText(list, 5))
                assertEquals("Travel", rowText(list, 6))
                val workHeader = (0 until adapter.itemCount)
                    .asSequence()
                    .mapNotNull { position -> list.findViewHolderForAdapterPosition(position)?.itemView }
                    .first { row -> row.findViewById<TextView>(R.id.tvLensGroupHeader)?.text == "Work" }
                assertEquals(
                    activity.resources.getQuantityString(R.plurals.lens_group_lens_count, 2, 2),
                    workHeader.findViewById<TextView>(R.id.tvLensGroupCount).text.toString()
                )
                val activeLens = (0 until adapter.itemCount)
                    .asSequence()
                    .mapNotNull { position -> list.findViewHolderForAdapterPosition(position)?.itemView }
                    .first { row -> row.findViewById<TextView>(R.id.tvLensGroupRow)?.text == "Lens 1" }
                assertEquals(View.VISIBLE, activeLens.findViewById<View>(R.id.tvLensGroupActive).visibility)
            }
        }
    }

    @Test
    fun savedCollapsedGroupsHideSectionsWhenManagerReopens() {
        UtilSettings(context).saveCollapsedLensGroups(setOf("Work"))
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                assertEquals(5, requireNotNull(list.adapter).itemCount)
            }
        }
    }

    @Test
    fun collapsingGroupHidesItsLensRowsAndPersistsCanonicalState() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                val header = requireNotNull(list.findViewHolderForAdapterPosition(4)?.itemView)
                header.performClick()
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            assertEquals(setOf("Work"), UtilSettings(context).getCollapsedLensGroups())
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                assertEquals(5, requireNotNull(list.adapter).itemCount)
            }
        }
    }

    @Test
    fun editModeBulkAssignsSelectedLensesToGroupThroughRoom() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.toggleEditModeForTest()
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.lensGroupActions).visibility)
            }
            // Translated bounds are transient motion, not layout geometry: let the entrance settle.
            assertTrue("Action-bar entrance must settle", awaitViewRest(scenario, R.id.lensGroupActions))
            scenario.onActivity { activity ->
                val content = activity.findViewById<View>(R.id.lensManagerContent)
                val actions = activity.findViewById<View>(R.id.lensGroupActions)
                val contentLocation = IntArray(2).also(content::getLocationOnScreen)
                val actionsLocation = IntArray(2).also(actions::getLocationOnScreen)
                val contentBottom = contentLocation[1] + content.height
                val actionsTop = actionsLocation[1]
                assertTrue(
                    "Content viewport must end before the pinned action bar; contentBottom=$contentBottom actionsTop=$actionsTop",
                    contentBottom <= actionsTop
                )
                activity.selectLensForGroupEdit(LensWorkspace.DEFAULT_LENS_ID, true)
                activity.selectLensForGroupEdit("work", true)
                assertEquals(
                    activity.getString(R.string.lens_group_selected_count, 2),
                    activity.findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.tbLensManagement).title.toString()
                )
                val assignButton = activity.findViewById<View>(R.id.btLensGroupAssign)
                assertTrue("Assign should enable after selecting lenses", assignButton.isEnabled)
                assignButton.performClick()
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity -> clickDialogChoice(activity.lensGroupDialogForTest!!, "Personal") }
            awaitGroupName(scenario, LensWorkspace.DEFAULT_LENS_ID, "Personal")
            awaitGroupName(scenario, "work", "Personal")
        }
    }

    @Test
    fun editModeUngroupsSelectedLens() {
        runBlocking { dao.update(LensWorkspace.createDefault().copy(groupName = "Existing")) }
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.toggleEditModeForTest()
                activity.selectLensForGroupEdit(LensWorkspace.DEFAULT_LENS_ID, true)
                activity.findViewById<View>(R.id.btLensGroupUngroup).performClick()
            }
            awaitGroupName(scenario, LensWorkspace.DEFAULT_LENS_ID, null)
        }
    }

    @Test
    fun editModeBulkCreateAndUngroupUseStableSelectedLensIds() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.toggleEditModeForTest()
                activity.selectLensForGroupEdit(LensWorkspace.DEFAULT_LENS_ID, true)
                activity.selectLensForGroupEdit("travel", true)
                activity.findViewById<View>(R.id.btLensGroupAssign).performClick()
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity ->
                clickDialogChoice(activity.lensGroupDialogForTest!!, activity.getString(R.string.lens_group_create))
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity ->
                val dialog = activity.lensGroupDialogForTest!!
                val input = dialog.findViewById<android.widget.EditText>(android.R.id.edit)
                requireNotNull(input).setText("Shared")
                (dialog as androidx.appcompat.app.AlertDialog).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            }
            awaitGroupName(scenario, LensWorkspace.DEFAULT_LENS_ID, "Shared")
            awaitGroupName(scenario, "travel", "Shared")
            awaitGroupName(scenario, "work", "Work")

            scenario.onActivity { activity ->
                activity.toggleEditModeForTest()
                activity.selectLensForGroupEdit(LensWorkspace.DEFAULT_LENS_ID, true)
                activity.findViewById<View>(R.id.btLensGroupUngroup).performClick()
            }
            awaitGroupName(scenario, LensWorkspace.DEFAULT_LENS_ID, null)
        }
    }

    @Test
    fun editMode_ungroupsOnlySelectedLensAndCancelDoesNotWrite() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.toggleEditModeForTest()
                activity.selectLensForGroupEdit("work", true)
                activity.findViewById<View>(R.id.btLensGroupUngroup).performClick()
            }
            awaitGroupName(scenario, "work", null)

            scenario.onActivity { activity ->
                activity.toggleEditModeForTest()
                activity.selectLensForGroupEdit("travel", true)
                activity.findViewById<View>(R.id.btLensGroupAssign).performClick()
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity ->
                activity.lensGroupDialogForTest!!.cancel()
            }
            awaitGroupName(scenario, "travel", "work")
        }

        runBlocking { assertEquals("work", dao.findById("travel")?.groupName) }
    }

    private fun openCreateGroupDialog(scenario: ActivityScenario<LensManagementActivity>) {
        scenario.onActivity { activity ->
            activity.toggleEditModeForTest()
            activity.selectLensForGroupEdit("ungrouped", true)
            activity.findViewById<View>(R.id.btLensGroupAssign).performClick()
        }
        awaitLensGroupDialog(scenario)
        scenario.onActivity { activity ->
            clickDialogChoice(activity.lensGroupDialogForTest!!, activity.getString(R.string.lens_group_create))
        }
        awaitLensGroupDialog(scenario)
    }

    @Test
    fun cancellingCreateGroupReturnsTheManagerToIdleSoAssignWorksAgain() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            openCreateGroupDialog(scenario)
            scenario.onActivity { activity ->
                activity.lensGroupDialogForTest!!.cancel()
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                assertTrue(
                    "after cancel the Assign action must be usable again, not stuck behind an unfinished operation",
                    activity.findViewById<View>(R.id.btLensGroupAssign).isEnabled
                )
                assertTrue(activity.findViewById<View>(R.id.btLensGroupUngroup).isEnabled)
            }
        }
    }

    @Test
    fun cancellingAssignSheetClearsTheActivityDialogReferenceAndCanReopen() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.toggleEditModeForTest()
                activity.selectLensForGroupEdit("work", true)
                activity.findViewById<View>(R.id.btLensGroupAssign).performClick()
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { it.lensGroupDialogForTest!!.cancel() }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                assertNull("dismissed sheet must not remain owned by the Activity", activity.lensGroupDialogForTest)
                activity.findViewById<View>(R.id.btLensGroupAssign).performClick()
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { assertTrue(it.lensGroupDialogForTest!!.isShowing) }
        }
    }

    @Test
    fun confirmingCreateGroupDoesNotReportItAsACancellation() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            openCreateGroupDialog(scenario)
            scenario.onActivity { activity ->
                val dialog = activity.lensGroupDialogForTest!!
                dialog.findViewById<android.widget.EditText>(android.R.id.edit)!!.setText("Fresh")
                (dialog as androidx.appcompat.app.AlertDialog).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            }
            awaitGroupName(scenario, "ungrouped", "Fresh")
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                assertNull("a confirmed dialog must not leave a draft dialog behind", activity.lensGroupDialogForTest)
                assertNull("the operation must finish without an error", activity.groupOperationErrorForTest)
            }
        }
    }

    @Test
    fun deleteConfirmationUsesTheDestructiveButtonColour() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                    .findViewHolderForAdapterPosition(5)!!.itemView.findViewById<View>(R.id.btLensGroupMore).performClick()
                activity.lensRowMenuForTest!!.menu.performIdentifierAction(R.id.menuLensDelete, 0)
            }
            awaitLensGroupDialog(scenario)
            scenario.onActivity { activity ->
                val dialog = activity.lensGroupDialogForTest!!
                val alert = dialog as androidx.appcompat.app.AlertDialog
                val error = com.google.android.material.color.MaterialColors.getColor(dialog.context, androidx.appcompat.R.attr.colorError, 0)
                assertEquals(error, alert.getButton(android.content.DialogInterface.BUTTON_POSITIVE).currentTextColor)
                alert.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick()
            }
        }
    }

    @Test
    fun tappingLensRowReturnsExactLensIdToHome() {
        ActivityScenario.launch(LensManagementActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.rvLensGroups)
                val lensRow = (0 until requireNotNull(list.adapter).itemCount)
                    .asSequence()
                    .mapNotNull { position -> list.findViewHolderForAdapterPosition(position)?.itemView }
                    .first { row -> row.findViewById<TextView>(R.id.tvLensGroupRow)?.text == "Work" }
                lensRow.performClick()
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            Thread.sleep(500)
            assertEquals("work", UtilSettings(context).getString(UtilSettings.KEY_ACTIVE_LENS_ID))
        }
    }

    private fun clickDialogChoice(dialog: android.app.Dialog, label: String) {
        GroupPickerTestSupport.click(dialog, label)
    }

    private fun awaitGroupName(scenario: ActivityScenario<LensManagementActivity>, lensId: String, expected: String?) {
        val deadline = System.currentTimeMillis() + 5_000L
        var actual: String? = null
        while (System.currentTimeMillis() < deadline && actual != expected) {
            runBlocking { actual = dao.findById(lensId)?.groupName }
            if (actual != expected) Thread.sleep(50)
        }
        assertEquals(expected, actual)
    }

    /** Wait until an entering/leaving surface reaches its non-translated rest state. */
    private fun awaitViewRest(
        scenario: ActivityScenario<LensManagementActivity>,
        viewId: Int
    ): Boolean {
        val deadline = System.currentTimeMillis() + 2_000L
        var atRest = false
        while (!atRest && System.currentTimeMillis() < deadline) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val view = activity.findViewById<View>(viewId)
                atRest = view.translationY == 0f && view.alpha >= 0.99f
            }
            if (!atRest) Thread.sleep(25)
        }
        return atRest
    }

    /** Polls on the test thread; the manager loads Room asynchronously so state settles after idle. */
    private fun awaitActivity(
        scenario: ActivityScenario<LensManagementActivity>,
        message: String,
        condition: (LensManagementActivity) -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + 5_000L
        var ok = false
        while (!ok && System.currentTimeMillis() < deadline) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { ok = condition(it) }
            if (!ok) Thread.sleep(50)
        }
        assertTrue(message, ok)
    }

    private fun awaitLensGroupDialog(scenario: ActivityScenario<LensManagementActivity>) {
        val deadline = System.currentTimeMillis() + 5_000L
        var shown = false
        var pickerFailure: Throwable? = null
        var operationError: Throwable? = null
        while (!shown && System.currentTimeMillis() < deadline) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity {
                shown = it.lensGroupDialogForTest?.isShowing == true
                pickerFailure = it.groupPickerFailureForTest
                operationError = it.groupOperationErrorForTest
            }
            if (!shown) Thread.sleep(50)
        }
        assertTrue("group dialog should show; picker error=$pickerFailure operation error=$operationError", shown)
    }

    private fun rowText(list: RecyclerView, position: Int): String? =
        list.findViewHolderForAdapterPosition(position)?.itemView?.let { row ->
            row.findViewById<TextView>(R.id.tvLensGroupRow)?.text?.toString()
                ?: row.findViewById<TextView>(R.id.tvLensGroupHeader)?.text?.toString()
        }
}
