package com.mckimquyen.a11y

import android.widget.TextView
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mckimquyen.R
import com.mckimquyen.gesture.EdgeSwipeDirection
import com.mckimquyen.ui.ActHome
import com.mckimquyen.views.LensView
import com.mckimquyen.views.OnEdgeSwipeListener
import com.mckimquyen.views.OnEmptySpaceLongPressListener
import com.mckimquyen.views.OnSearchSwipeDownListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A11Y-003 on a device: real strings, and the actions go through the framework's own dispatch (`performAccessibilityAction`). */
@RunWith(AndroidJUnit4::class)
class LensGestureActionsAccessibilityTest {
    @get:org.junit.Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Test
    fun theHostNodeOffersLabelledActionsAndEachOneReachesItsGestureListener() {
        val context = instrumentation.targetContext
        val calls = ArrayList<String>()
        val labels = HashMap<Int, String>()
        val performed = HashMap<Int, Boolean>()
        instrumentation.runOnMainSync {
            val view = LensView(context)
            view.setHasOtherLenses(true)
            view.onSearchSwipeDownListener = OnSearchSwipeDownListener { calls += "search" }
            view.onEdgeSwipeListener = OnEdgeSwipeListener { calls += it.name }
            view.onEmptySpaceLongPressListener = OnEmptySpaceLongPressListener { _, _ -> calls += "menu" }
            val node = AccessibilityNodeInfoCompat.wrap(view.createAccessibilityNodeInfo())
            node.actionList.forEach { labels[it.id] = it.label?.toString().orEmpty() }
            listOf(
                R.id.action_open_search, R.id.action_previous_lens, R.id.action_next_lens, R.id.action_open_lens_menu
            ).forEach { performed[it] = view.performAccessibilityAction(it, null) }
        }
        mapOf(
            R.id.action_open_search to R.string.lens_search_action,
            R.id.action_previous_lens to R.string.lens_previous_action,
            R.id.action_next_lens to R.string.lens_next_action,
            R.id.action_curvature_increase to R.string.lens_curvature_increase_action,
            R.id.action_curvature_decrease to R.string.lens_curvature_decrease_action,
            R.id.action_open_lens_menu to R.string.lens_menu_action
        ).forEach { (id, string) ->
            assertEquals("label of action $id", context.getString(string), labels[id])
        }
        assertTrue("every performed action reports success: $performed", performed.values.all { it })
        assertEquals(listOf("search", EdgeSwipeDirection.PREVIOUS.name, EdgeSwipeDirection.NEXT.name, "menu"), calls)
    }

    @Test
    fun theLensNameTellsTalkBackWhatATapDoes() {
        var label: String? = null
        ActivityScenario.launch(ActHome::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val name = activity.findViewById<TextView>(R.id.tvLensName)
                val node = AccessibilityNodeInfoCompat.wrap(name.createAccessibilityNodeInfo())
                label = node.actionList.firstOrNull { it.id == AccessibilityNodeInfoCompat.ACTION_CLICK }?.label?.toString()
            }
        }
        assertEquals(instrumentation.targetContext.getString(R.string.lens_menu_action), label)
    }
}
