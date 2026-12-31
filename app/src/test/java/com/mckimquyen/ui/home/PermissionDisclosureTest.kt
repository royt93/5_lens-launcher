package com.mckimquyen.ui.home

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.button.MaterialButton
import com.mckimquyen.R
import com.mckimquyen.search.ContactSearchUiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Play's User Data policy: say what is read and why, and take a yes, before the system permission dialog. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PermissionDisclosureTest {
    private lateinit var controller: ActivityController<Activity>
    private val activity get() = controller.get()
    private lateinit var delegate: HomeQuickActionDelegate
    private lateinit var row: View
    private lateinit var contactButton: MaterialButton
    private var searchText: CharSequence = ""

    @Before
    fun setUp() {
        controller = Robolectric.buildActivity(Activity::class.java)
        activity.setTheme(R.style.AppTheme_NoActionBar)
        controller.setup()
        delegate = HomeQuickActionDelegate(object : HomeQuickActionHost {
            override fun activity() = this@PermissionDisclosureTest.activity
            override fun searchText(): CharSequence = searchText
            override fun hideSearch() {}
            override fun refreshWebSearchFallback() {}
        })
        row = View(activity)
        contactButton = MaterialButton(activity)
        mapOf(
            "quickActionRow" to row, "quickActionDivider" to View(activity),
            "tvQuickActionLabel" to TextView(activity), "tvQuickActionValue" to TextView(activity),
            "contactActionRow" to View(activity), "contactActionDivider" to View(activity),
            "tvContactResultName" to TextView(activity), "tvContactResultPhone" to TextView(activity),
            "btContactCall" to contactButton, "btContactMessage" to MaterialButton(activity)
        ).forEach { (name, view) -> field(name).set(delegate, view) }
    }

    @After
    fun tearDown() {
        delegate.onDestroy()
        controller.pause().stop().destroy()
    }

    private fun field(name: String) = HomeQuickActionDelegate::class.java.getDeclaredField(name).apply { isAccessible = true }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun offerContacts() {
        HomeQuickActionDelegate::class.java.getDeclaredMethod("renderContactSearchState", ContactSearchUiState::class.java)
            .apply { isAccessible = true }.invoke(delegate, ContactSearchUiState.PermissionRequest)
    }

    private fun offerWifi() {
        searchText = "wifi name"
        delegate.updateQuickAction(searchText)
    }

    private fun dialog() = ShadowDialog.getLatestDialog() as? AlertDialog

    private fun press(which: Int) {
        requireNotNull(dialog()).getButton(which).performClick()
        idle()
    }

    private fun requested() = shadowOf(activity).lastRequestedPermission?.requestedPermissions?.toList()

    private fun message() = requireNotNull(dialog()).findViewById<TextView>(android.R.id.message)?.text.toString()

    @Test
    fun `contacts are explained first and requested only after a yes`() {
        offerContacts()
        contactButton.performClick()
        idle()

        assertTrue(dialog()?.isShowing == true)
        assertEquals(activity.getString(R.string.permission_disclosure_contacts_message), message())
        assertNull("nothing is asked before the yes", requested())

        press(AlertDialog.BUTTON_POSITIVE)

        assertEquals(listOf(Manifest.permission.READ_CONTACTS), requested())
    }

    @Test
    fun `declining the explanation asks for nothing`() {
        offerContacts()
        contactButton.performClick()
        idle()

        press(AlertDialog.BUTTON_NEGATIVE)

        assertNull(requested())
        assertFalse(dialog()?.isShowing == true)
    }

    @Test
    fun `location is explained first and requested only after a yes`() {
        offerWifi()
        row.performClick()
        idle()

        assertEquals(activity.getString(R.string.permission_disclosure_location_message), message())
        assertNull(requested())

        press(AlertDialog.BUTTON_POSITIVE)

        assertEquals(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), requested())
    }

    @Test
    fun `on Android 17 the yes is the system location button and nothing else is requested`() {
        val button = View(activity)
        var answer: ((Boolean?) -> Unit)? = null
        delegate.locationButtonFactoryForTest = java.util.function.BiFunction { _, onResult -> answer = { onResult.accept(it) }; button }
        offerWifi()
        row.performClick()
        idle()

        val shown = requireNotNull(dialog())
        assertNotNull("the system button sits in the explanation", button.parent)
        assertFalse(shown.getButton(AlertDialog.BUTTON_POSITIVE)?.visibility == View.VISIBLE)
        assertNull(requested())

        requireNotNull(answer)(true)
        idle()

        assertFalse(shown.isShowing)
        assertNull("the button grants by itself", requested())
    }

    @Test
    fun `a location button that cannot start says so and closes`() {
        var answer: ((Boolean?) -> Unit)? = null
        delegate.locationButtonFactoryForTest = java.util.function.BiFunction { _, onResult -> answer = { onResult.accept(it) }; View(activity) }
        offerWifi()
        row.performClick()
        idle()

        requireNotNull(answer)(null)
        idle()

        assertFalse(dialog()?.isShowing == true)
        assertEquals(activity.getString(R.string.location_button_unavailable), org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `the explanation closes with its screen`() {
        offerContacts()
        contactButton.performClick()
        idle()

        delegate.onDestroy()
        idle()

        assertFalse(dialog()?.isShowing == true)
    }

    @Test
    @Config(qualifiers = "vi")
    fun `the contact row is in the user's language`() {
        offerContacts()

        assertEquals("Cho phép danh bạ", contactButton.text.toString())
    }

    private fun answerLocationButton(granted: Boolean) {
        var answer: ((Boolean?) -> Unit)? = null
        delegate.locationButtonFactoryForTest = java.util.function.BiFunction { _, onResult -> answer = { onResult.accept(it) }; View(activity) }
        offerWifi()
        row.performClick()
        idle()
        requireNotNull(answer)(granted)
        idle()
    }

    @Test
    fun `refusing the location button offers the app settings`() {
        answerLocationButton(false)

        val snackbar = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
            .findViewById<TextView>(com.google.android.material.R.id.snackbar_text)
        assertEquals(activity.getString(R.string.permission_blocked_message), snackbar?.text.toString())
    }

    @Test
    fun `leaving the search closes the explanation`() {
        offerContacts()
        contactButton.performClick()
        idle()

        delegate.onSearchClosed()
        idle()

        assertFalse(dialog()?.isShowing == true)
        assertNull(requested())
    }

    @Test
    fun `the flashlight needs no permission`() {
        searchText = "flashlight"
        delegate.updateQuickAction(searchText)
        row.performClick()
        idle()

        assertNull(requested())
        assertEquals(PackageManager.PERMISSION_DENIED, activity.checkSelfPermission(Manifest.permission.CAMERA))
    }
}
