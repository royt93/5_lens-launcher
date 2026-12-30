package com.mckimquyen.ui

import android.app.Application
import android.os.Looper
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.mckimquyen.util.LocaleHelper
import com.mckimquyen.util.UtilSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LanguageSheetDismissTest {

    private val context get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() = UtilSettings(context).save(UtilSettings.KEY_READ_POLICY, true)

    private fun ActivityController<ActSettings>.sheet(): BottomSheetDialogFragment? {
        shadowOf(Looper.getMainLooper()).idle()
        get().supportFragmentManager.executePendingTransactions()
        return get().supportFragmentManager.findFragmentByTag(TAG) as? BottomSheetDialogFragment
    }

    @Test
    fun `closing the first launch language sheet without a choice does not bring it back`() {
        val controller = Robolectric.buildActivity(ActSettings::class.java).setup()
        val sheet = controller.sheet()
        assertNotNull("positive control: the first launch shows the sheet", sheet)

        sheet?.dialog?.cancel()
        assertNull("positive control: the sheet closed", controller.sheet())
        controller.pause().resume()

        assertNull("returning to the screen must not show it again", controller.sheet())
        assertTrue(LocaleHelper.isLanguageSelected(context))
    }

    @Test
    fun `a sheet that only went away with its screen is still offered next time`() {
        val controller = Robolectric.buildActivity(ActSettings::class.java).setup()
        assertNotNull(controller.sheet())

        controller.pause().stop().destroy()

        assertFalse("the user never closed it", LocaleHelper.isLanguageSelected(context))
    }

    private companion object {
        const val TAG = "LanguageFirstLaunchBottomSheet"
    }
}
