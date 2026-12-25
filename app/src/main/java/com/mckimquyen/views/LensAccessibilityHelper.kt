package com.mckimquyen.views

import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.VisibleForTesting
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import com.mckimquyen.R
import com.mckimquyen.model.App

/**
 * A11Y-001: Virtual accessibility node hierarchy for [LensView].
 *
 * Exposes each app icon drawn on the custom canvas as an accessible virtual view
 * to screen readers (TalkBack), supporting touch-exploration, D-pad/keyboard navigation,
 * action clicks, and action long-clicks.
 */
class LensAccessibilityHelper(
    private val host: LensView,
    private val appProvider: () -> List<App>?,
    private val rectProvider: (index: Int, outRect: Rect) -> Boolean,
    private val onAppClicked: (index: Int) -> Unit,
    private val onAppLongClicked: ((index: Int) -> Boolean)? = null,
    // UI-024: defaults to "off" so existing tests that don't pass this still get the pre-badge
    // announcement behavior rather than silently depending on a real SharedPreferences read.
    private val showBadgesSettingProvider: () -> Boolean = { false },
    private val onAppHidden: ((index: Int) -> Unit)? = null,
    private val onAppMoveRequested: ((index: Int) -> Unit)? = null,
    /** FISH-038: read on every populate, so TalkBack never offers a move while no other lens exists. */
    private val moveAvailableProvider: () -> Boolean = { false },
    /** FISH-029 (the only owner-approved TalkBack exception): one host-level focus toggle, never per app node. */
    private val focusLockPinnedProvider: () -> Boolean = { false },
    private val onFocusLockToggle: (() -> Boolean)? = null,
    /** FISH-035: one list step per call (+1 forward, -1 back); true when the order will change. */
    private val onRotateOrder: ((steps: Int) -> Boolean)? = null,
    /** A11Y-003: the gestures a screen-reader user cannot make; each is one host-level action, never per app node. */
    private val onOpenSearch: (() -> Boolean)? = null,
    private val onSwitchLens: ((forward: Boolean) -> Boolean)? = null,
    private val onAdjustCurvature: ((increase: Boolean) -> Boolean)? = null,
    private val onOpenLensMenu: (() -> Boolean)? = null
) : ExploreByTouchHelper(host) {

    override fun onPopulateNodeForHost(node: AccessibilityNodeInfoCompat) {
        super.onPopulateNodeForHost(node)
        if (onFocusLockToggle != null) {
            node.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                R.id.action_toggle_focus_lock, host.context.getString(R.string.lens_focus_lock_action)
            ))
            node.stateDescription = host.context.getString(
                if (focusLockPinnedProvider()) R.string.lens_focus_locked else R.string.lens_focus_unlocked
            )
        }
        // FISH-035 (owner-approved extension): exactly two host-level actions, never on app nodes.
        if (onRotateOrder != null) {
            node.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                R.id.action_rotate_order_forward, host.context.getString(R.string.lens_rotate_forward_action)
            ))
            node.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                R.id.action_rotate_order_back, host.context.getString(R.string.lens_rotate_back_action)
            ))
        }
        addGestureActions(node)
    }

    private fun addHostAction(node: AccessibilityNodeInfoCompat, id: Int, label: Int) {
        node.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(id, host.context.getString(label)))
    }

    private fun addGestureActions(node: AccessibilityNodeInfoCompat) {
        if (onOpenSearch != null) addHostAction(node, R.id.action_open_search, R.string.lens_search_action)
        if (onSwitchLens != null && moveAvailableProvider()) {
            addHostAction(node, R.id.action_previous_lens, R.string.lens_previous_action)
            addHostAction(node, R.id.action_next_lens, R.string.lens_next_action)
        }
        if (onAdjustCurvature != null) {
            addHostAction(node, R.id.action_curvature_increase, R.string.lens_curvature_increase_action)
            addHostAction(node, R.id.action_curvature_decrease, R.string.lens_curvature_decrease_action)
        }
        if (onOpenLensMenu != null) addHostAction(node, R.id.action_open_lens_menu, R.string.lens_menu_action)
    }

    private val gestureActionIds = setOf(
        R.id.action_open_search, R.id.action_previous_lens, R.id.action_next_lens,
        R.id.action_curvature_increase, R.id.action_curvature_decrease, R.id.action_open_lens_menu
    )

    private fun performGestureAction(action: Int): Boolean = when (action) {
        R.id.action_open_search -> onOpenSearch?.invoke()
        R.id.action_previous_lens -> if (moveAvailableProvider()) onSwitchLens?.invoke(false) else false
        R.id.action_next_lens -> if (moveAvailableProvider()) onSwitchLens?.invoke(true) else false
        R.id.action_curvature_increase -> onAdjustCurvature?.invoke(true)
        R.id.action_curvature_decrease -> onAdjustCurvature?.invoke(false)
        R.id.action_open_lens_menu -> onOpenLensMenu?.invoke()
        else -> false
    } == true

    private fun labelFor(app: App): String =
        if (LensView.shouldDrawNotificationBadge(showBadgesSettingProvider(), app.notificationCount)) {
            host.context.getString(R.string.notification_badge_count_description, app.label.toString(), app.notificationCount)
        } else {
            app.label.toString()
        }

    override fun performAccessibilityAction(host: android.view.View, action: Int, args: Bundle?): Boolean = when {
        action in gestureActionIds -> performGestureAction(action)
        action == R.id.action_toggle_focus_lock && onFocusLockToggle != null -> onFocusLockToggle.invoke()
        action == R.id.action_rotate_order_forward && onRotateOrder != null -> onRotateOrder.invoke(ROTATE_STEP_FORWARD)
        action == R.id.action_rotate_order_back && onRotateOrder != null -> onRotateOrder.invoke(ROTATE_STEP_BACK)
        else -> super.performAccessibilityAction(host, action, args)
    }

    override fun getVirtualViewAt(x: Float, y: Float): Int {
        val apps = appProvider() ?: return INVALID_ID
        val rect = Rect()
        val xi = x.toInt()
        val yi = y.toInt()
        for (i in apps.indices) {
            if (rectProvider(i, rect) && rect.contains(xi, yi)) {
                return i
            }
        }
        return INVALID_ID
    }

    override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
        val apps = appProvider() ?: return
        for (i in apps.indices) {
            virtualViewIds.add(i)
        }
    }

    override fun onPopulateNodeForVirtualView(virtualViewId: Int, node: AccessibilityNodeInfoCompat) {
        val apps = appProvider()
        if (apps == null || virtualViewId !in apps.indices) {
            node.text = ""
            node.contentDescription = ""
            node.setBoundsInParent(Rect(0, 0, 1, 1))
            return
        }

        val label = labelFor(apps[virtualViewId])

        node.text = label
        node.contentDescription = label
        node.className = "android.widget.Button"
        node.isFocusable = true
        node.isClickable = true
        node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
        if (onAppLongClicked != null) {
            node.isLongClickable = true
            node.addAction(AccessibilityNodeInfoCompat.ACTION_LONG_CLICK)
        }

        if (onAppHidden != null) {
            node.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                R.id.menuItemHideFromLens, host.context.getString(R.string.lens_hide_app)
            ))
        }

        if (onAppMoveRequested != null && moveAvailableProvider()) {
            node.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                R.id.menuItemMoveToLens, host.context.getString(R.string.menu_move_to_lens)
            ))
        }

        val bounds = Rect()
        if (rectProvider(virtualViewId, bounds) && !bounds.isEmpty) {
            node.setBoundsInParent(bounds)
        } else {
            node.setBoundsInParent(Rect(0, 0, 1, 1))
        }
    }

    override fun onPerformActionForVirtualView(
        virtualViewId: Int,
        action: Int,
        arguments: Bundle?
    ): Boolean {
        val apps = appProvider() ?: return false
        if (virtualViewId !in apps.indices) return false

        return when (action) {
            AccessibilityNodeInfoCompat.ACTION_CLICK -> {
                onAppClicked(virtualViewId)
                true
            }
            AccessibilityNodeInfoCompat.ACTION_LONG_CLICK -> {
                onAppLongClicked?.invoke(virtualViewId) ?: false
            }
            R.id.menuItemHideFromLens -> {
                val hide = onAppHidden ?: return false
                hide(virtualViewId)
                true
            }
            R.id.menuItemMoveToLens -> {
                val move = onAppMoveRequested ?: return false
                if (!moveAvailableProvider()) return false
                move(virtualViewId)
                true
            }
            else -> false
        }
    }

    override fun onPopulateEventForVirtualView(virtualViewId: Int, event: AccessibilityEvent) {
        val apps = appProvider()
        if (apps != null && virtualViewId in apps.indices) {
            val label = labelFor(apps[virtualViewId])
            event.contentDescription = label
            event.text.add(label)
        }
    }

    @VisibleForTesting
    internal fun testPopulateNodeForHost(node: AccessibilityNodeInfoCompat) = onPopulateNodeForHost(node)

    @VisibleForTesting
    internal fun testPopulateEventForVirtualView(id: Int, event: AccessibilityEvent) =
        onPopulateEventForVirtualView(id, event)

    @VisibleForTesting
    internal fun testPerformActionForHost(action: Int) = performAccessibilityAction(host, action, null)

    @VisibleForTesting
    internal fun testGetVirtualViewAt(x: Float, y: Float): Int = getVirtualViewAt(x, y)

    @VisibleForTesting
    internal fun testGetVisibleVirtualViews(ids: MutableList<Int>) = getVisibleVirtualViews(ids)

    @VisibleForTesting
    internal fun testPopulateNodeForVirtualView(id: Int, node: AccessibilityNodeInfoCompat) =
        onPopulateNodeForVirtualView(id, node)

    @VisibleForTesting
    internal fun testPerformActionForVirtualView(id: Int, action: Int, args: Bundle?) =
        onPerformActionForVirtualView(id, action, args)

    private companion object {
        const val ROTATE_STEP_FORWARD = 1
        const val ROTATE_STEP_BACK = -1
    }
}
