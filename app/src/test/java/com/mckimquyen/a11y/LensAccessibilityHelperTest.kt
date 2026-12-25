package com.mckimquyen.a11y

import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import androidx.test.core.app.ApplicationProvider
import com.mckimquyen.model.App
import com.mckimquyen.views.LensAccessibilityHelper
import com.mckimquyen.views.LensView
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A11Y-001: Unit tests for [LensAccessibilityHelper] virtual view hierarchy.
 *
 * Verifies that custom canvas coordinates are correctly resolved to virtual view IDs,
 * accessibility node info is properly populated with app labels and button semantics,
 * and accessibility click/long-click actions dispatch to registered handlers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensAccessibilityHelperTest {

    private lateinit var context: Context
    private lateinit var mockLensView: LensView
    private lateinit var sampleApps: List<App>
    private val appRects = mutableMapOf<Int, Rect>()
    private var lastClickedIndex = -1
    private var lastLongClickedIndex = -1

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        mockLensView = mock(LensView::class.java)
        // Unit tests run without merged Android resources (see FISH-011: enabling them runs the real
        // RApplication), so the three FISH-029 strings are stubbed on a mocked context.
        val stringContext = mock(Context::class.java)
        `when`(stringContext.getString(com.mckimquyen.R.string.lens_focus_lock_action)).thenReturn(ACTION_TITLE)
        `when`(stringContext.getString(com.mckimquyen.R.string.lens_focus_locked)).thenReturn(STATE_LOCKED)
        `when`(stringContext.getString(com.mckimquyen.R.string.lens_focus_unlocked)).thenReturn(STATE_RELEASED)
        `when`(stringContext.getString(com.mckimquyen.R.string.lens_rotate_forward_action)).thenReturn(ROTATE_FORWARD)
        `when`(stringContext.getString(com.mckimquyen.R.string.lens_rotate_back_action)).thenReturn(ROTATE_BACK)
        `when`(stringContext.getString(com.mckimquyen.R.string.lens_search_action)).thenReturn(SEARCH_LABEL)
        `when`(stringContext.getString(com.mckimquyen.R.string.lens_previous_action)).thenReturn(PREVIOUS_LABEL)
        `when`(stringContext.getString(com.mckimquyen.R.string.lens_next_action)).thenReturn(NEXT_LABEL)
        `when`(stringContext.getString(com.mckimquyen.R.string.lens_curvature_increase_action)).thenReturn(CURVE_UP_LABEL)
        `when`(stringContext.getString(com.mckimquyen.R.string.lens_curvature_decrease_action)).thenReturn(CURVE_DOWN_LABEL)
        `when`(stringContext.getString(com.mckimquyen.R.string.lens_menu_action)).thenReturn(MENU_LABEL)
        `when`(stringContext.getString(com.mckimquyen.R.string.notification_badge_count_description, "Calculator", 3)).thenReturn("Calculator, 3 unread")
        `when`(mockLensView.context).thenReturn(stringContext)

        sampleApps = listOf(
            App(id = 1, label = "Calculator", packageName = "com.android.calculator2", name = "CalculatorActivity"),
            App(id = 2, label = "Camera", packageName = "com.android.camera2", name = "CameraActivity"),
            App(id = 3, label = "Settings", packageName = "com.android.settings", name = "SettingsActivity")
        )

        appRects[0] = Rect(10, 10, 50, 50)
        appRects[1] = Rect(60, 10, 100, 50)
        appRects[2] = Rect(110, 10, 150, 50)

        lastClickedIndex = -1
        lastLongClickedIndex = -1
        rotateCalls = mutableListOf()
        rotateResult = true
        hostCalls = mutableListOf()
        hostResult = true
    }

    private var focusPinned = false
    private var focusToggleCalls = 0
    private var focusToggleResult = true
    private var rotateCalls = mutableListOf<Int>()
    private var rotateResult = true
    private var hostCalls = mutableListOf<String>()
    private var hostResult = true

    private fun createHelper(
        apps: List<App>? = sampleApps,
        showBadgesSetting: Boolean = false,
        withFocusLock: Boolean = false,
        withRotate: Boolean = false,
        withHostActions: Boolean = false,
        otherLensExists: Boolean = false
    ): LensAccessibilityHelper {
        return LensAccessibilityHelper(
            host = mockLensView,
            appProvider = { apps },
            rectProvider = { index, outRect ->
                val r = appRects[index]
                if (r != null) {
                    outRect.set(r)
                    true
                } else {
                    false
                }
            },
            onAppClicked = { index -> lastClickedIndex = index },
            onAppLongClicked = { index ->
                lastLongClickedIndex = index
                true
            },
            showBadgesSettingProvider = { showBadgesSetting },
            moveAvailableProvider = { otherLensExists },
            focusLockPinnedProvider = { focusPinned },
            onOpenSearch = if (withHostActions) { { hostCalls += "search"; hostResult } } else null,
            onSwitchLens = if (withHostActions) { { forward -> hostCalls += if (forward) "next" else "previous"; hostResult } } else null,
            onAdjustCurvature = if (withHostActions) { { increase -> hostCalls += if (increase) "curve+" else "curve-"; hostResult } } else null,
            onOpenLensMenu = if (withHostActions) { { hostCalls += "menu"; hostResult } } else null,
            onFocusLockToggle = if (withFocusLock) {
                { focusToggleCalls++; if (focusToggleResult) focusPinned = !focusPinned; focusToggleResult }
            } else null,
            onRotateOrder = if (withRotate) {
                { steps -> rotateCalls += steps; rotateResult }
            } else null
        )
    }

    @Test
    fun `getVirtualViewAt - resolves correct app index when touching inside item bounds`() {
        val helper = createHelper()

        // Point inside App 0 (Rect: 10, 10, 50, 50)
        val id0 = helper.testGetVirtualViewAt(25f, 25f)
        assertEquals(0, id0)

        // Point inside App 1 (Rect: 60, 10, 100, 50)
        val id1 = helper.testGetVirtualViewAt(80f, 30f)
        assertEquals(1, id1)

        // Point inside App 2 (Rect: 110, 10, 150, 50)
        val id2 = helper.testGetVirtualViewAt(120f, 40f)
        assertEquals(2, id2)
    }

    @Test
    fun `getVirtualViewAt - returns INVALID_ID when touching outside any item bounds`() {
        val helper = createHelper()

        val idOutside = helper.testGetVirtualViewAt(200f, 200f)
        assertEquals(ExploreByTouchHelper.INVALID_ID, idOutside)
    }

    @Test
    fun `getVirtualViewAt - returns INVALID_ID when app list is null`() {
        val helper = createHelper(apps = null)

        val id = helper.testGetVirtualViewAt(25f, 25f)
        assertEquals(ExploreByTouchHelper.INVALID_ID, id)
    }

    @Test
    fun `getVisibleVirtualViews - populates all virtual view IDs`() {
        val helper = createHelper()
        val ids = mutableListOf<Int>()

        helper.testGetVisibleVirtualViews(ids)

        assertEquals(listOf(0, 1, 2), ids)
    }

    @Test
    fun `onPopulateNodeForVirtualView - populates label, class name and actions`() {
        val helper = createHelper()
        val platformNode = AccessibilityNodeInfo.obtain()
        val node = AccessibilityNodeInfoCompat.wrap(platformNode)

        helper.testPopulateNodeForVirtualView(1, node)

        assertEquals("Camera", node.contentDescription)
        assertEquals("Camera", node.text)
        assertEquals("android.widget.Button", node.className)
        assertTrue(node.isClickable)
        assertTrue(node.isFocusable)
        assertTrue(node.isLongClickable)

        val bounds = Rect()
        @Suppress("DEPRECATION")
        node.getBoundsInParent(bounds)
        assertEquals(Rect(60, 10, 100, 50), bounds)
    }

    @Test
    fun `onPopulateNodeForVirtualView - UI-024 stays silent on unread count when badges setting is off`() {
        val appsWithBadge = listOf(sampleApps[0].copyWithNotificationCount(3), sampleApps[1], sampleApps[2])
        val helper = createHelper(apps = appsWithBadge, showBadgesSetting = false)
        val node = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())

        helper.testPopulateNodeForVirtualView(0, node)

        assertEquals("Calculator", node.contentDescription)
    }

    @Test
    fun `onPerformActionForVirtualView - ACTION_CLICK triggers onAppClicked`() {
        val helper = createHelper()

        val result = helper.testPerformActionForVirtualView(
            id = 2,
            action = AccessibilityNodeInfoCompat.ACTION_CLICK,
            args = null
        )

        assertTrue(result)
        assertEquals(2, lastClickedIndex)
    }

    @Test
    fun `onPerformActionForVirtualView - ACTION_LONG_CLICK triggers onAppLongClicked`() {
        val helper = createHelper()

        val result = helper.testPerformActionForVirtualView(
            id = 0,
            action = AccessibilityNodeInfoCompat.ACTION_LONG_CLICK,
            args = null
        )

        assertTrue(result)
        assertEquals(0, lastLongClickedIndex)
    }

    @Test
    fun `onPerformActionForVirtualView - unknown action returns false`() {
        val helper = createHelper()

        val result = helper.testPerformActionForVirtualView(
            id = 0,
            action = AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD,
            args = null
        )

        assertFalse(result)
        assertEquals(-1, lastClickedIndex)
    }

    // ============================================================ FISH-029 (narrow TalkBack exception)

    @Test
    fun `host node exposes exactly one toggle focus lock action and app nodes do not`() {
        val helper = createHelper(withFocusLock = true)
        val host = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())
        helper.testPopulateNodeForHost(host)
        val ids = host.actionList.map { it.id }
        assertEquals(1, ids.count { it == com.mckimquyen.R.id.action_toggle_focus_lock })
        assertEquals(ACTION_TITLE, host.actionList.first { it.id == com.mckimquyen.R.id.action_toggle_focus_lock }.label)

        val app = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())
        helper.testPopulateNodeForVirtualView(0, app)
        assertFalse(app.actionList.any { it.id == com.mckimquyen.R.id.action_toggle_focus_lock })
    }

    @Test
    fun `host action toggles deterministically and reports state description`() {
        val helper = createHelper(withFocusLock = true)
        assertTrue(helper.testPerformActionForHost(com.mckimquyen.R.id.action_toggle_focus_lock))
        assertTrue(focusPinned)
        val pinned = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())
        helper.testPopulateNodeForHost(pinned)
        assertEquals(STATE_LOCKED, pinned.stateDescription)

        assertTrue(helper.testPerformActionForHost(com.mckimquyen.R.id.action_toggle_focus_lock))
        assertFalse(focusPinned)
        val released = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())
        helper.testPopulateNodeForHost(released)
        assertEquals(STATE_RELEASED, released.stateDescription)
        assertEquals(2, focusToggleCalls)
    }

    @Test
    fun `host action reports failure and leaves state unchanged when the view cannot toggle`() {
        focusToggleResult = false
        val helper = createHelper(withFocusLock = true)
        assertFalse(helper.testPerformActionForHost(com.mckimquyen.R.id.action_toggle_focus_lock))
        assertFalse(focusPinned)
    }

    @Test
    fun `no focus lock action without a toggle handler`() {
        val helper = createHelper(withFocusLock = false)
        val host = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())
        helper.testPopulateNodeForHost(host)
        assertFalse(host.actionList.any { it.id == com.mckimquyen.R.id.action_toggle_focus_lock })
        assertFalse(helper.testPerformActionForHost(com.mckimquyen.R.id.action_toggle_focus_lock))
    }

    // ============================================================ FISH-035 (owner-approved TalkBack extension)

    @Test
    fun `host node exposes exactly one forward and one back rotate action and app nodes do not`() {
        val helper = createHelper(withFocusLock = true, withRotate = true)
        val host = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())
        helper.testPopulateNodeForHost(host)
        val forward = com.mckimquyen.R.id.action_rotate_order_forward
        val back = com.mckimquyen.R.id.action_rotate_order_back
        assertEquals(1, host.actionList.count { it.id == forward })
        assertEquals(1, host.actionList.count { it.id == back })
        assertEquals(ROTATE_FORWARD, host.actionList.first { it.id == forward }.label)
        assertEquals(ROTATE_BACK, host.actionList.first { it.id == back }.label)
        assertEquals("focus lock action is unchanged", 1, host.actionList.count { it.id == com.mckimquyen.R.id.action_toggle_focus_lock })

        val app = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())
        helper.testPopulateNodeForVirtualView(0, app)
        assertFalse(app.actionList.any { it.id == forward || it.id == back })
    }

    @Test
    fun `forward performs plus one and back performs minus one`() {
        val helper = createHelper(withRotate = true)
        assertTrue(helper.testPerformActionForHost(com.mckimquyen.R.id.action_rotate_order_forward))
        assertTrue(helper.testPerformActionForHost(com.mckimquyen.R.id.action_rotate_order_back))
        assertEquals(listOf(1, -1), rotateCalls)
    }

    @Test
    fun `rotate actions report failure when the view refuses`() {
        rotateResult = false
        val helper = createHelper(withRotate = true)
        assertFalse(helper.testPerformActionForHost(com.mckimquyen.R.id.action_rotate_order_forward))
        assertFalse(helper.testPerformActionForHost(com.mckimquyen.R.id.action_rotate_order_back))
        assertEquals("the handler was asked once per action", listOf(1, -1), rotateCalls)
    }

    @Test
    fun `without a rotate handler there are no rotate actions and performing them fails`() {
        val helper = createHelper(withFocusLock = true, withRotate = false)
        val host = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())
        helper.testPopulateNodeForHost(host)
        assertFalse(host.actionList.any { it.id == com.mckimquyen.R.id.action_rotate_order_forward })
        assertFalse(host.actionList.any { it.id == com.mckimquyen.R.id.action_rotate_order_back })
        assertTrue("focus lock still present", host.actionList.any { it.id == com.mckimquyen.R.id.action_toggle_focus_lock })
        assertFalse(helper.testPerformActionForHost(com.mckimquyen.R.id.action_rotate_order_forward))
        assertTrue(rotateCalls.isEmpty())
    }

    @Test
    fun `rotate actions alone do not add a focus lock state description`() {
        val helper = createHelper(withFocusLock = false, withRotate = true)
        val host = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())
        helper.testPopulateNodeForHost(host)
        assertNull(host.stateDescription)
        assertFalse(host.actionList.any { it.id == com.mckimquyen.R.id.action_toggle_focus_lock })
    }

    // ============================================================ A11Y-003 (owner reopened 2026-12-25): host-level gesture actions

    private fun hostNode(helper: LensAccessibilityHelper) =
        AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain()).also { helper.testPopulateNodeForHost(it) }

    private val searchId = com.mckimquyen.R.id.action_open_search
    private val previousId = com.mckimquyen.R.id.action_previous_lens
    private val nextId = com.mckimquyen.R.id.action_next_lens
    private val curveUpId = com.mckimquyen.R.id.action_curvature_increase
    private val curveDownId = com.mckimquyen.R.id.action_curvature_decrease
    private val menuId = com.mckimquyen.R.id.action_open_lens_menu

    @Test
    fun `host exposes search curvature and menu actions with labels, and lens switching only when another lens exists`() {
        val single = hostNode(createHelper(withHostActions = true, otherLensExists = false))
        assertEquals(SEARCH_LABEL, single.actionList.single { it.id == searchId }.label)
        assertEquals(CURVE_UP_LABEL, single.actionList.single { it.id == curveUpId }.label)
        assertEquals(CURVE_DOWN_LABEL, single.actionList.single { it.id == curveDownId }.label)
        assertEquals(MENU_LABEL, single.actionList.single { it.id == menuId }.label)
        assertFalse("a single lens has nothing to switch to", single.actionList.any { it.id == previousId || it.id == nextId })

        val many = hostNode(createHelper(withHostActions = true, otherLensExists = true))
        assertEquals(PREVIOUS_LABEL, many.actionList.single { it.id == previousId }.label)
        assertEquals(NEXT_LABEL, many.actionList.single { it.id == nextId }.label)
    }

    @Test
    fun `each host action reaches its handler with the right direction`() {
        val helper = createHelper(withHostActions = true, otherLensExists = true)
        assertTrue(helper.testPerformActionForHost(searchId))
        assertTrue(helper.testPerformActionForHost(previousId))
        assertTrue(helper.testPerformActionForHost(nextId))
        assertTrue(helper.testPerformActionForHost(curveUpId))
        assertTrue(helper.testPerformActionForHost(curveDownId))
        assertTrue(helper.testPerformActionForHost(menuId))
        assertEquals(listOf("search", "previous", "next", "curve+", "curve-", "menu"), hostCalls)
    }

    @Test
    fun `host actions report failure when the view refuses`() {
        hostResult = false
        val helper = createHelper(withHostActions = true, otherLensExists = true)
        listOf(searchId, previousId, nextId, curveUpId, curveDownId, menuId).forEach {
            assertFalse(helper.testPerformActionForHost(it))
        }
        assertEquals("the handler was still asked once per action", 6, hostCalls.size)
    }

    @Test
    fun `switching lenses is refused while no other lens exists and the handler is not asked`() {
        val helper = createHelper(withHostActions = true, otherLensExists = false)
        assertFalse(helper.testPerformActionForHost(previousId))
        assertFalse(helper.testPerformActionForHost(nextId))
        assertTrue(hostCalls.isEmpty())
    }

    @Test
    fun `without host handlers there are no host actions and performing them fails`() {
        val helper = createHelper(withHostActions = false, otherLensExists = true)
        val node = hostNode(helper)
        listOf(searchId, previousId, nextId, curveUpId, curveDownId, menuId).forEach { id ->
            assertFalse(node.actionList.any { it.id == id })
            assertFalse(helper.testPerformActionForHost(id))
        }
        assertTrue(hostCalls.isEmpty())
    }

    @Test
    fun `app nodes never carry the host actions`() {
        val helper = createHelper(withHostActions = true, otherLensExists = true)
        val app = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())
        helper.testPopulateNodeForVirtualView(0, app)
        val hostIds = setOf(searchId, previousId, nextId, curveUpId, curveDownId, menuId)
        assertFalse(app.actionList.any { it.id in hostIds })
    }

    @Test
    fun `the spoken event text is the same label as the node, badge included`() {
        val apps = listOf(sampleApps[0].copyWithNotificationCount(3), sampleApps[1], sampleApps[2])
        val helper = createHelper(apps = apps, showBadgesSetting = true)
        val node = AccessibilityNodeInfoCompat.wrap(AccessibilityNodeInfo.obtain())
        helper.testPopulateNodeForVirtualView(0, node)
        val event = android.view.accessibility.AccessibilityEvent.obtain()
        helper.testPopulateEventForVirtualView(0, event)
        assertEquals("positive control: the node carries the badge", "Calculator, 3 unread", node.text.toString())
        assertEquals(node.text.toString(), event.contentDescription.toString())
        assertEquals(listOf(node.text.toString()), event.text.map { it.toString() })
    }

    private companion object {
        const val SEARCH_LABEL = "Open search"
        const val PREVIOUS_LABEL = "Previous lens"
        const val NEXT_LABEL = "Next lens"
        const val CURVE_UP_LABEL = "Increase curvature"
        const val CURVE_DOWN_LABEL = "Decrease curvature"
        const val MENU_LABEL = "Manage lenses"
        const val ROTATE_FORWARD = "Rotate order forward"
        const val ROTATE_BACK = "Rotate order back"
        const val ACTION_TITLE = "Toggle focus lock"
        const val STATE_LOCKED = "Focus locked"
        const val STATE_RELEASED = "Focus released"
    }
}
